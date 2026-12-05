package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class UiScreenTheme {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static long renderFrame;
    private static long blurredFrame = -1;
    private static boolean blurFailureLogged;
    private static boolean blurUnavailable;

    public static void beginFrame() {
        renderFrame++;
    }

    static boolean claimBlurForCurrentFrame() {
        if (blurredFrame == renderFrame) {
            return false;
        }
        blurredFrame = renderFrame;
        return true;
    }

    public static void applyBackground(GuiGraphicsExtractor graphics) {
        applyBackground(graphics, true);
    }

    public static void applyBackgroundAfterVanillaBackground(GuiGraphicsExtractor graphics) {
        applyBackground(graphics, false);
    }

    private static void applyBackground(GuiGraphicsExtractor graphics, boolean requestBlur) {
        Minecraft client = Minecraft.getInstance();
        Screen screen = MinecraftScreenAdapter.getScreen(client);
        if (screen instanceof ModuleMenuScreen || screen instanceof ModuleOptionsScreen) {
            if (requestBlur) {
                blurBackgroundIfEnabled(graphics);
            }
            return;
        }
        if (!UiButtonRenderer.supportsThemedScreenChrome(screen)) {
            return;
        }
        boolean htrClientUi = UiButtonRenderer.isHtrClientUi(screen);
        boolean optionsScreen = screen instanceof OptionsScreen;
        if (UiButtonRenderer.usesFlatMenuButtons(screen)) {
            if (requestBlur) {
                blurBackgroundIfEnabled(graphics);
            }
            int alpha = (int) Math.round(TansClient.preferences().menuOpacity().value() * 255);
            drawThemeBackground(graphics, 0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha);
            return;
        }
        if (!TansClient.preferences().vanillaUiEnabled().value() && !htrClientUi) {
            return;
        }
        if (requestBlur) {
            blurBackgroundIfEnabled(graphics);
        }
        double opacity = htrClientUi || optionsScreen
                ? TansClient.preferences().menuOpacity().value()
                : TansClient.preferences().vanillaUiOpacity().value();
        int alpha = (int) Math.round(opacity * 255);
        drawThemeBackground(graphics, 0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha);
    }

    public static void drawThemeBackground(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int alpha
    ) {
        if (TansClient.preferences().animatedBackground().value()) {
            UiShape.animatedThemeGradient(graphics, left, top, right, bottom, alpha);
        } else {
            UiShape.themeGradient(graphics, left, top, right, bottom, alpha);
        }
    }

    private static void blurBackgroundIfEnabled(GuiGraphicsExtractor graphics) {
        if (blurUnavailable || !UiTheme.BLUR_ENABLED || !TansClient.preferences().vanillaUiBlurEnabled().value()
                || !claimBlurForCurrentFrame()) {
            return;
        }
        try {
            graphics.blurBeforeThisStratum();
        } catch (IllegalStateException error) {
            if (!blurFailureLogged) {
                LOGGER.warn("Screen blur was unavailable for this frame; rendering without blur.", error);
                blurFailureLogged = true;
                blurUnavailable = true;
            }
        }
    }

    private UiScreenTheme() {}
}
