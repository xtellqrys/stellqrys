package com.tanlauncher.tansclient.media;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class ObsReplayBufferClient implements WebSocket.Listener, AutoCloseable {
    private final String password;
    private final Consumer<String> statusListener;
    private final CompletableFuture<ObsReplayBufferClient> identified = new CompletableFuture<>();
    private final Map<String, CompletableFuture<JsonObject>> pending = new ConcurrentHashMap<>();
    private final AtomicLong requestSequence = new AtomicLong();
    private final StringBuilder incoming = new StringBuilder();
    private volatile WebSocket socket;

    private ObsReplayBufferClient(String password, Consumer<String> statusListener) {
        this.password = password;
        this.statusListener = statusListener;
    }

    public static CompletableFuture<ObsReplayBufferClient> connect(
            String url,
            String password,
            Consumer<String> statusListener
    ) {
        ObsReplayBufferClient client = new ObsReplayBufferClient(password, statusListener);
        try {
            URI endpoint = URI.create(url);
            if (!"ws".equalsIgnoreCase(endpoint.getScheme()) && !"wss".equalsIgnoreCase(endpoint.getScheme())) {
                return CompletableFuture.failedFuture(
                        new IllegalArgumentException("OBS WebSocket URL must use ws:// or wss://."));
            }
            HttpClient.newHttpClient().newWebSocketBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .buildAsync(endpoint, client)
                    .whenComplete((socket, error) -> {
                        if (error != null) {
                            client.identified.completeExceptionally(error);
                        } else {
                            client.socket = socket;
                        }
                    });
        } catch (IllegalArgumentException error) {
            return CompletableFuture.failedFuture(error);
        }
        return client.identified;
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        socket = webSocket;
        webSocket.request(1);
        statusListener.accept("Connected to OBS WebSocket; negotiating protocol.");
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        incoming.append(data);
        if (last) {
            String message = incoming.toString();
            incoming.setLength(0);
            handleMessage(message);
        }
        webSocket.request(1);
        return null;
    }

    private void handleMessage(String message) {
        JsonObject root;
        try {
            root = JsonParser.parseString(message).getAsJsonObject();
        } catch (JsonSyntaxException | IllegalStateException error) {
            identified.completeExceptionally(new IllegalStateException("OBS sent an invalid WebSocket message.", error));
            return;
        }
        int opcode = root.has("op") ? root.get("op").getAsInt() : -1;
        JsonObject data = root.has("d") && root.get("d").isJsonObject()
                ? root.getAsJsonObject("d")
                : new JsonObject();
        if (opcode == 0) {
            identify(data);
        } else if (opcode == 2) {
            identified.complete(this);
            statusListener.accept("Connected to OBS Replay Buffer.");
        } else if (opcode == 7) {
            completeRequest(data);
        }
    }

    private void identify(JsonObject hello) {
        JsonObject identify = new JsonObject();
        identify.addProperty("rpcVersion", 1);
        identify.addProperty("eventSubscriptions", 0);
        if (hello.has("authentication") && hello.get("authentication").isJsonObject()) {
            JsonObject auth = hello.getAsJsonObject("authentication");
            String challenge = auth.get("challenge").getAsString();
            String salt = auth.get("salt").getAsString();
            if (password.isEmpty()) {
                identified.completeExceptionally(
                        new IllegalStateException("OBS requires a WebSocket password; enter it in Clip Recorder options."));
                return;
            }
            identify.addProperty("authentication", authentication(password, salt, challenge));
        }
        JsonObject envelope = new JsonObject();
        envelope.addProperty("op", 1);
        envelope.add("d", identify);
        send(envelope);
    }

    public CompletableFuture<JsonObject> request(String requestType, JsonObject requestData) {
        if (socket == null || !identified.isDone() || identified.isCompletedExceptionally()) {
            return CompletableFuture.failedFuture(new IllegalStateException("OBS WebSocket is not ready."));
        }
        String id = "htr-" + requestSequence.incrementAndGet() + "-" + UUID.randomUUID();
        JsonObject request = new JsonObject();
        request.addProperty("requestType", requestType);
        request.addProperty("requestId", id);
        if (requestData != null) {
            request.add("requestData", requestData);
        }
        JsonObject envelope = new JsonObject();
        envelope.addProperty("op", 6);
        envelope.add("d", request);
        CompletableFuture<JsonObject> result = new CompletableFuture<>();
        pending.put(id, result);
        result.orTimeout(10, TimeUnit.SECONDS).whenComplete((ignored, error) -> {
            if (error != null) {
                pending.remove(id, result);
            }
        });
        send(envelope).whenComplete((ignored, error) -> {
            if (error != null) {
                CompletableFuture<JsonObject> waiting = pending.remove(id);
                if (waiting != null) {
                    waiting.completeExceptionally(error);
                }
            }
        });
        return result;
    }

    private CompletableFuture<WebSocket> send(JsonObject message) {
        WebSocket current = socket;
        if (current == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("OBS WebSocket is not connected."));
        }
        return current.sendText(message.toString(), true);
    }

    private void completeRequest(JsonObject response) {
        String id = response.has("requestId") ? response.get("requestId").getAsString() : "";
        CompletableFuture<JsonObject> result = pending.remove(id);
        if (result == null) {
            return;
        }
        JsonObject status = response.has("requestStatus") && response.get("requestStatus").isJsonObject()
                ? response.getAsJsonObject("requestStatus")
                : new JsonObject();
        if (status.has("result") && status.get("result").getAsBoolean()) {
            result.complete(response.has("responseData") && response.get("responseData").isJsonObject()
                    ? response.getAsJsonObject("responseData")
                    : new JsonObject());
        } else {
            String comment = status.has("comment") ? status.get("comment").getAsString() : "OBS rejected the request.";
            result.completeExceptionally(new IllegalStateException(comment));
        }
    }

    public static String authentication(String password, String salt, String challenge) {
        String secret = Base64.getEncoder().encodeToString(sha256((password + salt).getBytes(StandardCharsets.UTF_8)));
        return Base64.getEncoder().encodeToString(sha256((secret + challenge).getBytes(StandardCharsets.UTF_8)));
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable.", error);
        }
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        identified.completeExceptionally(new IllegalStateException("OBS WebSocket closed: " + reason));
        pending.values().forEach(future ->
                future.completeExceptionally(new IllegalStateException("OBS WebSocket closed.")));
        pending.clear();
        socket = null;
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        identified.completeExceptionally(error);
        pending.values().forEach(future -> future.completeExceptionally(error));
        pending.clear();
    }

    @Override
    public void close() {
        WebSocket current = socket;
        socket = null;
        if (current != null) {
            current.sendClose(WebSocket.NORMAL_CLOSURE, "HTR Clip Recorder disabled");
        }
        pending.values().forEach(future ->
                future.completeExceptionally(new IllegalStateException("OBS WebSocket closed.")));
        pending.clear();
    }
}
