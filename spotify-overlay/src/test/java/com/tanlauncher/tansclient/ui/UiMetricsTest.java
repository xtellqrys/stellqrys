package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiMetricsTest {
    private static final int[][] RESOLUTIONS = {
            {854, 480},
            {1280, 720},
            {1920, 1080},
            {1524, 802}
    };

    @Test
    void virtualCanvasFitsCommonResolutionsAndGuiScales() {
        for (int[] resolution : RESOLUTIONS) {
            for (int guiScale : new int[]{1, 2, 3, 4, 5, autoGuiScale(resolution[0], resolution[1])}) {
                int width = ceilDivide(resolution[0], guiScale);
                int height = ceilDivide(resolution[1], guiScale);
                float scale = UiMetrics.viewportScale(
                        UiMetrics.VIRTUAL_WIDTH, UiMetrics.VIRTUAL_HEIGHT, width, height);

                assertTrue(scale > 0.0F, "UI scale must be positive");
                assertTrue(scale <= 2.0F, "UI scale must respect the maximum");
                assertTrue(UiMetrics.VIRTUAL_WIDTH * scale <= width + 0.001F,
                        "virtual canvas must fit viewport width");
                assertTrue(UiMetrics.VIRTUAL_HEIGHT * scale <= height + 0.001F,
                        "virtual canvas must fit viewport height");
            }
        }
    }

    @Test
    void mouseCoordinatesRoundTripThroughTheVirtualViewport() {
        for (int[] resolution : RESOLUTIONS) {
            for (int guiScale : new int[]{1, 2, 3, 4, 5, autoGuiScale(resolution[0], resolution[1])}) {
                int width = ceilDivide(resolution[0], guiScale);
                int height = ceilDivide(resolution[1], guiScale);
                float scale = UiMetrics.viewportScale(
                        UiMetrics.VIRTUAL_WIDTH, UiMetrics.VIRTUAL_HEIGHT, width, height);
                double virtualX = UiMetrics.VIRTUAL_WIDTH * 0.37;
                double virtualY = UiMetrics.VIRTUAL_HEIGHT * 0.68;
                double screenX = width / 2.0 + (virtualX - UiMetrics.VIRTUAL_WIDTH / 2.0) * scale;
                double screenY = height / 2.0 + (virtualY - UiMetrics.VIRTUAL_HEIGHT / 2.0) * scale;

                assertEquals(virtualX, UiMetrics.toVirtualCoordinate(
                        screenX, width, UiMetrics.VIRTUAL_WIDTH, scale), 0.0001);
                assertEquals(virtualY, UiMetrics.toVirtualCoordinate(
                        screenY, height, UiMetrics.VIRTUAL_HEIGHT, scale), 0.0001);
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
