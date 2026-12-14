import { ACCENTS, normalizePlayerName } from "./store.js";
import {
  getPushConfig,
  sendTestPush,
  subscribePush,
  unsubscribePush,
} from "./api.js";
import { icon } from "./icons.js";
import { closeDialog, openDialog, showToast } from "./ui.js";
import {
  copyToClipboard,
  formatRelativeTime,
  isStandalone,
} from "./util.js";
import { getClientRelease } from "./updates.js";

export function initSettingsView({
  store,
  meta,
  updates = null,
  getInstallPrompt = () => null,
  clearInstallPrompt = () => {},
}) {
  const themeButtons = [...document.querySelectorAll("#theme-segmented [data-theme-value]")];
  const swatchContainer = document.getElementById("accent-swatches");
  const accentCurrent = document.getElementById("accent-current");
  const refreshSelect = document.getElementById("refresh-select");
  const playerInput = document.getElementById("settings-player-name");
  const toggleTimestamps = document.getElementById("toggle-timestamps");
  const togglePixelFont = document.getElementById("toggle-pixel-font");
  const clientTokenInput = document.getElementById("settings-client-token");
  const chatHint = document.getElementById("settings-chat-hint");
  const chatHintText = document.getElementById("settings-chat-hint-text");
  const chatModeText = document.getElementById("settings-chat-mode");
  const installButton = document.getElementById("install-button");
  const licensesButton = document.getElementById("licenses-button");
  const resetButton = document.getElementById("reset-settings");
  const resetDialog = document.getElementById("reset-dialog");
  const resetForm = document.getElementById("reset-form");
  const licensesDialog = document.getElementById("licenses-dialog");
  const installDialog = document.getElementById("install-dialog");
  const copyQqButton = document.getElementById("copy-qq");
  const aboutDocsLink = document.getElementById("about-docs-link");
  const aboutMapLink = document.getElementById("about-map-link");
  const aboutVersion = document.getElementById("about-version");
  const footnoteVersion = document.getElementById("settings-footnote-version");
  const currentVersionElement = document.getElementById("update-current-version");
  const checkUpdateButton = document.getElementById("check-update-button");
  const updateLastChecked = document.getElementById("update-last-checked");
  const togglePush = document.getElementById("toggle-push");
  const pushStatusText = document.getElementById("push-status-text");
  const pushTestWrap = document.getElementById("push-test-wrap");
  const pushTestButton = document.getElementById("push-test-button");
  const pushHint = document.getElementById("push-hint");

  const clientRelease = getClientRelease();
  const version = clientRelease.version !== "0.0.0"
    ? clientRelease.version
    : (meta?.app?.version || "1.0.0");
  if (aboutVersion) aboutVersion.textContent = `v${version}`;
  if (footnoteVersion) footnoteVersion.textContent = `v${version}`;
  if (currentVersionElement) {
    currentVersionElement.textContent =
      `v${version} · build ${clientRelease.build || meta?.release?.build || "dev"}`;
  }

  if (meta?.links?.docs && aboutDocsLink) aboutDocsLink.href = meta.links.docs;
  if (meta?.links?.map && aboutMapLink) aboutMapLink.href = meta.links.map;
  const qqGroup = String(meta?.links?.qqGroup || "365828945");
  if (copyQqButton) {
    copyQqButton.dataset.qq = qqGroup;
    const small = copyQqButton.querySelector(".about-link-copy small");
    if (small) small.textContent = `${qqGroup} · 点击复制群号`;
  }

  function renderSwatches() {
    if (!swatchContainer) return;
    swatchContainer.innerHTML = Object.entries(ACCENTS).map(([id, accent]) => `
      <button
        class="swatch"
        type="button"
        role="radio"
        data-accent="${id}"
        aria-checked="false"
        aria-label="${accent.name}主题色"
      >
        <span class="swatch-dot" style="--swatch-color:${accent.color}">${icon("check")}</span>
        <span class="swatch-name">${accent.name}</span>
      </button>
    `).join("");
  }

  function syncControls() {
    const settings = store.settings;
    for (const button of themeButtons) {
      button.setAttribute(
        "aria-pressed",
        button.dataset.themeValue === settings.theme ? "true" : "false",
      );
    }
    if (swatchContainer) {
      swatchContainer.querySelectorAll("[data-accent]").forEach((button) => {
        button.setAttribute(
          "aria-checked",
          button.dataset.accent === settings.accent ? "true" : "false",
        );
      });
    }
    if (accentCurrent) {
      accentCurrent.textContent = ACCENTS[settings.accent]?.name || "海盐";
    }
    if (refreshSelect && document.activeElement !== refreshSelect) {
      refreshSelect.value = String(settings.refreshSeconds);
    }
    if (playerInput && document.activeElement !== playerInput) {
      playerInput.value = settings.playerName;
    }
    toggleTimestamps?.setAttribute(
      "aria-checked",
      settings.chatTimestamps ? "true" : "false",
    );
    togglePixelFont?.setAttribute(
      "aria-checked",
      settings.pixelFont ? "true" : "false",
    );
    if (clientTokenInput && document.activeElement !== clientTokenInput) {
      clientTokenInput.value = settings.clientToken;
    }
  }

  function setChatInfo() {
    const chat = meta?.chat;
    if (!chatHint || !chatHintText || !chatModeText) return;
    if (!chat) {
      chatHintText.textContent = "正在读取聊天连接状态…";
      chatModeText.textContent = "聊天模式：未知";
      return;
    }
    if (chat.mode === "demo") {
      chatHint.classList.remove("is-bridge");
      chatHintText.textContent =
        "当前为演示模式，聊天消息来自本地模拟。部署并配置聊天桥后，这里会显示实时连接状态。";
      chatModeText.textContent =
        `聊天模式：演示模式 · 聊天桥：未配置`
        + `${chat.clientTokenRequired ? " · 已启用客户端令牌" : ""}`;
      return;
    }
    const online = Boolean(chat.bridge?.online);
    chatHint.classList.toggle("is-bridge", online);
    chatHintText.textContent = online
      ? "聊天桥已连接，消息会实时转发到游戏服务器。"
      : "聊天桥已配置，但尚未收到心跳。发送消息前请确认游戏侧桥接服务正在运行。";
    chatModeText.textContent =
      `聊天模式：聊天桥 · ${online ? "在线" : "等待心跳"} · `
      + `${chat.clientTokenRequired ? "已启用客户端访问令牌" : "未启用客户端访问令牌"}`;
  }

  function updateInstallLabel() {
    if (!installButton) return;
    const label = installButton.lastElementChild;
    const installed = isStandalone();
    if (label && label.tagName === "SPAN") {
      label.textContent = installed ? "已安装到桌面" : "安装到桌面";
    }
    installButton.title = installed ? "HCM 已在独立窗口中运行" : "安装 HaiCubeMobile";
  }

  const PUSH_ID_KEY = "hcm.push.subscriptionId";
  const pushState = {
    supported: false,
    subscribed: false,
    busy: false,
    subscriptionId: readPushId(),
  };

  function readPushId() {
    try {
      return localStorage.getItem(PUSH_ID_KEY) || "";
    } catch {
      return "";
    }
  }

  function writePushId(id) {
    try {
      if (id) localStorage.setItem(PUSH_ID_KEY, id);
      else localStorage.removeItem(PUSH_ID_KEY);
    } catch {
      /* Storage may be unavailable. */
    }
  }

  function pushIsSupported() {
    return (
      "serviceWorker" in navigator
      && "PushManager" in window
      && "Notification" in window
    );
  }

  async function getServiceWorkerRegistration() {
    if (updates?.getRegistration) return updates.getRegistration();
    if (!("serviceWorker" in navigator)) return null;
    try {
      return await navigator.serviceWorker.ready;
    } catch {
      return null;
    }
  }

  function urlBase64ToUint8Array(value) {
    const padding = "=".repeat((4 - (value.length % 4)) % 4);
    const base64 = (value + padding).replace(/-/g, "+").replace(/_/g, "/");
    const raw = atob(base64);
    const output = new Uint8Array(raw.length);
    for (let index = 0; index < raw.length; index += 1) {
      output[index] = raw.charCodeAt(index);
    }
    return output;
  }

  function syncUpdateUi(detail = null) {
    if (!updates) {
      if (checkUpdateButton) checkUpdateButton.disabled = true;
      return;
    }
    const state = detail || updates.getState?.();
    if (!state) return;
    const checking = Boolean(state.checking);
    const applying = Boolean(state.applying);
    if (checkUpdateButton) {
      checkUpdateButton.disabled = checking || applying;
      const label = checkUpdateButton.querySelector("span:last-child");
      if (label) {
        label.textContent = applying ? "正在更新…" : checking ? "检查中…" : "检查更新";
      }
    }
    if (currentVersionElement && state.current) {
      currentVersionElement.textContent =
        `v${state.current.version} · build ${state.current.build}`;
    }
    if (!updateLastChecked) return;
    if (checking) updateLastChecked.textContent = "正在检查更新…";
    else if (applying) updateLastChecked.textContent = "正在应用更新…";
    else if (state.lastError) updateLastChecked.textContent = `检查失败：${state.lastError}`;
    else if (!state.lastCheckedAt) updateLastChecked.textContent = "尚未检查更新";
    else {
      const checked = formatRelativeTime(state.lastCheckedAt);
      updateLastChecked.textContent = state.updateAvailable && state.latest
        ? `发现新版本 v${state.latest.version} · 上次检查 ${checked}`
        : `已是最新 · 上次检查 ${checked}`;
    }
  }

  function syncPushUi() {
    const supported = pushIsSupported();
    pushState.supported = supported;
    const permission = supported ? Notification.permission : "unsupported";
    const denied = supported && permission === "denied";
    if (togglePush) {
      togglePush.setAttribute("aria-checked", pushState.subscribed ? "true" : "false");
      togglePush.disabled = !supported || pushState.busy || denied;
    }
    if (pushStatusText) {
      if (!supported) pushStatusText.textContent = "当前浏览器不支持 Web Push";
      else if (pushState.busy) pushStatusText.textContent = "正在处理…";
      else if (denied) pushStatusText.textContent = "通知权限已被拒绝，请在浏览器设置中允许通知";
      else if (pushState.subscribed) pushStatusText.textContent = "已开启 · 发布新版本时会推送通知";
      else if (permission === "granted") pushStatusText.textContent = "通知权限已允许，开启后即可接收版本推送";
      else pushStatusText.textContent = "开启后，发布新版本时可通过通知提醒你";
    }
    if (pushHint) {
      pushHint.textContent = !supported
        ? "当前浏览器或环境不支持 Web Push；新版本仍会在应用内提示。"
        : denied
          ? "请在浏览器站点设置中允许通知，然后重新打开此页面。"
          : "推送需要 HTTPS 与通知权限；iOS 需先“添加到主屏幕”。";
    }
    if (pushTestWrap) pushTestWrap.hidden = !(supported && pushState.subscribed);
    if (pushTestButton) pushTestButton.disabled = pushState.busy;
  }

  async function loadPushState() {
    if (!pushIsSupported()) {
      syncPushUi();
      return;
    }
    try {
      const registration = await getServiceWorkerRegistration();
      if (!registration?.pushManager) {
        pushState.supported = false;
        syncPushUi();
        return;
      }
      const subscription = await registration.pushManager.getSubscription();
      pushState.subscribed = Boolean(subscription);
      if (subscription) {
        let id = readPushId();
        if (!id) {
          try {
            const result = await subscribePush(subscription.toJSON());
            id = result.id || "";
            if (id) writePushId(id);
          } catch (error) {
            console.warn("[hcm] Could not refresh push subscription:", error);
          }
        }
        pushState.subscriptionId = id;
      } else {
        pushState.subscriptionId = "";
        if (readPushId()) writePushId("");
      }
    } catch (error) {
      console.warn("[hcm] Could not read push subscription:", error);
      pushState.subscribed = false;
    }
    syncPushUi();
  }

  async function enablePush() {
    if (pushState.busy) return;
    if (!pushIsSupported()) {
      showToast("当前浏览器不支持 Web Push", { type: "error" });
      return;
    }
    pushState.busy = true;
    syncPushUi();
    try {
      const permission = Notification.permission === "granted"
        ? "granted"
        : await Notification.requestPermission();
      if (permission !== "granted") {
        showToast(
          permission === "denied"
            ? "通知权限已被拒绝，请在浏览器设置中允许通知"
            : "未获得通知权限",
          { type: "error" },
        );
        return;
      }
      const registration = await getServiceWorkerRegistration();
      if (!registration?.pushManager) throw new Error("Service Worker 尚未就绪");
      const config = await getPushConfig();
      if (!config?.enabled || !config.publicKey) {
        throw new Error("服务端尚未启用 Web Push");
      }
      let subscription = await registration.pushManager.getSubscription();
      if (!subscription) {
        subscription = await registration.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey: urlBase64ToUint8Array(config.publicKey),
        });
      }
      const result = await subscribePush(subscription.toJSON());
      pushState.subscribed = true;
      pushState.subscriptionId = result.id || "";
      if (pushState.subscriptionId) writePushId(pushState.subscriptionId);
      showToast("更新推送已开启", { duration: 2000 });
    } catch (error) {
      console.warn("[hcm] Could not enable push:", error);
      showToast(error?.message || "开启推送失败，请稍后再试", { type: "error" });
    } finally {
      pushState.busy = false;
      syncPushUi();
    }
  }

  async function disablePush() {
    if (pushState.busy) return;
    pushState.busy = true;
    syncPushUi();
    try {
      const registration = await getServiceWorkerRegistration();
      const subscription = await registration?.pushManager.getSubscription();
      if (subscription) {
        try {
          await unsubscribePush({
            endpoint: subscription.endpoint,
            id: pushState.subscriptionId,
          });
        } catch (error) {
          console.warn("[hcm] Could not remove server push subscription:", error);
        }
        await subscription.unsubscribe();
      } else if (pushState.subscriptionId) {
        try {
          await unsubscribePush({ id: pushState.subscriptionId });
        } catch (error) {
          console.warn("[hcm] Could not remove server push subscription:", error);
        }
      }
      pushState.subscribed = false;
      pushState.subscriptionId = "";
      writePushId("");
      showToast("更新推送已关闭", { duration: 1800 });
    } catch (error) {
      console.warn("[hcm] Could not disable push:", error);
      showToast(error?.message || "关闭推送失败，请稍后再试", { type: "error" });
    } finally {
      pushState.busy = false;
      syncPushUi();
    }
  }

  async function sendTestNotification() {
    if (pushState.busy) return;
    pushState.busy = true;
    syncPushUi();
    try {
      let id = pushState.subscriptionId || readPushId();
      if (!id) {
        const registration = await getServiceWorkerRegistration();
        const subscription = await registration?.pushManager.getSubscription();
        if (!subscription) throw new Error("请先开启更新推送");
        const result = await subscribePush(subscription.toJSON());
        id = result.id || "";
        pushState.subscriptionId = id;
        if (id) writePushId(id);
      }
      const result = await sendTestPush(id);
      if (result?.ok) {
        showToast("测试通知已发送，请查看系统通知", { duration: 2200 });
      } else if (result?.gone) {
        pushState.subscribed = false;
        pushState.subscriptionId = "";
        writePushId("");
        showToast("推送订阅已失效，请重新开启", { type: "error" });
      } else {
        showToast("测试通知发送失败，请检查网络或服务端日志", { type: "error" });
      }
    } catch (error) {
      console.warn("[hcm] Test push failed:", error);
      showToast(error?.message || "测试通知发送失败", { type: "error" });
    } finally {
      pushState.busy = false;
      syncPushUi();
    }
  }

  function blurOnEnter(input) {
    input?.addEventListener("keydown", (event) => {
      if (event.key === "Enter") {
        event.preventDefault();
        input.blur();
      }
    });
  }

  function commitPlayerName() {
    if (!playerInput) return;
    const previous = store.settings.playerName;
    const raw = playerInput.value.trim();
    const next = normalizePlayerName(raw);
    store.update({ playerName: next });
    playerInput.value = next;
    if (next !== previous) {
      showToast(next ? "游戏 ID 已保存" : "已清除游戏 ID", { duration: 1600 });
    } else if (raw !== next && raw) {
      showToast("已移除游戏 ID 中的不可用字符", { duration: 2200 });
    }
  }

  function commitClientToken() {
    if (!clientTokenInput) return;
    const previous = store.settings.clientToken;
    const next = clientTokenInput.value.trim();
    clientTokenInput.value = next;
    if (next === previous) return;
    store.update({ clientToken: next });
    showToast(next ? "访问令牌已保存" : "访问令牌已清除", { duration: 1600 });
  }

  for (const button of themeButtons) {
    button.addEventListener("click", () => {
      const value = button.dataset.themeValue;
      if (value && value !== store.settings.theme) store.update({ theme: value });
    });
  }

  swatchContainer?.addEventListener("click", (event) => {
    const button = event.target.closest("[data-accent]");
    if (!button) return;
    const value = button.dataset.accent;
    if (value && value !== store.settings.accent) store.update({ accent: value });
  });

  refreshSelect?.addEventListener("change", () => {
    const value = Number(refreshSelect.value);
    if ([0, 15, 30, 60].includes(value)) {
      store.update({ refreshSeconds: value });
    }
  });

  playerInput?.addEventListener("change", commitPlayerName);
  blurOnEnter(playerInput);

  clientTokenInput?.addEventListener("change", commitClientToken);
  blurOnEnter(clientTokenInput);

  toggleTimestamps?.addEventListener("click", () => {
    store.update({ chatTimestamps: !store.settings.chatTimestamps });
  });

  togglePixelFont?.addEventListener("click", () => {
    store.update({ pixelFont: !store.settings.pixelFont });
  });

  resetButton?.addEventListener("click", () => openDialog(resetDialog));

  resetForm?.addEventListener("submit", (event) => {
    event.preventDefault();
    const changed = store.reset();
    closeDialog(resetDialog);
    showToast(
      changed.length > 0 ? "已恢复默认设置" : "当前已经是默认设置",
      { duration: 1800 },
    );
  });

  licensesButton?.addEventListener("click", () => openDialog(licensesDialog));

  installButton?.addEventListener("click", async () => {
    if (isStandalone()) {
      showToast("HCM 已在独立窗口中运行");
      return;
    }
    const promptEvent = getInstallPrompt();
    if (promptEvent) {
      promptEvent.prompt();
      try {
        const choice = await promptEvent.userChoice;
        if (choice?.outcome === "accepted") {
          showToast("正在安装 HaiCubeMobile…", { duration: 2200 });
        }
      } catch {
        openDialog(installDialog);
      }
      clearInstallPrompt();
      return;
    }
    openDialog(installDialog);
  });

  copyQqButton?.addEventListener("click", async () => {
    const group = copyQqButton.dataset.qq || qqGroup;
    try {
      await copyToClipboard(group);
      showToast(`已复制 QQ 群号：${group}`, { duration: 2200 });
    } catch {
      showToast("复制失败，请手动复制群号", { type: "error" });
    }
  });

  checkUpdateButton?.addEventListener("click", () => {
    if (!updates) return;
    void updates.checkForUpdates({ manual: true });
  });

  document.addEventListener("hcm:update-status", (event) => {
    syncUpdateUi(event.detail);
  });

  togglePush?.addEventListener("click", () => {
    if (pushState.busy) return;
    if (pushState.subscribed) void disablePush();
    else void enablePush();
  });

  pushTestButton?.addEventListener("click", () => {
    void sendTestNotification();
  });

  store.addEventListener("change", syncControls);
  document.addEventListener("hcm:installed", updateInstallLabel);
  window.matchMedia("(display-mode: standalone)").addEventListener?.("change", updateInstallLabel);

  renderSwatches();
  syncControls();
  setChatInfo();
  updateInstallLabel();
  syncUpdateUi();
  void loadPushState();

  return {};
}
