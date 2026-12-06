package com.tanlauncher.tansclient.common;

import java.awt.Font;

public final class GlyphCoverage {
    private GlyphCoverage() {
    }

    public static void requireDrawnGlyphs(Font font, String text) {
        int unsupported = font.canDisplayUpTo(text);
        if (unsupported >= 0) {
            char character = text.charAt(unsupported);
            throw new IllegalArgumentException(
                    "Font cannot draw U+" + String.format("%04X", (int) character));
        }
    }

    public static boolean usesUnsupportedCharacter(String text) {
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character < 32 || character > 126) {
                return true;
            }
        }
        return false;
    }
}
