import { readFileSync } from 'node:fs';

const pkg = JSON.parse(
  readFileSync(new URL('../package.json', import.meta.url), 'utf8'),
);

export const APP = {
  name: 'HaiCubeMobile',
  shortName: 'HCM',
  version: pkg.version,
  description: '海立方 Minecraft 社的移动端助手',
};

export const LINKS = {
  website: 'https://www.haicube.top/',
  docs: 'https://docs.haicube.top/',
  map: 'https://map.haicube.top/',
  qqGroup: '365828945',
};

/**
 * Mirrors the groups listed on the official HaiCube website.
 * `probe` is false for addresses we deliberately do not ping automatically
 * (for example the campus-only IPv6 line).
 */
export const SERVERS = [
  {
    id: 'vanilla',
    name: '原版服',
    type: 'Survival',
    description: '包含 生存/创造，长期开放',
    versionHint: '推荐 26.4',
    tags: ['原版', '生存', '创造'],
    addresses: [
      { label: '主线路', address: 'mc.haicube.top', primary: true, probe: true },
      { label: '备用线路', address: 'mc2.haicube.top', probe: true },
      { label: '备用线路', address: 'mc3.haicube.top', probe: true },
      { label: 'IPv6线路', address: 'mcv6.haicube.top', probe: false },
    ],
    mapUrl: 'https://map.haicube.top/survival',
  },
  {
    id: 'modded',
    name: '模组服',
    type: 'Modded',
    description: '整合包：宝可梦大师',
    versionHint: '',
    tags: ['模组', '整合包', '宝可梦'],
    addresses: [
      { label: '地址', address: 'mod.haicube.top', primary: true, probe: true },
      { label: '备用', address: 'nic.mc6.cn:44381', probe: true },
    ],
  },
  {
    id: 'habby',
    name: '哈皮列车小游戏服',
    type: 'Minigames',
    description: '哈皮列车小游戏服务器，需安装整合包',
    versionHint: '推荐 1.21.x',
    tags: ['小游戏', '列车', '娱乐'],
    addresses: [
      { label: '地址', address: 'mc.fengchunye.top', primary: true, probe: true },
    ],
  },
  {
    id: 'minigames',
    name: '小游戏合集服',
    type: 'Minigames',
    description: '多种小游戏合集，随时开一局',
    versionHint: '推荐 26.2',
    tags: ['小游戏', '合集', '娱乐'],
    addresses: [
      { label: '地址', address: 'mc1.fengchunye.top', primary: true, probe: true },
      { label: '备用', address: 'minigames.fengchunye.top', probe: true },
    ],
  },
];

/** Split "host:port" / "[::1]:25565" / "host" without confusing IPv6 literals. */
export function splitAddress(address, defaultPort = 25565) {
  const value = String(address ?? '').trim();
  if (!value) return { host: '', port: defaultPort };
  if (value.startsWith('[')) {
    const close = value.indexOf(']');
    if (close !== -1) {
      const host = value.slice(1, close);
      const rest = value.slice(close + 1);
      const port = rest.startsWith(':') ? Number(rest.slice(1)) : defaultPort;
      return { host, port: Number.isFinite(port) ? port : defaultPort };
    }
  }
  const colon = value.lastIndexOf(':');
  if (colon !== -1 && value.indexOf(':') === colon) {
    const maybePort = Number(value.slice(colon + 1));
    if (Number.isInteger(maybePort) && maybePort > 0 && maybePort < 65536) {
      return { host: value.slice(0, colon), port: maybePort };
    }
  }
  return { host: value, port: defaultPort };
}
