package com.tanlauncher.tansclient.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThemeEditorValuesTest {
    @Test
    void changingSurfaceSettingsPreservesTheExistingGradient() {
        ThemeConfig original = ThemeConfig.defaults();
        ThemeConfig updated = original.withThemeEditorValues(
                original.accentColor(), original.gradientStartColor(), original.gradientEndColor(),
                75, 15);

        assertEquals(original.gradientStartColor(), updated.gradientStartColor());
        assertEquals(original.gradientMiddleColor(), updated.gradientMiddleColor());
        assertEquals(original.gradientEndColor(), updated.gradientEndColor());
        assertEquals(75, updated.designTokens().glass().surfaceOpacity());
        assertEquals(15, updated.cornerRadius());
    }
}
