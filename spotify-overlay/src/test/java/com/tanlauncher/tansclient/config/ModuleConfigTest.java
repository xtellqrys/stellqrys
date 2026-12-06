package com.tanlauncher.tansclient.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.hud.HudModule;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleConfigTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void savesAndRestoresModuleStateAndSettings() throws IOException {
        Path path = temporaryDirectory.resolve("config").resolve("modules.json");
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);
        module.setEnabled(true);
        module.showAverage.setValue(true);
        module.scale.setValue(1.5);
        module.moveTo(32, 48);
        module.setScale(1.2f);

        ModuleConfig.save(path, manager);
        module.setEnabled(false);
        module.showAverage.setValue(false);
        module.scale.setValue(1.0);
        module.moveTo(8, 8);
        module.setScale(1.0f);

        assertTrue(ModuleConfig.load(path, manager, LoggerFactory.getLogger("module-config-test")));
        assertTrue(module.isEnabled());
        assertTrue(module.showAverage.value());
        assertEquals(1.5, module.scale.value());
        assertEquals(32, module.x());
        assertEquals(48, module.y());
        assertEquals(1.2f, module.scale());
    }

    @Test
    void missingConfigLeavesDefaultsUntouched() throws IOException {
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);
        ClientPreferences preferences = new ClientPreferences();

        assertFalse(ModuleConfig.load(
                temporaryDirectory.resolve("missing.json"),
                manager, preferences,
                LoggerFactory.getLogger("module-config-test")
        ));
        assertFalse(module.isEnabled());
        assertFalse(module.showAverage.value());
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
        assertTrue(ModuleConfig.load(path, manager, preferences, LoggerFactory.getLogger("module-config-test")));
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
        assertTrue(ModuleConfig.load(path, manager, preferences, LoggerFactory.getLogger("module-config-test")));
        assertTrue(preferences.vanillaUiEnabled().value());
        JsonObject migrated = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        assertEquals(3, migrated.get("schemaVersion").getAsInt());
        assertTrue(migrated.getAsJsonObject("preferences")
                .get("vanillaUiEnabled").getAsBoolean());
    }

    @Test
    void missingSettingsInImportedConfigResetToDefaults() throws IOException {
        Path path = temporaryDirectory.resolve("legacy-config.json");
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);
        ModuleConfig.save(path, manager);
        JsonObject root = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        root.getAsJsonObject("modules").getAsJsonObject("fps")
                .getAsJsonObject("settings").remove("scale");
        Files.writeString(path, root.toString());

        module.scale.setValue(1.8);
        assertTrue(ModuleConfig.load(path, manager, LoggerFactory.getLogger("module-config-test")));

        assertEquals(1.0, module.scale.value());
    }

    @Test
    void globalHudScaleIsIndependentOfGuiScaleAndClamped() {
        assertEquals(1.4F, HudModule.apparentScale(null, 1.4F));
        assertEquals(0.5F, HudModule.apparentScale(null, 0.1F));
        assertEquals(2.0F, HudModule.apparentScale(null, 3.0F));
    }

    @Test
    void savesAndRestoresClientPreferences() throws IOException {
        Path path = temporaryDirectory.resolve("preferences.json");
        ModuleManager manager = new ModuleManager();
        ClientPreferences preferences = new ClientPreferences();
        preferences.globalHudScale().setValue(1.4);
        preferences.moduleSortByCategory().setValue(true);
        preferences.serverCompatibleMode().setValue(false);
        preferences.menuScale().setValue(0.85);
        preferences.menuOpacity().setValue(0.75);
        preferences.themeColor().setValue(0xFF123456);
        preferences.hudEditMode().setValue(true);
        preferences.vanillaUiEnabled().setValue(false);
        preferences.vanillaUiBlurEnabled().setValue(true);
        preferences.vanillaUiTextShadow().setValue(true);
        preferences.htrLoadingScreen().setValue(false);
        preferences.vanillaUiOpacity().setValue(0.55);
        preferences.vanillaUiTextScale().setValue(1.15);

        ModuleConfig.save(path, manager, preferences);
        JsonObject savedConfig = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        JsonObject savedPreferences = savedConfig.getAsJsonObject("preferences");
        savedPreferences.addProperty("vanillaOptionsLayout", false);
        savedPreferences.addProperty("vanillaPauseLayout", false);
        Files.writeString(path, savedConfig.toString());
        preferences.reset();
        assertTrue(ModuleConfig.load(path, manager, preferences, LoggerFactory.getLogger("module-config-test")));

        assertEquals(1.4, preferences.globalHudScale().value());
        assertTrue(preferences.moduleSortByCategory().value());
        assertFalse(preferences.serverCompatibleMode().value());
        assertEquals(0.85, preferences.menuScale().value());
        assertEquals(0.75, preferences.menuOpacity().value());
        assertEquals(0xFF123456, preferences.themeColor().value());
        assertTrue(preferences.hudEditMode().value());
        assertFalse(preferences.vanillaUiEnabled().value());
        assertTrue(preferences.vanillaUiBlurEnabled().value());
        assertTrue(preferences.vanillaUiTextShadow().value());
        assertFalse(preferences.htrLoadingScreen().value());
        assertEquals(0.55, preferences.vanillaUiOpacity().value());
        assertEquals(1.15, preferences.vanillaUiTextScale().value());
    }

    @Test
    void savesAndRestoresNormalizedHudPositionAndAnchor() throws IOException {
        Path path = temporaryDirectory.resolve("normalized-modules.json");
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);
        module.setAnchor(HudModule.Anchor.BOTTOM_CENTER);
        module.setNormalizedLayout(-0.15F, 0.2F, 1.3F);

        ModuleConfig.save(path, manager);
        module.setAnchor(HudModule.Anchor.TOP_LEFT);
        module.setNormalizedLayout(0.01F, 0.01F, 1.0F);

        assertTrue(ModuleConfig.load(path, manager, LoggerFactory.getLogger("module-config-test")));
        assertEquals(HudModule.Anchor.BOTTOM_CENTER, module.anchor());
        assertEquals(-0.15F, module.xPercent(), 0.0001F);
        assertEquals(0.2F, module.yPercent(), 0.0001F);
        assertEquals(1.3F, module.scale());
    }

    private static final class TestModule extends HudModule {
        private final BooleanSetting showAverage = addSetting(
                new BooleanSetting("show-average", "Show average", "", false)
        );
        private final NumberSetting scale = addSetting(
                new NumberSetting("scale", "Scale", "", 1.0, 0.5, 2.0, 0.1)
        );

        private TestModule() {
            super("fps", "FPS", "Shows the current frame rate.", false);
        }

        @Override
        protected int contentWidth(net.minecraft.client.Minecraft client) {
            return 20;
        }

        @Override
        protected int contentHeight(net.minecraft.client.Minecraft client) {
            return 10;
        }

        @Override
        protected void renderContent(
                net.minecraft.client.Minecraft client,
                net.minecraft.client.gui.GuiGraphics graphics,
                float tickDelta
        ) {
        }
    }
}
