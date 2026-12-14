import { randomUUID } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import path from 'node:path';

export const CHAT_LIMITS = {
  text: 500,
  player: 24,
  history: 250,
  clientId: 80,
};

export const CHAT_KINDS = ['chat', 'join', 'leave', 'system'];

const DEMO_PLAYERS = ['Alex', '方块君', '海风', '小满', 'Misaka'];

const DEMO_REPLIES = [
  '收到！等会儿我上号看看。',
  '哈哈，好呀，待会儿一起下矿吗？',
  '附魔台已经修好了，就在生存服出生点旁边。',
  '你要不要来小游戏服玩一局？',
  '我刚挖到一组钻石，今天运气不错。',
  '好，我去大厅接你。',
  '这主意不错，我这就去群里喊人。',
  '别忘了先在菜单里领一下每日奖励。',
];

const DEMO_SEED = [
  {
    kind: 'system',
    player: '',
    text: '演示模式：以下对话由本地模拟。接入聊天桥后，这里会显示服务器真实玩家的发言。',
    ago: 222_000,
  },
  { kind: 'join', player: 'Alex', text: '加入了游戏', ago: 204_000 },
  {
    kind: 'chat',
    player: 'Alex',
    text: '有人一起去下界挖远古残骸吗？',
    ago: 171_000,
  },
  { kind: 'join', player: '方块君', text: '加入了游戏', ago: 154_000 },
  {
    kind: 'chat',
    player: '方块君',
    text: '我在生存服门口等你，顺便帮你修一下附魔台。',
    ago: 123_000,
  },
];

export class HttpError extends Error {
  constructor(status, code, message) {
    super(message);
    this.name = 'HttpError';
    this.status = status;
    this.code = code;
  }
}

function charLength(value) {
  return [...value].length;
}

function cleanText(value) {
  return String(value ?? '')
    .replace(/\u0000/g, '')
    .replace(/\r\n?/g, '\n')
    .trim();
}

function hasControlChars(value) {
  return /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/.test(value);
}

function validateMessageText(value, { client = false } = {}) {
  let text = cleanText(value);
  if (!text) throw new HttpError(400, 'EMPTY_TEXT', '消息不能为空');
  if (client) text = text.replace(/\s*\n+\s*/g, ' ');
  if (charLength(text) > CHAT_LIMITS.text) {
    throw new HttpError(400, 'TEXT_TOO_LONG', `消息最多 ${CHAT_LIMITS.text} 个字符`);
  }
  if (hasControlChars(text)) {
    throw new HttpError(400, 'INVALID_TEXT', '消息包含无法发送的控制字符');
  }
  if (client && /^[/／]/.test(text)) {
    throw new HttpError(400, 'COMMANDS_NOT_ALLOWED', '聊天栏不能发送以 / 开头的服务器指令');
  }
  return text;
}

function validatePlayer(value) {
  const player = cleanText(value).replace(/\s*\n+\s*/g, ' ');
  if (!player) throw new HttpError(400, 'PLAYER_REQUIRED', '请先设置游戏 ID');
  if (charLength(player) > CHAT_LIMITS.player) {
    throw new HttpError(400, 'PLAYER_TOO_LONG', `游戏 ID 最多 ${CHAT_LIMITS.player} 个字符`);
  }
  if (hasControlChars(player) || /[<>/\\]/.test(player)) {
    throw new HttpError(400, 'INVALID_PLAYER', '游戏 ID 含有不可用的字符');
  }
  return player;
}

function validateExternalId(value) {
  if (value == null || value === '') return null;
  const id = String(value);
  if (!id || id.length > 120 || /[\u0000-\u001f\u007f]/.test(id)) {
    throw new HttpError(400, 'INVALID_ID', '消息 ID 无效');
  }
  return id;
}

function validateServerLabel(value) {
  if (value == null || value === '') return '';
  const server = cleanText(value).replace(/\s*\n+\s*/g, ' ').trim();
  if (!server) return '';
  if (charLength(server) > 32 || hasControlChars(server)) {
    throw new HttpError(400, 'INVALID_SERVER', '服务器标识无效');
  }
  return server;
}

function isKind(value) {
  return CHAT_KINDS.includes(value);
}

export class ChatHub {
  constructor({
    mode = 'demo',
    outboundUrl = '',
    bridgeToken = '',
    historyFile = null,
    now = () => Date.now(),
    fetchImpl = fetch,
    outboundTimeoutMs = 6000,
    bridgeStaleMs = 75_000,
    demoReplies = true,
    demoSeed = true,
    logger = console,
  } = {}) {
    this.mode = mode === 'bridge' ? 'bridge' : 'demo';
    this.outboundUrl = outboundUrl;
    this.bridgeToken = bridgeToken;
    this.historyFile = this.mode === 'bridge' ? historyFile : null;
    this.now = now;
    this.fetchImpl = fetchImpl;
    this.outboundTimeoutMs = outboundTimeoutMs;
    this.bridgeStaleMs = bridgeStaleMs;
    this.demoReplies = demoReplies;
    this.logger = logger;

    this.subscribers = new Set();
    this.demoTimers = new Set();
    this.clientDedupe = new Map();
    this.reservedMessages = new Map();
    this.sendQueue = Promise.resolve();
    this.seq = 0;
    this.messages = [];
    this.bridgeLastSeen = 0;
    this.closed = false;

    this.instanceId = randomUUID().replace(/-/g, '').slice(0, 12);

    if (this.mode === 'bridge') this.loadHistory();
    if (this.mode === 'demo' && demoSeed) this.seedDemo();

    this.lastAnnouncedBridgeOnline = this.isBridgeOnline();
    if (this.mode === 'bridge') {
      this.bridgeTimer = setInterval(() => {
        const online = this.isBridgeOnline();
        if (online !== this.lastAnnouncedBridgeOnline) {
          this.lastAnnouncedBridgeOnline = online;
          this.notifyStatus();
        }
      }, 5000);
      this.bridgeTimer.unref?.();
    }
  }

  /* ---------- status ---------- */

  isBridgeOnline() {
    return (
      this.mode === 'bridge' &&
      this.bridgeLastSeen > 0 &&
      this.now() - this.bridgeLastSeen < this.bridgeStaleMs
    );
  }

  getStatus() {
    const bridge = this.mode === 'bridge';
    return {
      mode: this.mode,
      bridge: {
        configured: bridge,
        online: this.isBridgeOnline(),
        lastSeen: this.bridgeLastSeen || null,
        staleAfterMs: this.bridgeStaleMs,
      },
      instanceId: this.instanceId,
    };
  }

  touchBridge() {
    if (this.mode !== 'bridge') return;
    this.bridgeLastSeen = this.now();
    const online = this.isBridgeOnline();
    if (online !== this.lastAnnouncedBridgeOnline) {
      this.lastAnnouncedBridgeOnline = online;
      this.notifyStatus();
    }
  }

  notifyStatus() {
    const status = this.getStatus();
    for (const subscriber of this.subscribers) {
      try {
        subscriber({ type: 'status', status });
      } catch (error) {
        this.logger?.warn?.('[chat] subscriber failed:', error?.message || error);
      }
    }
  }

  /* ---------- subscriptions ---------- */

  subscribe(callback) {
    this.subscribers.add(callback);
    return () => this.subscribers.delete(callback);
  }

  emit(event) {
    for (const subscriber of this.subscribers) {
      try {
        subscriber(event);
      } catch (error) {
        this.logger?.warn?.('[chat] subscriber failed:', error?.message || error);
      }
    }
  }

  /* ---------- message storage ---------- */

  loadHistory() {
    if (!this.historyFile || !existsSync(this.historyFile)) return;
    try {
      const parsed = JSON.parse(readFileSync(this.historyFile, 'utf8'));
      if (
        typeof parsed?.instanceId === 'string' &&
        /^[a-f0-9]{6,32}$/.test(parsed.instanceId) &&
        Array.isArray(parsed.messages)
      ) {
        this.instanceId = parsed.instanceId;
        this.messages = parsed.messages
          .filter((message) => message && isKind(message.kind) && Number.isInteger(message.seq))
          .slice(-CHAT_LIMITS.history);
        this.seq = Math.max(
          Number.isInteger(parsed.seq) ? parsed.seq : 0,
          ...this.messages.map((message) => message.seq),
          0,
        );
      }
    } catch (error) {
      this.logger?.warn?.('[chat] could not read chat history:', error?.message || error);
    }
  }

  saveHistory() {
    if (!this.historyFile) return;
    try {
      mkdirSync(path.dirname(this.historyFile), { recursive: true });
      writeFileSync(
        this.historyFile,
        JSON.stringify({
          instanceId: this.instanceId,
          seq: this.seq,
          messages: this.messages,
        }),
        'utf8',
      );
    } catch (error) {
      this.logger?.warn?.('[chat] could not save chat history:', error?.message || error);
    }
  }

  nextMessage(kind, player, text) {
    this.seq += 1;
    return {
      id: `${this.instanceId}:${this.seq}`,
      seq: this.seq,
      kind,
      player,
      text,
      ts: this.now(),
    };
  }

  commitMessage(message, source) {
    message.source = source;
    this.messages.push(message);
    if (this.messages.length > CHAT_LIMITS.history) {
      this.messages.splice(0, this.messages.length - CHAT_LIMITS.history);
    }
    this.saveHistory();
    this.emit({ type: 'message', message });
    return message;
  }

  getSnapshot({ after = 0 } = {}) {
    return {
      instanceId: this.instanceId,
      cursor: this.seq,
      status: this.getStatus(),
      messages: after > 0
        ? this.messages.filter((message) => message.seq > after)
        : this.messages,
    };
  }

  messagesAfter(seq) {
    return this.messages.filter((message) => message.seq > seq);
  }

  /* ---------- demo mode ---------- */

  seedDemo() {
    if (this.messages.length > 0) return;
    for (const item of DEMO_SEED) {
      const message = {
        ...this.nextMessage(item.kind, item.player, item.text),
        ts: this.now() - item.ago,
      };
      this.commitMessage(message, 'demo');
    }
  }

  scheduleDemoReply(trigger) {
    if (!this.demoReplies) return;
    const timer = setTimeout(() => {
      this.demoTimers.delete(timer);
      if (this.closed) return;
      const candidates = DEMO_PLAYERS.filter((player) => player !== trigger.player);
      const player = candidates[Math.floor(Math.random() * candidates.length)];
      const text = DEMO_REPLIES[Math.floor(Math.random() * DEMO_REPLIES.length)];
      const message = this.nextMessage('chat', player, text);
      this.commitMessage(message, 'demo');
    }, 850 + Math.floor(Math.random() * 900));
    timer.unref?.();
    this.demoTimers.add(timer);
  }

  /* ---------- client sending ---------- */

  addClientMessage(payload) {
    const run = this.sendQueue.then(() => this.processClientMessage(payload));
    this.sendQueue = run.catch(() => {});
    return run;
  }

  async processClientMessage(payload) {
    if (!payload || typeof payload !== 'object' || Array.isArray(payload)) {
      throw new HttpError(400, 'INVALID_BODY', '请求内容无效');
    }
    const player = validatePlayer(payload.player);
    const text = validateMessageText(payload.text, { client: true });
    const clientId = payload.clientId == null || payload.clientId === ''
      ? null
      : String(payload.clientId).slice(0, CHAT_LIMITS.clientId);

    if (clientId) {
      this.pruneClientDedupe();
      const existing = this.clientDedupe.get(clientId);
      if (existing) return { message: existing, duplicate: true };
    }

    if (this.mode === 'bridge') {
      const message = this.nextMessage('chat', player, text);
      this.reservedMessages.set(message.id, message);
      try {
        await this.sendToBridge(message);
      } finally {
        this.reservedMessages.delete(message.id);
      }
      if (clientId) {
        message.clientId = clientId;
      }
      this.commitMessage(message, 'client');
      if (clientId) this.clientDedupe.set(clientId, message);
      this.touchBridge();
      return { message, duplicate: false };
    }

    const message = this.nextMessage('chat', player, text);
    if (clientId) message.clientId = clientId;
    this.commitMessage(message, 'client');
    if (clientId) this.clientDedupe.set(clientId, message);
    this.scheduleDemoReply(message);
    return { message, duplicate: false };
  }

  pruneClientDedupe() {
    const cutoff = this.now() - 5 * 60_000;
    for (const [key, message] of this.clientDedupe) {
      if (message.ts < cutoff) this.clientDedupe.delete(key);
    }
  }

  async sendToBridge(message) {
    if (!this.outboundUrl) {
      throw new HttpError(502, 'BRIDGE_NOT_CONFIGURED', '聊天桥还没有配置，消息没有发送');
    }
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), this.outboundTimeoutMs);
    let response;
    try {
      response = await this.fetchImpl(this.outboundUrl, {
        method: 'POST',
        signal: controller.signal,
        headers: {
          'content-type': 'application/json',
          ...(this.bridgeToken ? { authorization: `Bearer ${this.bridgeToken}` } : {}),
        },
        body: JSON.stringify({
          type: 'hcm.chat.outbound',
          message: {
            id: message.id,
            player: message.player,
            text: message.text,
            ts: message.ts,
          },
        }),
      });
    } catch (error) {
      this.logger?.warn?.('[chat] bridge outbound failed:', error?.message || error);
      throw new HttpError(502, 'BRIDGE_UNAVAILABLE', '聊天桥暂时不可用，消息没有发送');
    } finally {
      clearTimeout(timer);
    }
    if (!response.ok) {
      try {
        await response.body?.cancel?.();
      } catch {
        /* ignore */
      }
      throw new HttpError(502, 'BRIDGE_REJECTED', '聊天桥拒绝了这条消息，请稍后再试');
    }
    try {
      await response.body?.cancel?.();
    } catch {
      /* ignore */
    }
  }

  /* ---------- bridge ingest ---------- */

  ingest(payload) {
    if (this.mode !== 'bridge') {
      throw new HttpError(409, 'BRIDGE_DISABLED', '当前是演示模式，未启用聊天桥');
    }
    if (!payload || typeof payload !== 'object' || Array.isArray(payload)) {
      throw new HttpError(400, 'INVALID_BODY', '请求内容无效');
    }
    if (!isKind(payload.kind)) {
      throw new HttpError(400, 'INVALID_KIND', '未知的消息类型');
    }
    const kind = payload.kind;
    let player = '';
    let text = '';
    let server = '';

    if (kind === 'system') {
      text = validateMessageText(payload.text);
    } else {
      player = validatePlayer(payload.player);
      server = validateServerLabel(payload.server);
      if (kind === 'chat') {
        text = validateMessageText(payload.text);
      } else {
        const raw = cleanText(payload.text);
        text = raw || (kind === 'join' ? '加入了游戏' : '离开了游戏');
        if (charLength(text) > CHAT_LIMITS.text || hasControlChars(text)) {
          throw new HttpError(400, 'INVALID_TEXT', '消息内容无效');
        }
      }
    }

    const externalId = validateExternalId(payload.id);
    if (externalId) {
      const reserved = this.reservedMessages.get(externalId);
      if (reserved) {
        this.touchBridge();
        return { message: reserved, duplicate: true };
      }
      const existing = this.messages.find((message) => message.id === externalId);
      if (existing) {
        this.touchBridge();
        return { message: existing, duplicate: true };
      }
    }

    const message = this.nextMessage(kind, player, text);
    if (externalId) message.id = externalId;
    if (server) message.server = server;
    this.commitMessage(message, 'bridge');
    this.touchBridge();
    return { message, duplicate: false };
  }

  heartbeat() {
    if (this.mode !== 'bridge') {
      throw new HttpError(409, 'BRIDGE_DISABLED', '当前是演示模式，未启用聊天桥');
    }
    this.touchBridge();
    return { ok: true, status: this.getStatus() };
  }

  /* ---------- lifecycle ---------- */

  close() {
    this.closed = true;
    for (const timer of this.demoTimers) clearTimeout(timer);
    this.demoTimers.clear();
    if (this.bridgeTimer) clearInterval(this.bridgeTimer);
    this.saveHistory();
    this.subscribers.clear();
  }
}
