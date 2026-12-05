package com.tanlauncher.tansclient.modules.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ComboCounterModuleTest {
    @Test
    void countsOnlyConsecutiveHitsOnTheSameTargetWithinTimeout() {
        ComboCounterModule module = new ComboCounterModule();
        module.setEnabled(true);

        module.recordConfirmedHit(7, 1_000);
        module.recordConfirmedHit(7, 2_000);
        assertEquals(2, module.comboCount(2_000));

        module.recordConfirmedHit(8, 2_100);
        assertEquals(1, module.comboCount(2_100));

        module.recordConfirmedHit(8, 4_101);
        assertEquals(1, module.comboCount(4_101));
    }

    @Test
    void disablingModuleClearsTheCombo() {
        ComboCounterModule module = new ComboCounterModule();
        module.setEnabled(true);
        module.recordConfirmedHit(7, 1_000);
        module.setEnabled(false);

        assertEquals(0, module.comboCount(1_100));
    }
}
