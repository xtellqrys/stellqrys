package com.tanlauncher.tansclient.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

public final class UiMetrics {
    public static final int VIRTUAL_WIDTH = 960;
    public static final int VIRTUAL_HEIGHT = 540;
    public static final int MENU_VIRTUAL_WIDTH = VIRTUAL_WIDTH;
    public static final int MENU_VIRTUAL_HEIGHT = VIRTUAL_HEIGHT;
    public static final int PANEL_MARGIN = 16;
    public static final int PANEL_CORNER_RADIUS = 16;
    public static final int CONTROL_HEIGHT = 20;
    public static final int SMALL_CONTROL_HEIGHT = 18;
    public static final int BUTTON_CORNER_RADIUS = 4;
    public static final float BUTTON_FONT_SIZE = 8.5F;
    public static final int BUTTON_LABEL_TRACKING = 1;
    public static final int RADIUS_SMALL = 4;
    public static final int RADIUS_LARGE = 12;
    public static final int RADIUS_PANEL = 16;
    public static final int ICON_SMALL = 14;
    public static final int ICON_MEDIUM = 24;
    public static final int ICON_LARGE = 36;
    public static final int FONT_DISPLAY = 40;
    public static final int FONT_PAGE_TITLE = 28;
    public static final int FONT_TITLE = 16;
    public static final int FONT_HEADING = 20;
    public static final int FONT_BODY = 14;
    public static final int FONT_CAPTION = 12;
    public static final int FONT_SMALL = 11;
    public static final int SPACE_1 = 4;
    public static final int SPACE_2 = 8;
    public static final int SPACE_3 = 12;
    public static final int SPACE_4 = 16;
    public static final int SPACE_5 = 24;
    public static final int SPACE_6 = 32;
    public static final int SPACE_7 = 48;
    public static final int CARD_MIN_HEIGHT = 88;
    public static final int CARD_MAX_HEIGHT = 96;
    public static final int CARD_DESCRIPTION_LINES = 2;
    public static final int CARD_SCROLLBAR_WIDTH = 4;
    public static final int TEXT_MINIMUM_SCALE_PERCENT = 80;

    private UiMetrics() {}

    public static void setVirtualViewport(Screen screen) {
        screen.width = VIRTUAL_WIDTH;
        screen.height = VIRTUAL_HEIGHT;
    }

    public static void setMenuViewport(Screen screen) {
        screen.width = MENU_VIRTUAL_WIDTH;
        screen.height = MENU_VIRTUAL_HEIGHT;
    }

    public static float viewportScale(int virtualWidth, int virtualHeight, int width, int height) {
        if (virtualWidth <= 0 || virtualHeight <= 0 || width <= 0 || height <= 0) {
            return 0.0F;
        }
        return Math.min(2.0F, Math.min(width / (float) virtualWidth, height / (float) virtualHeight));
    }

    public static double toVirtualCoordinate(
            double coordinate,
            int viewportSize,
            int virtualSize,
            float scale
    ) {
        return virtualSize / 2.0 + (coordinate - viewportSize / 2.0) / scale;
    }

    public static float viewportScale() {
        Minecraft client = Minecraft.getInstance();
        return viewportScale(
                VIRTUAL_WIDTH,
                VIRTUAL_HEIGHT,
                client.getWindow().getGuiScaledWidth(),
                client.getWindow().getGuiScaledHeight()
        );
    }
}
