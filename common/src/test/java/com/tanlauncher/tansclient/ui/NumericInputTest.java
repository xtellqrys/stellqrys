package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NumericInputTest {
    @Test
    void acceptsCustomValuesAndPercentages() {
        assertEquals(1.23, NumericInput.parse(" 1.23 ", 0.5, 2.0, false));
        assertEquals(0.625, NumericInput.parse("62.5%", 0.35, 0.85, true));
        assertEquals(0.35, NumericInput.parse("35", 0.35, 0.85, true));
    }

    @Test
    void rejectsInvalidNonFiniteAndOutOfRangeValues() {
        for (String value : new String[]{"", "abc", "NaN", "Infinity", "34", "86"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> NumericInput.parse(value, 0.35, 0.85, true));
        }
    }

    @Test
    void parsesWholeThemeValuesAndRejectsFractionalOrOutOfRangeInput() {
        assertEquals(12, NumericInput.parseWholeNumber("12", 2, 20, false));
        assertEquals(82, NumericInput.parseWholeNumber("82%", 60, 100, true));
        for (String value : new String[]{"59%", "101", "82.5", "NaN", ""}) {
            assertThrows(IllegalArgumentException.class,
                    () -> NumericInput.parseWholeNumber(value, 60, 100, true));
        }
    }
}
