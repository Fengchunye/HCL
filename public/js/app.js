import { configureApi, getMeta } from "./api.js";
import { initChatView } from "./chat-view.js";
import { initDocsView } from "./docs-view.js";
import { hydrateIcons } from "./icons.js";
import { initSettingsView } from "./settings-view.js";
import { initStatusView } from "./status-view.js";
import { Store } from "./store.js";
import { setupDialogDismiss } from "./ui.js";
import { initUpdates } from "./updates.js";

const VIEW_NAMES = ["status", "chat", "docs", "settings"];
const TITLES = {
  status: "HaiCubeMobile · 服务器状态",
  chat: "跨服聊天 · HCM",
  docs: "帮助文档 · HCM",
  settings: "设置 · HCM",
};

const FALLBACK_META = {
  app: {
    name: "HaiCubeMobile",
    shortName: "HCM",
    version: "1.0.0",
    description: "海立方 Minecraft 社的移动端助手",
  },
  links: {
    website: "https://www.haicube.top/",
    docs: "https://docs.haicube.top/",
    map: "https://map.haicube.top/",
    qqGroup: "365828945",
  },
  chat: {
    mode: "demo",
    bridge: { configured: false, online: false, lastSeen: null, staleAfterMs: 75000 },
    clientTokenRequired: false,
  },
};

function mergeMeta(data) {
  if (!data || typeof data !== "object") return FALLBACK_META;
  return {
    app: { ...FALLBACK_META.app, ...(data.app || {}) },
    links: { ...FALLBACK_META.links, ...(data.links || {}) },
    chat: data.chat || FALLBACK_META.chat,
  };
}

function viewFromHash() {
  const match = /^#\/?([a-z]+)/.exec(window.location.hash || "");
  const name = match?.[1];
  return VIEW_NAMES.includes(name) ? name : "status";
}

async function boot() {
  hydrateIcons(document);
  setupDialogDismiss(document);
  const updates = initUpdates();

  const store = new Store();
  configureApi({ getToken: () => store.settings.clientToken });

  const viewInstances = {};
  const viewElements = [...document.querySelectorAll(".view[data-view]")];
  const dockLinks = [...document.querySelectorAll("[data-view-link]")];
  const chatBadge = document.getElementById("chat-badge");
  const chatDockLink = document.querySelector('[data-view-link="chat"]');
  let currentView = null;

  let deferredInstallPrompt = null;
  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    deferredInstallPrompt = event;
    document.dispatchEvent(new CustomEvent("hcm:install-available"));
  });
  window.addEventListener("appinstalled", () => {
    deferredInstallPrompt = null;
    document.dispatchEvent(new CustomEvent("hcm:installed"));
  });

  const statusView = initStatusView({ store });
  viewInstances.status = statusView;

  let meta = FALLBACK_META;
  try {
    meta = mergeMeta(await getMeta());
  } catch (error) {
    console.warn("[hcm] Could not load app metadata:", error?.message || error);
  }

  function updateUnreadBadge(count) {
    if (!chatBadge) return;
    if (count > 0) {
      chatBadge.hidden = false;
      chatBadge.textContent = count > 99 ? "99+" : String(count);
      chatDockLink?.setAttribute("aria-label", `聊天，${count} 条新消息`);
    } else {
      chatBadge.hidden = true;
      chatBadge.textContent = "";
      chatDockLink?.removeAttribute("aria-label");
    }
  }

  function createView(name) {
    if (name === "chat") {
      return initChatView({ store, meta, onUnread: updateUnreadBadge });
    }
    if (name === "docs") {
      return initDocsView({ meta });
    }
    if (name === "settings") {
      return initSettingsView({
        store,
        meta,
        updates,
        getInstallPrompt: () => deferredInstallPrompt,
        clearInstallPrompt: () => {
          deferredInstallPrompt = null;
        },
      });
    }
    return statusView;
  }

  function getView(name) {
    if (!viewInstances[name]) viewInstances[name] = createView(name);
    return viewInstances[name];
  }

  function activateView(name, { updateHistory = false } = {}) {
    if (!VIEW_NAMES.includes(name)) name = "status";
    if (currentView && currentView !== name) {
      viewInstances[currentView]?.deactivate?.();
    }
    const instance = getView(name);
    for (const element of viewElements) {
      element.classList.toggle("is-active", element.dataset.view === name);
    }
    for (const link of dockLinks) {
      const active = link.dataset.viewLink === name;
      link.classList.toggle("is-active", active);
      if (active) link.setAttribute("aria-current", "page");
      else link.removeAttribute("aria-current");
    }
    document.title = TITLES[name] || "HaiCubeMobile · HCM";
    document.documentElement.dataset.view = name;
    currentView = name;
    instance.activate?.();
    if (updateHistory) {
      window.history.replaceState(null, "", `#/${name}`);
    }
  }

  window.addEventListener("hashchange", () => {
    const name = viewFromHash();
    activateView(name);
    if (!/^#\/(status|chat|docs|settings)$/.test(window.location.hash)) {
      window.history.replaceState(null, "", `#/${name}`);
    }
  });

  const initialView = viewFromHash();
  if (!/^#\/(status|chat|docs|settings)$/.test(window.location.hash)) {
    window.history.replaceState(null, "", `#/${initialView}`);
  }
  activateView(initialView);

  // Make the PWA handle "open in new window" and tab restoration predictably.
  window.addEventListener("pageshow", (event) => {
    if (event.persisted) activateView(viewFromHash());
  });
}

boot().catch((error) => {
  console.error("[hcm] Boot failed:", error);
  const statusText = document.getElementById("hero-status-text");
  if (statusText) statusText.textContent = "应用初始化失败，请刷新重试";
});
