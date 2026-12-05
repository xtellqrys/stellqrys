package com.tanlauncher.tansclient.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleSearchTest {
    @Test
    void ignoresSeparatorsWhenMatchingNamesAndDescriptions() {
        assertTrue(ModuleSearch.matches("hit_", "Hitbox", "Renders entity hitboxes."));
        assertTrue(ModuleSearch.matches("combo counter", "ComboCounter", "Counts hits."));
        assertFalse(ModuleSearch.matches("hit_color", "Hitbox", "Renders entity hitboxes."));
    }

    @Test
    void blankQueryMatchesAllModules() {
        assertTrue(ModuleSearch.matches(" _-. ", "Hitbox"));
    }
}
