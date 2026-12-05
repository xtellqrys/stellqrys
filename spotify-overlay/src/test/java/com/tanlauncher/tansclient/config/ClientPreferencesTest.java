package com.tanlauncher.tansclient.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientPreferencesTest {
    @Test
    void enablesLauncherThemeAndAnimatedMenuBackgroundByDefault() {
        ClientPreferences preferences = new ClientPreferences();

        assertTrue(preferences.vanillaUiEnabled().value());
        assertTrue(preferences.useLauncherTheme().value());
        assertTrue(preferences.animatedBackground().value());
    }
}
