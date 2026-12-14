import { getAppVersion } from "./api.js";
import { openDialog, showToast } from "./ui.js";

const DISMISS_KEY = "hcm.update.dismissed";
const AUTO_CHECK_INTERVAL_MS = 15 * 60_000;
const VISIBILITY_CHECK_MS = 5 * 60_000;

export function getClientRelease() {
  const release = window.__HCM_RELEASE__;
  if (release && typeof release === "object") {
    return {
      version: typeof release.version === "string" ? release.version : "0.0.0",
      build: typeof release.build === "string" ? release.build : "dev",
      title: typeof release.title === "string" ? release.title : "",
      publishedAt: release.publishedAt || null,
    };
  }
  return { version: "0.0.0", build: "dev", title: "", publishedAt: null };
}

function compareVersions(left, right) {
  const split = (value) => String(value || "")
    .split(/[.+-]/)
    .map((part) => Number.parseInt(part, 10));
  const a = split(left);
  const b = split(right);
  const length = Math.max(a.length, b.length);
  for (let index = 0; index < length; index += 1) {
    const av = Number.isFinite(a[index]) ? a[index] : 0;
    const bv = Number.isFinite(b[index]) ? b[index] : 0;
    if (av !== bv) return av > bv ? 1 : -1;
  }
  return 0;
}

export function isUpdateAvailable(latest, current = getClientRelease()) {
  if (!latest || typeof latest !== "object" || !latest.version || !latest.build) {
    return false;
  }
  const comparison = compareVersions(latest.version, current.version);
  if (comparison > 0) return true;
  if (comparison < 0) return false;
  return latest.build !== current.build;
}

function readDismissed() {
  try {
    const raw = JSON.parse(localStorage.getItem(DISMISS_KEY) || "null");
    return raw && typeof raw === "object" ? raw : null;
  } catch {
    return null;
  }
}

function writeDismissed(release) {
  try {
    localStorage.setItem(
      DISMISS_KEY,
      JSON.stringify({ version: release.version, build: release.build }),
    );
  } catch {
    /* Storage may be unavailable. */
  }
}

function isDismissed(dismissed, release) {
  return Boolean(
    dismissed
    && dismissed.version === release.version
    && dismissed.build === release.build,
  );
}

export function initUpdates() {
  const dialog = document.getElementById("update-dialog");
  const titleElement = document.getElementById("update-dialog-title");
  const versionsElement = document.getElementById("update-versions");
  const notesElement = document.getElementById("update-notes");
  const progressElement = document.getElementById("update-progress");
  const nowButton = document.getElementById("update-now");
  const laterButton = document.getElementById("update-later");

  const state = {
    registrationPromise: null,
    registration: null,
    latest: null,
    checking: false,
    applying: false,
    offered: null,
    lastCheckedAt: 0,
    lastError: null,
    updateAvailable: false,
  };
  let checkPromise = null;
  let autoTimer = null;
  let bound = false;

  function registerServiceWorker() {
    if (state.registrationPromise) return state.registrationPromise;
    if (!("serviceWorker" in navigator)) {
      state.registrationPromise = Promise.resolve(null);
      return state.registrationPromise;
    }
    state.registrationPromise = navigator.serviceWorker
      .register("/sw.js")
      .then((registration) => {
        state.registration = registration;
        return registration;
      })
      .catch((error) => {
        console.warn("[hcm] Service worker registration failed:", error);
        return null;
      });
    return state.registrationPromise;
  }

  function snapshotState() {
    return {
      current: getClientRelease(),
      latest: state.latest,
      checking: state.checking,
      applying: state.applying,
      updateAvailable: state.updateAvailable,
      lastCheckedAt: state.lastCheckedAt,
      lastError: state.lastError?.message || null,
    };
  }

  function emitStatus() {
    document.dispatchEvent(new CustomEvent("hcm:update-status", {
      detail: snapshotState(),
    }));
  }

  function renderNotes(release) {
    notesElement.replaceChildren();
    if (Array.isArray(release.notes) && release.notes.length > 0) {
      const list = document.createElement("ul");
      for (const note of release.notes) {
        const item = document.createElement("li");
        item.textContent = note;
        list.appendChild(item);
      }
      notesElement.appendChild(list);
    } else {
      const paragraph = document.createElement("p");
      paragraph.textContent = release.title || "常规改进与修复";
      notesElement.appendChild(paragraph);
    }
  }

  function showUpdateDialog(latest, current = getClientRelease()) {
    if (!dialog) return;
    state.offered = latest;
    if (titleElement) titleElement.textContent = `发现新版本 v${latest.version}`;
    if (versionsElement) {
      versionsElement.textContent =
        `当前 v${current.version}（${current.build}） → 最新 v${latest.version}（${latest.build}）`;
    }
    renderNotes(latest);
    if (progressElement) {
      progressElement.hidden = true;
      progressElement.textContent = "";
    }
    if (nowButton) {
      nowButton.disabled = false;
      nowButton.textContent = "立即更新";
    }
    if (laterButton) laterButton.disabled = false;
    if (!dialog.open) openDialog(dialog);
  }

  async function checkForUpdates({ manual = false, notifyWhenCurrent = manual } = {}) {
    if (state.checking) {
      if (manual) showToast("正在检查更新…");
      return checkPromise || { available: false };
    }
    if (navigator.onLine === false) {
      if (manual) showToast("当前处于离线状态，联网后再检查更新", { type: "error" });
      return { available: false, offline: true };
    }
    state.checking = true;
    state.lastError = null;
    emitStatus();
    checkPromise = (async () => {
      const current = getClientRelease();
      try {
        const latest = await getAppVersion();
        state.latest = latest;
        state.lastCheckedAt = Date.now();
        state.lastError = null;
        const available = isUpdateAvailable(latest, current);
        state.updateAvailable = available;
        if (available) {
          const dismissed = readDismissed();
          if (manual || !isDismissed(dismissed, latest)) {
            showUpdateDialog(latest, current);
          }
        } else if (notifyWhenCurrent) {
          showToast("已是最新版本", { duration: 2000 });
        }
        return { available, latest, current };
      } catch (error) {
        state.lastError = error;
        if (manual) {
          showToast(error?.message || "检查更新失败，请稍后再试", { type: "error" });
        }
        return { available: false, error, current };
      } finally {
        state.checking = false;
        emitStatus();
      }
    })();
    checkPromise.finally(() => {
      checkPromise = null;
    });
    return checkPromise;
  }

  function waitForWorkerState(worker, targetStates, timeoutMs = 6000) {
    return new Promise((resolve) => {
      if (targetStates.includes(worker.state)) {
        resolve(worker);
        return;
      }
      const finish = () => {
        clearTimeout(timer);
        worker.removeEventListener("statechange", onState);
        resolve(worker);
      };
      const onState = () => {
        if (targetStates.includes(worker.state) || worker.state === "redundant") finish();
      };
      const timer = setTimeout(finish, timeoutMs);
      worker.addEventListener("statechange", onState);
    });
  }

  async function applyUpdate() {
    if (state.applying) return;
    state.applying = true;
    emitStatus();
    if (nowButton) {
      nowButton.disabled = true;
      nowButton.textContent = "正在更新…";
    }
    if (laterButton) laterButton.disabled = true;
    if (progressElement) {
      progressElement.hidden = false;
      progressElement.textContent = "正在准备更新资源…";
    }

    let reloaded = false;
    const reloadOnce = () => {
      if (reloaded) return;
      reloaded = true;
      window.location.reload();
    };

    try {
      const registration = await registerServiceWorker();
      if ("serviceWorker" in navigator) {
        navigator.serviceWorker.addEventListener("controllerchange", reloadOnce, { once: true });
      }
      if (registration) {
        if (progressElement) progressElement.textContent = "正在检查新版本资源…";
        try {
          await registration.update();
        } catch {
          /* Continue with a normal reload if the update check fails. */
        }
        let worker = registration.waiting || registration.installing;
        if (worker && worker.state !== "installed") {
          await waitForWorkerState(worker, ["installed"]);
        }
        if (!worker) {
          worker = registration.waiting || registration.installing;
        }
        const waitingWorker = registration.waiting
          || (worker && worker.state === "installed" ? worker : null);
        if (waitingWorker) {
          if (progressElement) progressElement.textContent = "正在应用更新…";
          waitingWorker.postMessage({ type: "SKIP_WAITING" });
          setTimeout(reloadOnce, 2500);
          return;
        }
      }
      if (progressElement) progressElement.textContent = "正在刷新应用…";
      setTimeout(reloadOnce, 250);
    } catch (error) {
      state.applying = false;
      if (progressElement) {
        progressElement.textContent = "更新失败，请检查网络后重试，或手动刷新页面。";
      }
      if (nowButton) {
        nowButton.disabled = false;
        nowButton.textContent = "立即更新";
      }
      if (laterButton) laterButton.disabled = false;
      emitStatus();
    }
  }

  function bindEvents() {
    if (bound) return;
    bound = true;
    nowButton?.addEventListener("click", applyUpdate);
    dialog?.addEventListener("close", () => {
      if (state.applying) return;
      if (state.offered) writeDismissed(state.offered);
      state.offered = null;
    });
    if ("serviceWorker" in navigator) {
      navigator.serviceWorker.addEventListener("message", (event) => {
        if (event.data?.type === "HCM_UPDATE_AVAILABLE_FROM_PUSH") {
          checkForUpdates({ manual: true, notifyWhenCurrent: false });
        }
      });
    }
  }

  function startSchedule() {
    clearInterval(autoTimer);
    autoTimer = setInterval(() => {
      if (!document.hidden) checkForUpdates();
    }, AUTO_CHECK_INTERVAL_MS);
    document.addEventListener("visibilitychange", () => {
      if (document.hidden) return;
      if (Date.now() - state.lastCheckedAt > VISIBILITY_CHECK_MS) {
        checkForUpdates();
      }
    });
    window.addEventListener("online", () => {
      checkForUpdates();
    });
  }

  function consumeUpdateIntent() {
    const params = new URLSearchParams(window.location.search);
    if (!params.has("update")) return false;
    params.delete("update");
    const query = params.toString();
    const nextUrl = `${window.location.pathname}${query ? `?${query}` : ""}${window.location.hash || "#/status"}`;
    window.history.replaceState(null, "", nextUrl);
    return true;
  }

  bindEvents();
  const fromPush = consumeUpdateIntent();
  registerServiceWorker().then((registration) => {
    registration?.update().catch(() => {});
  });
  startSchedule();
  if (fromPush) {
    setTimeout(() => {
      checkForUpdates({ manual: true, notifyWhenCurrent: false });
    }, 250);
  } else {
    setTimeout(() => checkForUpdates(), 300);
  }

  return {
    checkForUpdates,
    applyUpdate,
    getState: snapshotState,
    getRegistration: registerServiceWorker,
  };
}
