let tokenProvider = () => "";

export function configureApi({ getToken } = {}) {
  if (typeof getToken === "function") tokenProvider = getToken;
}

export class ApiError extends Error {
  constructor(message, { status = 0, code = "ERROR" } = {}) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
  }
}

async function request(path, { method = "GET", body, timeoutMs = 15_000, headers = {} } = {}) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  const token = tokenProvider();
  const finalHeaders = { Accept: "application/json", ...headers };
  if (body !== undefined) finalHeaders["Content-Type"] = "application/json";
  if (token) finalHeaders.Authorization = `Bearer ${token}`;

  let response;
  try {
    response = await fetch(path, {
      method,
      headers: finalHeaders,
      body: body !== undefined ? JSON.stringify(body) : undefined,
      cache: "no-store",
      credentials: "same-origin",
      signal: controller.signal,
    });
  } catch (error) {
    if (error?.name === "AbortError") {
      throw new ApiError("请求超时，请稍后再试", { code: "TIMEOUT" });
    }
    throw new ApiError("无法连接到 HCM 服务，请检查网络", { code: "NETWORK" });
  } finally {
    clearTimeout(timer);
  }

  const text = await response.text();
  let payload = null;
  if (text) {
    try {
      payload = JSON.parse(text);
    } catch {
      throw new ApiError(`服务返回了异常响应（${response.status}）`, {
        status: response.status,
        code: "INVALID_RESPONSE",
      });
    }
  }
  if (!response.ok) {
    throw new ApiError(payload?.error?.message || `请求失败（${response.status}）`, {
      status: response.status,
      code: payload?.error?.code || "HTTP_ERROR",
    });
  }
  return payload;
}

export function getMeta() {
  return request("/api/meta", { timeoutMs: 8000 });
}

export function getAppVersion() {
  return request("/api/app/version", { timeoutMs: 8000 });
}

export function getPushConfig() {
  return request("/api/push/config", { timeoutMs: 8000 });
}

export function subscribePush(subscription) {
  return request("/api/push/subscribe", {
    method: "POST",
    body: subscription,
    timeoutMs: 10_000,
  });
}

export function unsubscribePush(payload) {
  return request("/api/push/unsubscribe", {
    method: "POST",
    body: payload,
    timeoutMs: 8000,
  });
}

export function sendTestPush(id) {
  return request("/api/push/test", {
    method: "POST",
    body: { id },
    timeoutMs: 12_000,
  });
}

export function getStatus({ force = false } = {}) {
  return request(`/api/status${force ? "?refresh=1" : ""}`, { timeoutMs: 25_000 });
}

export function getChatSnapshot() {
  return request("/api/chat/messages", { timeoutMs: 10_000 });
}

export function sendChatMessage(payload) {
  return request("/api/chat/messages", {
    method: "POST",
    body: payload,
    timeoutMs: 16_000,
  });
}

export function chatStreamUrl({ after = 0, instance = "" } = {}) {
  const params = new URLSearchParams();
  if (after > 0) params.set("after", String(after));
  if (instance) params.set("instance", instance);
  const query = params.toString();
  return `/api/chat/stream${query ? `?${query}` : ""}`;
}
