package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiButtonRendererTest {
    @Test
    void buttonStateColorsAreOpaque() {
        int translucentBase = 0x80506070;

        assertEquals(0xFF, UiButtonRenderer.stateColor(translucentBase, true, false, false) >>> 24);
        assertEquals(0xFF, UiButtonRenderer.stateColor(translucentBase, true, true, false) >>> 24);
        assertEquals(0xFF, UiButtonRenderer.stateColor(translucentBase, true, true, true) >>> 24);
        assertEquals(0xFF, UiButtonRenderer.stateColor(translucentBase, false, false, false) >>> 24);
    }

    @Test
    void buttonFillChangesAsOneOpaqueColorForEachState() {
        int idle = UiButtonRenderer.buttonFillColor(true, false, false, 0.0F, 0);
        int hovered = UiButtonRenderer.buttonFillColor(true, false, false, 1.0F, 0);
        int pressed = UiButtonRenderer.buttonFillColor(true, false, true, 1.0F, 0);
        int disabled = UiButtonRenderer.buttonFillColor(false, false, false, 1.0F, 0);

        assertEquals(UiButtonRenderer.BUTTON_FILL, idle);
        assertEquals(UiButtonRenderer.BUTTON_FILL_HOVER, hovered);
        assertEquals(UiButtonRenderer.BUTTON_FILL_PRESSED, pressed);
        assertEquals(UiButtonRenderer.BUTTON_FILL_DISABLED, disabled);
        assertEquals(0xFF, idle >>> 24);
        assertNotEquals(idle, hovered);
    }

    @Test
    void selectedAndCustomFillsRemainSolidAndOpaque() {
        assertEquals(UiButtonRenderer.BUTTON_FILL_SELECTED,
                UiButtonRenderer.buttonFillColor(true, true, false, 0.0F, 0));
        assertEquals(UiButtonRenderer.BUTTON_FILL_SELECTED_HOVER,
                UiButtonRenderer.buttonFillColor(true, true, false, 1.0F, 0));
        assertEquals(0xFF13579B,
                UiButtonRenderer.buttonFillColor(true, false, false, 0.0F, 0xFF13579B));
    }

    @Test
    void buttonBorderChangesOnlyForEnabledHoverAndSelection() {
        int idle = UiButtonRenderer.buttonBorderColor(true, false, false, 0.0F);
        assertNotEquals(idle, UiButtonRenderer.buttonBorderColor(true, false, false, 1.0F));
        assertEquals(
                UiButtonRenderer.buttonBorderColor(false, false, false, 0.0F),
                UiButtonRenderer.buttonBorderColor(false, false, false, 1.0F));
        assertNotEquals(idle, UiButtonRenderer.buttonBorderColor(true, true, false, 0.0F));
    }

    @Test
    void roundedButtonHitAreaExcludesCornersButKeepsEdges() {
        assertFalse(UiButtonRenderer.containsRounded(0.1, 0.1, 0, 0, 20, 20));
        assertTrue(UiButtonRenderer.containsRounded(3.0, 3.0, 0, 0, 20, 20));
        assertTrue(UiButtonRenderer.containsRounded(10.0, 0.0, 0, 0, 20, 20));
    }

}
