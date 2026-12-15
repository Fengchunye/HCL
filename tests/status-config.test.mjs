import assert from "node:assert/strict";
import { mkdtemp, rm, writeFile } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { SERVERS } from "../src/config.mjs";
import { normalizeStatusServers, StatusConfigFile } from "../src/status-config.mjs";

const quietLogger = { info() {}, warn() {}, error() {} };

test("status server config normalizes addresses and rejects malformed entries", () => {
  const servers = normalizeStatusServers({
    servers: [
      {
        id: "alpha",
        name: "Alpha",
        type: "Survival",
        tags: ["生存", " 生存 ", ""],
        addresses: [
          { address: "alpha.example", probe: false, label: "备用" },
          { address: "alpha2.example", primary: true },
        ],
      },
    ],
  });
  assert.equal(servers.length, 1);
  assert.deepEqual(servers[0].tags, ["生存", "生存"]);
  assert.deepEqual(servers[0].addresses, [
    { label: "备用", address: "alpha.example", primary: false, probe: false },
    { label: "地址", address: "alpha2.example", primary: true, probe: true },
  ]);
  assert.throws(
    () => normalizeStatusServers({ servers: [{ id: "bad", addresses: [] }] }),
    /缺少 name/,
  );
  assert.throws(
    () => normalizeStatusServers({ servers: [{ id: "bad", name: "Bad", addresses: [{}] }] }),
    /缺少 address/,
  );
});

test("StatusConfigFile hot-reloads valid changes and keeps the last good list", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcl-status-config-"));
  try {
    const file = path.join(directory, "status-servers.json");
    const configPath = (id, name) => ({
      servers: [
        {
          id,
          name,
          addresses: [{ address: "127.0.0.1:25565" }],
        },
      ],
    });
    await writeFile(file, JSON.stringify(configPath("one", "One")));
    const config = new StatusConfigFile({ file, fallback: SERVERS, logger: quietLogger });
    assert.deepEqual(config.servers.map((server) => server.id), ["one"]);
    assert.equal(config.source, "file");

    await writeFile(file, JSON.stringify(configPath("two", "Two")));
    const update = config.refresh();
    assert.equal(update.changed, true);
    assert.deepEqual(update.servers.map((server) => server.id), ["two"]);

    await writeFile(file, "{ not json");
    const broken = config.refresh();
    assert.equal(broken.changed, false);
    assert.deepEqual(config.servers.map((server) => server.id), ["two"]);

    await writeFile(file, JSON.stringify(configPath("three", "Three")));
    const recovered = config.refresh();
    assert.equal(recovered.changed, true);
    assert.deepEqual(config.servers.map((server) => server.id), ["three"]);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("StatusConfigFile falls back when the configured file is missing", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcl-status-config-"));
  try {
    const config = new StatusConfigFile({
      file: path.join(directory, "missing.json"),
      fallback: SERVERS,
      logger: quietLogger,
    });
    assert.equal(config.source, "built-in");
    assert.deepEqual(config.servers, SERVERS);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
