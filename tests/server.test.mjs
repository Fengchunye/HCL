import assert from "node:assert/strict";
import { test } from "node:test";
import { ChatHub } from "../src/chat.mjs";
import { createHcmServer } from "../server.mjs";

const quietLogger = { info() {}, warn() {}, error() {} };
const fakeStatus = {
  get: async () => ({
    updatedAt: 123,
    serverCount: 0,
    onlineCount: 0,
    totalPlayers: 0,
    servers: [],
  }),
};

async function listen(instance) {
  await new Promise((resolve, reject) => {
    instance.server.once("error", reject);
    instance.server.listen(0, "127.0.0.1", resolve);
  });
  return `http://127.0.0.1:${instance.server.address().port}`;
}

test("API meta, status, root JSON and removed PWA paths", async () => {
  const hub = new ChatHub({
    mode: "demo",
    demoReplies: false,
    demoSeed: false,
    logger: quietLogger,
  });
  const instance = createHcmServer({
    env: { HCM_CHAT_MODE: "demo", HCM_RATE_LIMIT: "off" },
    chatHub: hub,
    statusService: fakeStatus,
    logger: quietLogger,
  });
  const base = await listen(instance);
  try {
    const metaResponse = await fetch(`${base}/api/meta`);
    assert.equal(metaResponse.status, 200);
    assert.match(metaResponse.headers.get("content-type"), /application\/json/);
    assert.equal(metaResponse.headers.get("cache-control"), "no-store");
    assert.equal(metaResponse.headers.get("x-content-type-options"), "nosniff");
    const meta = await metaResponse.json();
    assert.equal(meta.app.name, "HaiCubeMobile");
    assert.equal(meta.app.shortName, "HCM");
    assert.equal(meta.chat.mode, "demo");
    assert.equal(meta.chat.clientTokenRequired, false);
    assert.equal(meta.links.docs, undefined);
    assert.equal(meta.links.qqGroup, "365828945");
    assert.equal(meta.release, undefined);

    const statusResponse = await fetch(`${base}/api/status`);
    assert.equal(statusResponse.status, 200);
    assert.deepEqual(await statusResponse.json(), await fakeStatus.get());

    const rootResponse = await fetch(`${base}/`);
    assert.equal(rootResponse.status, 200);
    assert.match(rootResponse.headers.get("content-type"), /application\/json/);
    const root = await rootResponse.json();
    assert.equal(root.service, "HaiCubeMobile API");
    assert.equal(root.androidRelease, "/api/app/android");

    for (const removed of ["/index.html", "/manifest.webmanifest", "/sw.js", "/assets/icon-192.png"]) {
      const response = await fetch(`${base}${removed}`);
      assert.equal(response.status, 404);
    }

    const missingApi = await fetch(`${base}/api/nope`);
    assert.equal(missingApi.status, 404);
    assert.equal((await missingApi.json()).error.code, "NOT_FOUND");

    const traversal = await fetch(`${base}/..%2f..%2fpackage.json`);
    assert.equal(traversal.status, 404);
    const downloadTraversal = await fetch(`${base}/downloads/..%2f..%2fpackage.json`);
    assert.equal(downloadTraversal.status, 404);

    const wrongMethod = await fetch(`${base}/api/chat/heartbeat`);
    assert.equal(wrongMethod.status, 405);
    assert.equal((await wrongMethod.json()).error.code, "METHOD_NOT_ALLOWED");
  } finally {
    await instance.close();
  }
});

test("posting a chat message reaches an open SSE stream", async () => {
  const hub = new ChatHub({
    mode: "demo",
    demoReplies: false,
    demoSeed: false,
    logger: quietLogger,
  });
  const instance = createHcmServer({
    env: { HCM_CHAT_MODE: "demo", HCM_RATE_LIMIT: "off" },
    chatHub: hub,
    statusService: fakeStatus,
    logger: quietLogger,
  });
  const base = await listen(instance);
  const abort = new AbortController();
  const killTimer = setTimeout(() => abort.abort(), 5000);
  let reader;
  try {
    const snapshot = await (await fetch(`${base}/api/chat/messages`)).json();
    assert.equal(snapshot.instanceId, hub.instanceId);
    assert.equal(snapshot.messages.length, 0);

    const streamResponse = await fetch(
      `${base}/api/chat/stream?after=0&instance=${hub.instanceId}`,
      { signal: abort.signal },
    );
    assert.equal(streamResponse.status, 200);
    assert.equal(
      streamResponse.headers.get("content-type"),
      "text/event-stream; charset=utf-8",
    );
    reader = streamResponse.body.getReader();
    const decoder = new TextDecoder();
    let buffer = "";
    const readUntil = async (needle) => {
      while (!buffer.includes(needle)) {
        const { value, done } = await reader.read();
        if (done) break;
        buffer += decoder.decode(value, { stream: true });
      }
      assert.ok(buffer.includes(needle), `SSE buffer did not include ${needle}`);
    };
    await readUntil("event: ready");

    const postResponse = await fetch(`${base}/api/chat/messages`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        player: "Tester",
        text: "hello via SSE",
        clientId: "cid-server-test",
      }),
    });
    assert.equal(postResponse.status, 201);
    const posted = await postResponse.json();
    assert.equal(posted.message.text, "hello via SSE");
    assert.equal(posted.duplicate, false);
    await readUntil("event: message");
    assert.match(buffer, /hello via SSE/);
    assert.match(buffer, new RegExp(`id: ${hub.instanceId}:1`));

    const after = await (await fetch(`${base}/api/chat/messages`)).json();
    assert.equal(after.messages.length, 1);
    assert.equal(after.messages[0].player, "Tester");
  } finally {
    clearTimeout(killTimer);
    abort.abort();
    await reader?.cancel().catch(() => {});
    await instance.close();
  }
});

test("HCM_CLIENT_TOKEN protects posting chat", async () => {
  const hub = new ChatHub({
    mode: "demo",
    demoReplies: false,
    demoSeed: false,
    logger: quietLogger,
  });
  const instance = createHcmServer({
    env: {
      HCM_CHAT_MODE: "demo",
      HCM_RATE_LIMIT: "off",
      HCM_CLIENT_TOKEN: "client-secret",
    },
    chatHub: hub,
    statusService: fakeStatus,
    logger: quietLogger,
  });
  const base = await listen(instance);
  try {
    const denied = await fetch(`${base}/api/chat/messages`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ player: "Tester", text: "not allowed" }),
    });
    assert.equal(denied.status, 401);
    assert.equal((await denied.json()).error.code, "UNAUTHORIZED");

    const allowed = await fetch(`${base}/api/chat/messages`, {
      method: "POST",
      headers: {
        "content-type": "application/json",
        authorization: "Bearer client-secret",
      },
      body: JSON.stringify({ player: "Tester", text: "allowed" }),
    });
    assert.equal(allowed.status, 201);
    assert.equal((await allowed.json()).message.text, "allowed");

    const meta = await (await fetch(`${base}/api/meta`)).json();
    assert.equal(meta.chat.clientTokenRequired, true);
  } finally {
    await instance.close();
  }
});

test("bridge ingest and heartbeat require the bridge token", async () => {
  const hub = new ChatHub({
    mode: "bridge",
    bridgeToken: "bridge-secret",
    demoSeed: false,
    now: () => 5000,
    logger: quietLogger,
  });
  const instance = createHcmServer({
    env: {
      HCM_CHAT_MODE: "bridge",
      HCM_CHAT_BRIDGE_TOKEN: "bridge-secret",
      HCM_RATE_LIMIT: "off",
    },
    chatHub: hub,
    statusService: fakeStatus,
    logger: quietLogger,
  });
  const base = await listen(instance);
  try {
    const ingest = (headers) => fetch(`${base}/api/chat/ingest`, {
      method: "POST",
      headers: { "content-type": "application/json", ...headers },
      body: JSON.stringify({ kind: "chat", player: "Alex", text: "from game" }),
    });

    const noToken = await ingest({});
    assert.equal(noToken.status, 401);
    assert.equal((await noToken.json()).error.code, "UNAUTHORIZED");

    const wrongToken = await ingest({ "x-bridge-token": "wrong" });
    assert.equal(wrongToken.status, 401);

    const accepted = await ingest({ "x-bridge-token": "bridge-secret" });
    assert.equal(accepted.status, 201);
    assert.equal((await accepted.json()).message.text, "from game");
    assert.equal(hub.messages.length, 1);

    const heartbeat = await fetch(`${base}/api/chat/heartbeat`, {
      method: "POST",
      headers: { authorization: "Bearer bridge-secret" },
    });
    assert.equal(heartbeat.status, 200);
    const heartbeatBody = await heartbeat.json();
    assert.equal(heartbeatBody.ok, true);
    assert.equal(heartbeatBody.status.bridge.online, true);

    const status = await (await fetch(`${base}/api/chat/status`)).json();
    assert.equal(status.mode, "bridge");
    assert.equal(status.bridge.online, true);

    const meta = await (await fetch(`${base}/api/meta`)).json();
    assert.equal(meta.chat.mode, "bridge");
  } finally {
    await instance.close();
  }
});

test("Android release endpoint and removed PWA endpoints", async () => {
  const hub = new ChatHub({
    mode: "demo",
    demoReplies: false,
    demoSeed: false,
    logger: quietLogger,
  });
  const androidRelease = {
    available: true,
    versionCode: 4,
    versionName: "1.0.4",
    apkUrl: "/downloads/HaiCubeMobile-1.0.4-4.apk",
    sha256: "a".repeat(64),
    size: 12345,
    title: "HCM Android 1.0.4",
    notes: ["Android 更新"],
    publishedAt: "2026-12-15T00:00:00.000Z",
    minVersionCode: null,
  };
  const releaseService = {
    getAndroid: () => androidRelease,
  };
  const instance = createHcmServer({
    env: {
      HCM_CHAT_MODE: "demo",
      HCM_RATE_LIMIT: "off",
    },
    chatHub: hub,
    statusService: fakeStatus,
    releaseService,
    logger: quietLogger,
  });
  const base = await listen(instance);
  try {
    const android = await (await fetch(`${base}/api/app/android`)).json();
    assert.deepEqual(android, androidRelease);

    const meta = await (await fetch(`${base}/api/meta`)).json();
    assert.equal(meta.app.name, "HaiCubeMobile");
    assert.equal(meta.release, undefined);
    assert.equal(meta.links.docs, undefined);

    for (const removed of [
      "/api/app/version",
      "/api/push/config",
      "/api/push/subscribe",
      "/api/push/unsubscribe",
      "/api/push/test",
      "/api/admin/announce",
    ]) {
      const response = await fetch(`${base}${removed}`, { method: "POST" });
      assert.equal(response.status, 404);
      assert.equal((await response.json()).error.code, "NOT_FOUND");
    }
  } finally {
    await instance.close();
  }
});
