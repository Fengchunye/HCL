import { readFileSync } from 'node:fs';
import { SERVERS as DEFAULT_SERVERS } from './config.mjs';

function optionalText(raw, field, index) {
  const value = raw[field];
  if (value === undefined || value === null) return '';
  if (typeof value !== 'string') {
    throw new Error(`第 ${index + 1} 项服务器的 ${field} 必须是字符串`);
  }
  return value.trim();
}

/**
 * Validate and normalize a hot-reloadable status server list.
 * The file may be either an array of servers or an object with a `servers` array.
 */
export function normalizeStatusServers(input) {
  let list;
  if (Array.isArray(input)) {
    list = input;
  } else if (input && typeof input === 'object' && Array.isArray(input.servers)) {
    list = input.servers;
  } else {
    throw new Error('服务器配置必须是数组，或包含 servers 数组的对象');
  }

  const ids = new Set();
  return list.map((raw, serverIndex) => {
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) {
      throw new Error(`第 ${serverIndex + 1} 项服务器必须是对象`);
    }
    const id = typeof raw.id === 'string' ? raw.id.trim() : '';
    const name = typeof raw.name === 'string' ? raw.name.trim() : '';
    if (!id) throw new Error(`第 ${serverIndex + 1} 项服务器缺少 id`);
    if (!name) throw new Error(`第 ${serverIndex + 1} 项服务器缺少 name`);
    if (ids.has(id)) throw new Error(`服务器 id 重复：${id}`);
    ids.add(id);

    if (!Array.isArray(raw.addresses) || raw.addresses.length === 0) {
      throw new Error(`服务器 ${id} 必须至少提供一个地址`);
    }
    const addresses = raw.addresses.map((entry, addressIndex) => {
      if (!entry || typeof entry !== 'object' || Array.isArray(entry)) {
        throw new Error(`服务器 ${id} 的第 ${addressIndex + 1} 个地址必须是对象`);
      }
      const address = typeof entry.address === 'string' ? entry.address.trim() : '';
      if (!address) {
        throw new Error(`服务器 ${id} 的第 ${addressIndex + 1} 个地址缺少 address`);
      }
      const label = typeof entry.label === 'string' && entry.label.trim()
        ? entry.label.trim()
        : '地址';
      return {
        label,
        address,
        primary: entry.primary === true,
        probe: entry.probe !== false,
      };
    });

    if (raw.tags !== undefined && raw.tags !== null && !Array.isArray(raw.tags)) {
      throw new Error(`服务器 ${id} 的 tags 必须是数组`);
    }
    const tags = (raw.tags || []).map((tag, tagIndex) => {
      if (typeof tag !== 'string') {
        throw new Error(`服务器 ${id} 的第 ${tagIndex + 1} 个标签必须是字符串`);
      }
      return tag.trim();
    }).filter(Boolean);

    if (raw.mapUrl !== undefined && raw.mapUrl !== null && typeof raw.mapUrl !== 'string') {
      throw new Error(`服务器 ${id} 的 mapUrl 必须是字符串`);
    }
    const mapUrl = typeof raw.mapUrl === 'string' ? raw.mapUrl.trim() : '';

    return {
      id,
      name,
      type: optionalText(raw, 'type', serverIndex),
      description: optionalText(raw, 'description', serverIndex),
      versionHint: optionalText(raw, 'versionHint', serverIndex),
      tags,
      addresses,
      mapUrl: mapUrl || null,
    };
  });
}

/**
 * Reads a status server list file on demand. A missing or invalid file keeps
 * the last good list, so editing a broken file never empties the live status
 * page. Changes take effect without restarting the Node process.
 */
export class StatusConfigFile {
  constructor({ file, fallback = DEFAULT_SERVERS, logger = console } = {}) {
    this.file = typeof file === 'string' ? file : '';
    this.fallback = fallback;
    this.logger = logger;
    this.servers = fallback;
    this.source = 'built-in';
    this.lastContent = null;
    this.missing = false;
    this.refresh();
  }

  refresh() {
    if (!this.file) {
      return { changed: false, servers: this.servers, source: this.source };
    }

    let content;
    try {
      content = readFileSync(this.file, 'utf8');
    } catch (error) {
      if (!this.missing) {
        this.missing = true;
        this.logger?.warn?.(
          `[status] 无法读取服务器配置 ${this.file}：${error.message}；继续使用${this.source === 'file' ? '上一次有效配置' : '内置服务器列表'}`,
        );
      }
      return { changed: false, servers: this.servers, source: this.source };
    }
    this.missing = false;
    if (content === this.lastContent) {
      return { changed: false, servers: this.servers, source: this.source };
    }
    this.lastContent = content;

    try {
      const servers = normalizeStatusServers(JSON.parse(content.replace(/^\uFEFF/, '')));
      this.servers = servers;
      this.source = 'file';
      this.logger?.info?.(`[status] 已从 ${this.file} 加载 ${servers.length} 个服务器`);
      return { changed: true, servers, source: this.source };
    } catch (error) {
      this.logger?.warn?.(
        `[status] 已忽略无效服务器配置 ${this.file}：${error.message}；继续使用${this.source === 'file' ? '上一次有效配置' : '内置服务器列表'}`,
      );
      return { changed: false, servers: this.servers, source: this.source };
    }
  }
}
