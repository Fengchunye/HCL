import net from 'node:net';
import { performance } from 'node:perf_hooks';
import { SERVERS, splitAddress } from './config.mjs';

const PROTOCOL_VERSION = 769;
const MAX_PACKET_SIZE = 1_500_000;
const DEFAULT_TIMEOUT = 5000;
const PUBLIC_PROVIDERS = ['mcstatus.io', 'mcsrvstat.us'];

export function encodeVarInt(value) {
  let n = Number(value) >>> 0;
  const bytes = [];
  do {
    let byte = n & 0x7f;
    n >>>= 7;
    if (n !== 0) byte |= 0x80;
    bytes.push(byte);
  } while (n !== 0);
  return Buffer.from(bytes);
}

/** Returns `{ value, size }` or null when the buffer does not hold a full varint. */
export function readVarInt(buffer, offset = 0) {
  let value = 0;
  let size = 0;
  while (true) {
    if (offset + size >= buffer.length) return null;
    const byte = buffer[offset + size];
    value |= (byte & 0x7f) << (7 * size);
    size += 1;
    if ((byte & 0x80) === 0) return { value: value >>> 0, size };
    if (size >= 5) return null;
  }
}

export function encodeString(value) {
  const body = Buffer.from(String(value), 'utf8');
  return Buffer.concat([encodeVarInt(body.length), body]);
}

function packet(id, payload) {
  const body = Buffer.concat([encodeVarInt(id), payload]);
  return Buffer.concat([encodeVarInt(body.length), body]);
}

export function buildStatusRequest(host, port) {
  const portBytes = Buffer.alloc(2);
  portBytes.writeUInt16BE(port, 0);
  const handshake = Buffer.concat([
    encodeVarInt(PROTOCOL_VERSION),
    encodeString(host),
    portBytes,
    encodeVarInt(1),
  ]);
  return Buffer.concat([
    packet(0, handshake),
    packet(0, Buffer.alloc(0)),
  ]);
}

/**
 * Modern Minecraft server-list ping (1.7+).
 * Resolves with the raw JSON response and the time-to-status in milliseconds.
 */
export function minecraftPing(host, port = 25565, { timeoutMs = DEFAULT_TIMEOUT } = {}) {
  return new Promise((resolve, reject) => {
    let settled = false;
    let buffer = Buffer.alloc(0);
    let startedAt = performance.now();
    const socket = net.connect({ host, port });
    socket.setNoDelay(true);

    const finish = (error, value) => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      socket.destroy();
      if (error) reject(error);
      else resolve(value);
    };

    const timer = setTimeout(() => {
      const error = new Error('连接超时');
      error.code = 'ETIMEDOUT';
      finish(error);
    }, timeoutMs);

    socket.once('connect', () => {
      startedAt = performance.now();
      socket.write(buildStatusRequest(host, port));
    });

    socket.on('data', (chunk) => {
      buffer = Buffer.concat([buffer, chunk]);
      if (buffer.length > MAX_PACKET_SIZE) {
        const error = new Error('服务器返回的数据过大');
        error.code = 'INVALID_RESPONSE';
        finish(error);
        return;
      }
      while (true) {
        const length = readVarInt(buffer, 0);
        if (!length) break;
        if (length.value > MAX_PACKET_SIZE) {
          const error = new Error('服务器返回的数据无效');
          error.code = 'INVALID_RESPONSE';
          finish(error);
          return;
        }
        const packetStart = length.size;
        const packetEnd = packetStart + length.value;
        if (buffer.length < packetEnd) break;
        const body = buffer.subarray(packetStart, packetEnd);
        buffer = buffer.subarray(packetEnd);
        const id = readVarInt(body, 0);
        if (!id || id.value !== 0) continue;
        const strLength = readVarInt(body, id.size);
        if (!strLength) continue;
        const jsonStart = id.size + strLength.size;
        const jsonEnd = jsonStart + strLength.value;
        if (body.length < jsonEnd) continue;
        try {
          const raw = JSON.parse(body.subarray(jsonStart, jsonEnd).toString('utf8'));
          finish(null, {
            raw,
            latencyMs: Math.max(0, Math.round(performance.now() - startedAt)),
          });
        } catch {
          const error = new Error('服务器返回的数据无效');
          error.code = 'INVALID_RESPONSE';
          finish(error);
        }
        return;
      }
    });

    socket.once('error', (error) => finish(error));
    socket.once('end', () => {
      const error = new Error('服务器关闭了连接');
      error.code = 'ECONNRESET';
      finish(error);
    });
  });
}

/** Flatten a Minecraft chat component / MOTD into clean, readable text. */
export function flattenDescription(description) {
  const chunks = [];
  const walk = (node) => {
    if (node == null) return;
    if (typeof node === 'string' || typeof node === 'number') {
      chunks.push(String(node));
      return;
    }
    if (Array.isArray(node)) {
      for (const child of node) walk(child);
      return;
    }
    if (typeof node === 'object') {
      if (typeof node.text === 'string' || typeof node.text === 'number') {
        chunks.push(String(node.text));
      }
      if (Array.isArray(node.extra)) {
        for (const child of node.extra) walk(child);
      }
    }
  };
  walk(description);
  return chunks
    .join('')
    .replace(/§[0-9a-fk-orx]/gi, '')
    .replace(/\r\n?/g, '\n')
    .split('\n')
    .map((line) => line.replace(/[ \t]+$/g, ''))
    .join('\n')
    .trim();
}

function safeIcon(icon) {
  if (typeof icon !== 'string' || !icon) return null;
  const value = icon.startsWith('data:image/png;base64,')
    ? icon
    : `data:image/png;base64,${icon}`;
  if (!value.startsWith('data:image/png;base64,')) return null;
  if (value.length > 200_000) return null;
  if (!/^data:image\/png;base64,[A-Za-z0-9+/=\s]+$/.test(value)) return null;
  return value;
}

function safePlayerList(list) {
  if (!Array.isArray(list)) return [];
  return list
    .map((item) => {
      if (typeof item === 'string') return item;
      if (item && typeof item.name === 'string') return item.name;
      if (item && typeof item.name_clean === 'string') return item.name_clean;
      return '';
    })
    .filter(Boolean)
    .slice(0, 30);
}

function toCount(value) {
  const n = Number(value);
  if (!Number.isFinite(n) || n < 0) return 0;
  return Math.round(n);
}

function normalizeDirect(raw, latencyMs, fallbackMotd = '') {
  const players = raw && typeof raw.players === 'object' ? raw.players : {};
  const version = raw && raw.version;
  const versionName = typeof version === 'string'
    ? version
    : version && typeof version.name === 'string'
      ? version.name
      : '';
  return {
    online: true,
    players: {
      online: toCount(players.online),
      max: toCount(players.max),
      list: safePlayerList(players.sample ?? players.list),
    },
    version: {
      name: versionName,
      protocol: version && Number.isFinite(version.protocol) ? version.protocol : null,
    },
    motd: flattenDescription(raw?.description) || fallbackMotd,
    icon: safeIcon(raw?.icon ?? raw?.favicon),
    latencyMs: Number.isFinite(latencyMs) ? Math.max(0, Math.round(latencyMs)) : null,
  };
}

function cleanString(value, fallback = '') {
  if (typeof value === 'string') return value.trim() || fallback;
  if (Array.isArray(value)) {
    return value.filter((line) => typeof line === 'string').join('\n').trim() || fallback;
  }
  return fallback;
}

async function fetchJson(url, { timeoutMs = 5000, fetchImpl = fetch } = {}) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const response = await fetchImpl(url, {
      signal: controller.signal,
      headers: {
        accept: 'application/json',
        'user-agent': 'HaiCubeMobile/1.0 (+https://www.haicube.top/)',
      },
    });
    if (!response.ok) {
      const error = new Error(`HTTP ${response.status}`);
      error.code = 'HTTP_ERROR';
      throw error;
    }
    return await response.json();
  } finally {
    clearTimeout(timer);
  }
}

async function queryProvider(provider, address, options = {}) {
  const { timeoutMs = 4500, fetchImpl = fetch } = options;
  const startedAt = performance.now();
  if (provider === 'mcstatus.io') {
    const url = `https://api.mcstatus.io/v2/status/java/${encodeURIComponent(address)}`;
    const data = await fetchJson(url, { timeoutMs, fetchImpl });
    if (data?.online !== true) {
      const error = new Error('服务器当前离线');
      error.code = 'OFFLINE';
      throw error;
    }
    const motd = cleanString(data.motd?.clean);
    const list = safePlayerList(data.players?.list);
    return {
      online: true,
      players: {
        online: toCount(data.players?.online),
        max: toCount(data.players?.max),
        list,
      },
      version: {
        name: cleanString(data.version?.name_clean ?? data.version?.name),
        protocol: null,
      },
      motd,
      icon: safeIcon(data.icon),
      latencyMs: Math.max(0, Math.round(performance.now() - startedAt)),
      provider: 'mcstatus.io',
    };
  }
  if (provider === 'mcsrvstat.us') {
    const url = `https://api.mcsrvstat.us/3/${encodeURIComponent(address)}`;
    const data = await fetchJson(url, { timeoutMs, fetchImpl });
    if (data?.online !== true) {
      const error = new Error('服务器当前离线');
      error.code = 'OFFLINE';
      throw error;
    }
    const motd = cleanString(data.motd?.clean);
    return {
      online: true,
      players: {
        online: toCount(data.players?.online),
        max: toCount(data.players?.max),
        list: safePlayerList(data.players?.list ?? data.players?.sample),
      },
      version: {
        name: cleanString(data.version),
        protocol: null,
      },
      motd,
      icon: safeIcon(data.icon),
      latencyMs: Math.max(0, Math.round(performance.now() - startedAt)),
      provider: 'mcsrvstat.us',
    };
  }
  throw new Error(`Unknown status provider: ${provider}`);
}

function friendlyFailure(errors) {
  const codes = new Set();
  for (const error of errors) {
    if (!error) continue;
    if (error.code) codes.add(error.code);
    if (error.name === 'AbortError' || error.name === 'TimeoutError') codes.add('ETIMEDOUT');
    if (/超时|timeout/i.test(String(error.message))) codes.add('ETIMEDOUT');
  }
  if (codes.has('ENOTFOUND')) return '域名解析失败';
  if (codes.has('ECONNREFUSED')) return '服务器拒绝连接';
  if (codes.has('ETIMEDOUT')) return '连接超时';
  return '无法连接服务器';
}

function collectErrors(target, error) {
  if (!error) return;
  if (Array.isArray(error.errors)) {
    for (const child of error.errors) collectErrors(target, child);
    return;
  }
  target.push(error);
}

function serverBase(server) {
  return {
    id: server.id,
    name: server.name,
    type: server.type,
    description: server.description,
    versionHint: server.versionHint || '',
    tags: server.tags || [],
    addresses: server.addresses,
    mapUrl: server.mapUrl || null,
  };
}

function offlineServer(server, { error, probedAt, primaryAddress, errorCode = 'OFFLINE' } = {}) {
  return {
    ...serverBase(server),
    online: false,
    players: { online: 0, max: 0, list: [] },
    version: { name: '', protocol: null },
    motd: '',
    icon: null,
    latencyMs: null,
    provider: null,
    probedAddress: primaryAddress || null,
    error: error || '无法连接服务器',
    errorCode,
    probedAt: probedAt || Date.now(),
  };
}

/**
 * Query one server group: direct protocol ping first (all probeable lines in
 * parallel), then the public status APIs as a fallback.
 */
export async function queryServer(server, options = {}) {
  const {
    timeoutMs = DEFAULT_TIMEOUT,
    providerTimeoutMs = 4500,
    providerGraceMs = 1200,
    directPing = minecraftPing,
    providers = PUBLIC_PROVIDERS,
    fetchImpl = fetch,
  } = options;
  const probedAt = Date.now();
  const probeable = (server.addresses || []).filter((entry) => entry.probe !== false);
  const primary = (server.addresses || []).find((entry) => entry.primary) || server.addresses?.[0];
  const errors = [];

  let initialDirect = null;
  if (probeable.length > 0) {
    const attempts = probeable.map(async (entry) => {
      const { host, port } = splitAddress(entry.address);
      const rawResult = await directPing(host, port, { timeoutMs });
      return {
        entry,
        raw: rawResult.raw,
        latencyMs: rawResult.latencyMs,
      };
    });
    const directPromise = Promise.any(attempts);
    const directSettled = directPromise.then(
      (value) => ({ ok: true, value }),
      (error) => ({ ok: false, error }),
    );
    let graceTimer;
    const first = await Promise.race([
      directSettled,
      new Promise((resolve) => {
        graceTimer = setTimeout(() => resolve({ grace: true }), providerGraceMs);
      }),
    ]);
    clearTimeout(graceTimer);

    if (!first.grace && first.ok) {
      const winner = first.value;
      return {
        ...serverBase(server),
        ...normalizeDirect(winner.raw, winner.latencyMs, server.description),
        provider: 'direct',
        probedAddress: winner.entry.address,
        probedAt,
      };
    }

    if (!first.grace) {
      collectErrors(errors, first.error);
    } else {
      initialDirect = { directPromise, directSettled };
    }
  }

  if (primary && providers.length > 0) {
    const attempts = providers.map(async (provider) => {
      const result = await queryProvider(provider, primary.address, {
        timeoutMs: providerTimeoutMs,
        fetchImpl,
      });
      return { ...result, probedAddress: primary.address };
    });
    const providerPromise = Promise.any(attempts);
    try {
      let winner;
      if (initialDirect) {
        winner = await Promise.any([initialDirect.directPromise, providerPromise]);
      } else {
        winner = await providerPromise;
      }
      if ('raw' in winner) {
        return {
          ...serverBase(server),
          ...normalizeDirect(winner.raw, winner.latencyMs, server.description),
          provider: 'direct',
          probedAddress: winner.entry.address,
          probedAt,
        };
      }
      return { ...serverBase(server), ...winner, probedAt };
    } catch (error) {
      collectErrors(errors, error);
    }
  } else if (initialDirect) {
    try {
      const winner = await initialDirect.directPromise;
      return {
        ...serverBase(server),
        ...normalizeDirect(winner.raw, winner.latencyMs, server.description),
        provider: 'direct',
        probedAddress: winner.entry.address,
        probedAt,
      };
    } catch (error) {
      collectErrors(errors, error);
    }
  }

  return offlineServer(server, {
    error: friendlyFailure(errors),
    probedAt,
    primaryAddress: primary?.address || null,
  });
}

export class StatusService {
  constructor({
    servers = SERVERS,
    ttlMs = 25_000,
    query = queryServer,
    queryOptions = {},
    now = () => Date.now(),
    logger = console,
  } = {}) {
    this.servers = servers;
    this.ttlMs = ttlMs;
    this.query = query;
    this.queryOptions = queryOptions;
    this.now = now;
    this.logger = logger;
    this.cache = null;
    this.inflight = null;
  }

  async get({ force = false } = {}) {
    const isFresh = this.cache && this.now() - this.cache.updatedAt < this.ttlMs;
    if (!force && isFresh) return this.cache;
    if (!this.inflight) {
      this.inflight = this.refresh().finally(() => {
        this.inflight = null;
      });
    }
    return this.inflight;
  }

  async refresh() {
    const servers = await Promise.all(
      this.servers.map(async (server) => {
        try {
          return await this.query(server, this.queryOptions);
        } catch (error) {
          this.logger?.error?.(`[status] ${server.id}:`, error?.message || error);
          return offlineServer(server, {
            error: '状态查询失败',
            probedAt: this.now(),
            primaryAddress: server.addresses?.find((entry) => entry.primary)?.address,
          });
        }
      }),
    );
    const result = {
      updatedAt: this.now(),
      serverCount: servers.length,
      onlineCount: servers.filter((server) => server.online).length,
      totalPlayers: servers.reduce(
        (sum, server) => sum + (server.online ? toCount(server.players.online) : 0),
        0,
      ),
      servers,
    };
    this.cache = result;
    return result;
  }
}
