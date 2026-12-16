import { readFileSync } from 'node:fs';
import path from 'node:path';

function cleanText(value, maxLength) {
  return String(value ?? '').trim().slice(0, maxLength);
}

function normalizeDate(value, fallback = null) {
  if (typeof value !== 'string' || !value.trim()) return fallback;
  const time = Date.parse(value);
  if (!Number.isFinite(time)) return fallback;
  return new Date(time).toISOString();
}

export function normalizeAndroidRelease(raw) {
  if (!raw || typeof raw !== 'object') return null;
  const versionCode = Number(raw.versionCode);
  if (!Number.isInteger(versionCode) || versionCode <= 0) return null;
  const versionName = cleanText(raw.versionName, 32) || `1.0.${versionCode}`;
  const apkUrl = typeof raw.apkUrl === 'string'
    && (/^https?:\/\//i.test(raw.apkUrl.trim()) || raw.apkUrl.trim().startsWith('/'))
    ? raw.apkUrl.trim().slice(0, 500)
    : null;
  if (!apkUrl) return null;
  const githubApkUrl = typeof raw.githubApkUrl === 'string'
    && /^https?:\/\//i.test(raw.githubApkUrl.trim())
    ? raw.githubApkUrl.trim().slice(0, 500)
    : null;
  const notes = Array.isArray(raw.notes)
    ? raw.notes
      .filter((note) => typeof note === 'string' && note.trim())
      .map((note) => cleanText(note, 400))
      .slice(0, 24)
    : [];
  const sha256 = typeof raw.sha256 === 'string' && /^[a-f0-9]{64}$/i.test(raw.sha256.trim())
    ? raw.sha256.trim().toLowerCase()
    : null;
  const size = Number(raw.size);
  const minVersionCode = Number(raw.minVersionCode);
  return Object.freeze({
    available: true,
    versionCode,
    versionName,
    apkUrl,
    githubApkUrl,
    sha256,
    size: Number.isFinite(size) && size > 0 ? Math.round(size) : null,
    publishedAt: normalizeDate(raw.publishedAt, null),
    title: cleanText(raw.title, 120) || `HCL ${versionName}`,
    notes,
    minVersionCode: Number.isInteger(minVersionCode) && minVersionCode > 0 ? minVersionCode : null,
  });
}

export function normalizeWindowsRelease(raw) {
  if (!raw || typeof raw !== 'object') return null;
  const versionCode = Number(raw.versionCode);
  if (!Number.isInteger(versionCode) || versionCode <= 0) return null;
  const versionName = cleanText(raw.versionName, 32) || `1.0.${versionCode}`;
  const exeUrl = typeof raw.exeUrl === 'string'
    && (/^https?:\/\//i.test(raw.exeUrl.trim()) || raw.exeUrl.trim().startsWith('/'))
    ? raw.exeUrl.trim().slice(0, 500)
    : null;
  if (!exeUrl) return null;
  const githubExeUrl = typeof raw.githubExeUrl === 'string'
    && /^https?:\/\//i.test(raw.githubExeUrl.trim())
    ? raw.githubExeUrl.trim().slice(0, 500)
    : null;
  const portableUrl = typeof raw.portableUrl === 'string'
    && (/^https?:\/\//i.test(raw.portableUrl.trim()) || raw.portableUrl.trim().startsWith('/'))
    ? raw.portableUrl.trim().slice(0, 500)
    : null;
  const githubPortableUrl = typeof raw.githubPortableUrl === 'string'
    && /^https?:\/\//i.test(raw.githubPortableUrl.trim())
    ? raw.githubPortableUrl.trim().slice(0, 500)
    : null;
  const portableSha256 = typeof raw.portableSha256 === 'string'
    && /^[a-f0-9]{64}$/i.test(raw.portableSha256.trim())
    ? raw.portableSha256.trim().toLowerCase()
    : null;
  const portableSize = Number(raw.portableSize);
  const notes = Array.isArray(raw.notes)
    ? raw.notes
      .filter((note) => typeof note === 'string' && note.trim())
      .map((note) => cleanText(note, 400))
      .slice(0, 24)
    : [];
  const sha256 = typeof raw.sha256 === 'string' && /^[a-f0-9]{64}$/i.test(raw.sha256.trim())
    ? raw.sha256.trim().toLowerCase()
    : null;
  const size = Number(raw.size);
  const minVersionCode = Number(raw.minVersionCode);
  return Object.freeze({
    available: true,
    versionCode,
    versionName,
    exeUrl,
    githubExeUrl,
    sha256,
    size: Number.isFinite(size) && size > 0 ? Math.round(size) : null,
    publishedAt: normalizeDate(raw.publishedAt, null),
    title: cleanText(raw.title, 120) || `HaiCubeLauncher ${versionName}`,
    notes,
    minVersionCode: Number.isInteger(minVersionCode) && minVersionCode > 0 ? minVersionCode : null,
    portableUrl,
    githubPortableUrl,
    portableSha256,
    portableSize: Number.isFinite(portableSize) && portableSize > 0 ? Math.round(portableSize) : null,
  });
}

export class ReleaseService {
  constructor({ publicDir, logger = console } = {}) {
    this.androidFile = path.join(publicDir, 'android-release.json');
    this.windowsFile = path.join(publicDir, 'windows-release.json');
    this.logger = logger;
  }

  getAndroid() {
    try {
      const raw = JSON.parse(readFileSync(this.androidFile, 'utf8'));
      return normalizeAndroidRelease(raw);
    } catch (error) {
      if (error?.code !== 'ENOENT') {
        this.logger?.warn?.('[release] Could not read android-release.json:', error?.message || error);
      }
      return null;
    }
  }

  getWindows() {
    try {
      const raw = JSON.parse(readFileSync(this.windowsFile, 'utf8'));
      return normalizeWindowsRelease(raw);
    } catch (error) {
      if (error?.code !== 'ENOENT') {
        this.logger?.warn?.('[release] Could not read windows-release.json:', error?.message || error);
      }
      return null;
    }
  }
}
