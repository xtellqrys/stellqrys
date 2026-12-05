package com.tanlauncher.tansclient.ui;

import java.util.List;
import java.util.Locale;

public final class ClientMenuPhase3 {
    public static final List<String> SIDEBAR_LABELS = List.of(
            "Edit HUD",
            "Mods",
            "Profiles",
            "Keybinds",
            "Themes",
            "Preferences",
            "Changelog",
            "Credits"
    );
    public static final List<String> MODULE_FILTER_LABELS = List.of(
            "All",
            "Favorites",
            "Performance",
            "Visuals",
            "HUD",
            "Utility",
            "Quality of Life",
            "Other"
    );

    private ClientMenuPhase3() {}

    public static boolean matchesFilter(
            String filter,
            String category,
            String moduleId,
            boolean favorite,
            boolean isNew
    ) {
        String normalizedFilter = normalize(filter);
        String normalizedCategory = normalize(category);
        String id = moduleId == null ? "" : moduleId;
        return switch (normalizedFilter) {
            case "all" -> true;
            case "favorites" -> favorite;
            case "performance" -> normalizedCategory.equals("performance")
                    || id.equals("particle-changer");
            case "visuals" -> normalizedCategory.equals("visual");
            case "hud" -> normalizedCategory.equals("hud")
                    || normalizedCategory.equals("server");
            case "utility" -> normalizedCategory.equals("utility");
            case "qualityoflife" -> normalizedCategory.equals("mechanic")
                    || id.equals("toggle-sneak-sprint");
            case "other" -> normalizedCategory.equals("combat")
                    || (!matchesPrimaryCategory(normalizedCategory, id));
            default -> false;
        };
    }

    public static SidebarLayout sidebarLayout(int screenWidth, int screenHeight) {
        if (screenWidth <= 0 || screenHeight <= 0) {
            throw new IllegalArgumentException("Viewport dimensions must be positive.");
        }
        int width = Math.max(148, Math.min(230, screenWidth * 21 / 100));
        width = Math.min(width, Math.max(120, screenWidth / 3));
        int rowHeight = screenHeight < 300 ? 16 : Math.min(20, screenHeight / 24);
        int gap = screenHeight < 300 ? 2 : 4;
        int top = screenHeight < 300
                ? Math.max(40, screenHeight / 5)
                : Math.max(80, Math.min(96, screenHeight / 5));
        int requiredHeight = SIDEBAR_LABELS.size() * rowHeight
                + (SIDEBAR_LABELS.size() - 1) * gap;
        int availableHeight = Math.max(0, screenHeight - top - 72);
        if (requiredHeight > availableHeight) {
            gap = Math.max(1, gap - 1);
            rowHeight = Math.max(14, (availableHeight
                    - (SIDEBAR_LABELS.size() - 1) * gap) / SIDEBAR_LABELS.size());
        }
        return new SidebarLayout(width, top, rowHeight, gap);
    }

    public static String compactSectionLabel(String section) {
        String label = normalize(section);
        return switch (label) {
            case "hud" -> "HUD";
            case "display" -> "DISPLAY";
            case "behavior" -> "BEHAVIOR";
            case "keybinds" -> "KEYBINDS";
            case "colors" -> "COLORS";
            default -> section == null ? "" : section.trim().toUpperCase(Locale.ROOT);
        };
    }

    private static boolean matchesPrimaryCategory(String category, String id) {
        return category.equals("hud")
                || category.equals("server")
                || category.equals("utility")
                || category.equals("mechanic")
                || category.equals("visual")
                || category.equals("performance")
                || id.equals("particle-changer");
    }

    private static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT).replace(" ", "");
    }

    public record SidebarLayout(int width, int top, int rowHeight, int gap) {
        public int bottom() {
            return top + SIDEBAR_LABELS.size() * rowHeight
                    + (SIDEBAR_LABELS.size() - 1) * gap;
        }
    }
}
