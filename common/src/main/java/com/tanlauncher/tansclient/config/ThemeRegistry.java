package com.tanlauncher.tansclient.config;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class ThemeRegistry {
    public static final String CUSTOM_ID = "custom";

    private static final List<Palette> PRESETS = List.of(
            new Palette("purple", "Purple", 0xFF8F5BE8, 0xFFB18CFF, 0xFF120E1B,
                    0xFF171020, 0xFF7041B8, 0xFF25153A,
                    0xFF21133F, 0xFF2A1A4A, 0xFF493075, 0xFF5A4184,
                    0xFF180F2B, 0xFF1B1525, 0xFF3A2270, 0xFF8468B8,
                    0xFF705294, 0xFF302641),
            new Palette("ocean", "Ocean", 0xFF168DAB, 0xFF42C6D9, 0xFF0B151B,
                    0xFF0C1C25, 0xFF167F99, 0xFF102C38,
                    0xFF102B34, 0xFF16404C, 0xFF1B5966, 0xFF247080,
                    0xFF0A2028, 0xFF14232A, 0xFF1B5361, 0xFF42C6D9,
                    0xFF2C8495, 0xFF26353A),
            new Palette("sunset", "Sunset", 0xFFDB654B, 0xFFFFA06E, 0xFF1B1115,
                    0xFF211318, 0xFFC35455, 0xFF3A1D29,
                    0xFF3A211F, 0xFF53302A, 0xFF744337, 0xFF96523E,
                    0xFF2A1718, 0xFF281D1C, 0xFF663D35, 0xFFFFA06E,
                    0xFF9A5A4A, 0xFF3B2A29),
            new Palette("forest", "Forest", 0xFF3C9C68, 0xFF72D59A, 0xFF0E1713,
                    0xFF101D16, 0xFF287A53, 0xFF153526,
                    0xFF1C3526, 0xFF274C35, 0xFF356A48, 0xFF43875A,
                    0xFF13271B, 0xFF18221B, 0xFF2E6144, 0xFF72D59A,
                    0xFF41815A, 0xFF29382D),
            new Palette("mono", "Mono", 0xFF777E8B, 0xFFB8C0CC, 0xFF111317,
                    0xFF17191E, 0xFF555D69, 0xFF252930,
                    0xFF272B32, 0xFF363B44, 0xFF454B55, 0xFF555C67,
                    0xFF1B1E23, 0xFF22252A, 0xFF3A3F48, 0xFFB8C0CC,
                    0xFF737B87, 0xFF30343A)
    );
    private static final Map<String, Palette> BY_ID = PRESETS.stream()
            .collect(Collectors.toUnmodifiableMap(Palette::id, Function.identity()));

    public static List<Palette> presets() {
        return PRESETS;
    }

    public static Palette preset(String id) {
        Palette palette = BY_ID.get(id == null ? "" : id.toLowerCase(Locale.ROOT));
        if (palette == null) {
            throw new IllegalArgumentException("Unknown theme preset: " + id);
        }
        return palette;
    }

    public static Palette palette(ThemeConfig theme) {
        if (!CUSTOM_ID.equals(theme.presetId())) {
            Palette preset = BY_ID.get(theme.presetId());
            if (preset != null) {
                return preset;
            }
        }
        int accent = theme.accentColor();
        int background = theme.backgroundColor();
        return new Palette(CUSTOM_ID, "Custom", theme.primaryColor(), accent, background,
                theme.gradientStartColor(),
                theme.gradientMiddleColor(),
                theme.gradientEndColor(),
                mix(background, accent, 0.58),
                mix(background, accent, 0.68),
                mix(background, accent, 0.78),
                mix(background, accent, 0.86),
                mix(background, accent, 0.42),
                mix(background, accent, 0.30),
                mix(background, accent, 0.62),
                accent,
                mix(background, accent, 0.54),
                mix(background, accent, 0.32));
    }

    public static int hsvToColor(float hue, float saturation, float brightness) {
        float normalizedHue = ((hue % 360.0F) + 360.0F) % 360.0F;
        float normalizedSaturation = clamp(saturation);
        float normalizedBrightness = clamp(brightness);
        float chroma = normalizedBrightness * normalizedSaturation;
        float sector = normalizedHue / 60.0F;
        float intermediate = chroma * (1.0F - Math.abs(sector % 2.0F - 1.0F));
        float red;
        float green;
        float blue;
        if (sector < 1.0F) {
            red = chroma;
            green = intermediate;
            blue = 0.0F;
        } else if (sector < 2.0F) {
            red = intermediate;
            green = chroma;
            blue = 0.0F;
        } else if (sector < 3.0F) {
            red = 0.0F;
            green = chroma;
            blue = intermediate;
        } else if (sector < 4.0F) {
            red = 0.0F;
            green = intermediate;
            blue = chroma;
        } else if (sector < 5.0F) {
            red = intermediate;
            green = 0.0F;
            blue = chroma;
        } else {
            red = chroma;
            green = 0.0F;
            blue = intermediate;
        }
        float match = normalizedBrightness - chroma;
        return 0xFF000000
                | (Math.round((red + match) * 255.0F) << 16)
                | (Math.round((green + match) * 255.0F) << 8)
                | Math.round((blue + match) * 255.0F);
    }

    private static int mix(int first, int second, double amount) {
        int red = (int) (((first >> 16) & 0xFF) * (1 - amount) + ((second >> 16) & 0xFF) * amount);
        int green = (int) (((first >> 8) & 0xFF) * (1 - amount) + ((second >> 8) & 0xFF) * amount);
        int blue = (int) ((first & 0xFF) * (1 - amount) + (second & 0xFF) * amount);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    public record Palette(
            String id,
            String label,
            int primary,
            int accent,
            int background,
            int gradientStart,
            int gradientMiddle,
            int gradientEnd,
            int buttonFill,
            int buttonHoverFill,
            int buttonSelectedFill,
            int buttonSelectedHoverFill,
            int buttonPressedFill,
            int buttonDisabledFill,
            int buttonBorder,
            int buttonHoverBorder,
            int buttonSelectedBorder,
            int buttonDisabledBorder
    ) {}

    private ThemeRegistry() {}
}
