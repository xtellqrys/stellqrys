package com.tanlauncher.tansclient.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

class PerformanceFormattingTest {
    @Test
    void coordinateFormattingPreservesDisplayedPrecision() {
        assertEquals("12", PerformanceFormatting.coordinate(12.49, 0));
        assertEquals("-1.2", PerformanceFormatting.coordinate(-1.24, 1));
        assertEquals("0.13", PerformanceFormatting.coordinate(0.125, 2));
        assertEquals("7.000", PerformanceFormatting.coordinate(7, 3));
    }

    @Test
    void durationFormattingClampsAndPreservesMinutesBeyondAnHour() {
        assertEquals("0:00", PerformanceFormatting.minutesSeconds(-1));
        assertEquals("62:05", PerformanceFormatting.minutesSeconds(3_725));
        assertEquals("1:15", PerformanceFormatting.durationTicks(1_500));
    }

    @Test
    void joiningNonBlankMediaDetailsPreservesPreviousOutput() {
        assertEquals("Album · Source", PerformanceFormatting.joinNonBlank("Album", "Source", " · "));
        assertEquals("Source", PerformanceFormatting.joinNonBlank("", "Source", " · "));
        assertEquals("Album", PerformanceFormatting.joinNonBlank("Album", "", " · "));
        assertEquals("", PerformanceFormatting.joinNonBlank("", "", " · "));
    }

    @Test
    void cachedTimesReuseStringsUntilTheDisplayedSecondChanges() {
        CachedTimeText cache = new CachedTimeText();
        String first = cache.milliseconds(12_100);
        String same = cache.milliseconds(12_999);
        String changed = cache.milliseconds(13_000);

        assertSame(first, same);
        assertNotSame(first, changed);
        assertEquals("0:12", first);
        assertEquals("0:13", changed);
    }
}
