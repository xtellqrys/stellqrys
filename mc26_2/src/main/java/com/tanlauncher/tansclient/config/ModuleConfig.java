package com.tanlauncher.tansclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.Setting;
import net.minecraft.client.KeyMapping;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Objects;

public final class ModuleConfig {
    private static final int SCHEMA_VERSION = 3;
    private static final int LEGACY_SCHEMA_VERSION = 1;
    private static final int PREVIOUS_SCHEMA_VERSION = 2;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private ModuleConfig() {}

    public static boolean load(Path path, ModuleManager manager, Logger logger) throws IOException {
        return load(path, manager, null, logger);
    }

    public static boolean load(
            Path path,
            ModuleManager manager,
            ClientPreferences preferences,
            Logger logger
    ) throws IOException {
        return load(path, manager, preferences, Map.of(), logger);
    }

    public static boolean load(
            Path path,
            ModuleManager manager,
            ClientPreferences preferences,
            Map<String, KeyMapping> globalKeybinds,
            Logger logger
    ) throws IOException {
        if (!Files.isRegularFile(path)) {
            return false;
        }

        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
        } catch (JsonParseException error) {
            logger.warn("Ignoring malformed HTR Client Mod module configuration.", error);
            return false;
        }
        if (!parsed.isJsonObject()) {
            logger.warn("Ignoring HTR Client Mod module configuration with a non-object root.");
            return false;
        }

        JsonObject root = parsed.getAsJsonObject();
        Objects.requireNonNull(globalKeybinds, "globalKeybinds");
        if (!root.has("schemaVersion") || !root.get("schemaVersion").isJsonPrimitive()
                || !root.getAsJsonPrimitive("schemaVersion").isNumber()) {
            logger.warn("Ignoring unsupported HTR Client Mod module configuration schema.");
            return false;
        }
        int schemaVersion = root.get("schemaVersion").getAsInt();
        if (schemaVersion != LEGACY_SCHEMA_VERSION && schemaVersion != PREVIOUS_SCHEMA_VERSION
                && schemaVersion != SCHEMA_VERSION) {
            logger.warn("Ignoring unsupported HTR Client Mod module configuration schema.");
            return false;
        }
        JsonElement modulesElement = root.get("modules");
        if (modulesElement == null || !modulesElement.isJsonObject()) {
            logger.warn("Ignoring HTR Client Mod module configuration without a modules object.");
            return false;
        }
        if (preferences != null && root.has("preferences")) {
            try {
                preferences.loadJson(root.get("preferences"));
            } catch (IllegalArgumentException error) {
                logger.warn("Ignoring invalid HTR Client Mod preferences.", error);
            }
        }

        JsonObject modulesJson = modulesElement.getAsJsonObject();
        for (Module module : manager.all()) {
            module.resetSettings();
            if (!module.isLocked()) {
                module.setEnabled(false);
            }
        }
        loadKeybinds(root.get("keybinds"), manager, globalKeybinds, logger);
        for (Map.Entry<String, JsonElement> entry : modulesJson.entrySet()) {
            Module module = manager.find(entry.getKey()).orElse(null);
            if (module == null) {
                logger.debug("Ignoring settings for unknown module '{}'.", entry.getKey());
                continue;
            }
            if (!entry.getValue().isJsonObject()) {
                logger.warn("Ignoring invalid configuration for module '{}'.", module.id());
                continue;
            }

            JsonObject moduleJson = entry.getValue().getAsJsonObject();
            loadFavorite(module, moduleJson, logger);
            loadSettings(module, moduleJson, logger);
            loadEnabled(module, moduleJson, logger);
            if (module instanceof HudModule hudModule) {
                loadHudPosition(hudModule, moduleJson, logger);
            }
        }
        if (schemaVersion < SCHEMA_VERSION && preferences != null) {
            preferences.vanillaUiEnabled().setValue(true);
            root.addProperty("schemaVersion", SCHEMA_VERSION);
            root.add("preferences", preferences.toJson());
            persistRoot(path, root);
            logger.info("Migrated HTR Client settings to schema {} and themed button style.", SCHEMA_VERSION);
        }
        return true;
    }

    public static boolean loadKeybinds(
            Path path,
            ModuleManager manager,
            Map<String, KeyMapping> globalKeybinds,
            Logger logger
    ) throws IOException {
        if (!Files.isRegularFile(path)) {
            return false;
        }
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
        } catch (JsonParseException error) {
            logger.warn("Ignoring malformed HTR Client Mod keybind configuration.", error);
            return false;
        }
        if (!parsed.isJsonObject()) {
            logger.warn("Ignoring HTR Client Mod keybind configuration with a non-object root.");
            return false;
        }
        JsonObject root = parsed.getAsJsonObject();
        JsonElement modules = root.get("modules");
        if (modules == null || !modules.isJsonObject()) {
            logger.warn("Ignoring HTR Client Mod keybind configuration without a modules object.");
            return false;
        }
        loadKeybinds(root.get("keybinds"), manager, globalKeybinds, logger);
        return true;
    }

    private static void loadKeybinds(
            JsonElement keybindsElement,
            ModuleManager manager,
            Map<String, KeyMapping> globalKeybinds,
            Logger logger
    ) {
        if (keybindsElement == null) {
            return;
        }
        if (!keybindsElement.isJsonObject()) {
            logger.warn("Ignoring invalid HTR Client Mod keybind section.");
            return;
        }
        JsonObject keybinds = keybindsElement.getAsJsonObject();
        loadKeybindGroup(keybinds.get("global"), globalKeybinds, logger, "global");

        JsonElement moduleElement = keybinds.get("modules");
        if (moduleElement == null) {
            return;
        }
        if (!moduleElement.isJsonObject()) {
            logger.warn("Ignoring invalid module keybind section.");
            return;
        }
        for (Map.Entry<String, JsonElement> entry : moduleElement.getAsJsonObject().entrySet()) {
            Module module = manager.find(entry.getKey()).orElse(null);
            if (module == null || !entry.getValue().isJsonObject()) {
                logger.debug("Ignoring keybinds for unknown or invalid module '{}'.", entry.getKey());
                continue;
            }
            JsonObject moduleBindings = entry.getValue().getAsJsonObject();
            module.keybinds().forEach(binding -> {
                JsonElement key = moduleBindings.get(binding.id());
                if (key != null && key.isJsonPrimitive() && key.getAsJsonPrimitive().isString()) {
                    try {
                        binding.loadKey(key.getAsString());
                    } catch (IllegalArgumentException error) {
                        logger.warn("Ignoring invalid keybind '{}.{}'.", module.id(), binding.id(), error);
                    }
                }
            });
        }
        KeyMapping.resetMapping();
    }

    private static void loadKeybindGroup(
            JsonElement groupElement,
            Map<String, KeyMapping> keybinds,
            Logger logger,
            String groupName
    ) {
        if (groupElement == null || !groupElement.isJsonObject()) {
            return;
        }
        JsonObject values = groupElement.getAsJsonObject();
        for (Map.Entry<String, KeyMapping> entry : keybinds.entrySet()) {
            JsonElement value = values.get(entry.getKey());
            if (value == null) {
                continue;
            }
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
                logger.warn("Ignoring invalid {} keybind '{}'.", groupName, entry.getKey());
                continue;
            }
            try {
                entry.getValue().setKey(InputConstants.getKey(value.getAsString()));
            } catch (IllegalArgumentException error) {
                logger.warn("Ignoring invalid {} keybind '{}'.", groupName, entry.getKey(), error);
            }
        }
    }

    private static void loadFavorite(Module module, JsonObject moduleJson, Logger logger) {
        JsonElement favorite = moduleJson.get("favorite");
        if (favorite == null) {
            return;
        }
        if (!favorite.isJsonPrimitive() || !favorite.getAsJsonPrimitive().isBoolean()) {
            logger.warn("Ignoring invalid favorite state for module '{}'.", module.id());
            return;
        }
        module.setFavorite(favorite.getAsBoolean());
    }

    private static void loadHudPosition(HudModule module, JsonObject moduleJson, Logger logger) {
        JsonElement hudElement = moduleJson.get("hud");
        if (hudElement == null) {
            return;
        }
        if (!hudElement.isJsonObject()) {
            logger.warn("Ignoring invalid HUD layout for module '{}'.", module.id());
            return;
        }

        JsonObject hudJson = hudElement.getAsJsonObject();
        try {
            JsonElement x = hudJson.get("x");
            JsonElement y = hudJson.get("y");
            JsonElement xPercent = hudJson.get("xPercent");
            JsonElement yPercent = hudJson.get("yPercent");
            JsonElement scale = hudJson.get("scale");
            float nextScale = readOptionalScale(scale, module.scale());
            if (isNumber(xPercent) && isNumber(yPercent)) {
                module.setNormalizedLayout(
                        readPositionPercentage(xPercent),
                        readPositionPercentage(yPercent),
                        nextScale
                );
            } else {
                int nextX = isNumber(x) ? readPosition(x) : module.x();
                int nextY = isNumber(y) ? readPosition(y) : module.y();
                module.setLayout(nextX, nextY, nextScale);
            }
        } catch (IllegalArgumentException error) {
            logger.warn("Ignoring invalid HUD layout for module '{}'.", module.id(), error);
        }
    }

    private static float readPositionPercentage(JsonElement value) {
        double position = value.getAsDouble();
        if (!Double.isFinite(position) || position < -1.0 || position > 1.0) {
            throw new IllegalArgumentException("HUD position percentages must be between -1.0 and 1.0.");
        }
        return (float) position;
    }

    private static int readPosition(JsonElement value) {
        double position = value.getAsDouble();
        if (!Double.isFinite(position) || position < 0 || position > Integer.MAX_VALUE
                || position != Math.rint(position)) {
            throw new IllegalArgumentException("HUD position must be a non-negative integer.");
        }
        return (int) position;
    }

    private static float readScale(JsonElement value) {
        if (!isNumber(value)) {
            throw new IllegalArgumentException("HUD scale must be numeric.");
        }
        try {
            return value.getAsFloat();
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("HUD scale must be numeric.", error);
        }
    }

    private static float readOptionalScale(JsonElement value, float fallback) {
        return isNumber(value) ? readScale(value) : fallback;
    }

    private static boolean isNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    private static void loadEnabled(Module module, JsonObject moduleJson, Logger logger) {
        JsonElement enabled = moduleJson.get("enabled");
        if (enabled == null) {
            return;
        }
        if (!enabled.isJsonPrimitive() || !enabled.getAsJsonPrimitive().isBoolean()) {
            logger.warn("Ignoring invalid enabled state for module '{}'.", module.id());
            return;
        }
        try {
            module.setEnabled(enabled.getAsBoolean());
        } catch (IllegalStateException error) {
            logger.warn("Could not apply saved state for module '{}'.", module.id(), error);
        }
    }

    private static void loadSettings(Module module, JsonObject moduleJson, Logger logger) {
        JsonElement settingsElement = moduleJson.get("settings");
        if (settingsElement == null) {
            return;
        }
        if (!settingsElement.isJsonObject()) {
            logger.warn("Ignoring invalid settings object for module '{}'.", module.id());
            return;
        }

        JsonObject settingsJson = settingsElement.getAsJsonObject();
        for (Setting<?> setting : module.settings()) {
            JsonElement value = settingsJson.get(setting.id());
            if (value == null) {
                continue;
            }
            try {
                setting.loadJson(value);
            } catch (IllegalArgumentException error) {
                logger.warn("Ignoring invalid value for setting '{}.{}'.", module.id(), setting.id(), error);
            }
        }
    }

    public static void save(Path path, ModuleManager manager) throws IOException {
        save(path, manager, null);
    }

    public static void save(Path path, ModuleManager manager, ClientPreferences preferences) throws IOException {
        save(path, manager, preferences, Map.of());
    }

    public static void save(
            Path path,
            ModuleManager manager,
            ClientPreferences preferences,
            Map<String, KeyMapping> globalKeybinds
    ) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent == null) {
            throw new IOException("Module configuration path has no parent directory.");
        }
        Files.createDirectories(parent);

        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", SCHEMA_VERSION);
        JsonObject keybinds = new JsonObject();
        JsonObject globalJson = new JsonObject();
        globalKeybinds.forEach((id, mapping) -> globalJson.addProperty(id, mapping.saveString()));
        keybinds.add("global", globalJson);
        JsonObject moduleKeybinds = new JsonObject();
        JsonObject modulesJson = new JsonObject();
        for (Module module : manager.all()) {
            JsonObject moduleJson = new JsonObject();
            moduleJson.addProperty("enabled", module.isEnabled());
            moduleJson.addProperty("favorite", module.isFavorite());
            JsonObject settingsJson = new JsonObject();
            for (Setting<?> setting : module.settings()) {
                settingsJson.add(setting.id(), setting.toJson());
            }
            moduleJson.add("settings", settingsJson);
            JsonObject moduleBindings = new JsonObject();
            module.keybinds().forEach(binding ->
                    moduleBindings.addProperty(binding.id(), binding.serializedKey()));
            moduleKeybinds.add(module.id(), moduleBindings);
            if (module instanceof HudModule hudModule) {
                JsonObject hudJson = new JsonObject();
                hudJson.addProperty("x", hudModule.x());
                hudJson.addProperty("y", hudModule.y());
                hudJson.addProperty("scale", hudModule.scale());
                if (hudModule.hasNormalizedPosition()) {
                    hudJson.addProperty("xPercent", hudModule.xPercent());
                    hudJson.addProperty("yPercent", hudModule.yPercent());
                }
                moduleJson.add("hud", hudJson);
            }
            modulesJson.add(module.id(), moduleJson);
        }
        keybinds.add("modules", moduleKeybinds);
        root.add("keybinds", keybinds);
        root.add("modules", modulesJson);
        if (preferences != null) {
            root.add("preferences", preferences.toJson());
        }

        persistRoot(path, root);
    }

    private static void persistRoot(Path path, JsonObject root) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent == null) {
            throw new IOException("Module configuration path has no parent directory.");
        }
        Files.createDirectories(parent);
        Path temporaryPath = parent.resolve(path.getFileName() + ".tmp");
        try {
            Files.writeString(temporaryPath, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(
                        temporaryPath,
                        path.toAbsolutePath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING
                );
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporaryPath, path.toAbsolutePath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }
}
