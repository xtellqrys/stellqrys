package com.tanlauncher.tansclient.ui;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiFontResourceTest {
    @Test
    void interDefinitionUsesPackagedFontAndUnicodeFallbacks() throws Exception {
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/inter.json")) {
            JsonObject definition = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray providers = definition.getAsJsonArray("providers");

            assertEquals("tansclient:roboto-medium.ttf",
                    providers.get(0).getAsJsonObject().get("file").getAsString());
            assertEquals("tansclient:inter/intervariable.ttf",
                    providers.get(1).getAsJsonObject().get("file").getAsString());
            assertEquals("minecraft:default",
                    providers.get(2).getAsJsonObject().get("id").getAsString());
            assertEquals("minecraft:uniform",
                    providers.get(3).getAsJsonObject().get("id").getAsString());
        }
    }

    @Test
    void displayFontUsesHighResolutionPackagedInter() throws Exception {
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/inter-display.json")) {
            JsonObject definition = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray providers = definition.getAsJsonArray("providers");

            assertEquals("tansclient:roboto-medium.ttf",
                    providers.get(0).getAsJsonObject().get("file").getAsString());
            assertEquals(40.0, providers.get(0).getAsJsonObject().get("size").getAsDouble());
            assertEquals("tansclient:inter/intervariable.ttf",
                    providers.get(1).getAsJsonObject().get("file").getAsString());
            assertEquals(40.0, providers.get(1).getAsJsonObject().get("size").getAsDouble());
            assertEquals("minecraft:default",
                    providers.get(2).getAsJsonObject().get("id").getAsString());
            assertEquals("minecraft:uniform",
                    providers.get(3).getAsJsonObject().get("id").getAsString());
        }
    }

    @Test
    void buttonFontUsesPackagedRobotoMediumAtTheConfiguredSize() throws Exception {
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/button.json")) {
            JsonObject definition = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray providers = definition.getAsJsonArray("providers");
            JsonObject provider = providers.get(0).getAsJsonObject();

            assertEquals("ttf", provider.get("type").getAsString());
            assertEquals("tansclient:roboto-medium.ttf", provider.get("file").getAsString());
            assertEquals(UiButtonRenderer.BUTTON_FONT_SIZE, provider.get("size").getAsDouble());
            assertEquals(8.0, provider.get("oversample").getAsDouble());
            assertEquals(0.0, provider.getAsJsonArray("shift").get(0).getAsDouble());
            assertEquals(0.0, provider.getAsJsonArray("shift").get(1).getAsDouble());
            assertEquals("reference", providers.get(1).getAsJsonObject().get("type").getAsString());
            assertEquals("minecraft:default",
                    providers.get(1).getAsJsonObject().get("id").getAsString());
            assertEquals("minecraft:uniform",
                    providers.get(2).getAsJsonObject().get("id").getAsString());
        }
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/roboto-medium.ttf")) {
            assertTrue(stream != null, "Roboto Medium must be packaged for button labels");
            Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
            assertEquals(-1, font.canDisplayUpTo("SINGLEPLAYER MULTIPLAYER OPTIONS QUIT GAME"));
        }
    }

    @Test
    void packagedInterContainsCommonLauncherGlyphs() throws Exception {
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/inter/intervariable.ttf")) {
            assertTrue(stream != null, "Inter font must be packaged as a classpath resource");
            Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
            assertEquals(-1, font.canDisplayUpTo("HTR Launcher .gg/htrdx 0123456789 AaZz?!-"));
        }
    }

    @Test
    void frakturLogoFontUsesPackagedUnifrakturAndFallback() throws Exception {
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/fraktur.json")) {
            JsonObject definition = JsonParser.parseReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray providers = definition.getAsJsonArray("providers");

            assertEquals("tansclient:fraktur/unifrakturmaguntia-book.ttf",
                    providers.get(0).getAsJsonObject().get("file").getAsString());
            assertEquals("minecraft:default",
                    providers.get(1).getAsJsonObject().get("id").getAsString());
        }
        try (InputStream stream = UiFontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/fraktur/unifrakturmaguntia-book.ttf")) {
            assertTrue(stream != null, "Fraktur font must be packaged for the title wordmark");
            Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
            assertEquals(-1, font.canDisplayUpTo(".gg/htrdx"));
        }
    }
}
