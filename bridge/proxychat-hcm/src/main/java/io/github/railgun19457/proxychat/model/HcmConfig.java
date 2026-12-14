package io.github.railgun19457.proxychat.model;

/**
 * HCM bridge settings, stored in the {@code [hcm]} section of config.toml.
 * The HTTP listener host/port is read when the proxy starts; every other field
 * is re-read on {@code /proxychat reload}.
 */
public record HcmConfig(
        boolean enabled,
        String baseUrl,
        String token,
        String listenHost,
        int listenPort,
        int heartbeatSeconds,
        int timeoutMs,
        boolean forwardChat,
        boolean forwardJoinLeave,
        String format
) {
    public static final String DEFAULT_BASE_URL = "http://127.0.0.1:8787";
    public static final String DEFAULT_FORMAT =
            "<gray>[HCM]</gray> <white><{player}></white> <white>{message}</white>";

    public HcmConfig {
        baseUrl = normalizeBaseUrl(baseUrl);
        token = token == null ? "" : token.trim();
        listenHost = listenHost == null || listenHost.isBlank() ? "127.0.0.1" : listenHost.trim();
        if (listenPort < 1 || listenPort > 65535) listenPort = 3214;
        if (heartbeatSeconds < 5) heartbeatSeconds = 5;
        if (heartbeatSeconds > 3600) heartbeatSeconds = 3600;
        if (timeoutMs < 500) timeoutMs = 500;
        if (timeoutMs > 30_000) timeoutMs = 30_000;
        format = format == null || format.isBlank() ? DEFAULT_FORMAT : format;
    }

    public String ingestUrl() {
        return baseUrl + "/api/chat/ingest";
    }

    public String heartbeatUrl() {
        return baseUrl + "/api/chat/heartbeat";
    }

    public boolean usable() {
        return enabled && !token.isBlank();
    }

    private static String normalizeBaseUrl(String value) {
        String candidate = value == null ? "" : value.trim();
        while (candidate.endsWith("/")) {
            candidate = candidate.substring(0, candidate.length() - 1);
        }
        if (candidate.isBlank()
                || (!candidate.startsWith("http://") && !candidate.startsWith("https://"))) {
            return DEFAULT_BASE_URL;
        }
        return candidate;
    }
}
