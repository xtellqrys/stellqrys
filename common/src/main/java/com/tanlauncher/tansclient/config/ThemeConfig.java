package com.tanlauncher.tansclient.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public record ThemeConfig(
        int primaryColor,
        int accentColor,
        int backgroundColor,
        int cornerRadius,
        int gradientStartColor,
        int gradientMiddleColor,
        int gradientEndColor,
        int gradientAngle,
        String fontFamily,
        boolean blurEnabled,
        boolean reduceMotion,
        DesignTokens designTokens,
        int successColor,
        int dangerColor,
        String presetId
) {
    private static final String DEFAULT_FONT = "tansclient:inter";
    private static final DesignTokens DEFAULT_TOKENS = DesignTokens.defaults();
    private static final ThemeRegistry.Palette DEFAULT_PALETTE = ThemeRegistry.preset("purple");
    private static final ThemeConfig DEFAULTS = new ThemeConfig(
            DEFAULT_PALETTE.primary(),
            DEFAULT_PALETTE.accent(),
            DEFAULT_PALETTE.background(),
            12,
            DEFAULT_PALETTE.gradientStart(),
            DEFAULT_PALETTE.gradientMiddle(),
            DEFAULT_PALETTE.gradientEnd(),
            135,
            DEFAULT_FONT,
            true,
            false,
            DEFAULT_TOKENS,
            0xFF66D49B,
            0xFFFF7A7A,
            "purple"
    );

    public ThemeConfig(
            int primaryColor,
            int accentColor,
            int backgroundColor,
            int cornerRadius,
            int gradientStartColor,
            int gradientEndColor,
            String fontFamily,
            boolean blurEnabled
    ) {
        this(primaryColor, accentColor, backgroundColor, cornerRadius, gradientStartColor,
                    primaryColor, gradientEndColor, 135, fontFamily, blurEnabled, false, DEFAULT_TOKENS,
                0xFF66D49B, 0xFFFF7A7A, ThemeRegistry.CUSTOM_ID);
    }

    public ThemeConfig(int primaryColor, int accentColor, int backgroundColor, int cornerRadius) {
        this(
                primaryColor,
                accentColor,
                backgroundColor,
                cornerRadius,
                backgroundColor,
                primaryColor,
                mix(backgroundColor, primaryColor, 0.12),
                135,
                DEFAULT_FONT,
                true,
                false,
                DEFAULT_TOKENS,
                0xFF66D49B,
                0xFFFF7A7A,
                ThemeRegistry.CUSTOM_ID
        );
    }

    public static ThemeConfig load(Path path, Logger logger) {
        if (!Files.isRegularFile(path)) {
            return DEFAULTS;
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path));
            if (!parsed.isJsonObject()) {
                logger.warn("Ignoring malformed HTR theme configuration.");
                return DEFAULTS;
            }
            JsonObject root = parsed.getAsJsonObject();
            int primaryColor = color(root, "primaryColor", DEFAULTS.primaryColor(), logger);
            int backgroundColor = color(root, "backgroundColor", DEFAULTS.backgroundColor(), logger);
            return new ThemeConfig(
                    primaryColor,
                    color(root, "accentColor", DEFAULTS.accentColor(), logger),
                    backgroundColor,
                    cornerRadius(root, logger),
                    color(root, "gradientStart", backgroundColor, logger),
                    color(root, "gradientMiddle", primaryColor, logger),
                    color(root, "gradientEnd", mix(backgroundColor, primaryColor, 0.12), logger),
                    gradientAngle(root, logger),
                    fontFamily(root, logger),
                    blurEnabled(root, logger),
                    reduceMotion(root, logger),
                    DesignTokens.parse(root.get("designTokens"), logger),
                    color(root, "successColor", DEFAULTS.successColor(), logger),
                    color(root, "dangerColor", DEFAULTS.dangerColor(), logger),
                    presetId(root, logger)
            );
        } catch (IOException | JsonParseException | IllegalStateException error) {
            logger.warn("Could not read HTR theme configuration; default colors will be used.", error);
            return DEFAULTS;
        }
    }

    public static ThemeConfig defaults() {
        return DEFAULTS;
    }

    public ThemeConfig withPreset(String id) {
        if (ThemeRegistry.CUSTOM_ID.equals(id)) {
            return copy(primaryColor, accentColor, backgroundColor, gradientStartColor,
                    gradientMiddleColor, gradientEndColor, id);
        }
        ThemeRegistry.Palette palette = ThemeRegistry.preset(id);
        return copy(palette.primary(), palette.accent(), palette.background(),
                palette.gradientStart(), palette.gradientMiddle(), palette.gradientEnd(), palette.id());
    }

    public ThemeConfig withCustomAccent(int color) {
        int opaqueColor = 0xFF000000 | (color & 0x00FFFFFF);
        return withCustomColors(primaryColor, opaqueColor, backgroundColor, cornerRadius);
    }

    public ThemeConfig withCustomColors(int primary, int accent, int background, int radius) {
        int opaquePrimary = 0xFF000000 | (primary & 0x00FFFFFF);
        int opaqueAccent = 0xFF000000 | (accent & 0x00FFFFFF);
        int opaqueBackground = 0xFF000000 | (background & 0x00FFFFFF);
        return copy(opaquePrimary, opaqueAccent, opaqueBackground,
                mix(opaqueBackground, opaqueAccent, 0.12),
                opaqueAccent,
                mix(opaqueBackground, opaqueAccent, 0.24),
                ThemeRegistry.CUSTOM_ID)
                .withCornerRadius(radius);
    }

    public ThemeConfig withCornerRadius(int radius) {
        return new ThemeConfig(primaryColor, accentColor, backgroundColor, radius, gradientStartColor,
                gradientMiddleColor, gradientEndColor, gradientAngle, fontFamily, blurEnabled,
                reduceMotion, designTokens, successColor, dangerColor, presetId);
    }

    public ThemeConfig withThemeEditorValues(
            int accent,
            int gradientStart,
            int gradientEnd,
            int panelOpacity,
            int radius
    ) {
        int boundedRadius = Math.max(2, Math.min(20, radius));
        int boundedOpacity = Math.max(60, Math.min(100, panelOpacity));
        Glass glass = designTokens.glass();
        DesignTokens updatedTokens = new DesignTokens(
                designTokens.spacing(),
                designTokens.typography(),
                new Radii(designTokens.radii().sm(), designTokens.radii().md(),
                        designTokens.radii().lg(), boundedRadius, designTokens.radii().pill()),
                new Glass(boundedOpacity, glass.strongSurfaceOpacity(), glass.subtleSurfaceOpacity(),
                        glass.blurRadius(), glass.borderOpacity(), glass.highlightOpacity(),
                        glass.shadowOpacity(), glass.shadowBlur()),
                designTokens.motion()
        );
        int opaqueAccent = 0xFF000000 | (accent & 0x00FFFFFF);
        int opaqueStart = 0xFF000000 | (gradientStart & 0x00FFFFFF);
        int opaqueEnd = 0xFF000000 | (gradientEnd & 0x00FFFFFF);
        int middle = opaqueStart == gradientStartColor && opaqueEnd == gradientEndColor
                ? gradientMiddleColor : mix(opaqueStart, opaqueEnd, 0.5);
        return new ThemeConfig(primaryColor, opaqueAccent, backgroundColor, boundedRadius,
                opaqueStart, middle, opaqueEnd, gradientAngle,
                fontFamily, blurEnabled, reduceMotion, updatedTokens, successColor, dangerColor,
                ThemeRegistry.CUSTOM_ID);
    }

    public void save(Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        JsonObject json = new JsonObject();
        json.add("primaryColor", new JsonPrimitive(toHex(primaryColor)));
        json.add("accentColor", new JsonPrimitive(toHex(accentColor)));
        json.add("backgroundColor", new JsonPrimitive(toHex(backgroundColor)));
        json.add("successColor", new JsonPrimitive(toHex(successColor)));
        json.add("dangerColor", new JsonPrimitive(toHex(dangerColor)));
        json.addProperty("cornerRadius", cornerRadius);
        json.add("gradientStart", new JsonPrimitive(toHex(gradientStartColor)));
        json.add("gradientMiddle", new JsonPrimitive(toHex(gradientMiddleColor)));
        json.add("gradientEnd", new JsonPrimitive(toHex(gradientEndColor)));
        json.addProperty("gradientAngle", gradientAngle);
        json.addProperty("fontFamily", fontFamily);
        json.addProperty("blurEnabled", blurEnabled);
        json.addProperty("reduceMotion", reduceMotion);
        json.addProperty("preset", presetId);
        json.add("designTokens", designTokens.toJson());
        Files.writeString(path, json.toString() + System.lineSeparator());
    }

    private ThemeConfig copy(
            int primary,
            int accent,
            int background,
            int gradientStart,
            int gradientMiddle,
            int gradientEnd,
            String preset
    ) {
        return new ThemeConfig(primary, accent, background, cornerRadius, gradientStart, gradientMiddle,
                gradientEnd, gradientAngle, fontFamily, blurEnabled, reduceMotion, designTokens,
                successColor, dangerColor, preset);
    }

    private static String presetId(JsonObject root, Logger logger) {
        JsonElement element = root.get("preset");
        if (element == null) {
            return ThemeRegistry.CUSTOM_ID;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            logger.warn("Ignoring invalid HTR theme preset.");
            return ThemeRegistry.CUSTOM_ID;
        }
        String value = element.getAsString().toLowerCase(java.util.Locale.ROOT);
        if (ThemeRegistry.CUSTOM_ID.equals(value)) {
            return value;
        }
        try {
            return ThemeRegistry.preset(value).id();
        } catch (IllegalArgumentException error) {
            logger.warn("Ignoring unknown HTR theme preset '{}'.", value);
            return ThemeRegistry.CUSTOM_ID;
        }
    }

    private static String toHex(int color) {
        return String.format(java.util.Locale.ROOT, "#%06X", color & 0x00FFFFFF);
    }

    private static int color(JsonObject root, String key, int fallback, Logger logger) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return fallback;
        }
        String value = element.getAsString();
        if (!value.matches("#[0-9a-fA-F]{6}")) {
            logger.warn("Ignoring invalid HTR theme color '{}'.", key);
            return fallback;
        }
        return 0xFF000000 | Integer.parseInt(value.substring(1), 16);
    }

    private static String fontFamily(JsonObject root, Logger logger) {
        JsonElement element = root.get("fontFamily");
        if (element == null) {
            return DEFAULTS.fontFamily();
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString();
            if (value.equals(DEFAULT_FONT) || value.equals("minecraft:default")
                    || value.equals("minecraft:uniform")) {
                return value;
            }
        }
        logger.warn("Ignoring unsupported HTR theme font family.");
        return DEFAULTS.fontFamily();
    }

    private static boolean blurEnabled(JsonObject root, Logger logger) {
        JsonElement element = root.get("blurEnabled");
        if (element == null) {
            return DEFAULTS.blurEnabled();
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            return element.getAsBoolean();
        }
        logger.warn("Ignoring invalid HTR theme blur setting.");
        return DEFAULTS.blurEnabled();
    }

    private static boolean reduceMotion(JsonObject root, Logger logger) {
        JsonElement element = root.get("reduceMotion");
        if (element == null) {
            return DEFAULTS.reduceMotion();
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            return element.getAsBoolean();
        }
        logger.warn("Ignoring invalid HTR reduced-motion setting.");
        return DEFAULTS.reduceMotion();
    }

    private static int cornerRadius(JsonObject root, Logger logger) {
        JsonElement element = root.get("cornerRadius");
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return DEFAULTS.cornerRadius();
        }
        int value;
        try {
            value = element.getAsInt();
        } catch (NumberFormatException error) {
            logger.warn("Ignoring invalid HTR theme corner radius.", error);
            return DEFAULTS.cornerRadius();
        }
        if (value < 2 || value > 20) {
            logger.warn("Ignoring out-of-range HTR theme corner radius.");
            return DEFAULTS.cornerRadius();
        }
        return value;
    }

    private static int gradientAngle(JsonObject root, Logger logger) {
        JsonElement element = root.get("gradientAngle");
        if (element == null) {
            return 135;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            logger.warn("Ignoring invalid HTR theme gradient angle.");
            return 135;
        }
        int value;
        try {
            value = element.getAsInt();
        } catch (NumberFormatException error) {
            logger.warn("Ignoring invalid HTR theme gradient angle.", error);
            return 135;
        }
        if (value < 0 || value > 360) {
            logger.warn("Ignoring out-of-range HTR theme gradient angle.");
            return 135;
        }
        return value;
    }

    private static int mix(int first, int second, double amount) {
        int red = (int) (((first >> 16) & 0xFF) * (1 - amount) + ((second >> 16) & 0xFF) * amount);
        int green = (int) (((first >> 8) & 0xFF) * (1 - amount) + ((second >> 8) & 0xFF) * amount);
        int blue = (int) ((first & 0xFF) * (1 - amount) + (second & 0xFF) * amount);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    public record DesignTokens(
            Spacing spacing,
            Typography typography,
            Radii radii,
            Glass glass,
            Motion motion
    ) {
        public static DesignTokens defaults() {
            return new DesignTokens(
                    new Spacing(4, 8, 12, 16, 24, 32, 48),
                    new Typography(
                            new TypeSizes(12, 11, 14, 16, 20, 28, 40),
                            new TypeLineHeights(16, 16, 21, 24, 28, 34, 48)
                    ),
                    new Radii(10, 14, 20, 28, 999),
                    new Glass(82, 94, 62, 18, 8, 10, 58, 38),
                    new Motion(120, 200, 300)
            );
        }

        private static DesignTokens parse(JsonElement value, Logger logger) {
            if (value == null) {
                return defaults();
            }
            if (!value.isJsonObject()) {
                logger.warn("Ignoring malformed HTR design tokens.");
                return defaults();
            }
            JsonObject tokens = value.getAsJsonObject();
            DesignTokens fallback = defaults();
            JsonObject spacing = section(tokens, "spacing", logger);
            JsonObject typography = section(tokens, "typography", logger);
            JsonObject sizes = section(typography, "sizes", logger);
            JsonObject lineHeights = section(typography, "lineHeights", logger);
            JsonObject radii = section(tokens, "radii", logger);
            JsonObject glass = section(tokens, "glass", logger);
            JsonObject motion = section(tokens, "motion", logger);
            return new DesignTokens(
                    new Spacing(
                            readToken(spacing, "xs", fallback.spacing.xs, 4, 8, logger),
                            readToken(spacing, "sm", fallback.spacing.sm, 4, 12, logger),
                            readToken(spacing, "md", fallback.spacing.md, 4, 16, logger),
                            readToken(spacing, "lg", fallback.spacing.lg, 4, 24, logger),
                            readToken(spacing, "xl", fallback.spacing.xl, 8, 32, logger),
                            readToken(spacing, "xxl", fallback.spacing.xxl, 12, 48, logger),
                            readToken(spacing, "xxxl", fallback.spacing.xxxl, 16, 64, logger)
                    ),
                    new Typography(
                            new TypeSizes(
                                    readToken(sizes, "caption", fallback.typography.sizes.caption, 10, 14, logger),
                                    readToken(sizes, "small", fallback.typography.sizes.small, 10, 14, logger),
                                    readToken(sizes, "body", fallback.typography.sizes.body, 12, 18, logger),
                                    readToken(sizes, "title", fallback.typography.sizes.title, 14, 22, logger),
                                    readToken(sizes, "heading", fallback.typography.sizes.heading, 16, 28, logger),
                                    readToken(sizes, "pageTitle", fallback.typography.sizes.pageTitle, 20, 36, logger),
                                    readToken(sizes, "display", fallback.typography.sizes.display, 28, 64, logger)
                            ),
                            new TypeLineHeights(
                                    readToken(lineHeights, "caption", fallback.typography.lineHeights.caption, 12, 20, logger),
                                    readToken(lineHeights, "small", fallback.typography.lineHeights.small, 12, 20, logger),
                                    readToken(lineHeights, "body", fallback.typography.lineHeights.body, 16, 28, logger),
                                    readToken(lineHeights, "title", fallback.typography.lineHeights.title, 18, 32, logger),
                                    readToken(lineHeights, "heading", fallback.typography.lineHeights.heading, 20, 40, logger),
                                    readToken(lineHeights, "pageTitle", fallback.typography.lineHeights.pageTitle, 24, 48, logger),
                                    readToken(lineHeights, "display", fallback.typography.lineHeights.display, 32, 72, logger)
                            )
                    ),
                    new Radii(
                            readToken(radii, "sm", fallback.radii.sm, 2, 12, logger),
                            readToken(radii, "md", fallback.radii.md, 6, 16, logger),
                            readToken(radii, "lg", fallback.radii.lg, 10, 24, logger),
                            readToken(radii, "panel", fallback.radii.panel, 16, 32, logger),
                            readToken(radii, "pill", fallback.radii.pill, 999, 999, logger)
                    ),
                    new Glass(
                            readToken(glass, "surfaceOpacity", fallback.glass.surfaceOpacity, 60, 100, logger),
                            readToken(glass, "strongSurfaceOpacity", fallback.glass.strongSurfaceOpacity, 70, 100, logger),
                            readToken(glass, "subtleSurfaceOpacity", fallback.glass.subtleSurfaceOpacity, 40, 100, logger),
                            readToken(glass, "blurRadius", fallback.glass.blurRadius, 0, 32, logger),
                            readToken(glass, "borderOpacity", fallback.glass.borderOpacity, 10, 80, logger),
                            readToken(glass, "highlightOpacity", fallback.glass.highlightOpacity, 0, 30, logger),
                            readToken(glass, "shadowOpacity", fallback.glass.shadowOpacity, 0, 90, logger),
                            readToken(glass, "shadowBlur", fallback.glass.shadowBlur, 0, 64, logger)
                    ),
                    new Motion(
                            readToken(motion, "fast", fallback.motion.fast, 0, 500, logger),
                            readToken(motion, "normal", fallback.motion.normal, 0, 700, logger),
                            readToken(motion, "slow", fallback.motion.slow, 0, 1000, logger)
                    )
            );
        }

        private JsonObject toJson() {
            JsonObject result = new JsonObject();
            JsonObject spacingJson = new JsonObject();
            spacingJson.addProperty("xs", spacing.xs);
            spacingJson.addProperty("sm", spacing.sm);
            spacingJson.addProperty("md", spacing.md);
            spacingJson.addProperty("lg", spacing.lg);
            spacingJson.addProperty("xl", spacing.xl);
            spacingJson.addProperty("xxl", spacing.xxl);
            spacingJson.addProperty("xxxl", spacing.xxxl);
            result.add("spacing", spacingJson);

            JsonObject sizes = new JsonObject();
            sizes.addProperty("caption", typography.sizes.caption);
            sizes.addProperty("small", typography.sizes.small);
            sizes.addProperty("body", typography.sizes.body);
            sizes.addProperty("title", typography.sizes.title);
            sizes.addProperty("heading", typography.sizes.heading);
            sizes.addProperty("pageTitle", typography.sizes.pageTitle);
            sizes.addProperty("display", typography.sizes.display);
            JsonObject lineHeights = new JsonObject();
            lineHeights.addProperty("caption", typography.lineHeights.caption);
            lineHeights.addProperty("small", typography.lineHeights.small);
            lineHeights.addProperty("body", typography.lineHeights.body);
            lineHeights.addProperty("title", typography.lineHeights.title);
            lineHeights.addProperty("heading", typography.lineHeights.heading);
            lineHeights.addProperty("pageTitle", typography.lineHeights.pageTitle);
            lineHeights.addProperty("display", typography.lineHeights.display);
            JsonObject typographyJson = new JsonObject();
            typographyJson.add("sizes", sizes);
            typographyJson.add("lineHeights", lineHeights);
            result.add("typography", typographyJson);

            JsonObject radiiJson = new JsonObject();
            radiiJson.addProperty("sm", radii.sm);
            radiiJson.addProperty("md", radii.md);
            radiiJson.addProperty("lg", radii.lg);
            radiiJson.addProperty("panel", radii.panel);
            radiiJson.addProperty("pill", radii.pill);
            result.add("radii", radiiJson);

            JsonObject glassJson = new JsonObject();
            glassJson.addProperty("surfaceOpacity", glass.surfaceOpacity);
            glassJson.addProperty("strongSurfaceOpacity", glass.strongSurfaceOpacity);
            glassJson.addProperty("subtleSurfaceOpacity", glass.subtleSurfaceOpacity);
            glassJson.addProperty("blurRadius", glass.blurRadius);
            glassJson.addProperty("borderOpacity", glass.borderOpacity);
            glassJson.addProperty("highlightOpacity", glass.highlightOpacity);
            glassJson.addProperty("shadowOpacity", glass.shadowOpacity);
            glassJson.addProperty("shadowBlur", glass.shadowBlur);
            result.add("glass", glassJson);

            JsonObject motionJson = new JsonObject();
            motionJson.addProperty("fast", motion.fast);
            motionJson.addProperty("normal", motion.normal);
            motionJson.addProperty("slow", motion.slow);
            result.add("motion", motionJson);
            return result;
        }
    }

    public record Spacing(int xs, int sm, int md, int lg, int xl, int xxl, int xxxl) {}

    public record Typography(TypeSizes sizes, TypeLineHeights lineHeights) {}

    public record TypeSizes(int caption, int small, int body, int title, int heading, int pageTitle, int display) {}

    public record TypeLineHeights(
            int caption,
            int small,
            int body,
            int title,
            int heading,
            int pageTitle,
            int display
    ) {}

    public record Radii(int sm, int md, int lg, int panel, int pill) {}

    public record Glass(
            int surfaceOpacity,
            int strongSurfaceOpacity,
            int subtleSurfaceOpacity,
            int blurRadius,
            int borderOpacity,
            int highlightOpacity,
            int shadowOpacity,
            int shadowBlur
    ) {}

    public record Motion(int fast, int normal, int slow) {}

    private static JsonObject section(JsonObject root, String key, Logger logger) {
        JsonElement element = root.get(key);
        if (element == null) {
            return new JsonObject();
        }
        if (element.isJsonObject()) {
            return element.getAsJsonObject();
        }
        logger.warn("Ignoring malformed HTR design token section '{}'.", key);
        return new JsonObject();
    }

    private static int readToken(JsonObject section, String key, int fallback, int minimum, int maximum,
                                 Logger logger) {
        JsonElement element = section.get(key);
        if (element == null) {
            return fallback;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            logger.warn("Ignoring invalid HTR design token '{}'.", key);
            return fallback;
        }
        try {
            int value = element.getAsInt();
            if (value < minimum || value > maximum) {
                logger.warn("Ignoring out-of-range HTR design token '{}'.", key);
                return fallback;
            }
            return value;
        } catch (NumberFormatException error) {
            logger.warn("Ignoring invalid HTR design token '{}'.", key, error);
            return fallback;
        }
    }
}
