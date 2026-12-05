package com.tanlauncher.tansclient.util;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public final class PerformanceHistoryStore {
    private static final int MAX_RESULTS = 2;

    public static List<FrameBenchmark.Snapshot> load(Path path, Logger logger) {
        if (!Files.isRegularFile(path)) {
            return new ArrayList<>();
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path));
            if (!parsed.isJsonArray()) {
                logger.warn("Ignoring malformed HTR FPS benchmark history.");
                return new ArrayList<>();
            }
            List<FrameBenchmark.Snapshot> results = new ArrayList<>();
            for (JsonElement element : parsed.getAsJsonArray()) {
                try {
                    if (element.isJsonObject()) {
                        results.add(parse(element.getAsJsonObject()));
                    }
                } catch (IllegalArgumentException | IllegalStateException error) {
                    logger.warn("Ignoring invalid HTR FPS benchmark result.", error);
                }
            }
            return new ArrayList<>(results.stream().limit(MAX_RESULTS).toList());
        } catch (IOException | JsonParseException error) {
            logger.warn("Could not read HTR FPS benchmark history.", error);
            return new ArrayList<>();
        }
    }

    public static void save(Path path, List<FrameBenchmark.Snapshot> results) throws IOException {
        Path parent = path.getParent();
        if (parent == null) {
            throw new IOException("The HTR FPS benchmark history path has no parent directory.");
        }
        Files.createDirectories(parent);
        JsonArray json = new JsonArray();
        for (FrameBenchmark.Snapshot result : results.stream().limit(MAX_RESULTS).toList()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("completedAtEpochMillis", result.completedAtEpochMillis());
            entry.addProperty("context", result.context());
            entry.addProperty("measuredMillis", result.measuredMillis());
            entry.addProperty("averageFps", result.averageFps());
            entry.addProperty("onePercentLowFps", result.onePercentLowFps());
            entry.addProperty("frameCount", result.frameCount());
            json.add(entry);
        }

        Path temporaryPath = Files.createTempFile(parent, "htr-fps-history-", ".tmp");
        try {
            Files.writeString(temporaryPath, json.toString() + System.lineSeparator());
            try {
                Files.move(temporaryPath, path,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporaryPath, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }

    private static FrameBenchmark.Snapshot parse(JsonObject json) {
        return new FrameBenchmark.Snapshot(
                requiredLong(json, "completedAtEpochMillis"),
                requiredString(json, "context"),
                requiredLong(json, "measuredMillis"),
                requiredDouble(json, "averageFps"),
                requiredDouble(json, "onePercentLowFps"),
                requiredInt(json, "frameCount")
        );
    }

    private static long requiredLong(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Missing numeric benchmark field: " + key);
        }
        return element.getAsLong();
    }

    private static int requiredInt(JsonObject json, String key) {
        long value = requiredLong(json, key);
        if (value > Integer.MAX_VALUE || value < Integer.MIN_VALUE) {
            throw new IllegalArgumentException("Benchmark field is outside the integer range: " + key);
        }
        return (int) value;
    }

    private static double requiredDouble(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Missing numeric benchmark field: " + key);
        }
        return element.getAsDouble();
    }

    private static String requiredString(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Missing text benchmark field: " + key);
        }
        return element.getAsString();
    }

    private PerformanceHistoryStore() {}
}
