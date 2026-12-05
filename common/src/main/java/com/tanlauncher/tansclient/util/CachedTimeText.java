package com.tanlauncher.tansclient.util;

public final class CachedTimeText {
    private long cachedSeconds = Long.MIN_VALUE;
    private String cached = "--:--";

    public String milliseconds(long milliseconds) {
        return seconds(Math.max(0, milliseconds) / 1_000);
    }

    public String ticks(int ticks) {
        return seconds(Math.max(0, ticks) / 20L);
    }

    public String reset() {
        cachedSeconds = Long.MIN_VALUE;
        cached = "--:--";
        return cached;
    }

    private String seconds(long seconds) {
        if (seconds != cachedSeconds) {
            cachedSeconds = seconds;
            cached = PerformanceFormatting.minutesSeconds(seconds);
        }
        return cached;
    }
}
