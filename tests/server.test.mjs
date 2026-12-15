import assert from "node:assert/strict";
import { mkdir, mkdtemp, rm, writeFile } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { createHclServer } from "../server.mjs";

const quietLogger = { info() {}, warn() {}, error() {} };

async function listen(instance) {
  await new Promise((resolve, reject) => {
    instance.server.once("error", reject);
    instance.server.listen(0, "127.0.0.1", resolve);
  });
  return `http://127.0.0.1:${instance.server.address().port}`;
}

const androidRelease = {
  available: true,
  versionCode: 7,
  versionName: "1.2.0",
  apkUrl: "/downloads/HCL-1.2.0-7.apk",
  sha256: "a".repeat(64),
  size: 12345,
  title: "HCL 1.2.0",
  notes: ["Android 更新"],
  publishedAt: "2026-12-15T00:00:00.000Z",
  minVersionCode: null,
};

test("update API exposes health and Android release, chat/status are gone", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcl-server-"));
  try {
    const instance = createHclServer({
      env: {},
      publicDir: directory,
      releaseService: { getAndroid: () => androidRelease },
      logger: quietLogger,
    });
    const base = await listen(instance);
    try {
      const root = await (await fetch(`${base}/`)).json();
      assert.equal(root.service, "HCL Update API");
      assert.equal(root.name, "HCL");
      assert.equal(root.androidRelease, "/api/app/android");

      const health = await fetch(`${base}/api/health`);
      assert.equal(health.status, 200);
      assert.match(health.headers.get("content-type"), /application\/json/);
      assert.equal(health.headers.get("x-content-type-options"), "nosniff");
      const healthBody = await health.json();
      assert.equal(healthBody.ok, true);
      assert.equal(healthBody.app.name, "HCL");
      assert.equal(healthBody.app.shortName, "HCL");

      const android = await (await fetch(`${base}/api/app/android`)).json();
      assert.deepEqual(android, androidRelease);

      for (const removed of [
        "/api/meta",
        "/api/status",
        "/api/chat/messages",
        "/api/chat/stream",
        "/api/meta/",
        "/index.html",
        "/manifest.webmanifest",
      ]) {
        const response = await fetch(`${base}${removed}`);
        assert.equal(response.status, 404, removed);
        assert.equal((await response.json()).error.code, "NOT_FOUND");
      }

      const wrongMethod = await fetch(`${base}/api/health`, { method: "POST" });
      assert.equal(wrongMethod.status, 405);
      assert.equal((await wrongMethod.json()).error.code, "METHOD_NOT_ALLOWED");
    } finally {
      await instance.close();
    }
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("downloads path serves APKs and blocks traversal", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcl-server-"));
  try {
    const downloads = path.join(directory, "downloads");
    await mkdir(downloads, { recursive: true });
    const content = Buffer.from("fake-apk-content");
    const apkPath = path.join(downloads, "HCL-test.apk");
    await writeFile(apkPath, content);
    await writeFile(
      path.join(directory, "android-release.json"),
      JSON.stringify({
        versionCode: 7,
        versionName: "1.2.0",
        apkUrl: "/downloads/HCL-test.apk",
      }),
    );

    const instance = createHclServer({ env: {}, publicDir: directory, logger: quietLogger });
    const base = await listen(instance);
    try {
      const response = await fetch(`${base}/downloads/HCL-test.apk`);
      assert.equal(response.status, 200);
      assert.equal(response.headers.get("content-type"), "application/vnd.android.package-archive");
      assert.equal(response.headers.get("content-length"), String(content.length));
      assert.deepEqual(Buffer.from(await response.arrayBuffer()), content);

      const head = await fetch(`${base}/downloads/HCL-test.apk`, { method: "HEAD" });
      assert.equal(head.status, 200);
      assert.equal(head.headers.get("content-length"), String(content.length));

      const conditional = await fetch(`${base}/downloads/HCL-test.apk`, {
        headers: { "if-none-match": response.headers.get("etag") },
      });
      assert.equal(conditional.status, 304);

      for (const traversal of [
        "/downloads/..%2fandroid-release.json",
        "/downloads/..%2f..%2fpackage.json",
        "/downloads/",
      ]) {
        const blocked = await fetch(`${base}${traversal}`);
        assert.equal(blocked.status, 404, traversal);
      }
    } finally {
      await instance.close();
    }
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
