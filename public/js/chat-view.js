import {
  chatStreamUrl,
  getChatSnapshot,
  sendChatMessage,
} from "./api.js";
import { normalizePlayerName } from "./store.js";
import { closeDialog, openDialog, showToast } from "./ui.js";
import {
  createId,
  escapeHTML,
  formatClock,
  prefersReducedMotion,
} from "./util.js";

const PLAYER_COLORS = [
  "#55ff55",
  "#ffff55",
  "#ffaa00",
  "#ff55ff",
  "#ff7b7b",
  "#7fe3ff",
  "#b8ff8a",
  "#f7b4ff",
];

function playerColor(name) {
  let hash = 0;
  for (const character of String(name ?? "")) {
    hash = (hash * 31 + character.codePointAt(0)) >>> 0;
  }
  return PLAYER_COLORS[hash % PLAYER_COLORS.length];
}

export function initChatView({ store, meta, onUnread = () => {} }) {
  const refs = {
    pill: document.getElementById("chat-conn-pill"),
    pillText: document.getElementById("chat-conn-text"),
    banner: document.getElementById("chat-banner"),
    bannerText: document.getElementById("chat-banner-text"),
    panel: document.getElementById("mc-chat-panel"),
    log: document.getElementById("chat-log"),
    jump: document.getElementById("chat-jump"),
    jumpText: document.getElementById("chat-jump-text"),
    form: document.getElementById("chat-form"),
    input: document.getElementById("chat-input"),
    send: document.getElementById("chat-send"),
    identityButton: document.getElementById("chat-identity-btn"),
    identityName: document.getElementById("chat-identity-name"),
    identityDialog: document.getElementById("identity-dialog"),
    identityForm: document.getElementById("identity-form"),
    identityInput: document.getElementById("identity-input"),
    identityError: document.getElementById("identity-error"),
  };

  const state = {
    active: false,
    started: false,
    starting: false,
    loaded: false,
    loadError: null,
    messages: [],
    seenIds: new Set(),
    instanceId: null,
    cursor: 0,
    status: meta?.chat
      ? { mode: meta.chat.mode, bridge: meta.chat.bridge }
      : null,
    connectionState: "idle",
    eventSource: null,
    reconnectTimer: null,
    sending: false,
    unread: 0,
    newBelow: 0,
    stickToBottom: true,
  };

  let identityAfterSave = null;

  /* ---------- rendering ---------- */

  function updateIdentityLabels() {
    const name = store.settings.playerName;
    if (refs.identityName) refs.identityName.textContent = name || "未设置";
    if (refs.identityButton) {
      refs.identityButton.title = name
        ? `以 ${name} 发言，点击修改游戏 ID`
        : "设置游戏 ID";
    }
  }

  function syncPreferences() {
    refs.log?.classList.toggle("show-times", Boolean(store.settings.chatTimestamps));
    refs.panel?.classList.toggle("no-pixel", !store.settings.pixelFont);
    updateIdentityLabels();
  }

  function updateConnectionUI() {
    const mode = state.status?.mode || meta?.chat?.mode || null;
    const bridgeOnline = Boolean(state.status?.bridge?.online);
    let label = "连接中";
    let pillClass = "is-loading";
    let banner = "";
    let danger = false;

    if (state.loadError) {
      label = "连接中断";
      pillClass = "is-offline";
      banner = `无法连接聊天服务：${state.loadError}。请点击聊天栏中的重试按钮。`;
      danger = true;
    } else if (!state.loaded) {
      label = "连接中";
      pillClass = "is-loading";
    } else if (state.connectionState === "connecting" || state.connectionState === "idle") {
      label = "连接中";
      pillClass = "is-loading";
    } else if (state.connectionState === "reconnecting") {
      label = "重连中";
      pillClass = "is-warn";
      banner = "与聊天服务的连接中断，正在自动重连…";
    } else if (state.connectionState === "closed") {
      label = "连接中断";
      pillClass = "is-offline";
      banner = "聊天服务连接已断开，正在尝试重新连接…";
      danger = true;
    } else if (mode === "demo") {
      label = "演示模式";
      pillClass = "is-demo";
      banner = "演示模式 · 当前消息来自本地模拟，尚未连接游戏服务器。";
    } else if (mode === "bridge" && !bridgeOnline) {
      label = "等待聊天桥";
      pillClass = "is-warn";
      banner = "聊天桥尚未就绪，发送消息可能会失败。";
    } else {
      label = "已连接";
      pillClass = "is-online";
    }

    if (refs.pill) refs.pill.className = `status-pill ${pillClass}`;
    if (refs.pillText) refs.pillText.textContent = label;
    if (refs.banner) {
      refs.banner.hidden = !banner;
      refs.banner.classList.toggle("is-danger", danger);
    }
    if (refs.bannerText) refs.bannerText.textContent = banner;
  }

  function setComposerEnabled() {
    const enabled = state.loaded;
    if (refs.input) refs.input.disabled = !enabled || state.sending;
    if (refs.send) {
      refs.send.disabled =
        !enabled || state.sending || !(refs.input?.value.trim().length > 0);
    }
  }

  function renderLoading() {
    if (!refs.log) return;
    refs.log.setAttribute("aria-busy", "true");
    refs.log.innerHTML = `
      <div class="mc-chat-loading">
        <span class="spinner"></span>
        <span>正在进入聊天频道…</span>
      </div>
    `;
  }

  function renderLogError(message) {
    if (!refs.log) return;
    refs.log.setAttribute("aria-busy", "false");
    refs.log.innerHTML = `
      <div class="mc-empty">
        <span>无法进入聊天频道<br>${escapeHTML(message)}</span>
        <button class="mc-button mc-retry" type="button" data-chat-retry>重试</button>
      </div>
    `;
  }

  function hourMark(timestamp) {
    return `[${formatClock(timestamp)}]`;
  }

  function createLine(message) {
    const kind = message.kind || "chat";
    const line = document.createElement("div");
    line.className = `mc-line mc-line--${kind}`;
    if (message.pending) line.classList.add("is-pending");
    if (message.clientId) line.dataset.clientId = message.clientId;
    if (message.id) line.dataset.id = message.id;

    const time = document.createElement("span");
    time.className = "mc-time";
    time.textContent = hourMark(message.ts || Date.now());
    line.appendChild(time);

    if (kind === "chat") {
      if (message.player === store.settings.playerName) line.classList.add("is-me");
      if (message.server) {
        const server = document.createElement("span");
        server.className = "mc-server";
        server.textContent = `[${message.server}] `;
        line.appendChild(server);
      }
      const open = document.createElement("span");
      open.className = "mc-bracket";
      open.textContent = "<";
      const name = document.createElement("span");
      name.className = "mc-player";
      name.textContent = message.player || "未知玩家";
      name.style.color = playerColor(message.player);
      const close = document.createElement("span");
      close.className = "mc-bracket";
      close.textContent = "> ";
      const text = document.createElement("span");
      text.className = "mc-text";
      text.textContent = message.text || "";
      line.append(open, name, close, text);
    } else if (kind === "join" || kind === "leave") {
      const symbol = document.createElement("span");
      symbol.className = "mc-symbol";
      symbol.textContent = kind === "join" ? "[+] " : "[-] ";
      const text = document.createElement("span");
      text.className = "mc-text";
      const fallback = kind === "join" ? "加入了游戏" : "离开了游戏";
      text.textContent = `${message.player ? `${message.player} ` : ""}${message.text || fallback}`;
      line.append(symbol, text);
      if (message.server) {
        const server = document.createElement("span");
        server.className = "mc-server";
        server.textContent = ` · ${message.server}`;
        line.appendChild(server);
      }
    } else {
      const prefix = document.createElement("span");
      prefix.className = "mc-prefix";
      prefix.textContent = "[HCM] ";
      const text = document.createElement("span");
      text.className = "mc-text";
      text.textContent = message.text || "";
      line.append(prefix, text);
    }
    return line;
  }

  function renderAllMessages({ scroll = false } = {}) {
    if (!refs.log) return;
    refs.log.setAttribute("aria-busy", "false");
    refs.log.replaceChildren();
    if (state.messages.length === 0) {
      const empty = document.createElement("div");
      empty.className = "mc-empty";
      empty.textContent = "还没有人说话，来打个招呼吧！";
      refs.log.appendChild(empty);
    } else {
      const fragment = document.createDocumentFragment();
      for (const message of state.messages) {
        fragment.appendChild(createLine(message));
      }
      refs.log.appendChild(fragment);
    }
    if (scroll) scrollToBottom();
  }

  function removePlaceholders() {
    refs.log?.querySelector(".mc-empty, .mc-chat-loading")?.remove();
  }

  function appendLine(message) {
    if (!refs.log) return;
    removePlaceholders();
    refs.log.appendChild(createLine(message));
  }

  function isNearBottom() {
    if (!refs.log) return true;
    return (
      refs.log.scrollHeight - refs.log.scrollTop - refs.log.clientHeight < 72
    );
  }

  function scrollToBottom({ smooth = false } = {}) {
    if (!refs.log) return;
    const run = () => {
      const top = refs.log.scrollHeight;
      if (smooth && !prefersReducedMotion()) {
        refs.log.scrollTo({ top, behavior: "smooth" });
      } else {
        refs.log.scrollTop = top;
      }
    };
    if (typeof requestAnimationFrame === "function") requestAnimationFrame(run);
    else run();
  }

  function updateJump() {
    if (!refs.jump) return;
    refs.jump.hidden = state.newBelow <= 0;
    if (refs.jumpText) {
      refs.jumpText.textContent = state.newBelow > 99
        ? "99+ 条新消息"
        : `${state.newBelow} 条新消息`;
    }
  }

  function notifyUnread() {
    onUnread(state.unread);
  }

  /* ---------- state updates ---------- */

  function applyInstance(snapshot) {
    if (!snapshot || typeof snapshot !== "object") return;
    const nextInstance = typeof snapshot.instanceId === "string"
      ? snapshot.instanceId
      : null;
    const instanceChanged = Boolean(nextInstance) && nextInstance !== state.instanceId;
    if (nextInstance) {
      if (instanceChanged) state.cursor = Number(snapshot.cursor) || 0;
      state.instanceId = nextInstance;
    }
    if (Number.isFinite(Number(snapshot.cursor))) {
      state.cursor = instanceChanged
        ? Number(snapshot.cursor)
        : Math.max(state.cursor, Number(snapshot.cursor));
    }
    if (snapshot.status) state.status = snapshot.status;
  }

  function applySnapshot(snapshot, { scroll = false } = {}) {
    if (!snapshot || typeof snapshot !== "object") return;
    applyInstance(snapshot);
    const messages = Array.isArray(snapshot.messages) ? snapshot.messages : [];
    state.messages = messages.slice(-300);
    state.seenIds = new Set(
      state.messages.map((message) => message.id).filter(Boolean),
    );
    if (state.loaded) renderAllMessages({ scroll: scroll && state.active });
    updateConnectionUI();
  }

  function updateCursor(message) {
    if (Number.isFinite(Number(message?.seq))) {
      state.cursor = Math.max(state.cursor, Number(message.seq));
    }
  }

  function findPending(clientId) {
    return state.messages.find(
      (message) => message.pending && message.clientId === clientId,
    );
  }

  function removePending(clientId) {
    const index = state.messages.findIndex(
      (message) => message.pending && message.clientId === clientId,
    );
    if (index >= 0) state.messages.splice(index, 1);
    if (refs.log) {
      for (const node of refs.log.querySelectorAll(".mc-line.is-pending")) {
        if (node.dataset.clientId === clientId) {
          node.remove();
          break;
        }
      }
    }
    if (state.messages.length === 0) renderAllMessages();
  }

  function handleIncomingMessage(message) {
    if (!message || typeof message !== "object" || !message.id) return;

    const pending = message.clientId ? findPending(message.clientId) : null;
    if (pending) {
      if (state.seenIds.has(message.id)) {
        removePending(message.clientId);
        return;
      }
      const index = state.messages.indexOf(pending);
      if (index >= 0) state.messages[index] = message;
      state.seenIds.add(message.id);
      updateCursor(message);
      state.newBelow = 0;
      state.stickToBottom = true;
      if (state.active) {
        renderAllMessages({ scroll: true });
        updateJump();
      } else {
        renderAllMessages();
        state.unread += 1;
        notifyUnread();
      }
      return;
    }

    if (state.seenIds.has(message.id)) return;
    state.messages.push(message);
    state.seenIds.add(message.id);
    updateCursor(message);

    if (state.messages.length > 320) {
      state.messages = state.messages.slice(-250);
      if (state.active) renderAllMessages({ scroll: state.stickToBottom });
      else renderAllMessages();
    } else if (state.loaded && refs.log) {
      appendLine(message);
    }

    if (!state.active) {
      state.unread += 1;
      notifyUnread();
      return;
    }
    if (state.stickToBottom) {
      scrollToBottom();
    } else {
      state.newBelow += 1;
      updateJump();
    }
  }

  /* ---------- chat lifecycle ---------- */

  function closeStream() {
    if (state.reconnectTimer) {
      clearTimeout(state.reconnectTimer);
      state.reconnectTimer = null;
    }
    if (state.eventSource) {
      state.eventSource.close();
      state.eventSource = null;
    }
  }

  function scheduleReconnect() {
    if (state.reconnectTimer || !state.started) return;
    state.reconnectTimer = setTimeout(() => {
      state.reconnectTimer = null;
      if (!state.started || !state.loaded) return;
      openStream();
    }, 4000);
  }

  function openStream() {
    closeStream();
    if (typeof EventSource === "undefined") {
      state.connectionState = "closed";
      updateConnectionUI();
      return;
    }
    let source;
    try {
      source = new EventSource(
        chatStreamUrl({ after: state.cursor, instance: state.instanceId }),
      );
    } catch {
      state.connectionState = "closed";
      updateConnectionUI();
      scheduleReconnect();
      return;
    }
    state.eventSource = source;
    state.connectionState = "connecting";
    updateConnectionUI();

    source.addEventListener("ready", (event) => {
      if (state.eventSource !== source) return;
      let data = null;
      try {
        data = JSON.parse(event.data);
      } catch {
        data = null;
      }
      if (data?.status) state.status = data.status;
      if (Number.isFinite(Number(data?.cursor))) {
        state.cursor = Math.max(state.cursor, Number(data.cursor));
      }
      if (state.reconnectTimer) {
        clearTimeout(state.reconnectTimer);
        state.reconnectTimer = null;
      }
      state.connectionState = "open";
      updateConnectionUI();
      setComposerEnabled();
    });

    source.addEventListener("message", (event) => {
      if (state.eventSource !== source) return;
      let message;
      try {
        message = JSON.parse(event.data);
      } catch {
        return;
      }
      handleIncomingMessage(message);
    });

    source.addEventListener("reset", (event) => {
      if (state.eventSource !== source) return;
      let snapshot;
      try {
        snapshot = JSON.parse(event.data);
      } catch {
        return;
      }
      applySnapshot(snapshot, { scroll: true });
    });

    source.addEventListener("status", (event) => {
      if (state.eventSource !== source) return;
      try {
        state.status = JSON.parse(event.data);
      } catch {
        return;
      }
      updateConnectionUI();
    });

    source.onerror = () => {
      if (state.eventSource !== source) return;
      const closed = source.readyState === EventSource.CLOSED;
      state.connectionState = closed ? "closed" : "reconnecting";
      updateConnectionUI();
      if (closed) scheduleReconnect();
    };
  }

  async function startChat() {
    if (state.starting || state.loaded) return;
    state.starting = true;
    state.loadError = null;
    state.connectionState = "idle";
    renderLoading();
    updateConnectionUI();
    setComposerEnabled();
    try {
      const snapshot = await getChatSnapshot();
      if (!snapshot || !Array.isArray(snapshot.messages)) {
        throw new Error("聊天服务返回了无效数据");
      }
      state.starting = false;
      state.loaded = true;
      state.connectionState = "idle";
      applySnapshot(snapshot, { scroll: true });
      openStream();
      setComposerEnabled();
    } catch (error) {
      state.starting = false;
      state.loaded = false;
      state.loadError = error?.message || "无法连接聊天服务";
      state.connectionState = "closed";
      renderLogError(state.loadError);
      updateConnectionUI();
      setComposerEnabled();
    }
  }

  function retryChat() {
    if (state.starting) return;
    state.loaded = false;
    state.loadError = null;
    closeStream();
    startChat();
  }

  /* ---------- identity ---------- */

  function openIdentityDialog({ afterSave = null } = {}) {
    identityAfterSave = afterSave;
    if (refs.identityError) refs.identityError.textContent = "";
    if (refs.identityInput) {
      refs.identityInput.value = store.settings.playerName || "";
    }
    openDialog(refs.identityDialog);
    setTimeout(() => {
      refs.identityInput?.focus();
      refs.identityInput?.select();
    }, 40);
  }

  function submitIdentity(event) {
    event.preventDefault();
    const clean = normalizePlayerName(refs.identityInput?.value || "");
    if (!clean) {
      if (refs.identityError) {
        refs.identityError.textContent = "请输入 1–24 个字符的游戏 ID";
      }
      refs.identityInput?.focus();
      return;
    }
    const after = identityAfterSave;
    identityAfterSave = null;
    store.update({ playerName: clean });
    closeDialog(refs.identityDialog);
    after?.();
  }

  /* ---------- sending ---------- */

  function submitCurrent() {
    if (state.sending || !state.loaded) return;
    const raw = refs.input?.value.trim() || "";
    if (!raw) return;
    if (/^[/／]/.test(raw)) {
      showToast("聊天栏不支持以 / 开头的服务器指令", { type: "error" });
      refs.input?.focus();
      return;
    }
    if (!store.settings.playerName) {
      openIdentityDialog({ afterSave: submitCurrent });
      return;
    }
    if ([...raw].length > 500) {
      showToast("消息最多 500 个字符", { type: "error" });
      return;
    }

    const player = store.settings.playerName;
    const clientId = createId("msg");
    const pending = {
      id: `pending:${clientId}`,
      kind: "chat",
      player,
      text: raw,
      ts: Date.now(),
      clientId,
      pending: true,
    };

    state.sending = true;
    refs.input.value = "";
    setComposerEnabled();
    state.messages.push(pending);
    appendLine(pending);
    state.stickToBottom = true;
    state.newBelow = 0;
    updateJump();
    scrollToBottom();

    void sendChatMessage({ text: raw, player, clientId })
      .then((result) => {
        if (result?.message) handleIncomingMessage(result.message);
      })
      .catch((error) => {
        removePending(clientId);
        if (refs.input && !refs.input.value) refs.input.value = raw;
        showToast(error?.message || "消息发送失败，请稍后再试", { type: "error" });
      })
      .finally(() => {
        state.sending = false;
        setComposerEnabled();
        refs.input?.focus({ preventScroll: true });
      });
  }

  /* ---------- lifecycle ---------- */

  function activate() {
    state.active = true;
    if (state.unread > 0) {
      state.unread = 0;
      notifyUnread();
    }
    state.newBelow = 0;
    updateJump();
    state.stickToBottom = true;
    syncPreferences();
    if (!state.started) {
      state.started = true;
      startChat();
    } else if (state.loadError && !state.starting) {
      retryChat();
    } else if (state.loaded) {
      scrollToBottom();
      updateConnectionUI();
    }
  }

  function deactivate() {
    state.active = false;
  }

  /* ---------- events ---------- */

  refs.form?.addEventListener("submit", (event) => {
    event.preventDefault();
    submitCurrent();
  });

  refs.input?.addEventListener("input", setComposerEnabled);

  refs.log?.addEventListener("scroll", () => {
    if (isNearBottom()) {
      state.stickToBottom = true;
      if (state.newBelow > 0) {
        state.newBelow = 0;
        updateJump();
      }
    } else {
      state.stickToBottom = false;
    }
  }, { passive: true });

  refs.log?.addEventListener("click", (event) => {
    if (event.target.closest("[data-chat-retry]")) {
      retryChat();
    }
  });

  refs.jump?.addEventListener("click", () => {
    state.stickToBottom = true;
    state.newBelow = 0;
    updateJump();
    scrollToBottom({ smooth: true });
  });

  refs.identityButton?.addEventListener("click", () => {
    openIdentityDialog();
  });

  refs.identityForm?.addEventListener("submit", submitIdentity);
  refs.identityInput?.addEventListener("input", () => {
    if (refs.identityError) refs.identityError.textContent = "";
  });
  refs.identityDialog?.addEventListener("close", () => {
    identityAfterSave = null;
  });

  store.addEventListener("change", (event) => {
    const changed = event.detail?.changed || [];
    if (changed.includes("playerName")) updateIdentityLabels();
    if (changed.includes("chatTimestamps") || changed.includes("pixelFont")) {
      syncPreferences();
    }
  });

  syncPreferences();
  updateConnectionUI();
  setComposerEnabled();

  return { activate, deactivate };
}
