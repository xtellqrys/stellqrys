package com.tanlauncher.tansclient.modules.visual;

import org.junit.jupiter.api.Test;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CustomSkiesModuleTest {
    private static final CustomSkiesModule.Appearance DEFAULTS =
            new CustomSkiesModule.Appearance(0xFF123456, 0xFF654321, true, true, true, 1.0);

    @Test
    void parsesResourcePackDefinitionAndPreservesOmittedValues() throws Exception {
        CustomSkiesModule.Appearance appearance = CustomSkiesModule.parseDefinition(
                new StringReader("""
                        {
                          "skyColor": "#FFABCDEF",
                          "showMoon": false,
                          "celestialSize": 1.5
                        }
                        """),
                DEFAULTS
        );

        assertEquals(0xFFABCDEF, appearance.skyColor());
        assertEquals(DEFAULTS.cloudColor(), appearance.cloudColor());
        assertFalse(appearance.showMoon());
        assertEquals(DEFAULTS.showSun(), appearance.showSun());
        assertEquals(DEFAULTS.showStars(), appearance.showStars());
        assertEquals(1.5, appearance.celestialSize());
    }

    @Test
    void rejectsUnsupportedCelestialSize() {
        assertThrows(IllegalArgumentException.class, () -> CustomSkiesModule.parseDefinition(
                new StringReader("{\"celestialSize\": 2.1}"),
                DEFAULTS
        ));
    }
}
