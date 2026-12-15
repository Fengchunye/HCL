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

export class ReleaseService {
  constructor({ publicDir, logger = console } = {}) {
    this.androidFile = path.join(publicDir, 'android-release.json');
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
}
