import assert from "node:assert/strict";
import { mkdtemp, rm, writeFile } from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import {
  ReleaseService,
  normalizeAndroidRelease,
  normalizeWindowsRelease,
} from "../src/release.mjs";

const quietLogger = { info() {}, warn() {}, error() {} };

test("normalizeAndroidRelease validates the update manifest", () => {
  const valid = normalizeAndroidRelease({
    versionCode: 7,
    versionName: "1.2.3",
    apkUrl: "/downloads/hcl.apk",
    githubApkUrl: "https://github.com/Fengchunye/HaiCubeLauncher/releases/download/v1.2.3/HCL-1.2.3-android.apk",
    sha256: "A".repeat(64),
    size: 12345.6,
    minVersionCode: 5,
    notes: ["note"],
    publishedAt: "2026-12-15T00:00:00Z",
  });
  assert.equal(valid.available, true);
  assert.equal(valid.versionCode, 7);
  assert.equal(valid.versionName, "1.2.3");
  assert.equal(valid.apkUrl, "/downloads/hcl.apk");
  assert.equal(
    valid.githubApkUrl,
    "https://github.com/Fengchunye/HaiCubeLauncher/releases/download/v1.2.3/HCL-1.2.3-android.apk",
  );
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
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcl-release-"));
  try {
    const service = new ReleaseService({
      publicDir: directory,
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

test("normalizeWindowsRelease validates the update manifest", () => {
  const valid = normalizeWindowsRelease({
    versionCode: 46,
    versionName: "2.0.12",
    exeUrl: "/downloads/HaiCubeLauncher-2.0.12-windows-x64.exe",
    githubExeUrl: "https://github.com/Fengchunye/HaiCubeLauncher/releases/download/v2.0.12/HaiCubeLauncher-2.0.12-windows-x64.exe",
    sha256: "B".repeat(64),
    size: 2048,
    portableUrl: "/downloads/HaiCubeLauncher-2.0.12-windows-x64-portable.zip",
    githubPortableUrl: "https://github.com/Fengchunye/HaiCubeLauncher/releases/download/v2.0.12/HaiCubeLauncher-2.0.12-windows-x64-portable.zip",
    portableSha256: "C".repeat(64),
    portableSize: 4096,
    minVersionCode: 44,
    notes: ["Windows fix"],
    publishedAt: "2026-12-16T00:00:00Z",
  });
  assert.equal(valid.available, true);
  assert.equal(valid.versionCode, 46);
  assert.equal(valid.versionName, "2.0.12");
  assert.equal(valid.exeUrl, "/downloads/HaiCubeLauncher-2.0.12-windows-x64.exe");
  assert.equal(valid.githubExeUrl, "https://github.com/Fengchunye/HaiCubeLauncher/releases/download/v2.0.12/HaiCubeLauncher-2.0.12-windows-x64.exe");
  assert.equal(valid.sha256, "b".repeat(64));
  assert.equal(valid.size, 2048);
  assert.equal(valid.portableUrl, "/downloads/HaiCubeLauncher-2.0.12-windows-x64-portable.zip");
  assert.equal(
    valid.githubPortableUrl,
    "https://github.com/Fengchunye/HaiCubeLauncher/releases/download/v2.0.12/HaiCubeLauncher-2.0.12-windows-x64-portable.zip",
  );
  assert.equal(valid.portableSha256, "c".repeat(64));
  assert.equal(valid.portableSize, 4096);
  assert.equal(valid.minVersionCode, 44);
  assert.deepEqual(valid.notes, ["Windows fix"]);

  assert.equal(normalizeWindowsRelease(null), null);
  assert.equal(normalizeWindowsRelease({ versionCode: 0, exeUrl: "/x.exe" }), null);
  assert.equal(normalizeWindowsRelease({ versionCode: 2 }), null);
  assert.equal(
    normalizeWindowsRelease({ versionCode: 2, versionName: "2.0", exeUrl: "javascript:alert(1)" }),
    null,
  );
  const invalidPortable = normalizeWindowsRelease({
    versionCode: 2,
    versionName: "2.0",
    exeUrl: "/x.exe",
    portableUrl: "javascript:alert(1)",
    portableSha256: "not-a-hash",
    portableSize: -1,
  });
  assert.equal(invalidPortable.portableUrl, null);
  assert.equal(invalidPortable.portableSha256, null);
  assert.equal(invalidPortable.portableSize, null);
});

test("ReleaseService reads windows-release.json when present", async () => {
  const directory = await mkdtemp(path.join(os.tmpdir(), "hcl-release-"));
  try {
    const service = new ReleaseService({
      publicDir: directory,
      logger: quietLogger,
    });
    assert.equal(service.getWindows(), null);
    await writeFile(
      path.join(directory, "windows-release.json"),
      JSON.stringify({
        versionCode: 9,
        versionName: "2.0.12",
        exeUrl: "/downloads/app.exe",
        notes: ["windows"],
      }),
    );
    const windows = service.getWindows();
    assert.equal(windows.versionCode, 9);
    assert.equal(windows.versionName, "2.0.12");
    assert.equal(windows.exeUrl, "/downloads/app.exe");
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
