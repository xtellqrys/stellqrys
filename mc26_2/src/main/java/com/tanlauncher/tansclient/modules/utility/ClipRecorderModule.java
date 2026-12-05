package com.tanlauncher.tansclient.modules.utility;

import com.google.gson.JsonObject;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.media.ObsReplayBufferClient;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import com.tanlauncher.tansclient.setting.StringSetting;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.ui.UiText;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;

public final class ClipRecorderModule extends HudModule {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final int MAX_REPLAY_BUFFER_MIB = 1024;
    private static ClipRecorderModule instance;
    private final NumberSetting clipLength = addSetting(
            new NumberSetting("clip-length", "Clip length", "", 15, 5, 60, 5, "s"), OptionSection.DISPLAY);
    private final EnumSetting<Quality> quality = addSetting(
            new EnumSetting<>("quality", "Quality", "", Quality.class, Quality.HIGH), OptionSection.DISPLAY);
    private final EnumSetting<MaxFps> maxFps = addSetting(
            new EnumSetting<>("max-fps", "Max FPS", "", MaxFps.class, MaxFps.FPS_60), OptionSection.DISPLAY);
    private final EnumSetting<Resolution> resolution = addSetting(
            new EnumSetting<>("resolution", "Resolution", "", Resolution.class, Resolution.NATIVE), OptionSection.DISPLAY);
    private final BooleanSetting includeAudio = addSetting(
            new BooleanSetting("include-audio", "Include audio", "", true), OptionSection.DISPLAY);
    private final StringSetting saveFolder = addSetting(
            new StringSetting("save-folder", "Save folder", "OBS recording directory; blank keeps the OBS profile value.",
                    "", 220), OptionSection.DISPLAY);
    private final BooleanSetting showToast = addSetting(
            new BooleanSetting("show-toast", "Show clip saved toast", "", true), OptionSection.DISPLAY);
    private final BooleanSetting toastSound = addSetting(
            new BooleanSetting("toast-sound", "Toast sound", "", false), OptionSection.DISPLAY);
    private final StringSetting websocketUrl = addSetting(
            new StringSetting("obs-websocket-url", "OBS WebSocket URL", "", "ws://127.0.0.1:4455", 200),
            OptionSection.BEHAVIOR);
    private final StringSetting websocketPassword = addSetting(
            new StringSetting("obs-websocket-password", "OBS WebSocket password",
                    "Saved in the module configuration file.", "", 256), OptionSection.BEHAVIOR);

    private volatile ObsReplayBufferClient connection;
    private volatile long generation;
    private volatile String status = "OBS Replay Buffer is not connected.";
    private String toastMessage = "";
    private long toastExpiresAt;

    public ClipRecorderModule() {
        super("clip-recorder", "Clip Recorder",
                "Saves OBS Replay Buffer clips with the configured video options.",
                ModuleCategory.UTILITY, true);
        instance = this;
    }

    public static ClipRecorderModule instance() {
        return instance;
    }

    public static void triggerSave() {
        if (instance != null) {
            instance.saveClip();
        }
    }

    public String status() {
        return status;
    }

    @Override
    protected void onEnable() {
        startObs();
    }

    @Override
    protected void onDisable() {
        generation++;
        ObsReplayBufferClient current = connection;
        connection = null;
        status = "OBS Replay Buffer stopped.";
        if (current != null) {
            current.request("StopReplayBuffer", new JsonObject()).whenComplete((ignored, error) -> {
                if (error != null) {
                    LOGGER.warn("Could not stop the OBS Replay Buffer cleanly.", error);
                }
                current.close();
            });
        }
    }

    private void startObs() {
        long startGeneration = ++generation;
        status = "Connecting to OBS...";
        ObsReplayBufferClient.connect(websocketUrl.value(), websocketPassword.value(), this::updateStatus)
                .thenAccept(client -> {
                    if (startGeneration != generation || !isEnabled()) {
                        client.close();
                        return;
                    }
                    connection = client;
                    configure(client, startGeneration)
                            .thenCompose(ignored -> client.request("StartReplayBuffer", new JsonObject()))
                            .whenComplete((ignored, error) -> {
                                if (error != null) {
                                    fail(startGeneration, "Could not start OBS Replay Buffer: " + message(error));
                                } else {
                                    updateStatus("OBS Replay Buffer is running.");
                                }
                            });
                })
                .exceptionally(error -> {
                    fail(startGeneration, "Could not connect to OBS: " + message(error));
                    return null;
                });
    }

    private CompletableFuture<Void> configure(ObsReplayBufferClient client, long startGeneration) {
        return client.request("GetVideoSettings", new JsonObject()).thenCompose(current -> {
            JsonObject video = new JsonObject();
            int fps = maxFps.value() == MaxFps.FPS_30 ? 30 : 60;
            video.addProperty("fpsNumerator", fps);
            video.addProperty("fpsDenominator", 1);
            switch (resolution.value()) {
                case P720 -> {
                    video.addProperty("outputWidth", 1280);
                    video.addProperty("outputHeight", 720);
                }
                case P1080 -> {
                    video.addProperty("outputWidth", 1920);
                    video.addProperty("outputHeight", 1080);
                }
                case NATIVE -> {
                    video.addProperty("outputWidth", current.get("outputWidth").getAsInt());
                    video.addProperty("outputHeight", current.get("outputHeight").getAsInt());
                }
            }
            return client.request("SetVideoSettings", video);
        }).thenCompose(ignored -> setProfileParameter(client, "RecQuality", quality.value().obsValue()))
                .thenCompose(ignored -> setProfileParameter(
                        client, "RecTracks", includeAudio.value() ? "1" : "0"))
                .thenCompose(ignored -> setProfileParameter(
                        client, "RecRBTime", Integer.toString(clipLength.value().intValue())))
                .thenCompose(ignored -> setProfileParameter(
                        client, "RecRBSize", Integer.toString(MAX_REPLAY_BUFFER_MIB)))
                .thenCompose(ignored -> saveFolder.value().isBlank()
                        ? CompletableFuture.completedFuture(new JsonObject())
                        : setProfileParameter(client, "FilePath", saveFolder.value()))
                .thenApply(ignored -> {
                    if (startGeneration != generation) {
                        throw new IllegalStateException("Clip Recorder was disabled during OBS setup.");
                    }
                    return null;
                });
    }

    private static CompletableFuture<JsonObject> setProfileParameter(
            ObsReplayBufferClient client, String name, String value
    ) {
        JsonObject request = new JsonObject();
        request.addProperty("parameterCategory", "SimpleOutput");
        request.addProperty("parameterName", name);
        request.addProperty("parameterValue", value);
        return client.request("SetProfileParameter", request);
    }

    private void saveClip() {
        if (!isEnabled()) {
            return;
        }
        ObsReplayBufferClient current = connection;
        if (current == null) {
            showResult("OBS Replay Buffer is not ready.", false);
            return;
        }
        updateStatus("Saving replay buffer...");
        current.request("SaveReplayBuffer", new JsonObject()).whenComplete((result, error) -> {
            if (error != null) {
                showResult("Could not save clip: " + message(error), false);
                return;
            }
            String savedPath = result.has("savedReplayPath")
                    ? result.get("savedReplayPath").getAsString()
                    : "";
            showResult(savedPath.isBlank() ? "Clip saved." : "Clip saved: " + savedPath, true);
        });
    }

    private void updateStatus(String nextStatus) {
        Minecraft.getInstance().execute(() -> status = nextStatus);
    }

    private void fail(long startGeneration, String error) {
        Minecraft.getInstance().execute(() -> {
            if (startGeneration == generation) {
                ObsReplayBufferClient current = connection;
                connection = null;
                if (current != null) {
                    current.close();
                }
                status = error;
                showToast(error, false);
            }
        });
    }

    private void showResult(String message, boolean saved) {
        Minecraft.getInstance().execute(() -> {
            status = message;
            if (saved) {
                updateToast("Clip saved.", true);
            } else {
                updateToast(message, false);
            }
        });
    }

    private void updateToast(String message, boolean success) {
        if (!showToast.value()) {
            return;
        }
        showToast(message, success);
    }

    private void showToast(String message, boolean success) {
        toastMessage = UiText.clamp(Minecraft.getInstance().font, message, 264);
        toastExpiresAt = System.currentTimeMillis() + 3_000;
        if (success && toastSound.value()) {
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.75F));
        }
    }

    private static String message(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    @Override
    protected boolean shouldRender(Minecraft client) {
        return isEnabled() && showToast.value() && System.currentTimeMillis() < toastExpiresAt;
    }

    @Override
    protected int contentWidth(Minecraft client) {
        return Math.min(300, Math.max(130, client.font.width(toastMessage) + 18));
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return 24;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        HudDrawing.drawCenteredText(this, client, graphics, toastMessage,
                contentWidth(client) / 2, 8, UiTheme.TEXT);
    }

    public enum Quality {
        STREAM("Stream"),
        HIGH("Indistinguishable"),
        LOSSLESS("Lossless");

        private final String obsValue;

        Quality(String obsValue) {
            this.obsValue = obsValue;
        }

        String obsValue() {
            return obsValue;
        }
    }

    public enum MaxFps {
        FPS_30,
        FPS_60
    }

    public enum Resolution {
        NATIVE,
        P720,
        P1080
    }
}
