package com.tanlauncher.tansclient.mixin;

import com.mojang.blaze3d.shaders.ShaderType;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.BackgroundManager;
import com.tanlauncher.tansclient.ui.UiShape;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.util.LoadingTracker;
import com.tanlauncher.tansclient.util.WorldLeaveDiagnostics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
    @Unique
    private static final Logger HTR_LOGGER = LoggerFactory.getLogger("tansclient");
    @Shadow
    @Final
    private ReloadInstance reload;
    @Unique
    private long htr$openedAt;
    @Unique
    private long htr$lastFrameAt;
    @Unique
    private float htr$displayedProgress;
    @Unique
    private boolean htr$renderFailed;
    @Unique
    private boolean htr$diagnosticsStarted;
    @Unique
    private boolean htr$diagnosticsFinished;
    @Unique
    private long htr$diagnosticReloadId;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void htr$renderLoadingOverlay(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        if (!htr$diagnosticsStarted) {
            htr$diagnosticsStarted = true;
            htr$diagnosticReloadId = WorldLeaveDiagnostics.resourceReloadStarted();
        }
        if (reload.isDone()) {
            if (!htr$diagnosticsFinished) {
                htr$diagnosticsFinished = true;
                WorldLeaveDiagnostics.resourceReloadFinished(htr$diagnosticReloadId);
            }
            return;
        }
        if (htr$renderFailed || !TansClient.preferences().htrLoadingScreen().value()) {
            BackgroundManager.renderLoadingBackground(graphics, graphics.guiWidth(), graphics.guiHeight());
            return;
        }
        try {
            long now = System.nanoTime();
            if (htr$openedAt == 0) {
                htr$openedAt = now;
                htr$displayedProgress = Math.max(0.0F, Math.min(1.0F, reload.getActualProgress()));
            }
            float realProgress = Math.max(0.0F, Math.min(1.0F, reload.getActualProgress()));
            LoadingTracker.updateResourceReload(realProgress);

            double elapsed = htr$lastFrameAt == 0
                    ? 1.0 / 60.0
                    : Math.min(0.05, (now - htr$lastFrameAt) / 1_000_000_000.0);
            htr$lastFrameAt = now;
            boolean reduceMotion = UiTheme.REDUCE_MOTION;
            if (reduceMotion) {
                htr$displayedProgress = realProgress;
            } else {
                float easing = (float) (1.0 - Math.exp(-12.0 * elapsed));
                htr$displayedProgress += (realProgress - htr$displayedProgress) * easing;
            }

            int width = graphics.guiWidth();
            int height = graphics.guiHeight();
            int panelWidth = Math.max(1, Math.min(360, width - 24));
            int panelHeight = Math.max(1, Math.min(120, height - 24));
            int left = (width - panelWidth) / 2;
            int top = (height - panelHeight) / 2;
            int fade = reduceMotion
                    ? 255
                    : (int) Math.round(255.0 * Math.min(1.0, (now - htr$openedAt) / 200_000_000.0));

            BackgroundManager.renderLoadingBackground(graphics, width, height);
            if (fade < 255) {
                graphics.fill(0, 0, width, height, UiTheme.withAlpha(UiTheme.BG, 255 - fade));
            }
            UiShape.rounded(graphics, left, top, left + panelWidth, top + panelHeight,
                    UiTheme.withAlpha(UiTheme.PANEL, fade), UiTheme.RADIUS_PANEL);
            LoadingTracker.Snapshot snapshot = LoadingTracker.snapshot();
            if (htr$textShadersReady()) {
                Font font = Minecraft.getInstance().font;
                graphics.centeredText(font, UiTheme.text("HTR CLIENT"),
                        width / 2, top + 16, UiTheme.withAlpha(UiTheme.TEXT, fade));
                graphics.text(font, UiTheme.text(snapshot.stage()), left + 24, top + 43,
                        UiTheme.withAlpha(UiTheme.TEXT, fade));
                if (!reduceMotion) {
                    drawPulsingDots(graphics, left + panelWidth - 37, top + 44, now, fade);
                }
                if (!snapshot.detail().isBlank()) {
                    graphics.text(font, UiTheme.text(snapshot.detail()), left + 24, top + 59,
                            UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, fade));
                }
            }

            int barLeft = left + 24;
            int barTop = top + panelHeight - 24;
            int barWidth = Math.max(1, panelWidth - 48);
            graphics.fill(barLeft, barTop, barLeft + barWidth, barTop + 4,
                    UiTheme.withAlpha(UiTheme.CARD, fade));
            int filledWidth = (int) Math.round(barWidth * htr$displayedProgress);
            if (filledWidth > 0) {
                graphics.fill(barLeft, barTop, barLeft + filledWidth, barTop + 4,
                        UiTheme.withAlpha(UiTheme.ACCENT, fade));
            }
            if (!reduceMotion && filledWidth > 0 && filledWidth < barWidth) {
                int shimmerX = barLeft + (int) ((now / 4_000_000L) % barWidth);
                graphics.fill(shimmerX, barTop, Math.min(barLeft + barWidth, shimmerX + 12), barTop + 4,
                        UiTheme.withAlpha(0x99FFFFFF, fade));
            }
            callbackInfo.cancel();
        } catch (RuntimeException error) {
            htr$renderFailed = true;
            HTR_LOGGER.error("HTR loading overlay failed; falling back to Minecraft's loading screen.", error);
        }
    }

    @Redirect(
            method = "extractRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"
            )
    )
    private void htr$replaceVanillaBackgroundFill(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int color
    ) {
        if (htr$renderFailed || !TansClient.preferences().htrLoadingScreen().value()) {
            BackgroundManager.renderLoadingBackground(graphics, graphics.guiWidth(), graphics.guiHeight());
        } else {
            graphics.fill(left, top, right, bottom, color);
        }
    }

    @Unique
    private static boolean htr$textShadersReady() {
        var shaderManager = Minecraft.getInstance().getShaderManager();
        Identifier textShader = Identifier.withDefaultNamespace("core/text");
        return shaderManager.getShader(textShader, ShaderType.VERTEX) != null
                && shaderManager.getShader(textShader, ShaderType.FRAGMENT) != null;
    }

    @Unique
    private static void drawPulsingDots(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            long now,
            int fade
    ) {
        for (int index = 0; index < 3; index++) {
            long phase = (now / 160_000_000L + index) % 3;
            int y = top + (phase == 0 ? 0 : 2);
            graphics.fill(left + index * 6, y, left + index * 6 + 3, y + 3,
                    UiTheme.withAlpha(UiTheme.ACCENT, fade));
        }
    }
}
