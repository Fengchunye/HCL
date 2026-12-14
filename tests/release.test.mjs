import assert from "node:assert/strict";
import { mkdtemp, rm, writeFile } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import {
  ReleaseService,
  normalizeAndroidRelease,
  normalizeRelease,
} from "../src/release.mjs";

const quietLogger = { info() {}, warn() {}, error() {} };

test("normalizeRelease keeps valid fields and sanitizes the rest", () => {
  const release = normalizeRelease({
    version: " 1.2.3 ",
    build: " build-1 ",
    publishedAt: "2026-12-15T00:00:00+08:00",
    title: " 发布标题 ",
    notes: [" note one ", "", 42, "x".repeat(500)],
    url: "javascript:alert(1)",
  });
  assert.equal(release.version, "1.2.3");
  assert.equal(release.build, "build-1");
  assert.equal(release.publishedAt, "2026-12-14T16:00:00.000Z");
  assert.equal(release.title, "发布标题");
  assert.deepEqual(release.notes, ["note one", "x".repeat(400)]);
  assert.equal(release.url, null);
  assert.ok(Object.isFrozen(release));
});

test("ReleaseService reads app-release.json and falls back when missing or invalid", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcm-release-"));
  try {
    await writeFile(
      path.join(directory, "app-release.json"),
      JSON.stringify({
        version: "2.0.0",
        build: "build-2",
        publishedAt: "2026-12-15T01:02:03.000Z",
        title: "HCM 2.0",
        notes: ["更新一", "更新二"],
      }),
    );
    const service = new ReleaseService({
      publicDir: directory,
      fallbackVersion: "1.0.0",
      logger: quietLogger,
    });
    const release = service.getLatest();
    assert.equal(release.version, "2.0.0");
    assert.equal(release.build, "build-2");
    assert.deepEqual(release.notes, ["更新一", "更新二"]);

    await writeFile(path.join(directory, "app-release.json"), "{ broken");
    const fallback = service.getLatest();
    assert.equal(fallback.version, "1.0.0");
    assert.equal(fallback.build, "dev");
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});

test("normalizeAndroidRelease validates the update manifest", () => {
  const valid = normalizeAndroidRelease({
    versionCode: 7,
    versionName: "1.2.3",
    apkUrl: "/downloads/hcm.apk",
    sha256: "A".repeat(64),
    size: 12345.6,
    minVersionCode: 5,
    notes: ["note"],
    publishedAt: "2026-12-15T00:00:00Z",
  });
  assert.equal(valid.available, true);
  assert.equal(valid.versionCode, 7);
  assert.equal(valid.versionName, "1.2.3");
  assert.equal(valid.apkUrl, "/downloads/hcm.apk");
  assert.equal(valid.sha256, "a".repeat(64));
  assert.equal(valid.size, 12346);
  assert.equal(valid.minVersionCode, 5);
  assert.deepEqual(valid.notes, ["note"]);

  assert.equal(normalizeAndroidRelease(null), null);
  assert.equal(normalizeAndroidRelease({ versionCode: 0, apkUrl: "/x.apk" }), null);
  assert.equal(normalizeAndroidRelease({ versionCode: 2 }), null);
  assert.equal(
    normalizeAndroidRelease({ versionCode: 2, versionName: "2.0", apkUrl: "javascript:alert(1)" }),
    null,
  );
});

test("ReleaseService reads android-release.json when present", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcm-release-"));
  try {
    const service = new ReleaseService({
      publicDir: directory,
      fallbackVersion: "1.0.0",
      logger: quietLogger,
    });
    assert.equal(service.getAndroid(), null);
    await writeFile(
      path.join(directory, "android-release.json"),
      JSON.stringify({
        versionCode: 3,
        versionName: "3.0.0",
        apkUrl: "/downloads/app.apk",
        notes: ["android"],
      }),
    );
    const android = service.getAndroid();
    assert.equal(android.versionCode, 3);
    assert.equal(android.versionName, "3.0.0");
    assert.equal(android.apkUrl, "/downloads/app.apk");
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
