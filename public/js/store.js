export const STORAGE_KEY = "hcm.settings.v1";

export const THEMES = ["light", "dark", "system"];
export const REFRESH_VALUES = [15, 30, 60, 0];

export const ACCENTS = {
  sea: { name: "海盐", color: "#006a6a", glow: "#3dc7bc" },
  grass: { name: "草绿", color: "#3d7a2f", glow: "#86d65f" },
  diamond: { name: "钻石", color: "#1f6fb2", glow: "#58c1f6" },
  amethyst: { name: "紫晶", color: "#6a4bb5", glow: "#ad8ff4" },
  lava: { name: "熔岩", color: "#b44a1f", glow: "#f59a58" },
  sakura: { name: "樱花", color: "#b43a6b", glow: "#f18fb7" },
};

export const DEFAULT_SETTINGS = Object.freeze({
  theme: "system",
  accent: "sea",
  refreshSeconds: 30,
  playerName: "",
  chatTimestamps: false,
  pixelFont: true,
  clientToken: "",
});

const COLOR_VARIABLES = {
  primary: "--primary",
  onPrimary: "--on-primary",
  primaryContainer: "--primary-container",
  onPrimaryContainer: "--on-primary-container",
  secondaryContainer: "--secondary-container",
  onSecondaryContainer: "--on-secondary-container",
  inversePrimary: "--inverse-primary",
  accentGlow: "--accent-glow",
  cubeTop: "--cube-top",
  cubeLeft: "--cube-left",
  cubeRight: "--cube-right",
  cubeEdge: "--cube-edge",
  spark: "--spark",
};

function clampChannel(value) {
  return Math.max(0, Math.min(255, Math.round(value)));
}

function hexToRgb(hex) {
  let value = String(hex ?? "").trim().replace("#", "");
  if (value.length === 3) {
    value = value.split("").map((part) => part + part).join("");
  }
  if (!/^[0-9a-f]{6}$/i.test(value)) return [0, 0, 0];
  return [
    parseInt(value.slice(0, 2), 16),
    parseInt(value.slice(2, 4), 16),
    parseInt(value.slice(4, 6), 16),
  ];
}

export function mixHex(a, b, weightB) {
  const t = Math.max(0, Math.min(1, Number(weightB) || 0));
  const ca = hexToRgb(a);
  const cb = hexToRgb(b);
  const mixed = ca.map((channel, index) => clampChannel(channel * (1 - t) + cb[index] * t));
  return `#${mixed.map((channel) => channel.toString(16).padStart(2, "0")).join("")}`;
}

function linearChannel(channel) {
  const c = channel / 255;
  return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
}

function luminance(hex) {
  const [r, g, b] = hexToRgb(hex).map(linearChannel);
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

/** Derive a compact Material-style tonal set from a single accent seed. */
export function accentPalette(accentId, theme) {
  const accent = ACCENTS[accentId] || ACCENTS.sea;
  const seed = accent.color;
  if (theme === "light") {
    const primary = seed;
    const onPrimary = luminance(primary) > 0.56 ? "#00201f" : "#ffffff";
    const primaryContainer = mixHex(seed, "#ffffff", 0.8);
    const onPrimaryContainer = mixHex(seed, "#000000", 0.52);
    return {
      primary,
      onPrimary,
      primaryContainer,
      onPrimaryContainer,
      secondaryContainer: mixHex(seed, "#ffffff", 0.84),
      onSecondaryContainer: mixHex(seed, "#000000", 0.46),
      inversePrimary: mixHex(seed, "#ffffff", 0.54),
      accentGlow: accent.glow,
      cubeTop: mixHex(seed, "#ffffff", 0.86),
      cubeLeft: mixHex(seed, "#ffffff", 0.24),
      cubeRight: mixHex(seed, "#000000", 0.38),
      cubeEdge: mixHex(seed, "#000000", 0.28),
      spark: "#ffe07e",
    };
  }
  return {
    primary: mixHex(seed, "#ffffff", 0.51),
    onPrimary: mixHex(seed, "#000000", 0.78),
    primaryContainer: mixHex(seed, "#000000", 0.48),
    onPrimaryContainer: mixHex(seed, "#ffffff", 0.84),
    secondaryContainer: mixHex(seed, "#000000", 0.34),
    onSecondaryContainer: mixHex(seed, "#ffffff", 0.86),
    inversePrimary: seed,
    accentGlow: mixHex(accent.glow, "#ffffff", 0.14),
    cubeTop: mixHex(seed, "#ffffff", 0.7),
    cubeLeft: mixHex(seed, "#ffffff", 0.28),
    cubeRight: mixHex(seed, "#000000", 0.22),
    cubeEdge: "#031010",
    spark: "#ffe07e",
  };
}

export function normalizePlayerName(value) {
  return [...String(value ?? "").replace(/[\u0000-\u001f\u007f<>/\\]/g, "").trim()]
    .slice(0, 24)
    .join("");
}

export function normalizeSettings(raw = {}) {
  const settings = { ...DEFAULT_SETTINGS };
  if (THEMES.includes(raw.theme)) settings.theme = raw.theme;
  if (Object.hasOwn(ACCENTS, raw.accent)) settings.accent = raw.accent;
  const refresh = Number(raw.refreshSeconds);
  if (REFRESH_VALUES.includes(refresh)) settings.refreshSeconds = refresh;
  settings.playerName = normalizePlayerName(raw.playerName);
  settings.chatTimestamps = Boolean(raw.chatTimestamps);
  settings.pixelFont = raw.pixelFont === undefined ? true : Boolean(raw.pixelFont);
  settings.clientToken = typeof raw.clientToken === "string"
    ? raw.clientToken.trim().slice(0, 200)
    : "";
  return settings;
}

export class Store extends EventTarget {
  constructor(storage = globalThis.localStorage) {
    super();
    this.storage = storage;
    this.media = window.matchMedia("(prefers-color-scheme: dark)");
    this.settings = this.readSettings();
    this.onSystemThemeChange = () => {
      if (this.settings.theme !== "system") return;
      this.applyTheme();
      this.dispatchEvent(new CustomEvent("themechange", {
        detail: { theme: this.resolvedTheme },
      }));
    };
    if (typeof this.media.addEventListener === "function") {
      this.media.addEventListener("change", this.onSystemThemeChange);
    } else if (typeof this.media.addListener === "function") {
      this.media.addListener(this.onSystemThemeChange);
    }
    this.applyTheme();
  }

  readSettings() {
    try {
      const stored = this.storage?.getItem(STORAGE_KEY);
      if (!stored) return normalizeSettings();
      return normalizeSettings(JSON.parse(stored));
    } catch {
      return normalizeSettings();
    }
  }

  writeSettings() {
    try {
      this.storage?.setItem(STORAGE_KEY, JSON.stringify(this.settings));
    } catch {
      /* Local storage can be unavailable in private browsing modes. */
    }
  }

  get resolvedTheme() {
    if (this.settings.theme === "system") {
      return this.media.matches ? "dark" : "light";
    }
    return this.settings.theme;
  }

  applyTheme() {
    const root = document.documentElement;
    const theme = this.resolvedTheme;
    root.dataset.theme = theme;
    root.dataset.themePref = this.settings.theme;
    root.dataset.accent = this.settings.accent;
    const colors = accentPalette(this.settings.accent, theme);
    for (const [key, value] of Object.entries(colors)) {
      root.style.setProperty(COLOR_VARIABLES[key], value);
    }
    const meta = document.getElementById("theme-color-meta");
    if (meta) {
      meta.setAttribute("content", theme === "dark" ? "#0e1716" : "#f6fbf9");
    }
  }

  update(patch, { silent = false } = {}) {
    const previous = this.settings;
    const next = normalizeSettings({ ...previous, ...patch });
    const changed = Object.keys(next).filter((key) => next[key] !== previous[key]);
    if (changed.length === 0) return false;
    this.settings = next;
    this.writeSettings();
    this.applyTheme();
    if (!silent) {
      this.dispatchEvent(new CustomEvent("change", {
        detail: { settings: next, changed },
      }));
    }
    return true;
  }

  reset(options) {
    const previous = this.settings;
    this.settings = normalizeSettings();
    this.writeSettings();
    this.applyTheme();
    const changed = Object.keys(this.settings).filter(
      (key) => this.settings[key] !== previous[key],
    );
    this.dispatchEvent(new CustomEvent("change", {
      detail: { settings: this.settings, changed },
    }));
    return changed;
  }
}
