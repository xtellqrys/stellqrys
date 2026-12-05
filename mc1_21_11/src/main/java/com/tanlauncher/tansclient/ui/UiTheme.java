package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.config.ThemeConfig;
import com.tanlauncher.tansclient.config.ThemeRegistry;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class UiTheme {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final Identifier INTER_FONT = Identifier.fromNamespaceAndPath("tansclient", "inter");
    private static final FontDescription WORDMARK_FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("tansclient", "fraktur"));
    public static final int WORDMARK_HEIGHT = 40;
    private static ThemeConfig currentTheme = ThemeConfig.defaults();
    private static final int[] GRADIENT_LOOKUP = new int[256];
    private static final int TEXT_CACHE_SIZE = 256;
    private static final Map<String, FontDescription> FONT_CACHE = new HashMap<>();
    private static final Set<String> WARNED_FONT_RESOURCES = ConcurrentHashMap.newKeySet();
    private static final Map<String, Component> TEXT_CACHE = createTextCache();
    public static int BG = 0xFF120E1B;
    public static int GRADIENT_START = 0xFF171020;
    public static int GRADIENT_MIDDLE = 0xFF7041B8;
    public static int GRADIENT_END = 0xFF25153A;
    public static int GRADIENT_ANGLE = 135;
    public static double GRADIENT_DIRECTION_X;
    public static double GRADIENT_DIRECTION_Y = -1.0;
    public static boolean BLUR_ENABLED = true;
    public static boolean REDUCE_MOTION;
    public static int BLUR_RADIUS = 18;
    public static FontDescription FONT = FontDescription.DEFAULT;
    public static int PANEL = 0xF011141B;
    public static int HEADER = 0xF0191D26;
    public static int SIDEBAR = 0xD91A1E27;
    public static int CARD = 0xD9232731;
    public static int CARD_HOVER = 0xE02C313D;
    public static int BORDER = 0xFF3B414D;
    public static int BACKDROP = 0x52000000;
    public static int SHADOW = 0x66000000;
    public static int TEXT = 0xFFF2F3F6;
    public static int TEXT_SECONDARY = 0xFFADB4C0;
    public static int TEXT_MUTED = 0xFF818A98;
    public static int ACCENT = 0xFFB18CFF;
    public static int ACCENT_2 = 0xFFB18CFF;
    public static int BUTTON_FILL = ACCENT;
    public static int BUTTON_HOVER_FILL = 0xFFBFA1FF;
    public static int BUTTON_SELECTED_FILL = ACCENT;
    public static int BUTTON_SELECTED_HOVER_FILL = BUTTON_HOVER_FILL;
    public static int BUTTON_PRESSED_FILL = 0xFF8E70CD;
    public static int BUTTON_DISABLED_FILL = 0xFF57436E;
    public static int BUTTON_BORDER = ACCENT;
    public static int BUTTON_HOVER_BORDER = BUTTON_HOVER_FILL;
    public static int BUTTON_SELECTED_BORDER = BUTTON_HOVER_FILL;
    public static int BUTTON_DISABLED_BORDER = BUTTON_DISABLED_FILL;
    public static int SUCCESS = 0xFF66D49B;
    public static int DANGER = 0xFFFF7A7A;
    public static int LOCKED = 0xFF818A98;
    public static final int CONTROL_HEIGHT = UiMetrics.CONTROL_HEIGHT;
    public static final int SMALL_CONTROL_HEIGHT = UiMetrics.SMALL_CONTROL_HEIGHT;
    public static int RADIUS_SMALL = UiMetrics.RADIUS_SMALL;
    public static int RADIUS_LARGE = UiMetrics.RADIUS_LARGE;
    public static int RADIUS_PANEL = UiMetrics.RADIUS_PANEL;
    public static final int ICON_SMALL = UiMetrics.ICON_SMALL;
    public static final int ICON_MEDIUM = UiMetrics.ICON_MEDIUM;
    public static final int ICON_LARGE = UiMetrics.ICON_LARGE;
    public static int FONT_DISPLAY = UiMetrics.FONT_DISPLAY;
    public static int FONT_PAGE_TITLE = UiMetrics.FONT_PAGE_TITLE;
    public static int FONT_TITLE = UiMetrics.FONT_TITLE;
    public static int FONT_HEADING = UiMetrics.FONT_HEADING;
    public static int FONT_BODY = UiMetrics.FONT_BODY;
    public static int FONT_CAPTION = UiMetrics.FONT_CAPTION;
    public static int FONT_SMALL = UiMetrics.FONT_SMALL;
    public static int HOVER_TRANSITION_MILLIS = 120;
    public static int MOTION_NORMAL_MILLIS = 200;
    public static int MOTION_SLOW_MILLIS = 300;
    public static int SPACE_1 = UiMetrics.SPACE_1;
    public static int SPACE_2 = UiMetrics.SPACE_2;
    public static int SPACE_3 = UiMetrics.SPACE_3;
    public static int SPACE_4 = UiMetrics.SPACE_4;
    public static int SPACE_5 = UiMetrics.SPACE_5;
    public static int SPACE_6 = UiMetrics.SPACE_6;
    public static int SPACE_7 = UiMetrics.SPACE_7;

    static {
        cacheGradientColors();
    }

    public static void apply(ThemeConfig theme) {
        currentTheme = theme;
        ThemeRegistry.Palette palette = ThemeRegistry.palette(theme);
        int background = palette.background() & 0x00FFFFFF;
        int accent = palette.accent() & 0x00FFFFFF;
        ThemeConfig.DesignTokens tokens = theme.designTokens();
        ThemeConfig.Glass glass = tokens.glass();
        ThemeConfig.TypeSizes type = tokens.typography().sizes();
        ThemeConfig.Radii radii = tokens.radii();
        ThemeConfig.Spacing spacing = tokens.spacing();

        GRADIENT_START = palette.gradientStart();
        GRADIENT_MIDDLE = palette.gradientMiddle();
        GRADIENT_END = palette.gradientEnd();
        GRADIENT_ANGLE = theme.gradientAngle();
        double gradientRadians = Math.toRadians(GRADIENT_ANGLE - 90.0);
        GRADIENT_DIRECTION_X = Math.cos(gradientRadians);
        GRADIENT_DIRECTION_Y = Math.sin(gradientRadians);
        BG = palette.background();
        BLUR_ENABLED = theme.blurEnabled() && glass.blurRadius() > 0;
        REDUCE_MOTION = theme.reduceMotion();
        BLUR_RADIUS = BLUR_ENABLED ? glass.blurRadius() : 0;
        FontDescription nextFont = resolveFont(theme.fontFamily());
        if (!nextFont.equals(FONT)) {
            TEXT_CACHE.clear();
        }
        FONT = nextFont;
        PANEL = withAlpha(background, alpha(glass.surfaceOpacity()));
        HEADER = withAlpha(mix(background, palette.primary() & 0x00FFFFFF, 0.12),
                alpha(glass.strongSurfaceOpacity()));
        SIDEBAR = withAlpha(mix(background, accent, 0.08), alpha(glass.subtleSurfaceOpacity()));
        CARD = withAlpha(mix(background, accent, 0.06), alpha(glass.subtleSurfaceOpacity()));
        CARD_HOVER = withAlpha(mix(background, accent, 0.18), alpha(glass.strongSurfaceOpacity()));
        BORDER = withAlpha(mix(background, accent, 0.42), alpha(glass.borderOpacity()));
        BACKDROP = withAlpha(mix(background, palette.primary() & 0x00FFFFFF, 0.08),
                alpha(Math.max(28, glass.subtleSurfaceOpacity() / 2)));
        SHADOW = withAlpha(0x000000, alpha(glass.shadowOpacity()));
        ACCENT = palette.accent();
        ACCENT_2 = palette.accent();
        int hoverAccent = mix(accent, 0xFFFFFF, 0.14);
        BUTTON_FILL = 0xFF000000 | accent;
        BUTTON_HOVER_FILL = 0xFF000000 | hoverAccent;
        BUTTON_SELECTED_FILL = BUTTON_FILL;
        BUTTON_SELECTED_HOVER_FILL = BUTTON_HOVER_FILL;
        BUTTON_PRESSED_FILL = 0xFF000000 | mix(accent, background, 0.20);
        BUTTON_DISABLED_FILL = 0xFF000000 | mix(accent, background, 0.40);
        BUTTON_BORDER = BUTTON_FILL;
        BUTTON_HOVER_BORDER = BUTTON_HOVER_FILL;
        BUTTON_SELECTED_BORDER = BUTTON_HOVER_FILL;
        BUTTON_DISABLED_BORDER = BUTTON_DISABLED_FILL;
        cacheGradientColors();
        SUCCESS = theme.successColor();
        DANGER = theme.dangerColor();
        RADIUS_LARGE = theme.cornerRadius();
        RADIUS_SMALL = radii.sm();
        RADIUS_PANEL = radii.panel();
        FONT_DISPLAY = type.display();
        FONT_PAGE_TITLE = type.pageTitle();
        FONT_TITLE = type.title();
        FONT_HEADING = type.heading();
        FONT_BODY = type.body();
        FONT_CAPTION = type.caption();
        FONT_SMALL = type.small();
        HOVER_TRANSITION_MILLIS = tokens.motion().fast();
        MOTION_NORMAL_MILLIS = tokens.motion().normal();
        MOTION_SLOW_MILLIS = tokens.motion().slow();
        SPACE_1 = spacing.xs();
        SPACE_2 = spacing.sm();
        SPACE_3 = spacing.md();
        SPACE_4 = spacing.lg();
        SPACE_5 = spacing.xl();
        SPACE_6 = spacing.xxl();
        SPACE_7 = spacing.xxxl();

        if (luminance(background) > 0.58) {
            TEXT = 0xFF20232B;
            TEXT_SECONDARY = 0xFF4A5260;
            TEXT_MUTED = 0xFF687283;
        } else {
            TEXT = 0xFFF2F3F6;
            TEXT_SECONDARY = 0xFFADB4C0;
            TEXT_MUTED = 0xFF818A98;
        }
        LOCKED = TEXT_MUTED;
        UiButtonRenderer.applyThemeColors();
    }

    public static ThemeConfig currentTheme() {
        return currentTheme;
    }

    public static int gradientColorAt(double position) {
        int index = Math.max(0, Math.min(GRADIENT_LOOKUP.length - 1,
                (int) Math.round(position * (GRADIENT_LOOKUP.length - 1))));
        return GRADIENT_LOOKUP[index];
    }

    public static Component text(String text) {
        return TEXT_CACHE.computeIfAbsent(text,
                value -> Component.literal(value).withStyle(style -> style.withFont(FONT)));
    }

    public static Component text(Component text) {
        return text.copy().withStyle(style -> style.withFont(FONT));
    }

    public static Component wordmark() {
        return Component.literal(".gg/htrdx").withStyle(style -> style.withFont(WORDMARK_FONT));
    }

    private static FontDescription resolveFont(String fontFamily) {
        FontDescription cached = FONT_CACHE.get(fontFamily);
        if (cached != null) {
            return cached;
        }
        FontDescription resolved = loadFont(fontFamily);
        FONT_CACHE.put(fontFamily, resolved);
        return resolved;
    }

    private static FontDescription loadFont(String fontFamily) {
        Identifier fontIdentifier;
        try {
            fontIdentifier = Identifier.parse(fontFamily);
        } catch (IllegalArgumentException error) {
            warnMissingFontOnce(fontFamily, "Invalid HTR font identifier", error);
            return FontDescription.DEFAULT;
        }
        if (!INTER_FONT.equals(fontIdentifier)) {
            return new FontDescription.Resource(fontIdentifier);
        }

        try (InputStream jsonStream = UiTheme.class.getResourceAsStream(
                     "/assets/tansclient/font/inter.json");
             InputStream fontStream = UiTheme.class.getResourceAsStream(
                     "/assets/tansclient/font/roboto-medium.ttf")) {
            if (jsonStream == null || fontStream == null) {
                throw new IOException("Bundled HTR font resources are missing.");
            }

            JsonObject definition = JsonParser.parseReader(
                    new InputStreamReader(jsonStream, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray providers = definition.getAsJsonArray("providers");
            if (providers == null) {
                throw new IllegalStateException("Inter font definition has no providers.");
            }
            boolean hasRoboto = false;
            boolean hasVanillaFallback = false;
            boolean hasUnicodeFallback = false;
            for (JsonElement element : providers) {
                JsonObject provider = element.getAsJsonObject();
                JsonElement typeValue = provider.get("type");
                if (typeValue == null || !typeValue.isJsonPrimitive()) {
                    throw new IllegalStateException("Inter font provider has no valid type.");
                }
                String type = typeValue.getAsString();
                JsonElement file = provider.get("file");
                JsonElement id = provider.get("id");
                hasRoboto |= type.equals("ttf")
                        && file != null
                        && file.isJsonPrimitive()
                        && file.getAsString().equals("tansclient:roboto-medium.ttf");
                hasVanillaFallback |= type.equals("reference")
                        && id != null
                        && id.isJsonPrimitive()
                        && id.getAsString().equals("minecraft:default");
                hasUnicodeFallback |= type.equals("reference")
                        && id != null
                        && id.isJsonPrimitive()
                        && id.getAsString().equals("minecraft:uniform");
            }
            if (!hasRoboto || !hasVanillaFallback || !hasUnicodeFallback) {
                throw new IllegalStateException(
                        "HTR font definition is missing Roboto or a vanilla glyph fallback.");
            }
            validateBundledFontResource("tansclient:font/inter/intervariable.ttf",
                    "/assets/tansclient/font/inter/intervariable.ttf");
            validateBundledFontResource("tansclient:font/fraktur/unifrakturmaguntia-book.ttf",
                    "/assets/tansclient/font/fraktur/unifrakturmaguntia-book.ttf");

            Font font = Font.createFont(Font.TRUETYPE_FONT, fontStream);
            if (font.canDisplayUpTo("HTR Launcher 0123456789 AaZz?!-") >= 0) {
                throw new FontFormatException("Roboto is missing required launcher glyphs.");
            }
            return new FontDescription.Resource(fontIdentifier);
        } catch (IOException | FontFormatException | IllegalStateException | JsonParseException error) {
            warnMissingFontOnce("tansclient:inter", "HTR UI font could not be loaded", error);
            return FontDescription.DEFAULT;
        }
    }

    private static void validateBundledFontResource(String identifier, String resourcePath) {
        if (UiTheme.class.getResourceAsStream(resourcePath) == null) {
            warnMissingFontOnce(identifier, "Bundled HTR font file is missing", null);
        }
    }

    private static void warnMissingFontOnce(String identifier, String message, Throwable error) {
        if (!WARNED_FONT_RESOURCES.add(identifier)) {
            return;
        }
        if (error == null) {
            LOGGER.warn("{}: {}; using Minecraft's default font.", message, identifier);
        } else {
            LOGGER.warn("{}: {}; using Minecraft's default font.", message, identifier, error);
        }
    }

    public static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF);
    }

    private static int alpha(int opacityPercent) {
        return Math.max(0, Math.min(255, Math.round(opacityPercent * 255.0F / 100.0F)));
    }

    private static int mix(int first, int second, double amount) {
        int red = (int) (((first >> 16) & 0xFF) * (1 - amount) + ((second >> 16) & 0xFF) * amount);
        int green = (int) (((first >> 8) & 0xFF) * (1 - amount) + ((second >> 8) & 0xFF) * amount);
        int blue = (int) ((first & 0xFF) * (1 - amount) + (second & 0xFF) * amount);
        return (red << 16) | (green << 8) | blue;
    }

    private static void cacheGradientColors() {
        for (int index = 0; index < GRADIENT_LOOKUP.length; index++) {
            double position = index / (double) (GRADIENT_LOOKUP.length - 1);
            int color = position <= 0.5
                    ? mix(GRADIENT_START, GRADIENT_MIDDLE, position * 2.0)
                    : mix(GRADIENT_MIDDLE, GRADIENT_END, (position - 0.5) * 2.0);
            GRADIENT_LOOKUP[index] = 0xFF000000 | (color & 0x00FFFFFF);
        }
    }

    private static double luminance(int color) {
        double red = ((color >> 16) & 0xFF) / 255.0;
        double green = ((color >> 8) & 0xFF) / 255.0;
        double blue = (color & 0xFF) / 255.0;
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue;
    }

    private static Map<String, Component> createTextCache() {
        return new LinkedHashMap<>(TEXT_CACHE_SIZE, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Component> eldest) {
                return size() > TEXT_CACHE_SIZE;
            }
        };
    }

    private UiTheme() {}
}
