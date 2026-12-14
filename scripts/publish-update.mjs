#!/usr/bin/env node
/**
 * Publish a front-end hot update and optionally send a Web Push announcement.
 *
 * Usage:
 *   npm run publish:update -- --version 1.1.0 --notes "新增 ..." --notes "修复 ..."
 *   npm run publish:update -- --notes-file release-notes.txt --notify
 *
 * Files updated:
 *   public/app-release.json   latest release metadata (served by /api/app/version)
 *   public/version.js         release marker loaded by the running client
 *   public/sw.js              CACHE_NAME is bumped so browsers install a new SW
 *   package.json              version is kept in sync
 *
 * Set HCM_ADMIN_TOKEN (and optionally HCM_URL) in .env to push a notification
 * through the running HCM server. Use --no-notify to skip that step.
 */
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(fileURLToPath(new URL('.', import.meta.url)), '..');
const PUBLIC_DIR = path.join(ROOT, 'public');
const RELEASE_FILE = path.join(PUBLIC_DIR, 'app-release.json');
const VERSION_FILE = path.join(PUBLIC_DIR, 'version.js');
const SW_FILE = path.join(PUBLIC_DIR, 'sw.js');
const PACKAGE_FILE = path.join(ROOT, 'package.json');
const LOCK_FILE = path.join(ROOT, 'package-lock.json');

function printHelp() {
  console.log(`HCM publish-update

Usage:
  npm run publish:update -- [options]

Options:
  --version <x.y.z>     New app version (defaults to package.json version)
  --title <text>        Release title (defaults to "HaiCubeMobile <version>")
  --notes <text>        Release note; repeat for multiple notes
  --notes-file <path>   Read release notes from a UTF-8 text file (one per line)
  --url <url>           Optional release / download URL
  --notify              Force a Web Push announcement (otherwise automatic when HCM_ADMIN_TOKEN is set)
  --no-notify           Never send a Web Push announcement
  --help                Show this help

Environment:
  HCM_URL               HCM server base URL (default http://127.0.0.1:${process.env.PORT || 8787})
  HCM_ADMIN_TOKEN       Admin token used for POST /api/admin/announce
`);
}

function parseArgs(argv) {
  const options = {
    version: '',
    title: '',
    notes: [],
    notesFile: '',
    url: '',
    notify: false,
    noNotify: false,
    help: false,
  };
  for (let index = 0; index < argv.length; index += 1) {
    const argument = argv[index];
    const next = () => {
      index += 1;
      if (index >= argv.length) {
        throw new Error(`Missing value for ${argument}`);
      }
      return argv[index];
    };
    if (argument === '--help' || argument === '-h') options.help = true;
    else if (argument === '--notify') options.notify = true;
    else if (argument === '--no-notify') options.noNotify = true;
    else if (argument === '--version') options.version = next();
    else if (argument === '--title') options.title = next();
    else if (argument === '--notes') options.notes.push(next());
    else if (argument === '--notes-file') options.notesFile = next();
    else if (argument === '--url') options.url = next();
    else throw new Error(`Unknown option: ${argument}`);
  }
  return options;
}

function cleanVersion(value) {
  const version = String(value || '').trim();
  if (!/^[0-9A-Za-z][0-9A-Za-z._-]{0,31}$/.test(version)) {
    throw new Error(`Invalid --version value: ${value}`);
  }
  return version;
}

function makeBuildId(date = new Date()) {
  return date.toISOString().replace(/[-:TZ.]/g, '').slice(0, 17);
}

function readJson(filePath, fallback = null) {
  try {
    return JSON.parse(readFileSync(filePath, 'utf8'));
  } catch {
    return fallback;
  }
}

function loadEnvFile() {
  const envFile = path.join(ROOT, '.env');
  if (!existsSync(envFile)) return;
  try {
    process.loadEnvFile(envFile);
  } catch (error) {
    console.warn(`[publish] Could not load .env: ${error.message}`);
  }
}

async function announce(options, version, build) {
  const baseUrl = String(process.env.HCM_URL || `http://127.0.0.1:${process.env.PORT || 8787}`)
    .replace(/\/+$/, '');
  const token = String(process.env.HCM_ADMIN_TOKEN || '');
  if (!token) {
    console.warn('[publish] HCM_ADMIN_TOKEN is not set; skipped push announcement.');
    return;
  }
  try {
    const response = await fetch(`${baseUrl}/api/admin/announce`, {
      method: 'POST',
      headers: {
        'content-type': 'application/json',
        authorization: `Bearer ${token}`,
      },
      body: '{}',
      signal: AbortSignal.timeout(15_000),
    });
    const payload = await response.json().catch(() => ({}));
    if (!response.ok) {
      console.warn(
        `[publish] Push announcement failed (HTTP ${response.status}): `
        + `${payload?.error?.message || 'unknown error'}`,
      );
      return;
    }
    console.log(
      `[publish] Push announcement for v${version} (${build}): `
      + `${payload.sent || 0} sent, ${payload.failed || 0} failed, `
      + `${payload.removed || 0} removed of ${payload.total || 0}.`,
    );
  } catch (error) {
    console.warn(`[publish] Could not reach ${baseUrl} to announce the update: ${error.message}`);
  }
}

async function main() {
  loadEnvFile();
  const options = parseArgs(process.argv.slice(2));
  if (options.help) {
    printHelp();
    return;
  }

  const pkg = readJson(PACKAGE_FILE, {});
  const previousRelease = readJson(RELEASE_FILE, {});
  const version = cleanVersion(options.version || previousRelease.version || pkg.version || '1.0.0');
  const title = String(options.title || `HaiCubeMobile ${version}`).trim().slice(0, 120);
  const notes = [...options.notes];

  if (options.notesFile) {
    const notesPath = path.resolve(ROOT, options.notesFile);
    const content = readFileSync(notesPath, 'utf8');
    for (const line of content.split(/\r?\n/)) {
      const note = line.trim().replace(/^[-*]\s+/, '');
      if (note) notes.push(note);
    }
  }
  const cleanedNotes = notes
    .map((note) => String(note).trim().slice(0, 400))
    .filter(Boolean)
    .slice(0, 24);
  if (cleanedNotes.length === 0) {
    cleanedNotes.push('常规改进与修复');
  }

  const now = new Date();
  const build = makeBuildId(now);
  const publishedAt = now.toISOString();
  const release = {
    version,
    build,
    publishedAt,
    title,
    notes: cleanedNotes,
    url: /^https?:\/\//i.test(options.url) ? options.url : null,
  };

  writeFileSync(RELEASE_FILE, `${JSON.stringify(release, null, 2)}\n`, 'utf8');
  writeFileSync(
    VERSION_FILE,
    `window.__HCM_RELEASE__ = Object.freeze(${JSON.stringify({
      version,
      build,
      title,
      publishedAt,
    })});\n`,
    'utf8',
  );

  const sw = readFileSync(SW_FILE, 'utf8');
  const cacheName = `hcm-shell-v${version.replace(/[^0-9A-Za-z._-]/g, '-')}-${build}`;
  const nextSw = sw.replace(
    /const CACHE_NAME = "[^"]+";/,
    `const CACHE_NAME = "${cacheName}";`,
  );
  if (nextSw === sw) {
    console.warn('[publish] Could not find CACHE_NAME in public/sw.js; browsers may not pick up the new service worker.');
  } else {
    writeFileSync(SW_FILE, nextSw, 'utf8');
  }

  if (pkg.version !== version) {
    pkg.version = version;
    writeFileSync(PACKAGE_FILE, `${JSON.stringify(pkg, null, 2)}\n`, 'utf8');
    const lock = readJson(LOCK_FILE, null);
    if (lock && typeof lock === 'object') {
      lock.version = version;
      if (lock.packages && lock.packages['']) lock.packages[''].version = version;
      writeFileSync(LOCK_FILE, `${JSON.stringify(lock, null, 2)}\n`, 'utf8');
    }
  }

  console.log(`[publish] Published v${version} (build ${build}) at ${publishedAt}`);
  console.log(`[publish] Updated ${path.relative(ROOT, RELEASE_FILE)}, ${path.relative(ROOT, VERSION_FILE)}, ${path.relative(ROOT, SW_FILE)}`);

  if (!options.noNotify && (options.notify || process.env.HCM_ADMIN_TOKEN)) {
    await announce(options, version, build);
  } else if (!options.noNotify) {
    console.log('[publish] Tip: set HCM_ADMIN_TOKEN in .env or pass --notify to also push an update notification.');
  }
  console.log('[publish] Running clients will detect the new build via /api/app/version and the new service worker on their next check.');
}

main().catch((error) => {
  console.error(`[publish] ${error.message}`);
  process.exitCode = 1;
});
