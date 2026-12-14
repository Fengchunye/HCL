import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";
import { mkdtemp, rm } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { HttpError } from "../src/chat.mjs";
import { PushService } from "../src/push.mjs";

const quietLogger = { info() {}, warn() {}, error() {} };

function makeSubscription(endpoint = "https://push.example.test/sub/one") {
  return {
    endpoint,
    expirationTime: null,
    keys: {
      p256dh: randomBytes(65).toString("base64url"),
      auth: randomBytes(16).toString("base64url"),
    },
  };
}

function createFakeWebpush() {
  const sent = [];
  const calls = [];
  const failWith = new Map();
  return {
    sent,
    calls,
    failWith,
    generateVAPIDKeys() {
      calls.push("generate");
      return { publicKey: "test-public-key", privateKey: "test-private-key" };
    },
    setVapidDetails(subject, publicKey, privateKey) {
      calls.push(["setVapidDetails", subject, publicKey, privateKey]);
    },
    async sendNotification(subscription, payload, options) {
      sent.push({ subscription, payload: JSON.parse(payload), options });
      const status = failWith.get(subscription.endpoint);
      if (status) {
        const error = new Error("push failed");
        error.statusCode = status;
        throw error;
      }
    },
  };
}

test("PushService generates VAPID keys, validates and persists subscriptions", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcm-push-"));
  let service;
  try {
    const fake = createFakeWebpush();
    service = new PushService({
      dataDir: directory,
      subject: "mailto:test@example.com",
      logger: quietLogger,
      webpushImpl: fake,
      now: () => 1_000,
    });
    assert.equal(service.getConfig().publicKey, "test-public-key");
    assert.equal(service.getConfig().enabled, true);
    assert.ok(fake.calls.some((call) => call[0] === "setVapidDetails"));

    const first = makeSubscription();
    const one = service.subscribe(first, { userAgent: "Node test" });
    assert.equal(one.count, 1);
    assert.match(one.id, /^[a-f0-9]{24}$/);
    const duplicate = service.subscribe(first);
    assert.equal(duplicate.id, one.id);
    assert.equal(duplicate.count, 1);
    const second = service.subscribe(makeSubscription("https://push.example.test/sub/two"));
    assert.equal(second.count, 2);
    assert.throws(
      () => service.subscribe({ endpoint: "http://insecure.example.test/x", keys: {} }),
      (error) => error instanceof HttpError && error.code === "INVALID_SUBSCRIPTION",
    );

    const reloaded = new PushService({
      dataDir: directory,
      subject: "mailto:test@example.com",
      logger: quietLogger,
      webpushImpl: fake,
      now: () => 2_000,
    });
    assert.equal(reloaded.getConfig().subscriptionCount, 2);
    assert.equal(reloaded.unsubscribe({ id: one.id }).removed, true);
    assert.equal(reloaded.unsubscribe({ id: second.id }).removed, true);
    assert.equal(reloaded.getConfig().subscriptionCount, 0);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("PushService sends update payloads, test notifications and prunes gone subscriptions", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcm-push-"));
  try {
    const fake = createFakeWebpush();
    const service = new PushService({
      dataDir: directory,
      subject: "mailto:test@example.com",
      logger: quietLogger,
      webpushImpl: fake,
      now: () => 1_000,
    });
    const good = makeSubscription("https://push.example.test/good");
    const gone = makeSubscription("https://push.example.test/gone");
    service.subscribe(good);
    const goneRecord = service.subscribe(gone);
    fake.failWith.set(gone.endpoint, 410);

    const result = await service.notifyUpdate({
      version: "1.2.3",
      build: "20261215120000",
      notes: ["新增功能 A", "修复问题 B"],
    });
    assert.deepEqual(result, { total: 2, sent: 1, failed: 0, removed: 1 });
    assert.equal(fake.sent.length, 2);
    const updatePayload = fake.sent.find((entry) => entry.subscription.endpoint === good.endpoint).payload;
    assert.equal(updatePayload.type, "update");
    assert.equal(updatePayload.title, "HCM 新版本 v1.2.3");
    assert.match(updatePayload.body, /新增功能 A/);
    assert.equal(updatePayload.url, "/?update=1#/status");
    assert.match(updatePayload.tag, /20261215120000/);
    assert.equal(fake.sent[0].options.TTL, 3600);
    assert.equal(service.getConfig().subscriptionCount, 1);

    const goodRecord = service.subscribe(good);
    const testResult = await service.sendTest(goodRecord.id);
    assert.equal(testResult.ok, true);
    const testPayload = fake.sent.at(-1).payload;
    assert.equal(testPayload.type, "test");
    assert.equal(testPayload.title, "HCM 测试通知");

    await assert.rejects(
      () => service.sendTest(goneRecord.id),
      (error) => error instanceof HttpError && error.code === "SUBSCRIPTION_NOT_FOUND",
    );
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
