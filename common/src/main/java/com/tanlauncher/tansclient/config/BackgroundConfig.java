package com.tanlauncher.tansclient.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public record BackgroundConfig(
        Type type,
        String imageFile,
        int blur,
        int dim,
        FitMode fitMode,
        AnimationStyle animationStyle,
        int speedPercent
) {
    private static final BackgroundConfig DEFAULTS = new BackgroundConfig(
            Type.GRADIENT, "", 0, 20, FitMode.COVER, AnimationStyle.ORBS, 100);

    public BackgroundConfig {
        type = type == null ? Type.GRADIENT : type;
        imageFile = safeImageFile(imageFile);
        blur = clamp(blur, 0, 30);
        dim = clamp(dim, 0, 100);
        fitMode = fitMode == null ? FitMode.COVER : fitMode;
        animationStyle = animationStyle == null ? AnimationStyle.ORBS : animationStyle;
        speedPercent = clamp(speedPercent, 25, 200);
        if (type == Type.IMAGE && imageFile.isEmpty()) {
            type = Type.GRADIENT;
        }
    }

    public static BackgroundConfig defaults() {
        return DEFAULTS;
    }

    public static BackgroundConfig load(Path path, Logger logger) {
        if (!Files.isRegularFile(path)) {
            return DEFAULTS;
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path));
            if (!parsed.isJsonObject()) {
                logger.warn("Ignoring malformed HTR background configuration.");
                return DEFAULTS;
            }
            JsonObject json = parsed.getAsJsonObject();
            return new BackgroundConfig(
                    enumValue(json, "type", Type.class, DEFAULTS.type, logger),
                    stringValue(json, "imageFile", "", logger),
                    intValue(json, "blur", DEFAULTS.blur, 0, 30, logger),
                    intValue(json, "dim", DEFAULTS.dim, 0, 100, logger),
                    enumValue(json, "fitMode", FitMode.class, DEFAULTS.fitMode, logger),
                    enumValue(json, "animationStyle", AnimationStyle.class,
                            DEFAULTS.animationStyle, logger),
                    intValue(json, "speedPercent", DEFAULTS.speedPercent, 25, 200, logger)
            );
        } catch (IOException | JsonParseException | IllegalStateException | NumberFormatException error) {
            logger.warn("Could not read HTR background configuration; defaults will be used.", error);
            return DEFAULTS;
        }
    }

    public void save(Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        JsonObject json = new JsonObject();
        json.addProperty("type", type.name().toLowerCase(Locale.ROOT));
        json.addProperty("imageFile", imageFile);
        json.addProperty("blur", blur);
        json.addProperty("dim", dim);
        json.addProperty("fitMode", fitMode.name().toLowerCase(Locale.ROOT));
        json.addProperty("animationStyle", animationStyle.name().toLowerCase(Locale.ROOT));
        json.addProperty("speedPercent", speedPercent);
        Files.writeString(path, json.toString() + System.lineSeparator());
    }

    public BackgroundConfig withType(Type value) {
        return new BackgroundConfig(value, imageFile, blur, dim, fitMode, animationStyle, speedPercent);
    }

    public BackgroundConfig withImageFile(String value) {
        return new BackgroundConfig(Type.IMAGE, value, blur, dim, fitMode, animationStyle, speedPercent);
    }

    public BackgroundConfig withoutImage() {
        return new BackgroundConfig(Type.GRADIENT, "", blur, dim, fitMode, animationStyle, speedPercent);
    }

    public BackgroundConfig withBlur(int value) {
        return new BackgroundConfig(type, imageFile, value, dim, fitMode, animationStyle, speedPercent);
    }

    public BackgroundConfig withDim(int value) {
        return new BackgroundConfig(type, imageFile, blur, value, fitMode, animationStyle, speedPercent);
    }

    public BackgroundConfig withFitMode(FitMode value) {
        return new BackgroundConfig(type, imageFile, blur, dim, value, animationStyle, speedPercent);
    }

    public BackgroundConfig withAnimationStyle(AnimationStyle value) {
        return new BackgroundConfig(type, imageFile, blur, dim, fitMode, value, speedPercent);
    }

    public BackgroundConfig withSpeedPercent(int value) {
        return new BackgroundConfig(type, imageFile, blur, dim, fitMode, animationStyle, value);
    }

    private static String safeImageFile(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        if (value.contains("/") || value.contains("\\") || !value.matches("(?i).+\\.(png|jpe?g)")) {
            return "";
        }
        return value;
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static String stringValue(JsonObject json, String key, String fallback, Logger logger) {
        JsonElement element = json.get(key);
        if (element == null) {
            return fallback;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return element.getAsString();
        }
        logger.warn("Ignoring invalid HTR background setting '{}'.", key);
        return fallback;
    }

    private static int intValue(
            JsonObject json,
            String key,
            int fallback,
            int minimum,
            int maximum,
            Logger logger
    ) {
        JsonElement element = json.get(key);
        if (element == null) {
            return fallback;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            logger.warn("Ignoring invalid HTR background setting '{}'.", key);
            return fallback;
        }
        try {
            int value = element.getAsInt();
            if (value < minimum || value > maximum) {
                logger.warn("Ignoring out-of-range HTR background setting '{}'.", key);
                return fallback;
            }
            return value;
        } catch (NumberFormatException error) {
            logger.warn("Ignoring invalid HTR background setting '{}'.", key, error);
            return fallback;
        }
    }

    private static <T extends Enum<T>> T enumValue(
            JsonObject json,
            String key,
            Class<T> type,
            T fallback,
            Logger logger
    ) {
        String value = stringValue(json, key, fallback.name(), logger);
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException error) {
            logger.warn("Ignoring unsupported HTR background setting '{}'.", key);
            return fallback;
        }
    }

    public enum Type {
        GRADIENT,
        IMAGE,
        ANIMATED
    }

    public enum FitMode {
        COVER,
        CONTAIN,
        STRETCH
    }

    public enum AnimationStyle {
        ORBS,
        PARTICLES,
        AURORA
    }
}
