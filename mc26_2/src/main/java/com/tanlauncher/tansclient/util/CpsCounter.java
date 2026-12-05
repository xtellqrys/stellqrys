package com.tanlauncher.tansclient.util;

import java.util.ArrayDeque;
import java.util.Deque;

public final class CpsCounter {
    private static final long WINDOW_MILLIS = 1_000L;
    private final Deque<Long> clickTimes = new ArrayDeque<>();

    public void recordClick(long timestampMillis) {
        clickTimes.addLast(timestampMillis);
        prune(timestampMillis);
    }

    public int count(long nowMillis) {
        prune(nowMillis);
        return clickTimes.size();
    }

    private void prune(long nowMillis) {
        while (!clickTimes.isEmpty() && nowMillis - clickTimes.peekFirst() >= WINDOW_MILLIS) {
            clickTimes.removeFirst();
        }
    }
}
