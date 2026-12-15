import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";

const manifest = readFileSync(
  new URL("../android/app/src/main/AndroidManifest.xml", import.meta.url),
  "utf8",
);

test("Android manifest disables native pointer tagging for the embedded JVM", () => {
  assert.match(manifest, /android:allowNativeHeapPointerTagging="false"/);
  assert.match(manifest, /android:memtagMode="off"/);
});

test("Android manifest keeps the ProfileInstaller crash workaround", () => {
  assert.match(manifest, /ProfileInstallerInitializer/);
  assert.match(manifest, /tools:node="remove"/);
});
