package com.tanlauncher.tansclient.modules.visual;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeChangerModuleTest {
    @Test
    void targetTimeProducesExpectedAngularOffset() {
        TimeChangerModule module = new TimeChangerModule();

        assertEquals(0.0f, module.getAngularOffset(6_000, 0.0f), 0.00001f);
        assertEquals((float) (Math.PI / 2.0), module.getAngularOffset(0, 0.0f), 0.00001f);
    }

    @Test
    void timeWrapsAtTheEndOfTheDay() {
        TimeChangerModule module = new TimeChangerModule();

        assertEquals((float) (Math.PI / 2.0), module.getAngularOffset(24_000, 0.0f), 0.00001f);
    }
}
