package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.modules.ClientModules;
import com.tanlauncher.tansclient.util.ClientInputState;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleRegistryLayoutTest {
    private static final Set<String> EXPECTED_MODULE_IDS = Set.of(
            "fps", "clock", "memory", "armor-status", "cps", "key-strokes", "coordinates",
            "day-counter", "direction-hud", "potion-effects", "potion-counter", "item-counter",
            "ping", "media-player", "server-address", "reach-display", "combo-counter", "cooldowns",
            "scoreboard", "titles", "attack-indicator", "view-angles", "saturation", "crosshair",
            "hit-color", "particle-changer", "time-changer", "toggle-sneak-sprint", "zoom",
            "waypoints", "tab-editor", "chat", "nick-hider", "custom-skies", "nametags",
            "fullbright", "low-fire", "screenshot-helper", "performance-preset", "freelook",
            "hit-animation", "cursor-scroll", "hitbox", "block-overlay", "speedometer",
            "keybinds-overlay", "clip-recorder", "resource-pack-quick-switcher"
    );

    @Test
    void everyRegisteredModuleIsInTheLibraryAndHudOptionsFollowHudType() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ModuleManager manager = new ModuleManager();
        ClientModules.register(manager, new ClientInputState());

        Set<String> registeredIds = manager.all().stream()
                .map(Module::id)
                .collect(Collectors.toSet());
        assertEquals(EXPECTED_MODULE_IDS, registeredIds);
        assertEquals(48, manager.all().size());

        for (Module module : manager.all()) {
            boolean isHud = module instanceof HudModule;
            assertEquals(isHud, ModuleOptionsScreen.hasHudControls(module), module.id());
        }

        for (String id : Set.of(
                "hitbox", "block-overlay", "speedometer", "keybinds-overlay", "clip-recorder",
                "resource-pack-quick-switcher"
        )) {
            assertTrue(manager.find(id).orElseThrow().isNew(), id + " must have the NEW badge");
        }
    }

    @Test
    void menuDestinationsAndKeystrokesOptionsAreVersionStable() {
        assertEquals(Set.of(
                "MODS", "SETTINGS", "PROFILES", "THEME",
                "WAYPOINTS", "CHANGELOG", "CREDITS"
        ), Set.of(ModuleMenuScreen.Tab.values()).stream()
                .map(Enum::name)
                .collect(Collectors.toSet()));

        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ModuleManager manager = new ModuleManager();
        ClientModules.register(manager, new ClientInputState());
        Module keystrokes = manager.find("key-strokes").orElseThrow();
        Set<String> keystrokesSettings = keystrokes.settings().stream()
                .map(setting -> setting.id())
                .collect(Collectors.toSet());
        assertTrue(keystrokesSettings.containsAll(Set.of(
                "key-size", "pressed-color", "unpressed-color", "pressed-text-color",
                "fade-time", "show-clicks", "show-cps", "show-lmb-cps", "show-rmb-cps",
                "show-movement-keys", "show-space-bar", "replace-key-names-with-arrows",
                "show-border", "inner-border", "inner-border-thickness", "inner-border-color",
                "show-shift", "show-ctrl"
        )));
    }
}
