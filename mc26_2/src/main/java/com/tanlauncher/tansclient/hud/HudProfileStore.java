package com.tanlauncher.tansclient.hud;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.setting.Setting;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HudProfileStore {
    private static final int SCHEMA_VERSION = 1;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Set<String> BUILT_IN_PROFILES = Set.of("Default", "PvP", "Minimal");
    private static final Set<String> PVP_MODULES = Set.of(
            "fps", "cps", "key-strokes", "coordinates", "direction-hud", "ping",
            "reach-display", "cooldowns", "armor-status", "combo-counter", "speedometer", "hitbox",
            "block-overlay"
    );
    private static final Set<String> MINIMAL_MODULES = Set.of("fps", "coordinates");

    private final Path path;
    private final ModuleManager modules;
    private final Logger logger;
    private final Map<String, JsonObject> profiles = new LinkedHashMap<>();
    private String activeProfile = "Default";

    private HudProfileStore(Path path, ModuleManager modules, Logger logger) {
        this.path = path;
        this.modules = modules;
        this.logger = logger;
    }

    public static HudProfileStore load(Path path, ModuleManager modules, Logger logger) throws IOException {
        HudProfileStore store = new HudProfileStore(path, modules, logger);
        if (Files.isRegularFile(path)) {
            store.readExisting();
        }
        if (store.profiles.isEmpty()) {
            store.createBuiltIns();
            store.persist();
        } else {
            store.ensureBuiltIns();
            if (!store.profiles.containsKey(store.activeProfile)) {
                store.activeProfile = "Default";
            }
            store.apply(store.activeProfile);
            store.persist();
        }
        return store;
    }

    public static HudProfileStore inMemory(Path path, ModuleManager modules, Logger logger) {
        HudProfileStore store = new HudProfileStore(path, modules, logger);
        store.createBuiltIns();
        return store;
    }

    public List<String> profileNames() {
        return List.copyOf(profiles.keySet());
    }

    public String activeProfile() {
        return activeProfile;
    }

    public void select(String name) {
        requireProfile(name);
        captureActive();
        activeProfile = name;
        apply(name);
    }

    public void create(String name) {
        String normalized = validateNewName(name);
        captureActive();
        profiles.put(normalized, profiles.get(activeProfile).deepCopy());
        activeProfile = normalized;
        apply(normalized);
    }

    public void duplicate(String sourceName, String newName) {
        requireProfile(sourceName);
        String normalized = validateNewName(newName);
        captureActive();
        profiles.put(normalized, profiles.get(sourceName).deepCopy());
        activeProfile = normalized;
        apply(normalized);
    }

    public void rename(String oldName, String newName) {
        requireCustomProfile(oldName);
        String normalized = validateNewName(newName);
        JsonObject profile = profiles.remove(oldName);
        profiles.put(normalized, profile);
        if (activeProfile.equals(oldName)) {
            activeProfile = normalized;
        }
    }

    public void delete(String name) {
        requireCustomProfile(name);
        profiles.remove(name);
        if (activeProfile.equals(name)) {
            activeProfile = "Default";
            apply(activeProfile);
        }
    }

    public String exportProfile(String name) {
        requireProfile(name);
        if (name.equals(activeProfile)) {
            captureActive();
        }
        JsonObject export = new JsonObject();
        export.addProperty("schemaVersion", SCHEMA_VERSION);
        export.addProperty("name", name);
        export.add("modules", profiles.get(name).getAsJsonObject("modules").deepCopy());
        return GSON.toJson(export);
    }

    public String importProfile(String serialized) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(serialized);
        } catch (JsonParseException error) {
            throw new IllegalArgumentException("The clipboard does not contain a valid HUD profile.", error);
        }
        if (!parsed.isJsonObject()) {
            throw new IllegalArgumentException("The imported HUD profile must be a JSON object.");
        }
        JsonObject root = parsed.getAsJsonObject();
        JsonElement schema = root.get("schemaVersion");
        JsonElement nameElement = root.get("name");
        JsonElement modulesElement = root.get("modules");
        if (!isInteger(schema) || schema.getAsInt() != SCHEMA_VERSION
                || nameElement == null || !nameElement.isJsonPrimitive()
                || !nameElement.getAsJsonPrimitive().isString()
                || modulesElement == null || !modulesElement.isJsonObject()) {
            throw new IllegalArgumentException("The imported HUD profile has an unsupported format.");
        }
        String importedName = nameElement.getAsString().replaceAll("[^A-Za-z0-9 _-]", "").trim();
        if (importedName.isEmpty() || !Character.isLetterOrDigit(importedName.charAt(0))) {
            importedName = "Imported";
        }
        importedName = importedName.substring(0, Math.min(20, importedName.length())).trim();
        String uniqueName = uniqueImportedName(importedName);
        JsonObject profile = new JsonObject();
        profile.add("modules", modulesElement.getAsJsonObject().deepCopy());
        profiles.put(uniqueName, profile);
        captureActive();
        activeProfile = uniqueName;
        apply(uniqueName);
        return uniqueName;
    }

    public void save() throws IOException {
        captureActive();
        persist();
    }

    private void readExisting() throws IOException {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
        } catch (JsonParseException error) {
            logger.warn("Ignoring malformed HTR HUD profile file.", error);
            return;
        }
        if (!parsed.isJsonObject()) {
            logger.warn("Ignoring HTR HUD profile file with a non-object root.");
            return;
        }
        JsonObject root = parsed.getAsJsonObject();
        JsonElement schema = root.get("schemaVersion");
        JsonElement profilesElement = root.get("profiles");
        if (!isInteger(schema) || schema.getAsInt() != SCHEMA_VERSION
                || profilesElement == null || !profilesElement.isJsonObject()) {
            logger.warn("Ignoring HTR HUD profile file with an unsupported schema.");
            return;
        }
        for (Map.Entry<String, JsonElement> entry : profilesElement.getAsJsonObject().entrySet()) {
            JsonElement modulesElement = entry.getValue().isJsonObject()
                    ? entry.getValue().getAsJsonObject().get("modules")
                    : null;
            if (isValidName(entry.getKey()) && modulesElement != null && modulesElement.isJsonObject()) {
                JsonObject profile = new JsonObject();
                profile.add("modules", modulesElement.getAsJsonObject().deepCopy());
                profiles.put(entry.getKey(), profile);
            } else {
                logger.warn("Ignoring invalid HTR HUD profile '{}'.", entry.getKey());
            }
        }
        JsonElement activeElement = root.get("activeProfile");
        if (activeElement != null && activeElement.isJsonPrimitive()
                && activeElement.getAsJsonPrimitive().isString()
                && profiles.containsKey(activeElement.getAsString())) {
            activeProfile = activeElement.getAsString();
        }
    }

    private void createBuiltIns() {
        JsonObject defaultProfile = snapshot();
        profiles.put("Default", defaultProfile);
        profiles.put("PvP", withEnabledModules(defaultProfile, PVP_MODULES));
        profiles.put("Minimal", withEnabledModules(defaultProfile, MINIMAL_MODULES));
        activeProfile = "Default";
    }

    private void ensureBuiltIns() {
        JsonObject defaultProfile = profiles.getOrDefault("Default", snapshot());
        profiles.putIfAbsent("Default", defaultProfile.deepCopy());
        migrateProfileDefaults();
        defaultProfile = profiles.get("Default");
        profiles.putIfAbsent("PvP", withEnabledModules(defaultProfile, PVP_MODULES));
        profiles.putIfAbsent("Minimal", withEnabledModules(defaultProfile, MINIMAL_MODULES));
        migrateProfileDefaults();
    }

    private void migrateProfileDefaults() {
        for (JsonObject profile : profiles.values()) {
            JsonObject moduleStates = profile.getAsJsonObject("modules");
            for (Module module : modules.all()) {
                JsonElement stateElement = moduleStates.get(module.id());
                if (stateElement == null || !stateElement.isJsonObject()) {
                    moduleStates.add(module.id(), snapshotModuleState(module));
                    continue;
                }
                JsonObject state = stateElement.getAsJsonObject();
                JsonObject current = snapshotModuleState(module);
                for (Map.Entry<String, JsonElement> entry : current.entrySet()) {
                    if ((entry.getKey().equals("xPercent") || entry.getKey().equals("yPercent"))
                            && (state.has("x") || state.has("y"))) {
                        continue;
                    }
                    if (!entry.getKey().equals("settings") && !state.has(entry.getKey())) {
                        state.add(entry.getKey(), entry.getValue().deepCopy());
                    }
                }
                JsonElement settingsElement = state.get("settings");
                JsonObject settings = settingsElement != null && settingsElement.isJsonObject()
                        ? settingsElement.getAsJsonObject()
                        : new JsonObject();
                for (Setting<?> setting : module.settings()) {
                    if (!settings.has(setting.id())) {
                        settings.add(setting.id(), setting.defaultJson());
                    }
                }
                state.add("settings", settings);
            }
        }
    }

    private JsonObject withEnabledModules(JsonObject source, Set<String> enabledModules) {
        JsonObject result = source.deepCopy();
        JsonObject moduleStates = result.getAsJsonObject("modules");
        for (Map.Entry<String, JsonElement> entry : moduleStates.entrySet()) {
            if (entry.getValue().isJsonObject()) {
                entry.getValue().getAsJsonObject().addProperty("enabled", enabledModules.contains(entry.getKey()));
            }
        }
        return result;
    }

    private void captureActive() {
        if (profiles.containsKey(activeProfile)) {
            profiles.put(activeProfile, snapshot());
        }
    }

    private JsonObject snapshot() {
        JsonObject moduleStates = new JsonObject();
        for (Module module : modules.all()) {
            moduleStates.add(module.id(), snapshotModuleState(module));
        }
        JsonObject profile = new JsonObject();
        profile.add("modules", moduleStates);
        return profile;
    }

    private JsonObject snapshotModuleState(Module module) {
        JsonObject state = new JsonObject();
        state.addProperty("enabled", module.isEnabled());
        JsonObject settings = new JsonObject();
        for (Setting<?> setting : module.settings()) {
            settings.add(setting.id(), setting.toJson().deepCopy());
        }
        state.add("settings", settings);
        if (module instanceof HudModule hudModule) {
            state.addProperty("x", hudModule.x());
            state.addProperty("y", hudModule.y());
            state.addProperty("scale", hudModule.scale());
            if (hudModule.hasNormalizedPosition()) {
                state.addProperty("xPercent", hudModule.xPercent());
                state.addProperty("yPercent", hudModule.yPercent());
            }
        }
        return state;
    }

    private void apply(String name) {
        JsonObject moduleStates = profiles.get(name).getAsJsonObject("modules");
        for (Module module : modules.all()) {
            module.resetSettings();
            JsonElement stateElement = moduleStates.get(module.id());
            if (stateElement == null || !stateElement.isJsonObject()) {
                try {
                    module.setEnabled(false);
                } catch (IllegalStateException error) {
                    logger.warn("Could not apply default HUD profile state for '{}'.", module.id(), error);
                }
                continue;
            }
            JsonObject state = stateElement.getAsJsonObject();
            loadSettings(module, state);
            JsonElement enabled = state.get("enabled");
            if (enabled != null && enabled.isJsonPrimitive() && enabled.getAsJsonPrimitive().isBoolean()) {
                try {
                    module.setEnabled(enabled.getAsBoolean());
                } catch (IllegalStateException error) {
                    logger.warn("Could not apply HUD profile state for '{}'.", module.id(), error);
                }
            }
            if (!(module instanceof HudModule hudModule)) {
                continue;
            }
            try {
                float scale = readScale(state.get("scale"), hudModule.scale());
                JsonElement xPercent = state.get("xPercent");
                JsonElement yPercent = state.get("yPercent");
                if (isNumber(xPercent) && isNumber(yPercent)) {
                    hudModule.setNormalizedLayout(
                            readPositionPercentage(xPercent),
                            readPositionPercentage(yPercent),
                            scale
                    );
                } else {
                    int x = readPosition(state.get("x"), hudModule.x());
                    int y = readPosition(state.get("y"), hudModule.y());
                    hudModule.setLayout(x, y, scale);
                }
            } catch (IllegalArgumentException error) {
                logger.warn("Ignoring invalid HUD profile layout for '{}'.", module.id(), error);
            }
        }
    }

    private void loadSettings(Module module, JsonObject state) {
        JsonElement settingsElement = state.get("settings");
        if (settingsElement == null || !settingsElement.isJsonObject()) {
            return;
        }
        JsonObject settings = settingsElement.getAsJsonObject();
        for (Setting<?> setting : module.settings()) {
            JsonElement value = settings.get(setting.id());
            if (value != null) {
                try {
                    setting.loadJson(value);
                } catch (IllegalArgumentException error) {
                    logger.warn("Ignoring invalid HUD profile setting '{}.{}'.", module.id(), setting.id(), error);
                }
            }
        }
    }

    private void persist() throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent == null) {
            throw new IOException("HUD profile path has no parent directory.");
        }
        Files.createDirectories(parent);
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", SCHEMA_VERSION);
        root.addProperty("activeProfile", activeProfile);
        JsonObject profileJson = new JsonObject();
        profiles.forEach(profileJson::add);
        root.add("profiles", profileJson);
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

    private void requireProfile(String name) {
        if (!profiles.containsKey(name)) {
            throw new IllegalArgumentException("HUD profile does not exist: " + name);
        }
    }

    private void requireCustomProfile(String name) {
        requireProfile(name);
        if (BUILT_IN_PROFILES.stream().anyMatch(builtIn -> builtIn.equalsIgnoreCase(name))) {
            throw new IllegalArgumentException("Built-in HUD profiles cannot be renamed or deleted.");
        }
    }

    private String validateNewName(String name) {
        String normalized = name == null ? "" : name.trim();
        if (!isValidName(normalized)) {
            throw new IllegalArgumentException("Profile names must be 1-32 letters, numbers, spaces, dashes, or underscores.");
        }
        if (profiles.keySet().stream().anyMatch(existing -> existing.equalsIgnoreCase(normalized))) {
            throw new IllegalArgumentException("A HUD profile with that name already exists.");
        }
        return normalized;
    }

    private String uniqueImportedName(String baseName) {
        String suffix = " Imported";
        String candidate = baseName + suffix;
        int copy = 2;
        while (containsProfileIgnoreCase(candidate)) {
            suffix = " Imported " + copy++;
            int maxBaseLength = Math.max(1, 32 - suffix.length());
            candidate = baseName.substring(0, Math.min(baseName.length(), maxBaseLength)) + suffix;
        }
        return validateNewName(candidate);
    }

    private boolean containsProfileIgnoreCase(String name) {
        return profiles.keySet().stream().anyMatch(existing -> existing.equalsIgnoreCase(name));
    }

    private static boolean isValidName(String name) {
        return name != null && name.matches("[A-Za-z0-9][A-Za-z0-9 _-]{0,31}");
    }

    private static boolean isInteger(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                && value.getAsDouble() == value.getAsInt();
    }

    private static int readPosition(JsonElement value, int fallback) {
        if (value == null) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("HUD position must be numeric.");
        }
        double position = value.getAsDouble();
        if (!Double.isFinite(position) || position < 0 || position > Integer.MAX_VALUE
                || position != Math.rint(position)) {
            throw new IllegalArgumentException("HUD position must be a non-negative integer.");
        }
        return (int) position;
    }

    private static boolean isNumber(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber();
    }

    private static float readPositionPercentage(JsonElement value) {
        double position = value.getAsDouble();
        if (!Double.isFinite(position) || position < -1.0 || position > 1.0) {
            throw new IllegalArgumentException("HUD position percentages must be between -1.0 and 1.0.");
        }
        return (float) position;
    }

    private static float readScale(JsonElement value, float fallback) {
        if (value == null) {
            return fallback;
        }
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("HUD scale must be numeric.");
        }
        float scale = value.getAsFloat();
        if (!Float.isFinite(scale) || scale < 0.5f || scale > 2.0f) {
            throw new IllegalArgumentException("HUD scale must be between 0.5 and 2.0.");
        }
        return scale;
    }
}
