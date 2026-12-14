#!/usr/bin/env node
import http from 'node:http';
import { createReadStream, existsSync, statSync } from 'node:fs';
import { networkInterfaces } from 'node:os';
import path from 'node:path';
import { timingSafeEqual } from 'node:crypto';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { APP, LINKS, SERVERS } from './src/config.mjs';
import { PushService } from './src/push.mjs';
import { ReleaseService } from './src/release.mjs';
import { StatusService } from './src/status.mjs';
import { ChatHub, HttpError } from './src/chat.mjs';

const ROOT_DIR = fileURLToPath(new URL('.', import.meta.url));
const DEFAULT_PUBLIC_DIR = path.join(ROOT_DIR, 'public');

const CSP = [
  "default-src 'self'",
  "script-src 'self'",
  "style-src 'self' 'unsafe-inline'",
  "img-src 'self' data:",
  "font-src 'self'",
  "connect-src 'self'",
  "frame-src https://haicube.top https://*.haicube.top",
  "worker-src 'self'",
  "manifest-src 'self'",
  "object-src 'none'",
  "base-uri 'self'",
  "form-action 'self'",
  "frame-ancestors 'none'",
].join('; ');

const SECURITY_HEADERS = {
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'strict-origin-when-cross-origin',
  'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
};

const MIME_TYPES = new Map([
  ['.html', 'text/html; charset=utf-8'],
  ['.css', 'text/css; charset=utf-8'],
  ['.js', 'text/javascript; charset=utf-8'],
  ['.mjs', 'text/javascript; charset=utf-8'],
  ['.json', 'application/json; charset=utf-8'],
  ['.webmanifest', 'application/manifest+json; charset=utf-8'],
  ['.svg', 'image/svg+xml; charset=utf-8'],
  ['.png', 'image/png'],
  ['.ico', 'image/x-icon'],
  ['.jpg', 'image/jpeg'],
  ['.jpeg', 'image/jpeg'],
  ['.webp', 'image/webp'],
  ['.apk', 'application/vnd.android.package-archive'],
  ['.woff2', 'font/woff2'],
  ['.woff', 'font/woff'],
  ['.txt', 'text/plain; charset=utf-8'],
  ['.md', 'text/markdown; charset=utf-8'],
]);

function readPort(value, fallback) {
  if (value === undefined || value === '') return fallback;
  const port = Number(value);
  return Number.isInteger(port) && port >= 0 && port <= 65535 ? port : fallback;
}

function readPositiveInt(value, fallback) {
  const n = Number(value);
  return Number.isFinite(n) && n > 0 ? Math.round(n) : fallback;
}

function readBearer(req) {
  const header = req.headers.authorization || '';
  const match = /^Bearer\s+(.+)$/i.exec(header);
  return match ? match[1].trim() : '';
}

function bridgeRequestToken(req) {
  return readBearer(req) || String(req.headers['x-bridge-token'] || '').trim();
}

function clientRequestToken(req) {
  return readBearer(req) || String(req.headers['x-hcm-token'] || '').trim();
}

function tokensEqual(actual, expected) {
  if (!actual || !expected) return false;
  const a = Buffer.from(actual);
  const b = Buffer.from(expected);
  if (a.length !== b.length) return false;
  return timingSafeEqual(a, b);
}

function clientIp(req) {
  return req.socket?.remoteAddress || 'unknown';
}

function createRateLimiter({ windowMs = 10_000, max = 20, minIntervalMs = 350 } = {}) {
  const buckets = new Map();
  const timer = setInterval(() => {
    const cutoff = Date.now() - windowMs * 2;
    for (const [key, bucket] of buckets) {
      if (bucket.last < cutoff) buckets.delete(key);
    }
  }, Math.max(windowMs, 30_000));
  timer.unref?.();
  return {
    check(key) {
      const now = Date.now();
      let bucket = buckets.get(key);
      if (!bucket || now - bucket.start >= windowMs) {
        bucket = { start: now, count: 0, last: 0 };
        buckets.set(key, bucket);
      }
      if (bucket.last && now - bucket.last < minIntervalMs) return false;
      if (bucket.count >= max) return false;
      bucket.count += 1;
      bucket.last = now;
      return true;
    },
    stop() {
      clearInterval(timer);
    },
  };
}

function sendJson(res, statusCode, payload, extraHeaders = {}) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    ...SECURITY_HEADERS,
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': Buffer.byteLength(body),
    'Cache-Control': 'no-store',
    ...extraHeaders,
  });
  res.end(body);
}

function sendError(res, error, logger) {
  if (res.headersSent) {
    try {
      res.end();
    } catch {
      /* ignore */
    }
    return;
  }
  if (error instanceof HttpError) {
    sendJson(res, error.status, {
      error: { code: error.code, message: error.message },
    });
    return;
  }
  logger?.error?.('[api] unhandled error:', error?.stack || error);
  sendJson(res, 500, {
    error: { code: 'INTERNAL_ERROR', message: '服务器内部错误，请稍后再试' },
  });
}

function readJsonBody(req, maxBytes = 16 * 1024) {
  return new Promise((resolve, reject) => {
    let size = 0;
    let settled = false;
    const chunks = [];
    const fail = (error) => {
      if (settled) return;
      settled = true;
      reject(error);
    };
    req.on('data', (chunk) => {
      if (settled) return;
      size += chunk.length;
      if (size > maxBytes) {
        fail(new HttpError(413, 'PAYLOAD_TOO_LARGE', '请求内容过大'));
        req.resume();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      if (settled) return;
      settled = true;
      if (size === 0) {
        resolve({});
        return;
      }
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString('utf8')));
      } catch {
        reject(new HttpError(400, 'INVALID_JSON', '无法解析 JSON 请求'));
      }
    });
    req.on('error', (error) => fail(error));
  });
}

function requireMethod(req, allowed) {
  if (!allowed.includes(req.method || 'GET')) {
    throw new HttpError(405, 'METHOD_NOT_ALLOWED', '不支持的请求方法');
  }
}

function parseSince(value) {
  const n = Number(value);
  return Number.isInteger(n) && n > 0 ? n : 0;
}

function sendEvent(res, event, data, id) {
  let chunk = '';
  if (id) chunk += `id: ${id}\n`;
  chunk += `event: ${event}\ndata: ${JSON.stringify(data)}\n\n`;
  try {
    res.write(chunk);
  } catch {
    /* the close handler will clean up */
  }
}

export function createHcmServer({
  env = process.env,
  logger = console,
  publicDir = DEFAULT_PUBLIC_DIR,
  chatHub = null,
  statusService = null,
  releaseService = null,
  pushService = null,
} = {}) {
  const host = env.HOST || '127.0.0.1';
  const port = readPort(env.PORT, 8787);
  const chatMode = String(env.HCM_CHAT_MODE || 'demo').toLowerCase() === 'bridge'
    ? 'bridge'
    : 'demo';
  const bridgeToken = String(env.HCM_CHAT_BRIDGE_TOKEN || '');
  const outboundUrl = String(env.HCM_CHAT_OUTBOUND_URL || '');
  const clientToken = String(env.HCM_CLIENT_TOKEN || '');
  const adminToken = String(env.HCM_ADMIN_TOKEN || '');
  const rateLimitEnabled = env.HCM_RATE_LIMIT !== 'off';
  const ttlMs = readPositiveInt(env.HCM_STATUS_TTL_MS, 25_000);
  const dataDir = path.resolve(ROOT_DIR, env.HCM_DATA_DIR || 'data');

  if (chatMode === 'bridge' && !chatHub && (!bridgeToken || !outboundUrl)) {
    throw new Error(
      'Bridge mode needs HCM_CHAT_BRIDGE_TOKEN and HCM_CHAT_OUTBOUND_URL. '
      + 'See .env.example, or leave HCM_CHAT_MODE=demo.',
    );
  }

  const hub = chatHub || new ChatHub({
    mode: chatMode,
    outboundUrl,
    bridgeToken,
    historyFile: chatMode === 'bridge' ? path.join(dataDir, 'chat-history.json') : null,
    logger,
  });
  const status = statusService || new StatusService({ ttlMs, logger });
  const release = releaseService || new ReleaseService({
    publicDir,
    fallbackVersion: APP.version,
    logger,
  });
  const push = pushService || new PushService({
    dataDir,
    subject: env.HCM_VAPID_SUBJECT || 'mailto:admin@haicube.top',
    publicKey: env.HCM_VAPID_PUBLIC_KEY || '',
    privateKey: env.HCM_VAPID_PRIVATE_KEY || '',
    logger,
  });
  const limiter = rateLimitEnabled ? createRateLimiter() : null;
  const pushLimiter = rateLimitEnabled
    ? createRateLimiter({ windowMs: 60_000, max: 20, minIntervalMs: 500 })
    : null;
  const sseClients = new Set();

  function requireClientWrite(req) {
    if (!clientToken) return;
    if (!tokensEqual(clientRequestToken(req), clientToken)) {
      throw new HttpError(401, 'UNAUTHORIZED', '需要填写正确的服务访问令牌');
    }
  }

  function requireBridge(req) {
    if (!bridgeToken) {
      throw new HttpError(503, 'BRIDGE_NOT_CONFIGURED', '聊天桥尚未配置共享令牌');
    }
    if (!tokensEqual(bridgeRequestToken(req), bridgeToken)) {
      throw new HttpError(401, 'UNAUTHORIZED', '聊天桥令牌不正确');
    }
  }

  function requireAdmin(req) {
    if (!adminToken) {
      throw new HttpError(503, 'ADMIN_NOT_CONFIGURED', '管理员令牌尚未配置');
    }
    if (!tokensEqual(clientRequestToken(req), adminToken)) {
      throw new HttpError(401, 'UNAUTHORIZED', '管理员令牌不正确');
    }
  }

  function requirePush(method) {
    if (!push || typeof push[method] !== 'function') {
      throw new HttpError(503, 'PUSH_NOT_CONFIGURED', '推送服务不可用');
    }
  }

  function handleChatStream(req, res, url) {
    res.writeHead(200, {
      ...SECURITY_HEADERS,
      'Content-Type': 'text/event-stream; charset=utf-8',
      'Cache-Control': 'no-cache, no-transform',
      Connection: 'keep-alive',
      'X-Accel-Buffering': 'no',
    });
    res.write('retry: 3000\n\n');

    let after = parseSince(url.searchParams.get('after'));
    let instance = url.searchParams.get('instance') || null;
    const lastEventId = req.headers['last-event-id'];

    if (lastEventId) {
      const separator = String(lastEventId).lastIndexOf(':');
      if (separator > 0) {
        const eventInstance = String(lastEventId).slice(0, separator);
        const eventSeq = Number(String(lastEventId).slice(separator + 1));
        if (Number.isInteger(eventSeq) && eventSeq >= 0) {
          after = eventSeq;
          instance = eventInstance;
        }
      }
    }

    if (instance && instance !== hub.instanceId) {
      sendEvent(res, 'reset', hub.getSnapshot());
    } else {
      for (const message of hub.messagesAfter(after)) {
        sendEvent(res, 'message', message, message.id);
      }
    }
    sendEvent(res, 'ready', {
      status: hub.getStatus(),
      cursor: hub.seq,
    });

    const unsubscribe = hub.subscribe((event) => {
      if (event.type === 'message') {
        sendEvent(res, 'message', event.message, event.message.id);
      } else if (event.type === 'status') {
        sendEvent(res, 'status', event.status);
      }
    });

    const ping = setInterval(() => {
      try {
        res.write(': ping\n\n');
      } catch {
        /* ignore */
      }
    }, 20_000);
    ping.unref?.();

    const client = { res };
    sseClients.add(client);
    const cleanup = () => {
      clearInterval(ping);
      unsubscribe();
      sseClients.delete(client);
    };
    req.on('close', cleanup);
    res.on('close', cleanup);
    res.on('error', cleanup);
  }

  async function handleApi(req, res, url) {
    const method = req.method || 'GET';
    const pathname = url.pathname;

    if (pathname === '/api/health') {
      requireMethod(req, ['GET']);
      const latest = release.getLatest();
      sendJson(res, 200, {
        ok: true,
        app: { ...APP, version: latest.version },
        release: { build: latest.build, publishedAt: latest.publishedAt },
        uptimeSeconds: Math.round(process.uptime()),
      });
      return true;
    }

    if (pathname === '/api/meta') {
      requireMethod(req, ['GET']);
      const latest = release.getLatest();
      sendJson(res, 200, {
        app: { ...APP, version: latest.version },
        links: LINKS,
        release: {
          version: latest.version,
          build: latest.build,
          publishedAt: latest.publishedAt,
        },
        chat: {
          ...hub.getStatus(),
          clientTokenRequired: Boolean(clientToken),
        },
      });
      return true;
    }

    if (pathname === '/api/app/version') {
      requireMethod(req, ['GET']);
      sendJson(res, 200, release.getLatest());
      return true;
    }

    if (pathname === '/api/app/android') {
      requireMethod(req, ['GET']);
      const androidRelease = typeof release.getAndroid === 'function' ? release.getAndroid() : null;
      if (!androidRelease) {
        throw new HttpError(404, 'ANDROID_RELEASE_NOT_FOUND', '尚无 Android 安装包发布');
      }
      sendJson(res, 200, androidRelease);
      return true;
    }

    if (pathname === '/api/push/config') {
      requireMethod(req, ['GET']);
      requirePush('getConfig');
      const config = push.getConfig();
      sendJson(res, 200, {
        enabled: config.enabled !== false,
        publicKey: config.publicKey || '',
        subject: config.subject || '',
      });
      return true;
    }

    if (pathname === '/api/push/subscribe') {
      requireMethod(req, ['POST']);
      requirePush('subscribe');
      if (pushLimiter && !pushLimiter.check(clientIp(req))) {
        throw new HttpError(429, 'RATE_LIMITED', '操作太频繁，请稍后再试');
      }
      const body = await readJsonBody(req);
      const subscription = body?.subscription ?? body;
      const result = push.subscribe(subscription, {
        userAgent: String(req.headers['user-agent'] || ''),
      });
      sendJson(res, 200, { ok: true, ...result });
      return true;
    }

    if (pathname === '/api/push/unsubscribe') {
      requireMethod(req, ['POST']);
      requirePush('unsubscribe');
      const body = await readJsonBody(req);
      const result = push.unsubscribe({
        id: body?.id,
        endpoint: body?.endpoint,
      });
      sendJson(res, 200, { ok: true, ...result });
      return true;
    }

    if (pathname === '/api/push/test') {
      requireMethod(req, ['POST']);
      requirePush('sendTest');
      if (pushLimiter && !pushLimiter.check(clientIp(req))) {
        throw new HttpError(429, 'RATE_LIMITED', '操作太频繁，请稍后再试');
      }
      const body = await readJsonBody(req);
      const result = await push.sendTest(body?.id);
      sendJson(res, 200, { ok: true, ...result });
      return true;
    }

    if (pathname === '/api/admin/announce') {
      requireMethod(req, ['POST']);
      requireAdmin(req);
      requirePush('notifyUpdate');
      const body = await readJsonBody(req);
      const latest = release.getLatest();
      const result = await push.notifyUpdate(latest, {
        title: typeof body?.title === 'string' ? body.title : '',
        body: typeof body?.body === 'string' ? body.body : '',
      });
      sendJson(res, 200, {
        ok: true,
        release: { version: latest.version, build: latest.build },
        ...result,
      });
      return true;
    }

    if (pathname === '/api/status') {
      requireMethod(req, ['GET']);
      const force = ['1', 'true', 'yes'].includes(
        String(url.searchParams.get('refresh') || '').toLowerCase(),
      );
      const result = await status.get({ force });
      sendJson(res, 200, result);
      return true;
    }

    if (pathname === '/api/chat/messages') {
      if (method === 'GET') {
        const after = parseSince(url.searchParams.get('after'));
        sendJson(res, 200, hub.getSnapshot({ after }));
        return true;
      }
      if (method === 'POST') {
        requireClientWrite(req);
        if (limiter && !limiter.check(clientIp(req))) {
          throw new HttpError(429, 'RATE_LIMITED', '发送太快了，请稍等几秒再试');
        }
        const body = await readJsonBody(req);
        const result = await hub.addClientMessage({
          text: body?.text,
          player: body?.player,
          clientId: body?.clientId,
        });
        sendJson(res, 201, { ok: true, ...result });
        return true;
      }
      requireMethod(req, ['GET', 'POST']);
    }

    if (pathname === '/api/chat/stream') {
      requireMethod(req, ['GET']);
      handleChatStream(req, res, url);
      return true;
    }

    if (pathname === '/api/chat/status') {
      requireMethod(req, ['GET']);
      sendJson(res, 200, hub.getStatus());
      return true;
    }

    if (pathname === '/api/chat/heartbeat') {
      requireMethod(req, ['POST']);
      requireBridge(req);
      await readJsonBody(req);
      const result = hub.heartbeat();
      sendJson(res, 200, result);
      return true;
    }

    if (pathname === '/api/chat/ingest') {
      requireMethod(req, ['POST']);
      requireBridge(req);
      const body = await readJsonBody(req);
      const result = hub.ingest(body);
      sendJson(res, 201, { ok: true, ...result });
      return true;
    }

    if (pathname.startsWith('/api/')) {
      throw new HttpError(404, 'NOT_FOUND', '接口不存在');
    }
    return false;
  }

  async function serveStatic(req, res, url) {
    const method = req.method || 'GET';
    if (method !== 'GET' && method !== 'HEAD') {
      sendJson(res, 405, {
        error: { code: 'METHOD_NOT_ALLOWED', message: '不支持的请求方法' },
      });
      return;
    }
    let pathname;
    try {
      pathname = decodeURIComponent(url.pathname);
    } catch {
      sendJson(res, 400, {
        error: { code: 'BAD_REQUEST', message: '请求路径无效' },
      });
      return;
    }
    if (pathname === '/') pathname = '/index.html';
    if (pathname === '/favicon.ico') pathname = '/assets/favicon.png';
    if (pathname.includes('\0')) {
      sendJson(res, 400, {
        error: { code: 'BAD_REQUEST', message: '请求路径无效' },
      });
      return;
    }

    const relative = pathname.replace(/^[/\\]+/, '');
    let filePath = path.resolve(publicDir, relative);
    if (filePath !== publicDir && !filePath.startsWith(publicDir + path.sep)) {
      sendJson(res, 404, {
        error: { code: 'NOT_FOUND', message: '页面不存在' },
      });
      return;
    }

    let fileStats;
    try {
      fileStats = statSync(filePath);
      if (fileStats.isDirectory()) {
        filePath = path.join(filePath, 'index.html');
        fileStats = statSync(filePath);
      }
    } catch {
      sendJson(res, 404, {
        error: { code: 'NOT_FOUND', message: '页面不存在' },
      });
      return;
    }
    if (!fileStats.isFile()) {
      sendJson(res, 404, {
        error: { code: 'NOT_FOUND', message: '页面不存在' },
      });
      return;
    }

    const ext = path.extname(filePath).toLowerCase();
    const contentType = MIME_TYPES.get(ext) || 'application/octet-stream';
    const etag = `W/"${fileStats.size.toString(16)}-${Math.floor(fileStats.mtimeMs).toString(16)}"`;
    const headers = {
      ...SECURITY_HEADERS,
      'Content-Type': contentType,
      'Cache-Control': 'no-cache',
      ETag: etag,
    };
    if (ext === '.html') headers['Content-Security-Policy'] = CSP;
    if (pathname === '/sw.js') headers['Service-Worker-Allowed'] = '/';

    if (req.headers['if-none-match'] === etag) {
      res.writeHead(304, { ...headers, ETag: etag });
      res.end();
      return;
    }

    headers['Content-Length'] = fileStats.size;
    res.writeHead(200, headers);
    if (method === 'HEAD') {
      res.end();
      return;
    }
    const stream = createReadStream(filePath);
    stream.on('error', () => {
      try {
        res.destroy();
      } catch {
        /* ignore */
      }
    });
    stream.pipe(res);
  }

  const server = http.createServer(async (req, res) => {
    const startedAt = Date.now();
    let url;
    try {
      url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
    } catch {
      sendJson(res, 400, {
        error: { code: 'BAD_REQUEST', message: '请求地址无效' },
      });
      return;
    }
    try {
      if (url.pathname.startsWith('/api/')) {
        const handled = await handleApi(req, res, url);
        if (!handled) {
          throw new HttpError(404, 'NOT_FOUND', '接口不存在');
        }
        if (url.pathname !== '/api/chat/stream') {
          logger?.info?.(
            `[api] ${req.method} ${url.pathname} ${res.statusCode} ${Date.now() - startedAt}ms`,
          );
        }
      } else {
        await serveStatic(req, res, url);
      }
    } catch (error) {
      sendError(res, error, logger);
    }
  });

  server.on('clientError', (error, socket) => {
    if (socket.writable) socket.end('HTTP/1.1 400 Bad Request\r\n\r\n');
  });

  let closed = false;
  async function close() {
    if (closed) return;
    closed = true;
    limiter?.stop();
    pushLimiter?.stop();
    hub.close();
    for (const client of sseClients) {
      try {
        client.res.end();
        client.res.destroy();
      } catch {
        /* ignore */
      }
    }
    sseClients.clear();
    await new Promise((resolve) => {
      if (!server.listening) {
        resolve();
        return;
      }
      server.close(() => resolve());
      server.closeAllConnections?.();
    });
  }

  server.on('close', () => {
    if (!closed) {
      closed = true;
      limiter?.stop();
      pushLimiter?.stop();
      hub.close();
    }
  });

  return {
    server,
    hub,
    statusService: status,
    releaseService: release,
    pushService: push,
    close,
    config: {
      host,
      port,
      publicDir,
      chatMode,
      bridgeConfigured: chatMode === 'bridge',
      clientTokenRequired: Boolean(clientToken),
      pushEnabled: Boolean(push && typeof push.getConfig === 'function'),
      adminConfigured: Boolean(adminToken),
    },
  };
}

function lanUrls(port) {
  const result = [];
  for (const entries of Object.values(networkInterfaces())) {
    for (const entry of entries || []) {
      if (entry.family === 'IPv4' && !entry.internal) {
        result.push(`http://${entry.address}:${port}`);
      }
    }
  }
  return result;
}

async function start() {
  const envFile = path.join(ROOT_DIR, '.env');
  if (existsSync(envFile)) {
    try {
      process.loadEnvFile(envFile);
    } catch (error) {
      console.warn(`[hcm] Could not load .env: ${error.message}`);
    }
  }
  let instance;
  try {
    instance = createHcmServer();
  } catch (error) {
    console.error(`[hcm] ${error.message}`);
    process.exitCode = 1;
    return;
  }
  const { server, config } = instance;
  const latestRelease = instance.releaseService?.getLatest?.() || {
    version: APP.version,
    build: 'dev',
  };

  server.on('error', (error) => {
    if (error.code === 'EADDRINUSE') {
      console.error(`[hcm] Port ${config.port} is already in use. Set PORT in .env to another port.`);
    } else {
      console.error('[hcm] Server error:', error.message);
    }
    process.exitCode = 1;
  });

  server.listen(config.port, config.host, () => {
    const shownHost = config.host === '0.0.0.0' || config.host === '::'
      ? '127.0.0.1'
      : config.host;
    const localUrl = `http://${shownHost}:${config.port}`;
    console.log('');
    console.log(`HaiCubeMobile (HCM) v${latestRelease.version} (build ${latestRelease.build})`);
    console.log(`Local:    ${localUrl}`);
    if (config.host === '0.0.0.0' || config.host === '::') {
      for (const url of lanUrls(config.port)) console.log(`LAN:      ${url}`);
    }
    console.log(`Chat:     ${config.chatMode}${config.chatMode === 'demo' ? ' (simulated messages)' : ''}`);
    if (config.chatMode === 'demo') {
      console.log('Tip:      set HCM_CHAT_MODE=bridge in .env to connect real game chat.');
    }
    if (config.pushEnabled) {
      console.log('Updates:  in-app update checks and Web Push are enabled.');
    }
    if (!config.adminConfigured) {
      console.log('Tip:      set HCM_ADMIN_TOKEN to allow push announcements for new releases.');
    }
    if (!instance.config.clientTokenRequired) {
      console.log('Note:     HCM_CLIENT_TOKEN is empty; chat posting is open to anyone who can reach this server.');
    }
    console.log('');
  });

  let stopping = false;
  const shutdown = async (signal) => {
    if (stopping) return;
    stopping = true;
    console.log(`\n[hcm] ${signal} received, shutting down...`);
    const force = setTimeout(() => process.exit(0), 2500);
    force.unref?.();
    try {
      await instance.close();
    } finally {
      process.exit(0);
    }
  };
  process.once('SIGINT', () => shutdown('SIGINT'));
  process.once('SIGTERM', () => shutdown('SIGTERM'));
}

const isMain = process.argv[1] && pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url;
if (isMain) {
  start();
}

export { SERVERS };
