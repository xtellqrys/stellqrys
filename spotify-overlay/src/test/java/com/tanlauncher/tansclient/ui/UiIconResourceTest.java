package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiIconResourceTest {
    private static final List<String> MODULE_IDS = List.of(
            "fps", "clock", "memory", "armor-status", "cps", "key-strokes", "coordinates",
            "day-counter", "direction-hud", "waypoints", "potion-effects", "potion-counter",
            "item-counter", "ping", "media-player", "server-address", "reach-display",
            "combo-counter", "cooldowns", "scoreboard", "titles", "attack-indicator",
            "view-angles", "saturation", "crosshair", "hit-color", "particle-changer",
            "time-changer", "toggle-sneak-sprint", "zoom", "tab-editor", "chat", "nick-hider",
            "custom-skies", "nametags", "fullbright", "low-fire", "screenshot-helper",
            "performance-preset", "freelook", "hit-animation", "cursor-scroll"
    );

    @Test
    void everyRegisteredModuleHasAnIconAndUnknownIdsUseFallback() {
        for (String id : MODULE_IDS) {
            assertTrue(IconTexture.hasModuleIcon(id), id);
        }
        assertFalse(IconTexture.hasModuleIcon("future-module"));
        assertEquals(42, IconTexture.moduleIconIndex("future-module"));
    }

    @Test
    void bothBundledIconAtlasesHaveTheExpectedGridDimensions() throws Exception {
        assertAtlasSize("module-icons-24.png", 192, 144);
        assertAtlasSize("module-icons-48.png", 384, 288);
    }

    private static void assertAtlasSize(String name, int width, int height) throws Exception {
        try (InputStream stream = UiIconResourceTest.class.getResourceAsStream(
                "/assets/tansclient/textures/gui/" + name)) {
            assertNotNull(stream, name + " must be bundled");
            var image = ImageIO.read(stream);
            assertNotNull(image, name + " must be a readable PNG");
            assertEquals(width, image.getWidth());
            assertEquals(height, image.getHeight());
            int cellSize = width / 8;
            int starX = (44 % 8) * cellSize + cellSize / 2;
            int starY = (44 / 8) * cellSize + cellSize / 2;
            assertTrue((image.getRGB(starX, starY) >>> 24) > 0, "filled favorite star must be present");
            int outlineLeft = (43 % 8) * cellSize;
            int outlineTop = (43 / 8) * cellSize;
            boolean hasOutlineStarPixels = false;
            for (int y = outlineTop; y < outlineTop + cellSize && !hasOutlineStarPixels; y++) {
                for (int x = outlineLeft; x < outlineLeft + cellSize; x++) {
                    if ((image.getRGB(x, y) >>> 24) > 0) {
                        hasOutlineStarPixels = true;
                        break;
                    }
                }
            }
            assertTrue(hasOutlineStarPixels, "outline favorite star must be present");
        }
    }
}
