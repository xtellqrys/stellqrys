package com.tanlauncher.tansclient.modules.utility;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ZoomModuleTest {
    @Test
    void easesInAndOutAndResetsWhenDisabled() {
        ZoomModule module = new ZoomModule();
        module.setEnabled(true);

        assertEquals(1.0f, module.updateZoom(true, 1_000), 0.001f);
        assertEquals(2.5f, module.updateZoom(true, 1_080), 0.001f);
        assertEquals(1.75f, module.updateZoom(false, 1_160), 0.001f);

        module.setEnabled(false);
        assertEquals(1.0f, module.multiplier(), 0.001f);
    }
}
