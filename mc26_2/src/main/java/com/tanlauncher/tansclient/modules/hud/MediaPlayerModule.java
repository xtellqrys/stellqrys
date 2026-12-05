package com.tanlauncher.tansclient.modules.hud;

import com.mojang.blaze3d.platform.NativeImage;
import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.media.MediaBridgeClient;
import com.tanlauncher.tansclient.media.MediaBridgeClient.MediaState;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import com.tanlauncher.tansclient.ui.UiShape;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.util.CachedTimeText;
import com.tanlauncher.tansclient.util.PerformanceFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;

public final class MediaPlayerModule extends HudModule {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final Identifier ARTWORK_TEXTURE =
            Identifier.fromNamespaceAndPath("tansclient", "media_artwork");
    private final EnumSetting<Layout> layout = addSetting(new EnumSetting<>(
            "layout", "Layout", "Choose compact or full media details.", Layout.class, Layout.COMPACT),
            OptionSection.DISPLAY);
    private final BooleanSetting showAlbumArt = addSetting(
            new BooleanSetting("show-album-art", "Show album art", "", true), OptionSection.DISPLAY);
    private final BooleanSetting showProgress = addSetting(
            new BooleanSetting("show-progress", "Show progress bar", "", true), OptionSection.DISPLAY);
    private final BooleanSetting showArtist = addSetting(
            new BooleanSetting("show-artist", "Show artist", "", true), OptionSection.DISPLAY);
    private final BooleanSetting scrollTitle = addSetting(
            new BooleanSetting("scroll-title", "Scroll long titles", "", true), OptionSection.DISPLAY);
    private final NumberSetting autoHideDelay = addSetting(
            new NumberSetting("auto-hide-delay", "Auto-hide delay", "", 0, 0, 300, 5, " s"),
            OptionSection.BEHAVIOR);
    private final ColorSetting titleColor = addSetting(new ColorSetting(
            "title-color", "Title color", "", 0xFFF0F0F2));
    private final ColorSetting artistColor = addSetting(new ColorSetting(
            "artist-color", "Artist color", "", 0xFFB7BAC6));
    private final ColorSetting progressColor = addSetting(new ColorSetting(
            "progress-color", "Progress color", "", 0xFF9B80FF));

    private final MediaBridgeClient bridge = new MediaBridgeClient();
    private String loadedArtworkKey = "";
    private boolean hasArtwork;
    private long lastActiveAt;
    private int titleScrollOffset;
    private MediaState cachedState;
    private String cachedError = "";
    private int cachedTextWidth = -1;
    private int cachedLayout = -1;
    private boolean cachedShowArtist;
    private boolean cachedScrollTitle;
    private String cachedTitle = "";
    private String cachedSubtitle = "";
    private String cachedSourceDetails = "";
    private String cachedTimes = "--:-- / --:--";
    private long cachedPositionSecond = -1;
    private long cachedDurationSecond = -1;
    private boolean cachedTimesActive;
    private final CachedTimeText positionTime = new CachedTimeText();
    private final CachedTimeText durationTime = new CachedTimeText();

    public MediaPlayerModule() {
        super("media-player", "Media Player", "Shows and controls the active Windows media session.", false);
    }

    public void tick() {
        bridge.tick();
    }

    public void playPause() {
        bridge.command("toggle");
    }

    public void previous() {
        bridge.command("previous");
    }

    public void next() {
        bridge.command("next");
    }

    @Override
    protected int contentWidth(Minecraft client) {
        return layout.value() == Layout.FULL ? 286 : 220;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return layout.value() == Layout.FULL ? 98 : 56;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        MediaState state = bridge.state();
        if (state.active()) {
            lastActiveAt = System.currentTimeMillis();
        } else if (autoHideDelay.value() > 0 && lastActiveAt > 0
                && System.currentTimeMillis() - lastActiveAt > autoHideDelay.value() * 1000) {
            return;
        }
        updateArtwork(client, state);
        int width = contentWidth(client);
        int height = contentHeight(client);
        HudDrawing.background(this, graphics, width, height, true);

        int coverSize = layout.value() == Layout.FULL ? 54 : 44;
        boolean drawArtwork = showAlbumArt.value();
        if (drawArtwork) {
            drawCover(graphics, coverSize);
        }
        int textX = drawArtwork ? coverSize + 12 : 8;
        int textWidth = width - textX - 8;
        refreshDetails(client, state, textWidth, true);
        String title = displayTitle(client, state, textWidth);
        HudDrawing.drawText(this, client, graphics, title,
                textX, 7, titleColor.value(), true);
        String subtitle = cachedSubtitle;
        if (showArtist.value()) {
            HudDrawing.drawText(this, client, graphics, subtitle,
                    textX, 20, artistColor.value(), false);
        }

        if (layout.value() == Layout.FULL) {
            HudDrawing.drawText(this, client, graphics, cachedSourceDetails,
                    textX, 31, artistColor.value(), false);
            if (showProgress.value()) {
                drawProgress(client, graphics, state, textX, width - textX - 8);
            }
            drawControls(client, graphics, state, 117, 70);
        } else {
            drawControls(client, graphics, state, textX, 34);
        }
        if (!bridge.lastError().isEmpty()) {
            HudDrawing.drawText(this, client, graphics, "Controls unavailable",
                    width - 94, height - 11, 0xFFFFCF78, false);
        }
    }

    public boolean handleScreenClick(
            Minecraft client,
            double mouseX,
            double mouseY,
            float globalScale,
            int button
    ) {
        if (button != 0 || !isEnabled() || !contains(client, mouseX, mouseY, globalScale)) {
            return false;
        }
        float effectiveScale = scale() * globalScale;
        if (effectiveScale <= 0) {
            return false;
        }
        double localX = (mouseX - screenX(client, globalScale)) / effectiveScale;
        double localY = (mouseY - screenY(client, globalScale)) / effectiveScale;
        int controlsX = layout.value() == Layout.FULL ? 117 : 44 + 12;
        int controlsY = layout.value() == Layout.FULL ? 70 : 34;
        if (localY < controlsY || localY > controlsY + 24) {
            return false;
        }
        int relativeX = (int) localX - controlsX;
        if (layout.value() == Layout.FULL) {
            if (relativeX >= 0 && relativeX < 27) {
                previous();
            } else if (relativeX >= 32 && relativeX < 63) {
                playPause();
            } else if (relativeX >= 68 && relativeX < 95) {
                next();
            } else {
                return false;
            }
        } else if (relativeX >= 0 && relativeX < 22) {
            previous();
        } else if (relativeX >= 26 && relativeX < 50) {
            playPause();
        } else if (relativeX >= 54 && relativeX < 76) {
            next();
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected void onDisable() {
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().getTextureManager().release(ARTWORK_TEXTURE));
        loadedArtworkKey = "";
        hasArtwork = false;
    }

    private String scrollingTitle(String title, int width) {
        Minecraft client = Minecraft.getInstance();
        if (client.font.width(title) <= width || title.length() < 3) {
            titleScrollOffset = 0;
            return title;
        }
        String padded = title + "   ";
        int start = (int) (System.currentTimeMillis() / 400 % padded.length());
        if (start == titleScrollOffset) {
            return cachedTitle;
        }
        titleScrollOffset = start;
        String rotated = padded.substring(start) + padded.substring(0, start);
        return cachedTitle = truncate(client, rotated, width);
    }

    private void drawCover(GuiGraphicsExtractor graphics, int size) {
        UiShape.rounded(graphics, 0, 0, size, size, styledColor(0xFF23202F), Math.min(7, cornerRadius()));
        if (hasArtwork) {
            graphics.blit(
                    RenderPipelines.GUI_TEXTURED,
                    ARTWORK_TEXTURE,
                    0,
                    0,
                    0.0F,
                    0.0F,
                    size,
                    size,
                    size,
                    size,
                    styledColor(0xFFFFFFFF)
            );
            return;
        }
        int center = size / 2;
        graphics.fill(center - 9, center - 2, center - 6, center + 5, styledColor(UiTheme.ACCENT));
        graphics.fill(center - 3, center - 7, center, center + 5, styledColor(UiTheme.ACCENT));
        graphics.fill(center + 3, center - 4, center + 6, center + 5, styledColor(UiTheme.ACCENT));
    }

    private void drawProgress(
            Minecraft client,
            GuiGraphicsExtractor graphics,
            MediaState state,
            int x,
            int width
    ) {
        int barY = 44;
        graphics.fill(x, barY, x + width, barY + 3, styledColor(0xFF393746));
        if (state.active() && state.durationMs() > 0) {
            double progress = Math.min(1.0, (double) state.positionMs() / state.durationMs());
            graphics.fill(x, barY, x + (int) Math.round(width * progress), barY + 3,
                    styledColor(progressColor.value()));
        }
        refreshTimes(state);
        HudDrawing.drawText(this, client, graphics, cachedTimes, x, 51, artistColor.value(), false);
    }

    private void drawControls(
            Minecraft client,
            GuiGraphicsExtractor graphics,
            MediaState state,
            int x,
            int y
    ) {
        int buttonSize = layout.value() == Layout.FULL ? 26 : 20;
        int gap = 6;
        drawButton(graphics, x, y, buttonSize, buttonSize, "<<");
        drawButton(graphics, x + buttonSize + gap, y, buttonSize + 4, buttonSize,
                state.isPlaying() ? "||" : ">");
        drawButton(graphics, x + buttonSize * 2 + gap * 2 + 4, y, buttonSize, buttonSize, ">>");
    }

    private void drawButton(
            GuiGraphicsExtractor graphics,
            int x,
            int y,
            int width,
            int height,
            String label
    ) {
        UiShape.rounded(graphics, x, y, x + width, y + height,
                styledColor(0xCC282632), Math.min(6, cornerRadius()));
        HudDrawing.drawCenteredText(this, Minecraft.getInstance(), graphics, label,
                x + width / 2, y + 6, titleColor.value());
    }

    private void updateArtwork(Minecraft client, MediaState state) {
        if (!state.active()) {
            if (!loadedArtworkKey.isEmpty()) {
                client.getTextureManager().release(ARTWORK_TEXTURE);
            }
            loadedArtworkKey = "";
            hasArtwork = false;
            return;
        }
        if (state.artworkKey().equals(loadedArtworkKey)) {
            return;
        }
        loadedArtworkKey = state.artworkKey();
        hasArtwork = false;
        client.getTextureManager().release(ARTWORK_TEXTURE);
        if (state.artworkBase64() == null || state.artworkBase64().isBlank()) {
            return;
        }
        try {
            byte[] imageBytes = Base64.getDecoder().decode(state.artworkBase64());
            NativeImage image = NativeImage.read(new ByteArrayInputStream(imageBytes));
            client.getTextureManager().register(
                    ARTWORK_TEXTURE,
                    new DynamicTexture(() -> "HTR media artwork", image)
            );
            hasArtwork = true;
        } catch (IllegalArgumentException | IOException error) {
            LOGGER.warn("Could not decode current media artwork.", error);
        }
    }

    private static String truncate(Minecraft client, String text, int maxWidth) {
        return client.font.plainSubstrByWidth(text, Math.max(1, maxWidth));
    }

    private static String nonBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private String displayTitle(Minecraft client, MediaState state, int textWidth) {
        String raw = state.active() ? nonBlank(state.title(), "Unknown track") : "Nothing playing";
        boolean needsRefresh = state != cachedState
                || textWidth != cachedTextWidth
                || layout.value().ordinal() != cachedLayout
                || scrollTitle.value() != cachedScrollTitle;
        if (needsRefresh) {
            cachedState = state;
            cachedTextWidth = textWidth;
            cachedLayout = layout.value().ordinal();
            cachedScrollTitle = scrollTitle.value();
            cachedTitle = truncate(client, raw, textWidth);
            titleScrollOffset = -1;
        }
        return cachedScrollTitle ? scrollingTitle(raw, textWidth) : cachedTitle;
    }

    private void refreshDetails(Minecraft client, MediaState state, int textWidth, boolean source) {
        String error = bridge.lastError();
        boolean detailsChanged = state != cachedState
                || textWidth != cachedTextWidth
                || layout.value().ordinal() != cachedLayout
                || !error.equals(cachedError)
                || showArtist.value() != cachedShowArtist;
        if (!detailsChanged && (!source || !cachedSourceDetails.isEmpty())) {
            return;
        }
        cachedError = error;
        cachedShowArtist = showArtist.value();
        String subtitle = state.active() ? nonBlank(state.artist(), "Unknown artist")
                : error.isEmpty() ? "Windows media session" : "Media controls unavailable";
        cachedSubtitle = truncate(client, subtitle, textWidth);
        cachedSourceDetails = truncate(client,
                PerformanceFormatting.joinNonBlank(
                        nonBlank(state.album(), ""),
                        nonBlank(state.sourceName(), "Windows media session"),
                        " · "),
                textWidth);
    }

    private void refreshTimes(MediaState state) {
        long positionSecond = Math.max(0, state.positionMs()) / 1_000;
        long durationSecond = Math.max(0, state.durationMs()) / 1_000;
        if (state.active() == cachedTimesActive
                && positionSecond == cachedPositionSecond
                && durationSecond == cachedDurationSecond) {
            return;
        }
        cachedTimesActive = state.active();
        cachedPositionSecond = positionSecond;
        cachedDurationSecond = durationSecond;
        cachedTimes = state.active()
                ? positionTime.milliseconds(state.positionMs()) + " / "
                        + durationTime.milliseconds(state.durationMs())
                : "--:-- / --:--";
    }

    public enum Layout {
        COMPACT,
        FULL
    }
}
