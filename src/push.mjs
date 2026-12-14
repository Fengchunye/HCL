import { createHash } from 'node:crypto';
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import * as webpush from 'web-push';
import { HttpError } from './chat.mjs';

const SUBSCRIPTION_FILE = 'push-subscriptions.json';
const VAPID_FILE = 'vapid.json';
const MAX_SUBSCRIPTIONS = 5000;
const MAX_PAYLOAD_BYTES = 3600;

function cleanString(value, maxLength) {
  return String(value ?? '').trim().slice(0, maxLength);
}

function validSubscription(raw) {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return null;
  const endpoint = cleanString(raw.endpoint, 2048);
  if (!/^https:\/\//i.test(endpoint)) return null;
  const keys = raw.keys && typeof raw.keys === 'object' ? raw.keys : {};
  const p256dh = cleanString(keys.p256dh, 200);
  const auth = cleanString(keys.auth, 100);
  if (!p256dh || !auth) return null;
  if (!/^[A-Za-z0-9_+/=-]{20,200}$/.test(p256dh)) return null;
  if (!/^[A-Za-z0-9_+/=-]{8,100}$/.test(auth)) return null;
  return {
    endpoint,
    expirationTime: raw.expirationTime ?? null,
    keys: { p256dh, auth },
  };
}

function subscriptionId(endpoint) {
  return createHash('sha256').update(endpoint).digest('hex').slice(0, 24);
}

export class PushService {
  constructor({
    dataDir,
    subject = 'mailto:admin@haicube.top',
    publicKey = '',
    privateKey = '',
    logger = console,
    webpushImpl = webpush,
    now = () => Date.now(),
  } = {}) {
    this.dataDir = dataDir;
    this.logger = logger;
    this.webpush = webpushImpl;
    this.now = now;
    this.subscriptions = new Map();
    mkdirSync(this.dataDir, { recursive: true });
    this.subscriptionFile = path.join(this.dataDir, SUBSCRIPTION_FILE);

    const validSubject = /^(mailto:|https:)/i.test(subject)
      ? subject.trim()
      : 'mailto:admin@haicube.top';
    this.subject = validSubject;
    this.publicKey = '';
    this.privateKey = '';
    this.configureVapid({ publicKey, privateKey });
    this.loadSubscriptions();
  }

  configureVapid({ publicKey, privateKey }) {
    const vapidFile = path.join(this.dataDir, VAPID_FILE);
    const candidates = [];
    if (publicKey && privateKey) {
      candidates.push({
        publicKey: cleanString(publicKey, 500),
        privateKey: cleanString(privateKey, 500),
        source: 'environment',
      });
    }
    if (existsSync(vapidFile)) {
      try {
        const stored = JSON.parse(readFileSync(vapidFile, 'utf8'));
        if (stored.publicKey && stored.privateKey) {
          candidates.push({
            publicKey: cleanString(stored.publicKey, 500),
            privateKey: cleanString(stored.privateKey, 500),
            source: 'file',
          });
        }
      } catch (error) {
        this.logger?.warn?.('[push] Could not read the stored VAPID key:', error?.message || error);
      }
    }
    try {
      const generated = this.webpush.generateVAPIDKeys();
      candidates.push({
        publicKey: generated.publicKey,
        privateKey: generated.privateKey,
        source: 'generated',
      });
    } catch (error) {
      this.logger?.error?.('[push] Could not generate VAPID keys:', error);
    }

    let lastError = null;
    for (const candidate of candidates) {
      try {
        this.webpush.setVapidDetails(
          this.subject,
          candidate.publicKey,
          candidate.privateKey,
        );
        this.publicKey = candidate.publicKey;
        this.privateKey = candidate.privateKey;
        if (candidate.source !== 'environment') {
          this.writeVapidFile(vapidFile, candidate.publicKey, candidate.privateKey);
        }
        if (candidate.source === 'generated') {
          this.logger?.info?.(
            `[push] Generated new VAPID keys and saved them to ${vapidFile}`,
          );
        }
        return;
      } catch (error) {
        lastError = error;
      }
    }
    throw new Error(`Unable to configure Web Push VAPID keys: ${lastError?.message || 'unknown error'}`);
  }

  writeVapidFile(filePath, publicKey, privateKey) {
    try {
      writeFileSync(
        filePath,
        JSON.stringify({ publicKey, privateKey }, null, 2),
        { encoding: 'utf8', mode: 0o600 },
      );
    } catch (error) {
      this.logger?.warn?.('[push] Could not save VAPID keys:', error?.message || error);
    }
  }

  loadSubscriptions() {
    if (!existsSync(this.subscriptionFile)) return;
    try {
      const raw = JSON.parse(readFileSync(this.subscriptionFile, 'utf8'));
      const entries = Array.isArray(raw) ? raw : raw?.subscriptions;
      if (!Array.isArray(entries)) return;
      for (const entry of entries) {
        const subscription = validSubscription(entry?.subscription ?? entry);
        if (!subscription) continue;
        const id = typeof entry?.id === 'string' && /^[a-f0-9]{16,64}$/.test(entry.id)
          ? entry.id
          : subscriptionId(subscription.endpoint);
        this.subscriptions.set(id, {
          id,
          subscription,
          createdAt: Number.isFinite(Number(entry?.createdAt)) ? Number(entry.createdAt) : this.now(),
          updatedAt: Number.isFinite(Number(entry?.updatedAt)) ? Number(entry.updatedAt) : this.now(),
          userAgent: cleanString(entry?.userAgent, 200),
        });
      }
    } catch (error) {
      this.logger?.warn?.('[push] Could not read push subscriptions:', error?.message || error);
    }
  }

  saveSubscriptions() {
    const entries = [...this.subscriptions.values()].sort(
      (left, right) => right.updatedAt - left.updatedAt,
    );
    try {
      writeFileSync(
        this.subscriptionFile,
        JSON.stringify({ subscriptions: entries }, null, 2),
        { encoding: 'utf8', mode: 0o600 },
      );
    } catch (error) {
      this.logger?.warn?.('[push] Could not save push subscriptions:', error?.message || error);
    }
  }

  getConfig() {
    return {
      enabled: true,
      publicKey: this.publicKey,
      subject: this.subject,
      subscriptionCount: this.subscriptions.size,
    };
  }

  subscribe(rawSubscription, { userAgent = '' } = {}) {
    const subscription = validSubscription(rawSubscription);
    if (!subscription) {
      throw new HttpError(400, 'INVALID_SUBSCRIPTION', '推送订阅信息无效');
    }
    const id = subscriptionId(subscription.endpoint);
    const existing = this.subscriptions.get(id);
    const now = this.now();
    this.subscriptions.set(id, {
      id,
      subscription,
      createdAt: existing?.createdAt || now,
      updatedAt: now,
      userAgent: cleanString(userAgent, 200),
    });
    if (this.subscriptions.size > MAX_SUBSCRIPTIONS) {
      const oldest = [...this.subscriptions.values()]
        .sort((left, right) => left.updatedAt - right.updatedAt)
        .slice(0, this.subscriptions.size - MAX_SUBSCRIPTIONS);
      for (const entry of oldest) this.subscriptions.delete(entry.id);
    }
    this.saveSubscriptions();
    return { id, count: this.subscriptions.size };
  }

  unsubscribe({ id = '', endpoint = '' } = {}) {
    let targetId = cleanString(id, 64);
    if (!targetId && endpoint) {
      targetId = subscriptionId(cleanString(endpoint, 2048));
    }
    const removed = targetId ? this.subscriptions.delete(targetId) : false;
    if (removed) this.saveSubscriptions();
    return { removed, count: this.subscriptions.size };
  }

  async sendTo(record, payload) {
    let serialized = JSON.stringify(payload);
    if (Buffer.byteLength(serialized, 'utf8') > MAX_PAYLOAD_BYTES) {
      serialized = JSON.stringify({
        ...payload,
        notes: undefined,
        body: cleanString(payload.body, 160),
      });
    }
    try {
      await this.webpush.sendNotification(record.subscription, serialized, {
        TTL: 3600,
        urgency: 'normal',
      });
      return { ok: true };
    } catch (error) {
      const statusCode = Number(error?.statusCode) || 0;
      if (statusCode === 404 || statusCode === 410) {
        this.subscriptions.delete(record.id);
        this.saveSubscriptions();
        return { ok: false, gone: true, statusCode };
      }
      this.logger?.warn?.(
        `[push] Delivery failed (${record.id}, HTTP ${statusCode || 'n/a'}):`,
        error?.body || error?.message || error,
      );
      return { ok: false, statusCode };
    }
  }

  async broadcast(payload) {
    const records = [...this.subscriptions.values()];
    const results = await Promise.all(records.map((record) => this.sendTo(record, payload)));
    let sent = 0;
    let gone = 0;
    let failed = 0;
    for (const result of results) {
      if (result.ok) sent += 1;
      else if (result.gone) gone += 1;
      else failed += 1;
    }
    return { total: records.length, sent, failed, removed: gone };
  }

  async sendTest(id) {
    const record = this.subscriptions.get(cleanString(id, 64));
    if (!record) {
      throw new HttpError(404, 'SUBSCRIPTION_NOT_FOUND', '推送订阅不存在，请重新开启推送');
    }
    const payload = {
      type: 'test',
      title: 'HCM 测试通知',
      body: '更新推送已配置成功，发布新版本时会在这里提醒你。',
      url: '/?update=1#/status',
      tag: 'hcm-test',
      icon: '/assets/icon-192.png',
      badge: '/assets/favicon.png',
    };
    const result = await this.sendTo(record, payload);
    return { ok: result.ok, gone: Boolean(result.gone), statusCode: result.statusCode || 0 };
  }

  async notifyUpdate(release, { title = '', body = '' } = {}) {
    const notes = Array.isArray(release?.notes) && release.notes.length > 0
      ? release.notes.slice(0, 2).filter(Boolean).join('；')
      : '';
    const defaultBody = notes
      ? cleanString(notes, 180)
      : `v${release?.version || '?'} 已发布，点击查看更新内容。`;
    const payload = {
      type: 'update',
      title: cleanString(title, 80) || `HCM 新版本 v${release?.version || '?'}`,
      body: cleanString(body, 400) || defaultBody,
      url: '/?update=1#/status',
      tag: `hcm-update-${cleanString(release?.build || 'latest', 48)}`,
      icon: '/assets/icon-192.png',
      badge: '/assets/favicon.png',
      data: {
        build: release?.build || null,
        version: release?.version || null,
      },
    };
    return this.broadcast(payload);
  }
}

export function pushDataDir(rootDir, env = process.env) {
  return path.resolve(rootDir, env.HCM_DATA_DIR || 'data');
}
