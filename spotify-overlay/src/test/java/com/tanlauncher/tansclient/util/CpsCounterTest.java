package com.tanlauncher.tansclient.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CpsCounterTest {
    @Test
    void countsClicksInsideTheRollingOneSecondWindow() {
        CpsCounter counter = new CpsCounter();
        counter.recordClick(100);
        counter.recordClick(500);
        counter.recordClick(1_099);

        assertEquals(3, counter.count(1_099));
        assertEquals(2, counter.count(1_100));
        assertEquals(0, counter.count(2_099));
    }
}
