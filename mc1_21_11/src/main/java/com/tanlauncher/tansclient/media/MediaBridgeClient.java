package com.tanlauncher.tansclient.media;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.google.gson.Gson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MediaBridgeClient {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final Gson GSON = new Gson();
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(2);
    private static final long POLL_INTERVAL_MS = 1_000;

    private volatile HttpClient httpClient;
    private final String baseUrl;
    private final String token;
    private final AtomicBoolean pollPending = new AtomicBoolean();
    private volatile long nextPollAt;
    private volatile MediaState state = MediaState.empty();
    private volatile String lastError = "";
    private volatile String lastLoggedError = "";

    public MediaBridgeClient() {
        int port = parsePort(System.getProperty("tanslauncher.media.port"));
        token = System.getProperty("tanslauncher.media.token", "");
        baseUrl = port > 0 && !token.isBlank() ? "http://127.0.0.1:" + port : "";
    }

    public MediaState state() {
        return state;
    }

    public String lastError() {
        return lastError;
    }

    public void tick() {
        if (baseUrl.isEmpty() || System.currentTimeMillis() < nextPollAt
                || !pollPending.compareAndSet(false, true)) {
            return;
        }
        nextPollAt = System.currentTimeMillis() + POLL_INTERVAL_MS;
        String artworkKey = URLEncoder.encode(state.artworkKey(), StandardCharsets.UTF_8);
        HttpRequest request = request(baseUrl + "/media/state?artworkKey=" + artworkKey)
                .GET()
                .build();
        httpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .whenComplete((response, failure) -> {
                    try {
                        if (failure != null) {
                            setError("Could not reach the HTR media bridge.");
                        } else if (response.statusCode() != 200) {
                            setError(responseError(response.body(), "Could not read Windows media status."));
                        } else {
                            state = parseState(response.body());
                            clearError();
                        }
                    } catch (RuntimeException error) {
                        setError("Could not decode Windows media status.");
                        LOGGER.warn("Could not decode Windows media status.", error);
                    } finally {
                        pollPending.set(false);
                    }
                });
    }

    public void command(String action) {
        if (baseUrl.isEmpty()) {
            setError("Launch Minecraft through HTR Launcher to enable media controls.");
            return;
        }
        String body = GSON.toJson(new MediaCommand(action));
        HttpRequest request = request(baseUrl + "/media/command")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        httpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .whenComplete((response, failure) -> {
                    if (failure != null) {
                        setError("Could not reach the HTR media bridge.");
                    } else if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        setError(responseError(response.body(), "The active media player rejected the command."));
                    } else {
                        clearError();
                    }
                });
    }

    private HttpRequest.Builder request(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Authorization", "Bearer " + token);
    }

    private HttpClient httpClient() {
        HttpClient current = httpClient;
        if (current == null) {
            synchronized (this) {
                current = httpClient;
                if (current == null) {
                    current = HttpClient.newBuilder()
                            .connectTimeout(REQUEST_TIMEOUT)
                            .build();
                    httpClient = current;
                }
            }
        }
        return current;
    }

    private void setError(String error) {
        lastError = error;
        if (!error.equals(lastLoggedError)) {
            lastLoggedError = error;
            LOGGER.warn("HTR media control request failed: {}", error);
        }
    }

    private void clearError() {
        lastError = "";
        lastLoggedError = "";
    }

    static MediaState parseState(String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return new MediaState(
                booleanValue(object, "active"),
                stringValue(object, "title"),
                stringValue(object, "artist"),
                stringValue(object, "album"),
                stringValue(object, "sourceName"),
                longValue(object, "durationMs"),
                longValue(object, "positionMs"),
                booleanValue(object, "isPlaying"),
                stringValue(object, "artworkKey"),
                nullableStringValue(object, "artworkBase64")
        );
    }

    private static String responseError(String json, String fallback) {
        try {
            return stringValue(JsonParser.parseString(json).getAsJsonObject(), "error", fallback);
        } catch (JsonSyntaxException | IllegalStateException ignored) {
            return fallback;
        }
    }

    private static String stringValue(JsonObject object, String key) {
        return stringValue(object, key, "");
    }

    private static String stringValue(JsonObject object, String key, String fallback) {
        return object.has(key) && !object.get(key).isJsonNull()
                ? object.get(key).getAsString()
                : fallback;
    }

    private static String nullableStringValue(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull()
                ? object.get(key).getAsString()
                : null;
    }

    private static boolean booleanValue(JsonObject object, String key) {
        return object.has(key) && object.get(key).getAsBoolean();
    }

    private static long longValue(JsonObject object, String key) {
        return object.has(key) ? Math.max(0, object.get(key).getAsLong()) : 0;
    }

    private static int parsePort(String value) {
        try {
            int port = Integer.parseInt(value);
            return port > 0 && port <= 65535 ? port : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private record MediaCommand(String action) {}

    public record MediaState(
            boolean active,
            String title,
            String artist,
            String album,
            String sourceName,
            long durationMs,
            long positionMs,
            boolean isPlaying,
            String artworkKey,
            String artworkBase64
    ) {
        public static MediaState empty() {
            return new MediaState(false, "", "", "", "", 0, 0, false, "", null);
        }
    }
}
