package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HtrPausePositionTest {
    @Test
    void pauseMenuIsCenteredAndAboveFooter() {
        int screenHeight = 519;
        int fontHeight = 9;
        int buttonHeight = 36;
        int gap = 4;
        int footerReserve = fontHeight + 16;
        int menuTop = HtrPauseScreen.menuTop(screenHeight, fontHeight, buttonHeight, gap);
        int groupBottom = menuTop + buttonHeight * 6 + gap * 5;

        assertTrue(menuTop >= 16);
        assertTrue(groupBottom <= screenHeight - footerReserve);
        assertEquals((Math.max(groupHeight(buttonHeight, gap),
                screenHeight - footerReserve) - groupHeight(buttonHeight, gap)) / 2,
                menuTop);
    }

    private static int groupHeight(int buttonHeight, int gap) {
        return buttonHeight * 6 + gap * 5;
    }
}
