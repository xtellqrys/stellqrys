package com.tanlauncher.tansclient.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ThemeConfigTest {
    @TempDir
    Path tempDirectory;

    @Test
    void loadsLauncherPaletteAndRadius() throws Exception {
        Path themeFile = tempDirectory.resolve("htr-theme.json");
        Files.writeString(themeFile, """
                {
                  "primaryColor": "#76D8BA",
                  "accentColor": "#92E7CE",
                  "backgroundColor": "#10191A",
                  "successColor": "#167347",
                  "dangerColor": "#B42332",
                  "cornerRadius": 14,
                  "gradientStart": "#10191A",
                  "gradientMiddle": "#76D8BA",
                  "gradientEnd": "#202F30",
                  "gradientAngle": 225,
                  "fontFamily": "minecraft:uniform",
                  "blurEnabled": false,
                  "reduceMotion": true,
                  "designTokens": {
                    "spacing": { "xs": 4 },
                    "typography": { "sizes": { "body": 14 } },
                    "radii": { "panel": 16 },
                    "glass": { "surfaceOpacity": 88, "blurRadius": 12 },
                    "motion": { "normal": 250 }
                  }
                }
                """);

        ThemeConfig theme = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));

        assertEquals(0xFF76D8BA, theme.primaryColor());
        assertEquals(0xFF92E7CE, theme.accentColor());
        assertEquals(0xFF10191A, theme.backgroundColor());
        assertEquals(0xFF167347, theme.successColor());
        assertEquals(0xFFB42332, theme.dangerColor());
        assertEquals(14, theme.cornerRadius());
        assertEquals(0xFF10191A, theme.gradientStartColor());
        assertEquals(0xFF76D8BA, theme.gradientMiddleColor());
        assertEquals(0xFF202F30, theme.gradientEndColor());
        assertEquals(225, theme.gradientAngle());
        assertEquals("minecraft:uniform", theme.fontFamily());
        assertEquals(false, theme.blurEnabled());
        assertEquals(true, theme.reduceMotion());
        assertEquals(4, theme.designTokens().spacing().xs());
        assertEquals(14, theme.designTokens().typography().sizes().body());
        assertEquals(16, theme.designTokens().radii().panel());
        assertEquals(88, theme.designTokens().glass().surfaceOpacity());
        assertEquals(12, theme.designTokens().glass().blurRadius());
        assertEquals(250, theme.designTokens().motion().normal());
    }

    @Test
    void fallsBackForInvalidColorAndRadius() throws Exception {
        Path themeFile = tempDirectory.resolve("htr-theme.json");
        Files.writeString(themeFile, """
                {
                  "primaryColor": "not-a-color",
                  "accentColor": "#92E7CE",
                  "backgroundColor": "#10191A",
                  "cornerRadius": 50,
                  "designTokens": { "glass": { "blurRadius": 100 } }
                }
                """);

        ThemeConfig theme = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));

        assertEquals(ThemeConfig.defaults().primaryColor(), theme.primaryColor());
        assertEquals(12, theme.cornerRadius());
        assertEquals(18, theme.designTokens().glass().blurRadius());
    }

    @Test
    void suppliesGradientDefaultsForExistingThemeFiles() throws Exception {
        Path themeFile = tempDirectory.resolve("htr-theme.json");
        Files.writeString(themeFile, """
                {
                  "primaryColor": "#76D8BA",
                  "accentColor": "#92E7CE",
                  "backgroundColor": "#10191A",
                  "cornerRadius": 12
                }
                """);

        ThemeConfig theme = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));

        assertEquals(0xFF10191A, theme.gradientStartColor());
        assertEquals(0xFF76D8BA, theme.gradientMiddleColor());
        assertEquals(135, theme.gradientAngle());
        assertEquals("tansclient:inter", theme.fontFamily());
        assertEquals(true, theme.blurEnabled());
        assertEquals(false, theme.reduceMotion());
        assertEquals(18, theme.designTokens().glass().blurRadius());
    }

    @Test
    void savesAndReloadsEditableThemeOverrides() throws Exception {
        Path themeFile = tempDirectory.resolve("config/tansclient/theme-override.json");
        ThemeConfig expected = new ThemeConfig(0xFF123456, 0xFFABCDEF, 0xFF090A0B, 18);

        expected.save(themeFile);

        ThemeConfig actual = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));
        assertEquals(expected, actual);
        assertEquals("custom", actual.presetId());
    }

    @Test
    void appliesAndPersistsThemePresets() throws Exception {
        Path themeFile = tempDirectory.resolve("theme-override.json");
        ThemeConfig ocean = ThemeConfig.defaults().withPreset("ocean");

        ocean.save(themeFile);

        ThemeConfig loaded = ThemeConfig.load(themeFile, LoggerFactory.getLogger(ThemeConfigTest.class));
        assertEquals("ocean", loaded.presetId());
        assertEquals(ThemeRegistry.preset("ocean").accent(), loaded.accentColor());
        assertEquals(ThemeRegistry.preset("ocean").gradientStart(), loaded.gradientStartColor());
        assertEquals(ThemeRegistry.preset("ocean").gradientEnd(), loaded.gradientEndColor());
    }

    @Test
    void customAccentUpdatesAccentAndGradientAndHsvConversion() {
        ThemeConfig custom = ThemeConfig.defaults().withCustomAccent(0xFF12ABEF);

        assertEquals("custom", custom.presetId());
        assertEquals(0xFF12ABEF, custom.accentColor());
        assertEquals(custom.accentColor(), custom.gradientMiddleColor());
        assertEquals(0xFFFF0000, ThemeRegistry.hsvToColor(0, 1, 1));
        assertEquals(0xFF00FF00, ThemeRegistry.hsvToColor(120, 1, 1));
        assertEquals(0xFF0000FF, ThemeRegistry.hsvToColor(240, 1, 1));
    }

    @Test
    void themeEditorValuesUpdateGradientOpacityAndRadiusWithinBounds() {
        ThemeConfig edited = ThemeConfig.defaults()
                .withThemeEditorValues(0x00123456, 0x00654321, 0x00010203, 140, 25);

        assertEquals("custom", edited.presetId());
        assertEquals(0xFF123456, edited.accentColor());
        assertEquals(0xFF654321, edited.gradientStartColor());
        assertEquals(0xFF010203, edited.gradientEndColor());
        assertEquals(20, edited.cornerRadius());
        assertEquals(20, edited.designTokens().radii().panel());
        assertEquals(100, edited.designTokens().glass().surfaceOpacity());
    }

    @Test
    void rejectsUnknownThemePresetIds() {
        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> ThemeConfig.defaults().withPreset("not-a-preset")
        );
    }
}
