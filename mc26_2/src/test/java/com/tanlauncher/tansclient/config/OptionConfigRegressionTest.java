package com.tanlauncher.tansclient.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OptionConfigRegressionTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void optionDefaultsRangesAndResetAreConsistent() {
        NumberSetting scale = new NumberSetting("scale", "Scale", "", 1.0, 0.5, 2.0, 0.1);
        assertEquals(1.0, scale.value());
        assertEquals(0.5, scale.minimum());
        assertEquals(2.0, scale.maximum());
        assertThrows(IllegalArgumentException.class, () -> scale.setValue(2.1));

        scale.setValue(1.5);
        scale.reset();
        assertEquals(1.0, scale.value());
    }

    @Test
    void moduleConfigRoundTripsAndMigratesMissingOptionsToDefaults() throws IOException {
        Path configPath = temporaryDirectory.resolve("modules.json");
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);
        module.setEnabled(true);
        module.enabledOption.setValue(true);
        module.scale.setValue(1.5);

        ModuleConfig.save(configPath, manager);
        JsonObject root = JsonParser.parseString(Files.readString(configPath)).getAsJsonObject();
        root.getAsJsonObject("modules").getAsJsonObject(module.id())
                .getAsJsonObject("settings").remove("scale");
        Files.writeString(configPath, root.toString());

        module.setEnabled(false);
        module.enabledOption.setValue(false);
        module.scale.setValue(1.8);
        assertTrue(ModuleConfig.load(configPath, manager, LoggerFactory.getLogger("option-config-test")));
        assertTrue(module.isEnabled());
        assertTrue(module.enabledOption.value());
        assertEquals(1.0, module.scale.value());
    }

    @Test
    void missingConfigDoesNotChangeOptionDefaults() throws IOException {
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);
        ClientPreferences preferences = new ClientPreferences();

        assertFalse(ModuleConfig.load(
                temporaryDirectory.resolve("missing.json"),
                manager, preferences,
                LoggerFactory.getLogger("option-config-test")
        ));
        assertFalse(module.enabledOption.value());
        assertEquals(1.0, module.scale.value());
        assertTrue(preferences.vanillaUiEnabled().value());
    }

    @Test
    void migratesLegacyVanillaButtonPreferenceToHtrOnce() throws IOException {
        Path path = temporaryDirectory.resolve("legacy-ui.json");
        ModuleManager manager = new ModuleManager();
        manager.register(new TestModule());
        ClientPreferences preferences = new ClientPreferences();
        preferences.vanillaUiEnabled().setValue(false);
        ModuleConfig.save(path, manager, preferences);

        JsonObject root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        root.addProperty("schemaVersion", 1);
        Files.writeString(path, root.toString());

        preferences.vanillaUiEnabled().setValue(false);
        assertTrue(ModuleConfig.load(path, manager, preferences, LoggerFactory.getLogger("option-config-test")));
        assertTrue(preferences.vanillaUiEnabled().value());
        JsonObject migrated = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        assertEquals(3, migrated.get("schemaVersion").getAsInt());
        assertTrue(migrated.getAsJsonObject("preferences")
                .get("vanillaUiEnabled").getAsBoolean());
    }

    @Test
    void migratesCurrentSchemaVanillaButtonPreferenceToHtrOnce() throws IOException {
        Path path = temporaryDirectory.resolve("previous-ui.json");
        ModuleManager manager = new ModuleManager();
        manager.register(new TestModule());
        ClientPreferences preferences = new ClientPreferences();
        preferences.vanillaUiEnabled().setValue(false);
        ModuleConfig.save(path, manager, preferences);

        JsonObject root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        root.addProperty("schemaVersion", 2);
        Files.writeString(path, root.toString());

        preferences.vanillaUiEnabled().setValue(false);
        assertTrue(ModuleConfig.load(path, manager, preferences, LoggerFactory.getLogger("option-config-test")));
        assertTrue(preferences.vanillaUiEnabled().value());
        JsonObject migrated = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        assertEquals(3, migrated.get("schemaVersion").getAsInt());
        assertTrue(migrated.getAsJsonObject("preferences")
                .get("vanillaUiEnabled").getAsBoolean());
    }

    private static final class TestModule extends Module {
        private final BooleanSetting enabledOption = addSetting(
                new BooleanSetting("enabled-option", "Enabled option", "", false)
        );
        private final NumberSetting scale = addSetting(
                new NumberSetting("scale", "Scale", "", 1.0, 0.5, 2.0, 0.1)
        );

        private TestModule() {
            super("option-test", "Option Test", "Test module.", ModuleCategory.VISUAL,
                    false, false, false);
        }
    }
}
