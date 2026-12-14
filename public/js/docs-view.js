const FALLBACK_DELAY_MS = 12_000;

function normalizeDocsUrl(value) {
  try {
    return new URL(value || "https://docs.haicube.top/").toString();
  } catch {
    return "https://docs.haicube.top/";
  }
}

export function initDocsView({ meta } = {}) {
  const docsUrl = normalizeDocsUrl(meta?.links?.docs);
  const docsOrigin = new URL(docsUrl).origin;

  const frame = document.getElementById("docs-frame");
  const wrap = document.getElementById("docs-frame-wrap");
  const loading = document.getElementById("docs-loading");
  const fallback = document.getElementById("docs-fallback");
  const refreshButton = document.getElementById("docs-refresh");
  const externalButton = document.getElementById("docs-open-external");
  const fallbackExternal = document.getElementById("docs-fallback-external");
  const fallbackRetry = document.getElementById("docs-fallback-retry");
  const chips = [...document.querySelectorAll("#docs-chips [data-doc-path]")];

  const state = {
    started: false,
    active: false,
    currentPath: "",
    currentUrl: docsUrl,
    loadToken: 0,
    loadTimer: null,
  };

  function resolvePath(path) {
    if (!path) return docsUrl;
    try {
      return new URL(path, docsOrigin).toString();
    } catch {
      return docsUrl;
    }
  }

  function setExternalTargets(url) {
    if (externalButton) externalButton.href = url;
    if (fallbackExternal) fallbackExternal.href = url;
  }

  function updateChips(path) {
    for (const chip of chips) {
      const selected = chip.dataset.docPath === path;
      chip.setAttribute("aria-selected", selected ? "true" : "false");
      chip.tabIndex = selected ? 0 : -1;
    }
  }

  function clearTimer() {
    clearTimeout(state.loadTimer);
    state.loadTimer = null;
  }

  function showFallback() {
    clearTimer();
    loading?.classList.add("is-hidden");
    frame?.classList.remove("is-loaded");
    wrap?.classList.add("is-blocked");
    if (fallback) fallback.hidden = false;
  }

  function load(path, { force = false } = {}) {
    if (!frame) return;
    state.loadToken += 1;
    const token = state.loadToken;
    state.currentPath = path;
    const target = resolvePath(path);
    state.currentUrl = target;
    updateChips(path);
    setExternalTargets(target);
    clearTimer();
    if (fallback) fallback.hidden = true;
    wrap?.classList.remove("is-blocked");
    frame.classList.remove("is-loaded");
    loading?.classList.remove("is-hidden");

    let src = target;
    if (force) {
      const separator = target.includes("?") ? "&" : "?";
      src = `${target}${separator}__hcm=${Date.now().toString(36)}`;
    }

    frame.onload = () => {
      if (token !== state.loadToken) return;
      clearTimer();
      loading?.classList.add("is-hidden");
      frame.classList.add("is-loaded");
      if (fallback) fallback.hidden = true;
      wrap?.classList.remove("is-blocked");
    };
    state.loadTimer = setTimeout(() => {
      if (token !== state.loadToken) return;
      showFallback();
    }, FALLBACK_DELAY_MS);
    frame.src = src;
  }

  function activate() {
    state.active = true;
    if (!state.started) {
      state.started = true;
      load("");
    }
  }

  function deactivate() {
    state.active = false;
  }

  for (const chip of chips) {
    chip.addEventListener("click", () => {
      const path = chip.dataset.docPath || "";
      const same = path === state.currentPath && state.started;
      load(path, { force: same });
    });
  }

  refreshButton?.addEventListener("click", () => {
    load(state.currentPath, { force: true });
  });

  fallbackRetry?.addEventListener("click", () => {
    load(state.currentPath, { force: true });
  });

  setExternalTargets(state.currentUrl);
  updateChips("");
  if (loading) loading.classList.remove("is-hidden");

  return { activate, deactivate };
}
