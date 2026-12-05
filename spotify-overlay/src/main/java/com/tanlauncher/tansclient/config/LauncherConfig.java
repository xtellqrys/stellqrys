package com.tanlauncher.tansclient.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

public record LauncherConfig(
        String launcherVersion,
        String accountName,
        String defaultProfile,
        List<String> lockedModules,
        boolean applyLauncherTheme
) {
    public static LauncherConfig defaults() {
        return new LauncherConfig("unknown", "", "Default", List.of(), true);
    }

    public static LauncherConfig load(Path path, Logger logger) {
        if (!Files.isRegularFile(path)) {
            return defaults();
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path));
            if (!parsed.isJsonObject()) {
                logger.warn("Ignoring malformed HTR Client Mod launcher configuration.");
                return defaults();
            }
            JsonObject root = parsed.getAsJsonObject();
            return new LauncherConfig(
                    stringValue(root, "launcherVersion", "unknown"),
                    stringValue(root, "accountName", ""),
                    stringValue(root, "defaultProfile", "Default"),
                    stringList(root, "lockedModules"),
                    booleanValue(root, "applyLauncherTheme", true)
            );
        } catch (IOException | JsonParseException | IllegalStateException error) {
            logger.warn("Could not read HTR Client Mod launcher configuration; defaults will be used.", error);
            return defaults();
        }
    }

    private static String stringValue(JsonObject root, String key, String fallback) {
        JsonElement element = root.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString()
                : fallback;
    }

    private static List<String> stringList(JsonObject root, String key) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonArray()) {
            return List.of();
        }
        JsonArray values = element.getAsJsonArray();
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (JsonElement value : values) {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                String moduleId = value.getAsString().trim();
                if (!moduleId.isEmpty()) {
                    unique.add(moduleId);
                }
            }
        }
        return new ArrayList<>(unique);
    }

    private static boolean booleanValue(JsonObject root, String key, boolean fallback) {
        JsonElement element = root.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()
                ? element.getAsBoolean()
                : fallback;
    }
}
