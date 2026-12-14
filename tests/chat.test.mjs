import assert from "node:assert/strict";
import { mkdtemp, rm } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { ChatHub, HttpError } from "../src/chat.mjs";

const quietLogger = { info() {}, warn() {}, error() {} };

function isHttpError(code, status) {
  return (error) => {
    assert.ok(error instanceof HttpError);
    assert.equal(error.code, code);
    if (status !== undefined) assert.equal(error.status, status);
    return true;
  };
}

test("demo mode seeds a conversation and accepts messages", async () => {
  const now = 1_700_000_000_000;
  const hub = new ChatHub({
    mode: "demo",
    demoReplies: false,
    now: () => now,
    logger: quietLogger,
  });
  assert.equal(hub.messages.length, 5);
  assert.equal(hub.instanceId.length, 12);
  const events = [];
  hub.subscribe((event) => events.push(event));

  const result = await hub.addClientMessage({
    player: "Tester",
    text: "hello HCM",
    clientId: "cid-12345678",
  });
  assert.equal(result.duplicate, false);
  assert.equal(result.message.id, `${hub.instanceId}:6`);
  assert.equal(result.message.seq, 6);
  assert.equal(result.message.source, "client");
  assert.equal(result.message.clientId, "cid-12345678");
  assert.equal(events.filter((event) => event.type === "message").length, 1);
  assert.equal(hub.messages.length, 6);

  const duplicate = await hub.addClientMessage({
    player: "Tester",
    text: "hello HCM",
    clientId: "cid-12345678",
  });
  assert.equal(duplicate.duplicate, true);
  assert.equal(duplicate.message.id, result.message.id);
  assert.equal(hub.messages.length, 6);
  hub.close();
});

test("client chat validation rejects empty, commands and bad identifiers", async () => {
  const hub = new ChatHub({
    mode: "demo",
    demoReplies: false,
    demoSeed: false,
    logger: quietLogger,
  });
  await assert.rejects(
    () => hub.addClientMessage({ player: "Tester", text: "   " }),
    isHttpError("EMPTY_TEXT", 400),
  );
  await assert.rejects(
    () => hub.addClientMessage({ player: "Tester", text: "/op Tester" }),
    isHttpError("COMMANDS_NOT_ALLOWED", 400),
  );
  await assert.rejects(
    () => hub.addClientMessage({ player: "Tester", text: "x".repeat(501) }),
    isHttpError("TEXT_TOO_LONG", 400),
  );
  await assert.rejects(
    () => hub.addClientMessage({ player: "<script>", text: "hello" }),
    isHttpError("INVALID_PLAYER", 400),
  );
  await assert.rejects(
    () => hub.addClientMessage({ player: "", text: "hello" }),
    isHttpError("PLAYER_REQUIRED", 400),
  );
  assert.equal(hub.messages.length, 0);
  assert.throws(() => hub.ingest({ kind: "chat", player: "Tester", text: "hi" }), isHttpError("BRIDGE_DISABLED", 409));
  hub.close();
});

test("bridge mode posts outbound messages with its token", async () => {
  const requests = [];
  let clock = 5000;
  const hub = new ChatHub({
    mode: "bridge",
    outboundUrl: "http://bridge.local/outbound",
    bridgeToken: "bridge-secret",
    now: () => clock,
    demoSeed: false,
    logger: quietLogger,
    fetchImpl: async (url, init) => {
      requests.push({ url, init });
      return { ok: true, body: null };
    },
  });
  const events = [];
  hub.subscribe((event) => events.push(event));

  const result = await hub.addClientMessage({
    player: "Alex",
    text: "from HCM",
    clientId: "cid-outbound",
  });
  assert.equal(requests.length, 1);
  assert.equal(requests[0].url, "http://bridge.local/outbound");
  assert.equal(requests[0].init.method, "POST");
  assert.equal(requests[0].init.headers.authorization, "Bearer bridge-secret");
  const payload = JSON.parse(requests[0].init.body);
  assert.equal(payload.type, "hcm.chat.outbound");
  assert.equal(payload.message.player, "Alex");
  assert.equal(payload.message.text, "from HCM");
  assert.equal(payload.message.id, result.message.id);
  assert.equal(hub.messages.length, 1);
  assert.equal(hub.getStatus().bridge.online, true);
  assert.equal(hub.getStatus().mode, "bridge");
  assert.equal(events.filter((event) => event.type === "status").length, 1);

  clock += 80_000;
  assert.equal(hub.getStatus().bridge.online, false);
  hub.heartbeat();
  assert.equal(hub.getStatus().bridge.online, true);
  assert.equal(hub.bridgeLastSeen, clock);
  hub.close();
});

test("bridge mode does not commit a message when outbound fails", async () => {
  const hub = new ChatHub({
    mode: "bridge",
    outboundUrl: "http://bridge.local/outbound",
    bridgeToken: "bridge-secret",
    now: () => 1000,
    demoSeed: false,
    logger: quietLogger,
    fetchImpl: async () => ({ ok: false, body: null }),
  });
  await assert.rejects(
    () => hub.addClientMessage({ player: "Alex", text: "nope" }),
    isHttpError("BRIDGE_REJECTED", 502),
  );
  assert.equal(hub.messages.length, 0);

  hub.fetchImpl = async () => {
    throw new Error("connect ECONNREFUSED");
  };
  await assert.rejects(
    () => hub.addClientMessage({ player: "Alex", text: "nope again" }),
    isHttpError("BRIDGE_UNAVAILABLE", 502),
  );
  assert.equal(hub.messages.length, 0);
  hub.close();
});

test("bridge echo of an in-flight HCM message is de-duplicated by id", async () => {
  let hub;
  hub = new ChatHub({
    mode: "bridge",
    outboundUrl: "http://bridge.local/outbound",
    bridgeToken: "bridge-secret",
    demoSeed: false,
    now: () => 1500,
    logger: quietLogger,
    fetchImpl: async (url, init) => {
      const payload = JSON.parse(init.body);
      const echoed = hub.ingest({
        kind: "chat",
        player: payload.message.player,
        text: payload.message.text,
        id: payload.message.id,
      });
      assert.equal(echoed.duplicate, true);
      return { ok: true, body: null };
    },
  });
  const result = await hub.addClientMessage({
    player: "Alex",
    text: "echo me once",
    clientId: "cid-echo-123",
  });
  assert.equal(hub.messages.length, 1);
  assert.equal(hub.messages[0].id, result.message.id);
  assert.equal(hub.messages[0].text, "echo me once");
  hub.close();
});

test("bridge ingest validates, defaults join/leave text, and de-duplicates ids", () => {
  const hub = new ChatHub({
    mode: "bridge",
    bridgeToken: "bridge-secret",
    demoSeed: false,
    now: () => 2000,
    logger: quietLogger,
  });
  const chat = hub.ingest({
    kind: "chat",
    player: "Alex",
    text: "hello from the server",
    server: "生存服",
    id: "external-001",
  });
  assert.equal(chat.duplicate, false);
  assert.equal(chat.message.id, "external-001");
  assert.equal(chat.message.source, "bridge");
  assert.equal(chat.message.server, "生存服");
  const duplicate = hub.ingest({
    kind: "chat",
    player: "Alex",
    text: "hello from the server",
    id: "external-001",
  });
  assert.equal(duplicate.duplicate, true);
  assert.equal(hub.messages.length, 1);

  const join = hub.ingest({ kind: "join", player: "Alex" });
  assert.equal(join.message.text, "加入了游戏");
  const leave = hub.ingest({ kind: "leave", player: "Alex" });
  assert.equal(leave.message.text, "离开了游戏");
  const system = hub.ingest({ kind: "system", text: "服务器将在 5 分钟后重启" });
  assert.equal(system.message.player, "");
  assert.equal(hub.messages.length, 4);

  assert.throws(
    () => hub.ingest({ kind: "shout", player: "Alex", text: "hi" }),
    isHttpError("INVALID_KIND", 400),
  );
  assert.throws(
    () => hub.ingest({ kind: "chat", player: "Alex", text: "" }),
    isHttpError("EMPTY_TEXT", 400),
  );
  assert.throws(
    () => hub.ingest({ kind: "chat", player: "Alex", text: "hi", id: "bad\nid" }),
    isHttpError("INVALID_ID", 400),
  );
  hub.close();
});

test("bridge mode persists history and restores its instance cursor", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcm-chat-"));
  const historyFile = path.join(directory, "chat-history.json");
  const first = new ChatHub({
    mode: "bridge",
    bridgeToken: "bridge-secret",
    historyFile,
    demoSeed: false,
    now: () => 1000,
    logger: quietLogger,
  });
  const originalInstance = first.instanceId;
  first.ingest({ kind: "chat", player: "Alex", text: "persist me" });
  const seq = first.seq;
  first.close();

  const second = new ChatHub({
    mode: "bridge",
    bridgeToken: "bridge-secret",
    historyFile,
    demoSeed: false,
    now: () => 2000,
    logger: quietLogger,
  });
  assert.equal(second.instanceId, originalInstance);
  assert.equal(second.seq, seq);
  assert.equal(second.messages.length, 1);
  assert.equal(second.messages[0].text, "persist me");
  const next = second.ingest({ kind: "chat", player: "Alex", text: "next" });
  assert.equal(next.message.seq, seq + 1);
  second.close();
  await rm(directory, { recursive: true, force: true });
});
