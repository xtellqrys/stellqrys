package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuPanelLayoutTest {
    private static final int[][] RESOLUTIONS = {
            {854, 480}, {1280, 720}, {1920, 1080}, {1524, 802}, {3840, 2160}
    };

    @Test
    void pauseMenuUsesVanillaTopPositionAndStaysAboveTheFooter() {
        int fontHeight = 9;
        int footerHeight = fontHeight + 4;

        for (int screenHeight : new int[]{192, 240, 302, 480, 720}) {
            int buttonHeight = Math.max(10, Math.min(20, (screenHeight - 70) / 7));
            int gap = Math.min(4, Math.max(1, screenHeight / 90));
            int menuTop = HtrPauseScreen.menuTop(
                    screenHeight, fontHeight, buttonHeight, gap);
            int groupBottom = menuTop + buttonHeight * 6 + gap * 5;
            int maximumTop = Math.max(0, screenHeight - footerHeight
                    - buttonHeight * 6 - gap * 5);

            assertTrue(menuTop - fontHeight - gap >= 0);
            assertTrue(groupBottom <= screenHeight - footerHeight);
            assertEquals(Math.min(screenHeight / 4 + 48, maximumTop), menuTop);
        }
    }

    @Test
    void libraryAndOptionsShareAContainedMenuViewportAtCommonScales() {
        assertEquals(UiMetrics.MENU_VIRTUAL_WIDTH, 960);
        assertEquals(UiMetrics.MENU_VIRTUAL_HEIGHT, 540);

        for (int[] resolution : RESOLUTIONS) {
            for (int guiScale : new int[]{1, 2, 3, 4, 5,
                    autoGuiScale(resolution[0], resolution[1])}) {
                int viewportWidth = ceilDivide(resolution[0], guiScale);
                int viewportHeight = ceilDivide(resolution[1], guiScale);
                float scale = UiMetrics.viewportScale(
                        UiMetrics.VIRTUAL_WIDTH, UiMetrics.VIRTUAL_HEIGHT,
                        viewportWidth, viewportHeight);
                double panelWidth = UiMetrics.MENU_VIRTUAL_WIDTH * scale;
                double panelHeight = UiMetrics.MENU_VIRTUAL_HEIGHT * scale;
                double left = (viewportWidth - panelWidth) / 2.0;
                double top = (viewportHeight - panelHeight) / 2.0;

                assertTrue(scale > 0.0F, "menu scale must remain positive");
                assertTrue(left >= 0.0 && left + panelWidth <= viewportWidth + 0.001,
                        "menu panel must fit viewport width");
                assertTrue(top >= 0.0 && top + panelHeight <= viewportHeight + 0.001,
                        "menu panel must fit viewport height");
                assertEquals(0.0, left * 2 + panelWidth - viewportWidth, 0.001,
                        "menu panel must remain centered horizontally");
                assertEquals(0.0, top * 2 + panelHeight - viewportHeight, 0.001,
                        "menu panel must remain centered vertically");
                assertEquals(1.0, UiMetrics.MENU_VIRTUAL_WIDTH
                        / (double) UiMetrics.VIRTUAL_WIDTH, 0.001);
                assertEquals(1.0, UiMetrics.MENU_VIRTUAL_HEIGHT
                        / (double) UiMetrics.VIRTUAL_HEIGHT, 0.001);
            }
        }
    }

    private static int autoGuiScale(int width, int height) {
        int scale = 1;
        while (scale < 5 && width / (scale + 1) >= 320 && height / (scale + 1) >= 240) {
            scale++;
        }
        return scale;
    }

    private static int ceilDivide(int value, int divisor) {
        return (value + divisor - 1) / divisor;
    }
}
