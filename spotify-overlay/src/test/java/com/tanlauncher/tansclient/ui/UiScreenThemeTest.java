package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiScreenThemeTest {
    @Test
    void blurCanOnlyBeClaimedOncePerRenderFrame() {
        UiScreenTheme.beginFrame();
        assertTrue(UiScreenTheme.claimBlurForCurrentFrame());
        assertFalse(UiScreenTheme.claimBlurForCurrentFrame());

        UiScreenTheme.beginFrame();
        assertTrue(UiScreenTheme.claimBlurForCurrentFrame());
    }
}
