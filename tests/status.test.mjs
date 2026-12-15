import assert from "node:assert/strict";
import net from "node:net";
import { test } from "node:test";
import { SERVERS, splitAddress } from "../src/config.mjs";
import {
  StatusService,
  encodeString,
  encodeVarInt,
  flattenDescription,
  minecraftPing,
  queryServer,
  readVarInt,
} from "../src/status.mjs";

const quietLogger = { info() {}, warn() {}, error() {} };

test("configured server groups match the public status page", () => {
  assert.deepEqual(SERVERS.map((server) => server.id), ["vanilla", "habby", "minigames"]);
  assert.equal(
    SERVERS.find((server) => server.id === "habby")?.name,
    "哈比列车小游戏服",
  );
});

const testServer = {
  id: "test",
  name: "Test Server",
  type: "Survival",
  description: "A test server",
  versionHint: "1.21",
  tags: ["test"],
  addresses: [
    { label: "主线路", address: "mc.example.test", primary: true, probe: true },
    { label: "IPv6", address: "mcv6.example.test", probe: false },
  ],
  mapUrl: null,
};

test("varint encode/read round-trips common protocol values", () => {
  for (const value of [0, 1, 127, 128, 255, 300, 25565, 2_097_151, 2_147_483_647]) {
    const encoded = encodeVarInt(value);
    const decoded = readVarInt(encoded);
    assert.deepEqual(decoded, { value, size: encoded.length });
  }
  assert.equal(readVarInt(Buffer.from([0x80])), null);
  assert.equal(readVarInt(Buffer.from([0x80, 0x80, 0x80, 0x80, 0x80])), null);
});

test("flattenDescription keeps text, extra children and line breaks", () => {
  const description = {
    text: "§a海立方",
    extra: [
      { text: " 原版服\n" },
      { text: "QQ群", extra: [{ text: " 365828945" }] },
      { text: "  " },
    ],
  };
  assert.equal(flattenDescription(description), "海立方 原版服\nQQ群 365828945");
  assert.equal(flattenDescription("§bHello §rWorld"), "Hello World");
  assert.equal(flattenDescription(null), "");
});

test("splitAddress handles IPv4, host names, ports and IPv6 literals", () => {
  assert.deepEqual(splitAddress("mc.haicube.top"), {
    host: "mc.haicube.top",
    port: 25565,
  });
  assert.deepEqual(splitAddress("nic.mc6.cn:44381"), {
    host: "nic.mc6.cn",
    port: 44381,
  });
  assert.deepEqual(splitAddress("[::1]:25570"), { host: "::1", port: 25570 });
  assert.deepEqual(splitAddress("[2001:db8::1]"), { host: "2001:db8::1", port: 25565 });
});

test("minecraftPing speaks the server-list protocol against a fake server", async () => {
  const sockets = new Set();
  const server = net.createServer((socket) => {
    sockets.add(socket);
    socket.on("close", () => sockets.delete(socket));
    socket.on("error", () => {});
    socket.once("data", () => {
      const raw = {
        version: { name: "Paper 1.21.4", protocol: 769 },
        players: { online: 3, max: 20, sample: [{ name: "Alex" }, { name: "Steve" }] },
        description: { text: "Hello", extra: [{ text: " §aWorld" }] },
        favicon: "data:image/png;base64,AAAA",
      };
      const json = Buffer.from(JSON.stringify(raw), "utf8");
      const body = Buffer.concat([encodeVarInt(0), encodeString(json.toString("utf8"))]);
      socket.write(Buffer.concat([encodeVarInt(body.length), body]));
      socket.resume();
    });
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const address = server.address();
  try {
    const result = await minecraftPing("127.0.0.1", address.port, { timeoutMs: 2000 });
    assert.equal(result.raw.version.name, "Paper 1.21.4");
    assert.equal(result.raw.players.online, 3);
    assert.ok(Number.isFinite(result.latencyMs));
  } finally {
    for (const socket of sockets) socket.destroy();
    await new Promise((resolve) => server.close(resolve));
  }
});

test("minecraftPing enforces the timeout", async () => {
  const sockets = new Set();
  const server = net.createServer((socket) => {
    sockets.add(socket);
    socket.on("close", () => sockets.delete(socket));
    socket.resume();
  });
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const address = server.address();
  try {
    await assert.rejects(
      () => minecraftPing("127.0.0.1", address.port, { timeoutMs: 120 }),
      (error) => error.code === "ETIMEDOUT",
    );
  } finally {
    for (const socket of sockets) socket.destroy();
    await new Promise((resolve) => server.close(resolve));
  }
});

test("queryServer normalizes a direct ping", async () => {
  const result = await queryServer(testServer, {
    providers: [],
    directPing: async (host, port) => {
      assert.equal(host, "mc.example.test");
      assert.equal(port, 25565);
      return {
        latencyMs: 42,
        raw: {
          version: { name: "Velocity 1.7.2-26.4", protocol: 769 },
          players: { online: 2, max: 100, sample: [{ name: "Alex" }] },
          description: { text: "海立方", extra: [{ text: "\n官网 haicube.top" }] },
          favicon: "data:image/png;base64,AAAA",
        },
      };
    },
  });
  assert.equal(result.id, "test");
  assert.equal(result.online, true);
  assert.equal(result.provider, "direct");
  assert.equal(result.players.online, 2);
  assert.deepEqual(result.players.list, ["Alex"]);
  assert.equal(result.motd, "海立方\n官网 haicube.top");
  assert.equal(result.latencyMs, 42);
  assert.equal(result.probedAddress, "mc.example.test");
  assert.ok(result.icon?.startsWith("data:image/png;base64,"));
});

test("queryServer falls back to a public provider", async () => {
  let fetchedUrl = "";
  const providerJson = {
    online: true,
    players: { online: 5, max: 50, list: [{ name_clean: "Alex" }] },
    version: { name_clean: "Paper 1.21.4" },
    motd: { clean: "海立方 原版服" },
    icon: "data:image/png;base64,AAAA",
  };
  const result = await queryServer(testServer, {
    providerGraceMs: 10,
    providers: ["mcstatus.io"],
    directPing: async () => {
      const error = new Error("refused");
      error.code = "ECONNREFUSED";
      throw error;
    },
    fetchImpl: async (url) => {
      fetchedUrl = String(url);
      return { ok: true, json: async () => providerJson };
    },
  });
  assert.match(fetchedUrl, /api\.mcstatus\.io\/v2\/status\/java\/mc\.example\.test$/);
  assert.equal(result.online, true);
  assert.equal(result.provider, "mcstatus.io");
  assert.equal(result.players.online, 5);
  assert.equal(result.version.name, "Paper 1.21.4");
  assert.equal(result.motd, "海立方 原版服");
});

test("queryServer returns a friendly offline result", async () => {
  const result = await queryServer(testServer, {
    providers: [],
    providerGraceMs: 5,
    directPing: async () => {
      const error = new Error("refused");
      error.code = "ECONNREFUSED";
      throw error;
    },
  });
  assert.equal(result.online, false);
  assert.equal(result.players.online, 0);
  assert.equal(result.error, "服务器拒绝连接");
  assert.equal(result.probedAddress, "mc.example.test");
});

test("StatusService caches, refreshes and aggregates totals", async () => {
  let clock = 1000;
  let calls = 0;
  const servers = [
    {
      id: "one",
      name: "One",
      online: true,
      players: { online: 2, max: 10, list: [] },
      version: { name: "1.21", protocol: 769 },
      motd: "",
      icon: null,
      latencyMs: 12,
      provider: "direct",
      addresses: [],
      probedAt: clock,
    },
    {
      id: "two",
      name: "Two",
      online: false,
      players: { online: 0, max: 0, list: [] },
      version: { name: "", protocol: null },
      motd: "",
      icon: null,
      latencyMs: null,
      provider: null,
      error: "连接超时",
      addresses: [],
      probedAt: clock,
    },
  ];
  const service = new StatusService({
    servers: [{ id: "one" }, { id: "two" }],
    ttlMs: 1000,
    now: () => clock,
    logger: quietLogger,
    query: async (server) => {
      calls += 1;
      return { ...servers.find((item) => item.id === server.id), probedAt: clock };
    },
  });

  const first = await service.get();
  assert.equal(calls, 2);
  assert.equal(first.onlineCount, 1);
  assert.equal(first.serverCount, 2);
  assert.equal(first.totalPlayers, 2);
  assert.equal(first.updatedAt, 1000);

  clock += 500;
  const cached = await service.get();
  assert.equal(calls, 2);
  assert.equal(cached, first);

  clock += 600;
  await service.get();
  assert.equal(calls, 4);

  await service.get({ force: true });
  assert.equal(calls, 6);
});
