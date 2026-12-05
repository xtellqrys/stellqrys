package com.tanlauncher.tansclient.util;

import java.util.Locale;

public final class PerformanceFormatting {
    private static final String[] DECIMAL_FORMATS = {"%.0f", "%.1f", "%.2f", "%.3f"};

    public static String coordinate(double value, int decimals) {
        if (decimals < 0 || decimals >= DECIMAL_FORMATS.length) {
            throw new IllegalArgumentException("Coordinate precision must be between 0 and 3.");
        }
        return String.format(Locale.ROOT, DECIMAL_FORMATS[decimals], value);
    }

    public static String minutesSeconds(long seconds) {
        long safeSeconds = Math.max(0, seconds);
        return safeSeconds / 60 + ":" + twoDigits(safeSeconds % 60);
    }

    public static String durationTicks(int ticks) {
        return minutesSeconds(Math.max(0, ticks) / 20L);
    }

    public static String joinNonBlank(String first, String second, String separator) {
        boolean firstBlank = first == null || first.isBlank();
        boolean secondBlank = second == null || second.isBlank();
        if (firstBlank) {
            return secondBlank ? "" : second;
        }
        return secondBlank ? first : first + separator + second;
    }

    private static String twoDigits(long value) {
        return value < 10 ? "0" + value : Long.toString(value);
    }

    private PerformanceFormatting() {}
}
