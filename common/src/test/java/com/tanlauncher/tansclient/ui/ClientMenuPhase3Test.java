package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientMenuPhase3Test {
    @Test
    void sidebarAndModChipLabelsAreStable() {
        assertEquals(List.of(
                "Edit HUD", "Mods", "Profiles", "Keybinds",
                "Themes", "Preferences", "Changelog", "Credits"
        ), ClientMenuPhase3.SIDEBAR_LABELS);
        assertEquals(List.of(
                "All", "Favorites", "Performance", "Visuals",
                "HUD", "Utility",                 "Quality", "Other"
        ), ClientMenuPhase3.MODULE_FILTER_LABELS);
    }

    @Test
    void filtersMapExistingCategoriesAndSpecialCases() {
        assertTrue(ClientMenuPhase3.matchesFilter(
                "HUD", "SERVER", "server-address", false, false));
        assertTrue(ClientMenuPhase3.matchesFilter(
                "Performance", "VISUAL", "particle-changer", false, false));
        assertTrue(ClientMenuPhase3.matchesFilter(
                "Quality of Life", "MECHANIC", "toggle-sneak-sprint", false, false));
        assertTrue(ClientMenuPhase3.matchesFilter(
                "Favorites", "UTILITY", "zoom", true, false));
        assertTrue(ClientMenuPhase3.matchesFilter(
                "Other", "COMBAT", "hitbox", false, true));
        assertFalse(ClientMenuPhase3.matchesFilter(
                "Visuals", "UTILITY", "zoom", false, false));
    }

    @Test
    void sidebarLayoutFitsResponsiveViewports() {
        for (int[] viewport : List.of(
                new int[]{320, 240},
                new int[]{480, 270},
                new int[]{960, 540},
                new int[]{1920, 1080}
        )) {
            ClientMenuPhase3.SidebarLayout layout =
                    ClientMenuPhase3.sidebarLayout(viewport[0], viewport[1]);
            assertTrue(layout.width() >= 120);
            assertTrue(layout.width() <= viewport[0] / 2);
            assertTrue(layout.top() >= 0);
            assertTrue(layout.bottom() <= viewport[1] - 72);
            assertTrue(layout.rowHeight() >= 14);
        }
    }

    @Test
    void sectionLabelsAreCompactAndUniform() {
        assertEquals("KEYBINDS", ClientMenuPhase3.compactSectionLabel("Keybinds"));
        assertEquals("QUALITY OF LIFE",
                ClientMenuPhase3.compactSectionLabel("Quality of Life"));
    }
}
