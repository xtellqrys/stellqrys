package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ColorPickerScreenTest {
    @Test
    void parsesRgbAndArgbHexColors() {
        assertEquals(0xFF123456, ColorPickerScreen.parseHexColor("#123456"));
        assertEquals(0x7F123456, ColorPickerScreen.parseHexColor("7F123456"));
    }

    @Test
    void rejectsMalformedHexColors() {
        assertThrows(IllegalArgumentException.class, () -> ColorPickerScreen.parseHexColor("#123"));
        assertThrows(IllegalArgumentException.class, () -> ColorPickerScreen.parseHexColor("#GGGGGG"));
    }
}
