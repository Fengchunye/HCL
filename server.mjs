#!/usr/bin/env node
import http from 'node:http';
import { createReadStream, existsSync, statSync } from 'node:fs';
import { networkInterfaces } from 'node:os';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { APP, SERVERS } from './src/config.mjs';
import { ReleaseService } from './src/release.mjs';
import { StatusConfigFile } from './src/status-config.mjs';
import { StatusService } from './src/status.mjs';

const ROOT_DIR = fileURLToPath(new URL('.', import.meta.url));
const DEFAULT_PUBLIC_DIR = path.join(ROOT_DIR, 'public');
  const MIME_TYPES = new Map([
    ['.apk', 'application/vnd.android.package-archive'],
    ['.exe', 'application/vnd.microsoft.portable-executable'],
    ['.zip', 'application/zip'],
  ]);
const SECURITY_HEADERS = {
  'X-Content-Type-Options': 'nosniff',
  'Referrer-Policy': 'strict-origin-when-cross-origin',
  'Permissions-Policy': 'camera=(), microphone=(), geolocation=()',
};

function readPort(value, fallback) {
  if (value === undefined || value === '') return fallback;
  const port = Number(value);
  return Number.isInteger(port) && port >= 0 && port <= 65535 ? port : fallback;
}

function readPositiveInt(value, fallback) {
  if (value === undefined || value === '') return fallback;
  const number = Number(value);
  return Number.isInteger(number) && number > 0 ? number : fallback;
}

function sendJson(res, status, payload, extraHeaders = {}) {
  const body = Buffer.from(JSON.stringify(payload));
  res.writeHead(status, {
    ...SECURITY_HEADERS,
    'Content-Type': 'application/json; charset=utf-8',
    'Content-Length': body.length,
    'Cache-Control': 'no-store',
    ...extraHeaders,
  });
  res.end(body);
}

function requireMethod(req, allowed) {
  const method = req.method || 'GET';
  if (!allowed.includes(method)) {
    const error = new Error('Method Not Allowed');
    error.status = 405;
    error.code = 'METHOD_NOT_ALLOWED';
    throw error;
  }
}

function sendError(res, error) {
  const status = Number(error?.status) || 500;
  sendJson(res, status, {
    error: {
      code: error?.code || (status === 404 ? 'NOT_FOUND' : 'INTERNAL_ERROR'),
      message: status === 500 ? '服务器内部错误' : (error?.message || '请求失败'),
    },
  });
}

async function serveDownload(req, res, url, publicDir) {
  const method = req.method || 'GET';
  if (method !== 'GET' && method !== 'HEAD') {
    sendJson(res, 405, {
      error: { code: 'METHOD_NOT_ALLOWED', message: '不支持的请求方法' },
    });
    return;
  }
  let pathname;
  try {
    pathname = decodeURIComponent(url.pathname);
  } catch {
    sendJson(res, 400, {
      error: { code: 'BAD_REQUEST', message: '请求路径无效' },
    });
    return;
  }
  if (pathname.includes('\0') || !pathname.startsWith('/downloads/')) {
    sendJson(res, 404, {
      error: { code: 'NOT_FOUND', message: '文件不存在' },
    });
    return;
  }

  const downloadsDir = path.join(publicDir, 'downloads');
  const relative = pathname.slice('/downloads/'.length);
  if (!relative) {
    sendJson(res, 404, { error: { code: 'NOT_FOUND', message: '文件不存在' } });
    return;
  }
  const filePath = path.resolve(downloadsDir, relative);
  if (!filePath.startsWith(downloadsDir + path.sep)) {
    sendJson(res, 404, { error: { code: 'NOT_FOUND', message: '文件不存在' } });
    return;
  }

  let stats;
  try {
    stats = statSync(filePath);
  } catch {
    sendJson(res, 404, { error: { code: 'NOT_FOUND', message: '文件不存在' } });
    return;
  }
  if (!stats.isFile()) {
    sendJson(res, 404, { error: { code: 'NOT_FOUND', message: '文件不存在' } });
    return;
  }

  const contentType = MIME_TYPES.get(path.extname(filePath).toLowerCase()) || 'application/octet-stream';
  const etag = `W/"${stats.size.toString(16)}-${Math.floor(stats.mtimeMs).toString(16)}"`;
  const headers = {
    ...SECURITY_HEADERS,
    'Content-Type': contentType,
    'Cache-Control': 'no-cache',
    ETag: etag,
  };
  if (req.headers['if-none-match'] === etag) {
    res.writeHead(304, headers);
    res.end();
    return;
  }
  headers['Content-Length'] = stats.size;
  res.writeHead(200, headers);
  if (method === 'HEAD') {
    res.end();
    return;
  }
  const stream = createReadStream(filePath);
  stream.on('error', () => {
    try { res.destroy(); } catch { /* ignore */ }
  });
  stream.pipe(res);
}

export function createHclServer({
  env = process.env,
  publicDir = DEFAULT_PUBLIC_DIR,
  releaseService = null,
  statusService = null,
  statusServiceFactory = null,
  statusConfigFile = null,
  logger = console,
} = {}) {
  const host = String(env.HOST || '127.0.0.1');
  const port = readPort(env.PORT, 8787);
  const release = releaseService || new ReleaseService({ publicDir, logger });
  const statusTtlMs = readPositiveInt(env.HCL_STATUS_TTL_MS, 25_000);
  const makeStatusService = (servers) => statusServiceFactory
    ? statusServiceFactory(servers)
    : new StatusService({ servers, ttlMs: statusTtlMs, logger });
  let statusConfig = null;
  let status;
  if (statusService) {
    status = statusService;
  } else {
    const configuredFile = statusConfigFile
      || (env.HCL_STATUS_SERVERS
        ? path.resolve(ROOT_DIR, String(env.HCL_STATUS_SERVERS))
        : path.join(ROOT_DIR, 'data', 'status-servers.json'));
    statusConfig = new StatusConfigFile({
      file: configuredFile,
      fallback: SERVERS,
      logger,
    });
    status = makeStatusService(statusConfig.servers);
  }

  const server = http.createServer(async (req, res) => {
    let url;
    try {
      url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
    } catch {
      sendJson(res, 400, {
        error: { code: 'BAD_REQUEST', message: '请求地址无效' },
      });
      return;
    }

    try {
      if (url.pathname.startsWith('/api/')) {
        if (url.pathname === '/api/health') {
          requireMethod(req, ['GET']);
          sendJson(res, 200, {
            ok: true,
            app: { ...APP },
            uptimeSeconds: Math.round(process.uptime()),
          });
          return;
        }
        if (url.pathname === '/api/app/android') {
          requireMethod(req, ['GET']);
          const androidRelease = release.getAndroid();
          if (!androidRelease) {
            sendJson(res, 404, {
              error: { code: 'NOT_FOUND', message: '尚未发布 Android 版本' },
            });
            return;
          }
          sendJson(res, 200, androidRelease);
          return;
        }
        if (url.pathname === '/api/app/windows') {
          requireMethod(req, ['GET']);
          const windowsRelease = release.getWindows();
          if (!windowsRelease) {
            sendJson(res, 404, {
              error: { code: 'NOT_FOUND', message: '尚未发布 Windows 版本' },
            });
            return;
          }
          sendJson(res, 200, windowsRelease);
          return;
        }
        if (url.pathname === '/api/status') {
          requireMethod(req, ['GET']);
          const force = ['1', 'true', 'yes'].includes(
            String(url.searchParams.get('refresh') || '').toLowerCase(),
          );
          if (statusConfig) {
            const update = statusConfig.refresh();
            if (update.changed) {
              status = makeStatusService(update.servers);
            }
          }
          const result = await status.get({ force });
          sendJson(res, 200, result);
          return;
        }
        sendJson(res, 404, {
          error: { code: 'NOT_FOUND', message: '接口不存在' },
        });
        return;
      }

      if (url.pathname === '/') {
        requireMethod(req, ['GET']);
        sendJson(res, 200, {
          service: 'HCL API',
          name: APP.name,
          version: APP.version,
          androidRelease: '/api/app/android',
          windowsRelease: '/api/app/windows',
          status: '/api/status',
          health: '/api/health',
        });
        return;
      }

      if (url.pathname.startsWith('/downloads/')) {
        await serveDownload(req, res, url, publicDir);
        return;
      }

      sendJson(res, 404, {
        error: { code: 'NOT_FOUND', message: '资源不存在' },
      });
    } catch (error) {
      sendError(res, error);
    }
  });

  server.on('clientError', (error, socket) => {
    if (socket.writable) socket.end('HTTP/1.1 400 Bad Request\r\n\r\n');
  });

  async function close() {
    await new Promise((resolve) => {
      if (!server.listening) {
        resolve();
        return;
      }
      server.close(() => resolve());
      server.closeAllConnections?.();
    });
  }

  return {
    server,
    releaseService: release,
    close,
    config: { host, port, publicDir, statusConfigFile: statusConfig?.file || null },
  };
}

function lanUrls(port) {
  const result = [];
  for (const entries of Object.values(networkInterfaces())) {
    for (const entry of entries || []) {
      if (entry.family === 'IPv4' && !entry.internal) {
        result.push(`http://${entry.address}:${port}`);
      }
    }
  }
  return result;
}

async function start() {
  const envFile = path.join(ROOT_DIR, '.env');
  if (existsSync(envFile)) {
    try {
      process.loadEnvFile(envFile);
    } catch (error) {
      console.warn(`[hcl] Could not load .env: ${error.message}`);
    }
  }
  let instance;
  try {
    instance = createHclServer();
  } catch (error) {
    console.error(`[hcl] ${error.message}`);
    process.exitCode = 1;
    return;
  }
  const { server, config } = instance;

  server.on('error', (error) => {
    if (error.code === 'EADDRINUSE') {
      console.error(`[hcl] Port ${config.port} is already in use. Set PORT in .env to another port.`);
    } else {
    console.error('[hcl] Server error:', error.message);
    }
    process.exitCode = 1;
  });

  server.listen(config.port, config.host, () => {
    const shownHost = config.host === '0.0.0.0' || config.host === '::' ? '127.0.0.1' : config.host;
    console.log('');
    console.log(`HCL API v${APP.version}`);
    console.log(`Local:    http://${shownHost}:${config.port}`);
    if (config.host === '0.0.0.0' || config.host === '::') {
      for (const url of lanUrls(config.port)) console.log(`LAN:      ${url}`);
    }
    console.log('Scope:    Android/Windows updates and Minecraft server status');
    if (config.statusConfigFile) {
      console.log(`Status:   ${config.statusConfigFile} (hot reload)`);
    }
    console.log('');
  });

  let stopping = false;
  const shutdown = async (signal) => {
    if (stopping) return;
    stopping = true;
    console.log(`\n[hcl] ${signal} received, shutting down...`);
    const force = setTimeout(() => process.exit(0), 2500);
    force.unref?.();
    try {
      await instance.close();
    } finally {
      process.exit(0);
    }
  };
  process.once('SIGINT', () => shutdown('SIGINT'));
  process.once('SIGTERM', () => shutdown('SIGTERM'));
}

const isMain = process.argv[1] && pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url;
if (isMain) {
  start();
}
