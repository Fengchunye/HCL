#!/usr/bin/env node
/**
 * Publish a built Windows MSI to the HCL server's static downloads and update
 * the Windows update manifest.
 *
 * Usage:
 *   npm run publish:windows -- \
 *     --msi desktop/app/build/compose/binaries/main/msi/HCL-2.0.10.msi \
 *     --version-code 44 --version-name 2.0.10 --notes "Windows 桌面版"
 */
import { createHash } from "node:crypto";
import {
  copyFileSync,
  existsSync,
  mkdirSync,
  readFileSync,
  statSync,
  writeFileSync,
} from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = path.resolve(fileURLToPath(new URL(".", import.meta.url)), "..");
const PUBLIC_DIR = path.join(ROOT, "public");
const DOWNLOADS_DIR = path.join(PUBLIC_DIR, "downloads");
const MANIFEST_FILE = path.join(PUBLIC_DIR, "windows-release.json");

function printHelp() {
  console.log(`HCL publish-windows

Usage:
  npm run publish:windows -- --msi <file> --version-code <n> --version-name <x.y.z> [options]

Required:
  --msi <path>            Built MSI file (relative to the repository root or absolute)
  --version-code <n>      Positive integer matching the app's update version code
  --version-name <text>   Version name matching the app (for example 2.0.10)

Options:
  --title <text>          Release title (default "HCL <versionName>")
  --notes <text>          Release note; repeat for multiple notes
  --notes-file <path>     Read release notes from a UTF-8 text file (one per line)
  --min-version-code <n>  Optional minimum version allowed to update
  --github-msi-url <url>  Override the default GitHub Releases MSI URL
  --help                  Show this help
`);
}

function parseArgs(argv) {
  const options = {
    msi: "",
    versionCode: "",
    versionName: "",
    title: "",
    notes: [],
    notesFile: "",
    minVersionCode: "",
    githubMsiUrl: "",
    help: false,
  };
  for (let index = 0; index < argv.length; index += 1) {
    const argument = argv[index];
    const next = () => {
      index += 1;
      if (index >= argv.length) throw new Error(`Missing value for ${argument}`);
      return argv[index];
    };
    if (argument === "--help" || argument === "-h") options.help = true;
    else if (argument === "--msi") options.msi = next();
    else if (argument === "--version-code") options.versionCode = next();
    else if (argument === "--version-name") options.versionName = next();
    else if (argument === "--title") options.title = next();
    else if (argument === "--notes") options.notes.push(next());
    else if (argument === "--notes-file") options.notesFile = next();
    else if (argument === "--min-version-code") options.minVersionCode = next();
    else if (argument === "--github-msi-url") options.githubMsiUrl = next();
    else throw new Error(`Unknown option: ${argument}`);
  }
  return options;
}

function safeName(value) {
  return String(value).replace(/[^0-9A-Za-z._-]/g, "-");
}

function main() {
  const options = parseArgs(process.argv.slice(2));
  if (options.help) {
    printHelp();
    return;
  }
  if (!options.msi) throw new Error("--msi is required");
  const msiPath = path.resolve(ROOT, options.msi);
  if (!existsSync(msiPath) || !statSync(msiPath).isFile()) {
    throw new Error(`MSI not found: ${msiPath}`);
  }
  const versionCode = Number(options.versionCode);
  if (!Number.isInteger(versionCode) || versionCode <= 0) {
    throw new Error("--version-code must be a positive integer");
  }
  const versionName = String(options.versionName || "").trim();
  if (!versionName) throw new Error("--version-name is required");
  const minVersionCode = options.minVersionCode ? Number(options.minVersionCode) : null;
  if (minVersionCode !== null && (!Number.isInteger(minVersionCode) || minVersionCode <= 0)) {
    throw new Error("--min-version-code must be a positive integer");
  }

  const notes = [...options.notes];
  if (options.notesFile) {
    const notesPath = path.resolve(ROOT, options.notesFile);
    for (const line of readFileSync(notesPath, "utf8").split(/\r?\n/)) {
      const note = line.trim().replace(/^[-*]\s+/, "");
      if (note) notes.push(note);
    }
  }
  const cleanedNotes = notes
    .map((note) => String(note).trim().slice(0, 400))
    .filter(Boolean)
    .slice(0, 24);
  if (cleanedNotes.length === 0) cleanedNotes.push("常规改进与修复");

  const bytes = readFileSync(msiPath);
  const sha256 = createHash("sha256").update(bytes).digest("hex");
  mkdirSync(DOWNLOADS_DIR, { recursive: true });
  const fileName = `HCL-${safeName(versionName)}-windows-x64.msi`;
  const target = path.join(DOWNLOADS_DIR, fileName);
  copyFileSync(msiPath, target);
  const githubMsiUrl = String(options.githubMsiUrl || "").trim()
    || `https://github.com/Fengchunye/HCL/releases/download/v${encodeURIComponent(versionName)}/${encodeURIComponent(fileName)}`;

  const manifest = {
    available: true,
    versionCode,
    versionName,
    title: String(options.title || `HCL ${versionName}`).trim().slice(0, 120),
    msiUrl: `/downloads/${fileName}`,
    sha256,
    size: bytes.length,
    publishedAt: new Date().toISOString(),
    minVersionCode,
    notes: cleanedNotes,
    githubMsiUrl,
  };
  writeFileSync(MANIFEST_FILE, `${JSON.stringify(manifest, null, 2)}\n`, "utf8");
  console.log(`[publish-windows] Published v${versionName} (versionCode ${versionCode})`);
  console.log(`[publish-windows] MSI: ${path.relative(ROOT, target)} (${bytes.length} bytes)`);
  console.log(`[publish-windows] SHA-256: ${sha256}`);
  console.log(`[publish-windows] Manifest: ${path.relative(ROOT, MANIFEST_FILE)}`);
  console.log("[publish-windows] Served by GET /api/app/windows and GET /downloads/<file>.");
}

try {
  main();
} catch (error) {
  console.error(`[publish-windows] ${error.message}`);
  process.exitCode = 1;
}
