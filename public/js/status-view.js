import { getStatus } from "./api.js";
import { fallbackCube, icon } from "./icons.js";
import { showToast } from "./ui.js";
import {
  clamp,
  copyToClipboard,
  escapeHTML,
  formatRelativeTime,
} from "./util.js";

const CACHE_KEY = "hcm.status.cache.v1";
const CACHE_MAX_AGE = 12 * 60 * 60 * 1000;

export function initStatusView({ store }) {
  const view = document.getElementById("view-status");
  const list = document.getElementById("server-list");
  const heroStatus = document.getElementById("hero-status");
  const heroStatusText = document.getElementById("hero-status-text");
  const heroMeta = document.getElementById("hero-meta");
  const updatedLabel = document.getElementById("status-updated");
  const refreshButton = document.getElementById("status-refresh");
  const footnote = document.getElementById("status-footnote-text");
  const dot = heroStatus?.querySelector(".pulse-dot");

  const state = {
    data: null,
    error: null,
    loading: false,
    active: false,
    lastAttemptAt: 0,
    pollTimer: null,
    labelTimer: null,
  };

  function refreshInterval() {
    return Number(store.settings.refreshSeconds) || 0;
  }

  function readCache() {
    try {
      const raw = localStorage.getItem(CACHE_KEY);
      if (!raw) return null;
      const cached = JSON.parse(raw);
      if (
        !cached ||
        !Array.isArray(cached.servers) ||
        !Number.isFinite(Number(cached.updatedAt))
      ) {
        return null;
      }
      if (Date.now() - Number(cached.updatedAt) > CACHE_MAX_AGE) return null;
      return cached;
    } catch {
      return null;
    }
  }

  function writeCache(data) {
    try {
      localStorage.setItem(CACHE_KEY, JSON.stringify(data));
    } catch {
      /* Storage may be full or unavailable; caching is optional. */
    }
  }

  function refreshSummary() {
    const seconds = refreshInterval();
    return seconds > 0 ? `每 ${seconds} 秒自动刷新` : "仅手动刷新";
  }

  function updateFootnote() {
    if (!footnote) return;
    footnote.textContent =
      "状态通过 Minecraft 服务器列表协议实时探测，离线时自动尝试公共查询接口。"
      + `${refreshSummary()}。点击地址即可复制。`;
  }

  function setDot(kind) {
    if (!dot) return;
    dot.className = `pulse-dot${kind ? ` is-${kind}` : ""}`;
  }

  function updateRelativeLabels() {
    const now = Date.now();
    const data = state.data;
    if (!data) {
      if (state.error) {
        setDot("offline");
        heroStatusText.textContent = "无法读取服务器状态";
        heroMeta.textContent = "请检查网络连接后重试";
        updatedLabel.textContent = "读取失败";
      }
      return;
    }
    const rel = formatRelativeTime(Number(data.updatedAt), now);
    const onlineCount = Number(data.onlineCount) || 0;
    const serverCount = Number(data.serverCount) || data.servers.length;
    const failedRefresh = Boolean(state.error);
    if (failedRefresh) {
      setDot(onlineCount > 0 ? "warn" : "offline");
      updatedLabel.textContent = `刷新失败 · 显示 ${rel} 的结果`;
      heroMeta.textContent = `本次刷新失败，正在显示 ${rel} 的数据`;
    } else {
      setDot(onlineCount === 0 ? "offline" : onlineCount < serverCount ? "warn" : "");
      updatedLabel.textContent = `更新于 ${rel} · ${refreshSummary()}`;
      heroMeta.textContent = onlineCount === serverCount
        ? "所有分组运行正常"
        : onlineCount === 0
          ? "服务器可能正在维护，稍后自动重试"
          : "部分分组暂时离线";
    }
    if (state.loading && !state.data) {
      heroStatusText.textContent = "正在检查服务器…";
    } else {
      heroStatusText.textContent = onlineCount === 0
        ? `暂时全部离线 · 0 / ${serverCount} 组`
        : `${onlineCount} / ${serverCount} 组在线 · ${Number(data.totalPlayers) || 0} 名玩家`;
    }
  }

  function renderSkeleton() {
    if (!list) return;
    list.setAttribute("aria-busy", "true");
    list.innerHTML = Array.from({ length: 4 }, () => `
      <article class="server-card skeleton-card" aria-hidden="true">
        <div class="skeleton-row">
          <div class="skeleton skeleton-icon"></div>
          <div class="server-headline">
            <div class="skeleton skeleton-title"></div>
            <div class="skeleton skeleton-tags"></div>
          </div>
          <div class="skeleton skeleton-pill"></div>
        </div>
        <div class="skeleton skeleton-line"></div>
        <div class="skeleton skeleton-line"></div>
        <div class="skeleton skeleton-stats"></div>
      </article>
    `).join("");
  }

  function renderError(error) {
    if (!list) return;
    list.setAttribute("aria-busy", "false");
    const message = error?.message || "网络请求失败";
    list.innerHTML = `
      <div class="status-error">
        <span class="status-error-icon">${icon("alert")}</span>
        <h3>无法读取服务器状态</h3>
        <p>${escapeHTML(message)}。请检查网络连接后重试。</p>
        <button class="filled-button" type="button" data-status-retry>
          ${icon("refresh")}<span>重试</span>
        </button>
      </div>
    `;
  }

  function serverCard(server, index) {
    const online = Boolean(server.online);
    const players = server.players || {};
    const version = server.version || {};
    const addresses = Array.isArray(server.addresses) ? server.addresses : [];
    const primaryAddress = addresses.find((entry) => entry.primary) || addresses[0];
    const address = primaryAddress?.address || "";
    const tags = Array.isArray(server.tags) ? server.tags : [];
    const tagMarkup = tags.length > 0
      ? `<div class="tag-row">${tags.map((tag) => `<span class="tag">${escapeHTML(tag)}</span>`).join("")}</div>`
      : "";
    const typeMarkup = server.type
      ? `<span class="type-tag">${escapeHTML(server.type)}</span>`
      : "";
    const iconMarkup = server.icon
      ? `<img src="${escapeHTML(server.icon)}" width="42" height="42" alt="" loading="lazy">`
      : fallbackCube();
    const isDirect = server.provider === "direct" && online;
    const latencyValue = isDirect && Number.isFinite(server.latencyMs)
      ? `${Math.round(server.latencyMs)}<small> ms</small>`
      : "—";
    const latencyTitle = isDirect
      ? "直连服务器测得的响应时间"
      : online
        ? "通过公共查询接口获取，未测量直连延迟"
        : "";
    const rawVersionName = online
      ? (version.name || "未知版本")
      : (server.versionHint || "无法获取");
    const versionName = online
      ? (rawVersionName.replace(
        /^(Velocity|Paper|Fabric|Vanilla|Spigot|Bukkit|Purpur|Leaves|Leaf|Forge|NeoForge|BungeeCord|Waterfall)\s+/i,
        "",
      ) || rawVersionName)
      : rawVersionName;
    const versionTitle = online && version.name
      ? version.name
      : server.versionHint || "";
    const motd = online
      ? (server.motd || server.description || "暂无服务器描述")
      : `${server.error || "无法连接服务器"}，稍后会自动重试。`;
    const maxPlayers = clamp(Number(players.max) || 0, 0, 9_999_999);
    const onlinePlayers = clamp(Number(players.online) || 0, 0, 9_999_999);
    const playerNames = Array.isArray(players.list) ? players.list.slice(0, 10) : [];
    const playerLine = online && playerNames.length > 0
      ? `<p class="player-line"><b>在线玩家</b><span>${escapeHTML(playerNames.join("、"))}${players.list.length > 10 ? " 等" : ""}</span></p>`
      : "";
    const lineDetails = addresses.length > 1
      ? `
        <details class="line-details">
          <summary><span>全部线路（${addresses.length}）</span>${icon("chevron-down")}</summary>
          <div class="line-list">
            ${addresses.map((entry) => `
              <div class="line-row">
                <span>${escapeHTML(entry.label || "线路")}</span>
                <code>${escapeHTML(entry.address)}</code>
                <button class="line-copy" type="button" data-copy="${escapeHTML(entry.address)}" aria-label="复制 ${escapeHTML(entry.address)}" title="复制地址">${icon("copy")}</button>
              </div>
            `).join("")}
          </div>
        </details>
      `
      : "";
    const addressButton = address
      ? `
        <button class="address-button" type="button" data-copy="${escapeHTML(address)}" aria-label="复制服务器地址 ${escapeHTML(address)}" title="复制服务器地址">
          <code>${escapeHTML(address)}</code>${icon("copy")}
        </button>
      `
      : "";
    const mapLink = server.mapUrl
      ? `<a class="map-link" href="${escapeHTML(server.mapUrl)}" target="_blank" rel="noopener noreferrer">网页地图 ${icon("external")}</a>`
      : "";

    return `
      <article class="server-card ${online ? "is-online" : "is-offline"}${index === 0 ? " is-primary" : ""}" data-server-id="${escapeHTML(server.id || "")}">
        <div class="card-top">
          <div class="server-icon">${iconMarkup}</div>
          <div class="server-headline">
            <div class="name-row">
              <h3 class="server-name">${escapeHTML(server.name || "服务器")}</h3>
              ${typeMarkup}
            </div>
            ${tagMarkup}
          </div>
          <span class="status-pill ${online ? "is-online" : "is-offline"}">
            <span class="status-dot" aria-hidden="true"></span>${online ? "在线" : "离线"}
          </span>
        </div>
        <p class="motd">${escapeHTML(motd)}</p>
        ${playerLine}
        <div class="stats-row">
          <div class="stat">
            <span class="stat-value">${online ? `${onlinePlayers}<small>/${maxPlayers}</small>` : "—"}</span>
            <span class="stat-label">在线玩家</span>
          </div>
          <div class="stat">
            <span class="stat-value" title="${escapeHTML(latencyTitle)}">${latencyValue}</span>
            <span class="stat-label">延迟</span>
          </div>
          <div class="stat">
            <span class="stat-value" title="${escapeHTML(versionTitle)}">${escapeHTML(versionName)}</span>
            <span class="stat-label">版本</span>
          </div>
        </div>
        <div class="card-footer">
          ${addressButton}
          ${mapLink}
        </div>
        ${lineDetails}
      </article>
    `;
  }

  function renderCards() {
    if (!list) return;
    const data = state.data;
    if (!data) {
      renderError(state.error || new Error("网络请求失败"));
      return;
    }
    const openIds = new Set(
      [...list.querySelectorAll(".server-card")]
        .filter((card) => card.querySelector(".line-details[open]"))
        .map((card) => card.dataset.serverId)
        .filter(Boolean),
    );
    const servers = Array.isArray(data.servers) ? data.servers : [];
    list.setAttribute("aria-busy", "false");
    list.innerHTML = servers.map(serverCard).join("");
    if (openIds.size > 0) {
      list.querySelectorAll(".server-card").forEach((card) => {
        if (openIds.has(card.dataset.serverId)) {
          card.querySelector(".line-details")?.setAttribute("open", "");
        }
      });
    }
    updateRelativeLabels();
  }

  function renderHero() {
    const data = state.data;
    if (!data) {
      if (state.error) {
        setDot("offline");
        heroStatusText.textContent = "无法读取服务器状态";
        heroMeta.textContent = "请检查网络连接后重试";
      } else {
        setDot("loading");
        heroStatusText.textContent = "正在检查服务器…";
        heroMeta.textContent = "连接四个服务器分组，获取实时状态";
      }
      return;
    }
    updateRelativeLabels();
  }

  function render() {
    if (state.data) renderCards();
    else if (state.error) renderError(state.error);
    else renderSkeleton();
    renderHero();
  }

  function setLoading(isLoading) {
    state.loading = isLoading;
    refreshButton?.classList.toggle("is-spinning", isLoading);
    if (list) {
      list.setAttribute("aria-busy", isLoading && !state.data ? "true" : "false");
    }
  }

  async function load({ force = false, manual = false } = {}) {
    if (state.loading) {
      if (manual) showToast("正在刷新，请稍候…");
      return;
    }
    state.lastAttemptAt = Date.now();
    setLoading(true);
    if (!state.data) render();
    try {
      const data = await getStatus({ force: force || manual });
      state.data = data;
      state.error = null;
      writeCache(data);
      render();
    } catch (error) {
      state.error = error;
      if (manual) {
        showToast(error?.message || "刷新失败，请稍后再试", { type: "error" });
      }
      if (state.data) renderHero();
      else renderError(error);
    } finally {
      setLoading(false);
      updateRelativeLabels();
      if (manual && state.data) {
        // A successful response is already visible; only celebrate manual refreshes.
        if (!state.error) showToast("服务器状态已更新", { duration: 1800 });
      }
    }
  }

  function schedulePolling() {
    clearInterval(state.pollTimer);
    state.pollTimer = null;
    if (!state.active) return;
    const seconds = refreshInterval();
    if (seconds <= 0) return;
    state.pollTimer = setInterval(() => {
      if (!state.active || document.hidden) return;
      load({ force: false, manual: false });
    }, seconds * 1000);
  }

  function startLabelTimer() {
    clearInterval(state.labelTimer);
    state.labelTimer = setInterval(() => {
      if (!state.active) return;
      updateRelativeLabels();
    }, 20_000);
  }

  function stopTimers() {
    clearInterval(state.pollTimer);
    clearInterval(state.labelTimer);
    state.pollTimer = null;
    state.labelTimer = null;
  }

  function activate() {
    state.active = true;
    if (!state.data) load({ force: false, manual: false });
    else if (Date.now() - state.lastAttemptAt > 5000) load({ force: false, manual: false });
    schedulePolling();
    startLabelTimer();
    updateRelativeLabels();
  }

  function deactivate() {
    state.active = false;
    stopTimers();
  }

  function setRefreshInterval() {
    updateFootnote();
    updateRelativeLabels();
    if (state.active) schedulePolling();
  }

  refreshButton?.addEventListener("click", () => load({ force: true, manual: true }));

  list?.addEventListener("click", async (event) => {
    const retry = event.target.closest("[data-status-retry]");
    if (retry) {
      load({ force: true, manual: true });
      return;
    }
    const copyButton = event.target.closest("[data-copy]");
    if (!copyButton) return;
    const value = copyButton.dataset.copy || "";
    if (!value) return;
    try {
      await copyToClipboard(value);
      showToast(`已复制：${value}`, { duration: 2000 });
    } catch {
      showToast("复制失败，请手动选择地址复制", { type: "error" });
    }
  });

  store.addEventListener("change", (event) => {
    const changed = event.detail?.changed || [];
    if (changed.includes("refreshSeconds")) setRefreshInterval();
  });

  document.addEventListener("visibilitychange", () => {
    if (document.hidden || !state.active) return;
    const seconds = refreshInterval();
    const staleAfter = seconds > 0 ? seconds * 1000 : 15_000;
    if (Date.now() - state.lastAttemptAt > staleAfter) {
      load({ force: false, manual: false });
    }
  });

  const cached = readCache();
  if (cached) {
    state.data = cached;
    state.lastAttemptAt = 0;
  }

  updateFootnote();
  updateRelativeLabels();
  if (state.data) renderCards();
  else renderSkeleton();
  renderHero();
  setLoading(false);

  return {
    activate,
    deactivate,
    refresh: () => load({ force: true, manual: true }),
  };
}
