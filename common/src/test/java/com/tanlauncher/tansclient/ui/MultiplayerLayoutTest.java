package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiplayerLayoutTest {
    @Test
    void keepsSearchListAndActionsSeparatedAtCommonGuiScales() {
        int[][] resolutions = {
                {1920, 1080},
                {1280, 720},
                {854, 480},
                {1524, 802}
        };

        for (int[] resolution : resolutions) {
            for (int scale = 1; scale <= 5; scale++) {
                int width = (resolution[0] + scale - 1) / scale;
                int height = (resolution[1] + scale - 1) / scale;
                MultiplayerLayout.Layout layout = MultiplayerLayout.calculate(width, height, 8);
                String viewport = width + "x" + height + " at scale " + scale;
                assertTrue(layout.searchTop() + layout.searchHeight() * 2 + 8 == layout.listTop(),
                        "header widgets overlap list at " + viewport);
                assertTrue(layout.listTop() + layout.listHeight() + 4 <= layout.footerTop(),
                        "list overlaps actions at " + viewport);
                assertTrue(layout.footerTop() + layout.rows() * layout.buttonHeight()
                                + Math.max(0, layout.rows() - 1) * layout.buttonGap() <= height - 8,
                        "actions exceed screen at " + viewport);
                assertTrue(layout.actionWidth() <= width);
                assertTrue(layout.columns() > 0);
                assertTrue(layout.buttonWidth() > 0);
                int actionLeft = (width - layout.actionWidth()) / 2;
                int actionRight = actionLeft + layout.columns() * layout.buttonWidth()
                        + (layout.columns() - 1) * layout.columnGap();
                assertTrue(actionLeft >= 0 && actionRight <= width,
                        "actions exceed horizontal bounds at " + viewport);
            }
        }
    }
}
