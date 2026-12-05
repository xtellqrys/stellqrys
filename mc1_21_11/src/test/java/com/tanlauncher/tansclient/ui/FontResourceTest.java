package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.common.GlyphCoverage;
import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class FontResourceTest {
    @Test
    void bundledInterResourceFilesExist() {
        assertNotNull(FontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/inter.json"));
        assertNotNull(FontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/inter/intervariable.ttf"));
        assertNotNull(FontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/fraktur.json"));
        assertNotNull(FontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/fraktur/unifrakturmaguntia-book.ttf"));
    }

    @Test
    void bundledRobotoFontDrawsRequiredLauncherText() throws Exception {
        try (InputStream stream = FontResourceTest.class.getResourceAsStream(
                "/assets/tansclient/font/roboto-medium.ttf")) {
            assertNotNull(stream);
            Font font = Font.createFont(Font.TRUETYPE_FONT, stream);
            assertDoesNotThrow(() -> GlyphCoverage.requireDrawnGlyphs(
                    font, "HTR Launcher 0123456789 AaZz?!-"));
        }
    }
}
