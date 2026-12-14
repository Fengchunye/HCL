const CACHE_NAME = "hcm-shell-v1.0.0-20261214205000";

const SHELL_ASSETS = [
  "/index.html",
  "/app.css",
  "/boot.js",
  "/manifest.webmanifest",
  "/version.js",
  "/js/app.js",
  "/js/api.js",
  "/js/chat-view.js",
  "/js/docs-view.js",
  "/js/icons.js",
  "/js/settings-view.js",
  "/js/status-view.js",
  "/js/store.js",
  "/js/ui.js",
  "/js/updates.js",
  "/js/util.js",
  "/assets/emblem.png",
  "/assets/icon-192.png",
  "/assets/icon-512.png",
  "/assets/maskable-512.png",
  "/assets/apple-touch-icon.png",
  "/assets/favicon.png",
  "/assets/chat-bg.svg",
  "/assets/fusion-pixel-12px-zh_hans.woff2",
  "/assets/licenses/OFL-fusion-pixel.txt",
  "/assets/licenses/ISC-lucide.txt",
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(CACHE_NAME)
      .then((cache) => cache.addAll(SHELL_ASSETS)),
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((key) => key.startsWith("hcm-shell-") && key !== CACHE_NAME)
            .map((key) => caches.delete(key)),
        ),
      )
      .then(() => self.clients.claim()),
  );
});

self.addEventListener("message", (event) => {
  if (event.data && event.data.type === "SKIP_WAITING") {
    self.skipWaiting();
  }
});

self.addEventListener("push", (event) => {
  let payload = {};
  try {
    payload = event.data ? event.data.json() : {};
  } catch {
    payload = {
      title: "HaiCubeMobile",
      body: event.data ? event.data.text() : "",
    };
  }
  const title = typeof payload.title === "string" && payload.title.trim()
    ? payload.title.trim()
    : "HaiCubeMobile";
  const options = {
    body: typeof payload.body === "string" ? payload.body : "",
    icon: typeof payload.icon === "string" ? payload.icon : "/assets/icon-192.png",
    badge: typeof payload.badge === "string" ? payload.badge : "/assets/favicon.png",
    tag: typeof payload.tag === "string" ? payload.tag : "hcm",
    data: {
      url: typeof payload.url === "string" ? payload.url : "/?update=1#/status",
      ...(payload.data && typeof payload.data === "object" ? payload.data : {}),
    },
  };
  event.waitUntil(self.registration.showNotification(title, options));
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const targetUrl = new URL(
    event.notification.data?.url || "/?update=1#/status",
    self.location.origin,
  ).href;
  event.waitUntil((async () => {
    const clientList = await self.clients.matchAll({
      type: "window",
      includeUncontrolled: true,
    });
    for (const client of clientList) {
      if (new URL(client.url).origin !== self.location.origin) continue;
      try {
        await client.focus();
      } catch {
        /* Focusing can be rejected by the browser; opening a window still works. */
      }
      client.postMessage({ type: "HCM_UPDATE_AVAILABLE_FROM_PUSH" });
      return;
    }
    if (self.clients.openWindow) {
      await self.clients.openWindow(targetUrl);
    }
  })());
});

async function networkFirst(request, fallbackUrl) {
  try {
    const response = await fetch(request);
    if (response.ok) {
      const copy = response.clone();
      const cache = await caches.open(CACHE_NAME);
      cache.put(request, copy).catch(() => {});
    }
    return response;
  } catch {
    const cached = await caches.match(request);
    if (cached) return cached;
    if (fallbackUrl) {
      const fallback = await caches.match(fallbackUrl);
      if (fallback) return fallback;
    }
    return new Response("当前离线，且没有可用的缓存副本。", {
      status: 503,
      statusText: "Offline",
      headers: { "Content-Type": "text/plain; charset=utf-8" },
    });
  }
}

self.addEventListener("fetch", (event) => {
  const request = event.request;
  if (request.method !== "GET") return;
  const url = new URL(request.url);

  // Only handle our own static shell. The docs iframe and external links go
  // straight to the network, and API calls must never be served from cache.
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith("/api/")) return;

  if (request.mode === "navigate") {
    event.respondWith(networkFirst(request, "/index.html"));
    return;
  }

  event.respondWith(networkFirst(request));
});
