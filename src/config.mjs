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
