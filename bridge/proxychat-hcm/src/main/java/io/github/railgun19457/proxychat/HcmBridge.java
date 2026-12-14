package io.github.railgun19457.proxychat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import io.github.railgun19457.proxychat.model.HcmConfig;
import io.github.railgun19457.proxychat.service.PluginLogger;
import net.kyori.adventure.text.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Two-way bridge between ProxyChat and HaiCubeMobile.
 *
 * <p>Inbound game chat is POSTed to {@code HCM_BASE_URL/api/chat/ingest} from a
 * background executor, while HCM's outbound messages are accepted on a small
 * localhost HTTP endpoint ({@code POST /hcm/outbound}) and broadcast through
 * the proxy with the configured MiniMessage format. The token is shared with
 * HCM ({@code HCM_CHAT_BRIDGE_TOKEN}).</p>
 */
public final class HcmBridge {
    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final int MAX_PLAYER_LENGTH = 24;
    private static final int MAX_MESSAGE_LENGTH = 500;
    private static final int MAX_SERVER_LENGTH = 32;
    private static final int RECENT_ID_LIMIT = 256;
    private static final long FAILURE_LOG_INTERVAL_MS = 30_000L;

    private final ProxyServer proxyServer;
    private final PluginLogger pluginLogger;
    private final ConfigManager configManager;
    private final HttpClient httpClient;
    private final ScheduledExecutorService heartbeatExecutor;
    private final ExecutorService ingestExecutor;
    private final Map<String, Boolean> recentIds = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > RECENT_ID_LIMIT;
        }
    };
    private final AtomicLong lastFailureLogAt = new AtomicLong(0L);

    private volatile boolean started;
    private volatile boolean hcmReachable = true;
    private long lastHeartbeatAt;
    private HttpServer httpServer;
    private ExecutorService httpExecutor;

    public HcmBridge(ProxyServer proxyServer, PluginLogger pluginLogger, ConfigManager configManager) {
        this.proxyServer = proxyServer;
        this.pluginLogger = pluginLogger;
        this.configManager = configManager;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(
                daemonFactory("ProxyChat-HCM-heartbeat")
        );
        this.ingestExecutor = Executors.newSingleThreadExecutor(
                daemonFactory("ProxyChat-HCM-ingest")
        );
    }

    public synchronized void start() {
        HcmConfig config = configManager.hcm();
        if (!config.enabled()) {
            pluginLogger.info(PluginLogger.Topic.LIFECYCLE, "HCM bridge disabled (hcm.enabled=false).");
            return;
        }
        if (config.token().isBlank()) {
            pluginLogger.warn(
                    PluginLogger.Topic.CONFIG,
                    "HCM bridge is enabled but hcm.token is empty. Set the same token as HCM_CHAT_BRIDGE_TOKEN."
            );
            return;
        }

        try {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress(config.listenHost(), config.listenPort()),
                    0
            );
            ExecutorService serverExecutor = Executors.newFixedThreadPool(
                    2,
                    daemonFactory("ProxyChat-HCM-http")
            );
            server.createContext("/hcm/outbound", this::handleOutbound);
            server.createContext("/", exchange -> {
                try {
                    respondJson(exchange, 404, "{\"ok\":false,\"error\":\"not found\"}");
                } finally {
                    exchange.close();
                }
            });
            server.setExecutor(serverExecutor);
            server.start();
            this.httpServer = server;
            this.httpExecutor = serverExecutor;
            this.started = true;
            this.hcmReachable = true;
            heartbeatExecutor.scheduleWithFixedDelay(this::heartbeatTick, 2, 2, TimeUnit.SECONDS);
            pluginLogger.info(
                    PluginLogger.Topic.LIFECYCLE,
                    "HCM bridge listening on {}:{}; forwarding to {}",
                    config.listenHost(),
                    config.listenPort(),
                    config.baseUrl()
            );
        } catch (IOException exception) {
            pluginLogger.error(
                    PluginLogger.Topic.CONFIG,
                    "Unable to start the HCM bridge HTTP server on "
                            + config.listenHost() + ":" + config.listenPort() + ".",
                    exception
            );
        }
    }

    public synchronized void stop() {
        started = false;
        if (httpServer != null) {
            try {
                httpServer.stop(0);
            } catch (Exception ignored) {
                // Proxy is shutting down; nothing useful to do here.
            }
            httpServer = null;
        }
        if (httpExecutor != null) {
            httpExecutor.shutdownNow();
            httpExecutor = null;
        }
        heartbeatExecutor.shutdownNow();
        ingestExecutor.shutdownNow();
    }

    // ------------------------------------------------------------------
    // Game -> HCM
    // ------------------------------------------------------------------

    public void forwardChat(String playerName, String serverRawName, String message) {
        HcmConfig config = configManager.hcm();
        if (!started || !config.usable() || !config.forwardChat()) {
            return;
        }
        JsonObject payload = basePayload("chat", playerName, serverRawName);
        if (payload == null) {
            return;
        }
        payload.addProperty("text", message == null ? "" : message);
        enqueueIngest(config, payload);
    }

    public void forwardJoin(String playerName, String serverRawName) {
        forwardPresence("join", playerName, serverRawName, "加入了游戏");
    }

    public void forwardLeave(String playerName, String serverRawName) {
        forwardPresence("leave", playerName, serverRawName, "离开了游戏");
    }

    private void forwardPresence(String kind, String playerName, String serverRawName, String text) {
        HcmConfig config = configManager.hcm();
        if (!started || !config.usable() || !config.forwardJoinLeave()) {
            return;
        }
        JsonObject payload = basePayload(kind, playerName, serverRawName);
        if (payload == null) {
            return;
        }
        payload.addProperty("text", text);
        enqueueIngest(config, payload);
    }

    private JsonObject basePayload(String kind, String playerName, String serverRawName) {
        if (playerName == null || playerName.isBlank()) {
            return null;
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("kind", kind);
        payload.addProperty("player", playerName);
        payload.addProperty("id", UUID.randomUUID().toString());

        String alias = "";
        try {
            alias = sanitizeServer(configManager.runtime().resolveServerAlias(serverRawName));
        } catch (Exception ignored) {
            // Missing runtime config should never break ProxyChat itself.
        }
        if (!alias.isBlank()) {
            payload.addProperty("server", alias);
        }
        return payload;
    }

    private void enqueueIngest(HcmConfig config, JsonObject payload) {
        if (!hcmReachable) {
            return;
        }
        try {
            ingestExecutor.execute(() -> postJson(
                    config.ingestUrl(),
                    config.token(),
                    config.timeoutMs(),
                    payload.toString(),
                    "ingest"
            ));
        } catch (RejectedExecutionException ignored) {
            // The bridge is stopping.
        }
    }

    // ------------------------------------------------------------------
    // HCM -> game
    // ------------------------------------------------------------------

    private void handleOutbound(HttpExchange exchange) {
        try {
            HcmConfig config = configManager.hcm();
            if (!config.usable()) {
                respondJson(exchange, 503, "{\"ok\":false,\"error\":\"hcm bridge disabled\"}");
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "POST");
                respondJson(exchange, 405, "{\"ok\":false,\"error\":\"method not allowed\"}");
                return;
            }
            if (!isAuthorized(exchange, config)) {
                respondJson(exchange, 401, "{\"ok\":false,\"error\":\"unauthorized\"}");
                return;
            }
            String contentLength = exchange.getRequestHeaders().getFirst("Content-Length");
            if (contentLength != null) {
                try {
                    if (Long.parseLong(contentLength) > MAX_BODY_BYTES) {
                        respondJson(exchange, 413, "{\"ok\":false,\"error\":\"payload too large\"}");
                        return;
                    }
                } catch (NumberFormatException ignored) {
                    // Fall through to the streaming size check.
                }
            }

            byte[] body = readLimited(exchange.getRequestBody());
            if (body == null) {
                respondJson(exchange, 413, "{\"ok\":false,\"error\":\"payload too large\"}");
                return;
            }

            JsonObject payload;
            try {
                JsonElement parsed = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) {
                    throw new IllegalArgumentException("expected object");
                }
                payload = parsed.getAsJsonObject();
            } catch (Exception exception) {
                respondJson(exchange, 400, "{\"ok\":false,\"error\":\"invalid json\"}");
                return;
            }
            if (!"hcm.chat.outbound".equals(stringMember(payload, "type"))) {
                respondJson(exchange, 400, "{\"ok\":false,\"error\":\"unsupported type\"}");
                return;
            }
            JsonElement messageElement = payload.get("message");
            if (messageElement == null || !messageElement.isJsonObject()) {
                respondJson(exchange, 400, "{\"ok\":false,\"error\":\"message missing\"}");
                return;
            }
            JsonObject message = messageElement.getAsJsonObject();
            String player = stringMember(message, "player").trim();
            String text = stringMember(message, "text").trim();
            String id = stringMember(message, "id").trim();
            if (!isValidPlayer(player) || !isValidText(text)) {
                respondJson(exchange, 400, "{\"ok\":false,\"error\":\"invalid player or text\"}");
                return;
            }
            if (!id.isEmpty() && id.length() > 120) {
                respondJson(exchange, 400, "{\"ok\":false,\"error\":\"invalid id\"}");
                return;
            }
            if (!id.isEmpty()) {
                synchronized (recentIds) {
                    if (recentIds.containsKey(id)) {
                        respondJson(exchange, 200, "{\"ok\":true,\"duplicate\":true}");
                        return;
                    }
                }
            }

            Component rendered = configManager.render(
                    config.format(),
                    Map.of("player", player, "message", text)
            );
            int delivered = 0;
            for (Player online : proxyServer.getAllPlayers()) {
                online.sendMessage(rendered);
                delivered++;
            }
            if (!id.isEmpty()) {
                synchronized (recentIds) {
                    recentIds.put(id, Boolean.TRUE);
                }
            }
            respondJson(exchange, 200, "{\"ok\":true,\"delivered\":" + delivered + "}");
        } catch (Exception exception) {
            pluginLogger.warn(
                    PluginLogger.Topic.CHAT,
                    "HCM outbound request failed: {}",
                    exception.getMessage()
            );
            try {
                respondJson(exchange, 500, "{\"ok\":false,\"error\":\"internal error\"}");
            } catch (IOException ignored) {
                // Response may already be committed.
            }
        } finally {
            exchange.close();
        }
    }

    private boolean isAuthorized(HttpExchange exchange, HcmConfig config) {
        String token = exchange.getRequestHeaders().getFirst("Authorization");
        if (token == null) {
            token = exchange.getRequestHeaders().getFirst("X-Bridge-Token");
        }
        if (token == null) {
            return false;
        }
        token = token.trim();
        if (token.regionMatches(true, 0, "Bearer ", 0, 7)) {
            token = token.substring(7).trim();
        }
        if (token.isEmpty() || config.token().isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                token.getBytes(StandardCharsets.UTF_8),
                config.token().getBytes(StandardCharsets.UTF_8)
        );
    }

    private static String stringMember(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return "";
        }
        try {
            return element.getAsString();
        } catch (Exception ignored) {
            return "";
        }
    }

    private static boolean isValidPlayer(String player) {
        if (player.isEmpty() || codePointLength(player) > MAX_PLAYER_LENGTH) {
            return false;
        }
        for (int index = 0; index < player.length(); index++) {
            char character = player.charAt(index);
            if (Character.isISOControl(character)
                    || character == '<' || character == '>' || character == '/' || character == '\\') {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidText(String text) {
        if (text.isEmpty() || codePointLength(text) > MAX_MESSAGE_LENGTH) {
            return false;
        }
        for (int index = 0; index < text.length(); index++) {
            if (Character.isISOControl(text.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private static String sanitizeServer(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "").replaceAll("[\\r\\n\\t]", " ").trim();
        if (codePointLength(cleaned) <= MAX_SERVER_LENGTH) {
            return cleaned;
        }
        int end = cleaned.offsetByCodePoints(0, MAX_SERVER_LENGTH);
        return cleaned.substring(0, end);
    }

    private static int codePointLength(String value) {
        return value.codePointCount(0, value.length());
    }

    private static byte[] readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > MAX_BODY_BYTES) {
                return null;
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static void respondJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=utf-8");
        headers.set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    // ------------------------------------------------------------------
    // HCM network calls
    // ------------------------------------------------------------------

    private void heartbeatTick() {
        try {
            HcmConfig config = configManager.hcm();
            if (!started || !config.usable()) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastHeartbeatAt < config.heartbeatSeconds() * 1000L) {
                return;
            }
            lastHeartbeatAt = now;
            postJson(config.heartbeatUrl(), config.token(), config.timeoutMs(), "{}", "heartbeat");
        } catch (Exception exception) {
            logFailure("heartbeat", exception.getMessage());
        }
    }

    private boolean postJson(String url, String token, int timeoutMs, String json, String label) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<Void> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.discarding()
            );
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                if (!hcmReachable) {
                    pluginLogger.info(PluginLogger.Topic.CHAT, "HCM connection restored.");
                }
                hcmReachable = true;
                return true;
            }
            hcmReachable = false;
            logFailure(label, "HTTP " + response.statusCode());
            return false;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception exception) {
            hcmReachable = false;
            logFailure(label, exception.getMessage());
            return false;
        }
    }

    private void logFailure(String label, String detail) {
        long now = System.currentTimeMillis();
        long last = lastFailureLogAt.get();
        if (now - last < FAILURE_LOG_INTERVAL_MS) {
            return;
        }
        if (!lastFailureLogAt.compareAndSet(last, now)) {
            return;
        }
        pluginLogger.warn(
                PluginLogger.Topic.CHAT,
                "HCM {} failed (will keep retrying quietly): {}",
                label,
                detail == null ? "unknown error" : detail
        );
    }

    private static ThreadFactory daemonFactory(String prefix) {
        AtomicInteger counter = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + "-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }
}
