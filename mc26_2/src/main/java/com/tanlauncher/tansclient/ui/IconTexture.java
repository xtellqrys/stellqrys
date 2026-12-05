package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Map;

public final class IconTexture {
    private static final int COLUMNS = 8;
    private static final int ROWS = 6;
    private static final int FALLBACK_INDEX = 42;
    private static final int OUTLINE_STAR_INDEX = 43;
    private static final int FILLED_STAR_INDEX = 44;
    private static final Identifier ICONS_24 = Identifier.fromNamespaceAndPath(
            "tansclient", "textures/gui/module-icons-24.png");
    private static final Identifier ICONS_48 = Identifier.fromNamespaceAndPath(
            "tansclient", "textures/gui/module-icons-48.png");
    private static final Map<String, Integer> MODULE_ICONS = Map.ofEntries(
            Map.entry("fps", 0),
            Map.entry("clock", 1),
            Map.entry("memory", 2),
            Map.entry("armor-status", 3),
            Map.entry("cps", 4),
            Map.entry("key-strokes", 5),
            Map.entry("coordinates", 6),
            Map.entry("day-counter", 7),
            Map.entry("direction-hud", 8),
            Map.entry("waypoints", 9),
            Map.entry("potion-effects", 10),
            Map.entry("potion-counter", 11),
            Map.entry("item-counter", 12),
            Map.entry("ping", 13),
            Map.entry("media-player", 14),
            Map.entry("server-address", 15),
            Map.entry("reach-display", 16),
            Map.entry("combo-counter", 17),
            Map.entry("cooldowns", 18),
            Map.entry("scoreboard", 19),
            Map.entry("titles", 20),
            Map.entry("attack-indicator", 21),
            Map.entry("view-angles", 22),
            Map.entry("saturation", 23),
            Map.entry("crosshair", 24),
            Map.entry("hit-color", 25),
            Map.entry("particle-changer", 26),
            Map.entry("time-changer", 27),
            Map.entry("toggle-sneak-sprint", 28),
            Map.entry("zoom", 29),
            Map.entry("tab-editor", 30),
            Map.entry("chat", 31),
            Map.entry("nick-hider", 32),
            Map.entry("custom-skies", 33),
            Map.entry("nametags", 34),
            Map.entry("fullbright", 35),
            Map.entry("low-fire", 36),
            Map.entry("screenshot-helper", 37),
            Map.entry("performance-preset", 38),
            Map.entry("freelook", 39),
            Map.entry("hit-animation", 40),
            Map.entry("cursor-scroll", 41),
            Map.entry("hitbox", 45),
            Map.entry("block-overlay", 46),
            Map.entry("speedometer", 47)
    );
    private IconTexture() {}

    public enum Icon {
        GEAR("settings"),
        THEME("palette"),
        SKINS("user-round"),
        MODULES("grid-2x2"),
        ACCOUNT("user-round"),
        SINGLEPLAYER("user-round"),
        MULTIPLAYER("users-round"),
        QUIT("log-out"),
        RESET("rotate-ccw"),
        MOVE("move"),
        CLOSE("x"),
        BACK("arrow-left"),
        SEARCH("search"),
        KEYBOARD("keyboard"),
        CHEVRON_LEFT("chevron-left"),
        CHEVRON_RIGHT("chevron-right"),
        CHEVRON_DOWN("chevron-down"),
        PLUS("plus"),
        MINUS("minus"),
        WAYPOINT("map-pin"),
        COLOR("paintbrush"),
        UPLOAD("file-up"),
        DOWNLOAD("file-down"),
        DELETE("trash-2"),
        EDIT("pencil");

        private final Identifier texture;

        Icon(String file) {
            texture = Identifier.fromNamespaceAndPath(
                    "tansclient", "textures/gui/icons/" + file + ".png");
        }
    }

    public static void drawIcon(GuiGraphicsExtractor graphics, Icon icon, int centerX, int centerY, int size) {
        drawIcon(graphics, icon, centerX, centerY, size, UiTheme.TEXT);
    }

    public static void drawIcon(
            GuiGraphicsExtractor graphics,
            Icon icon,
            int centerX,
            int centerY,
            int size,
            int tint
    ) {
        int left = centerX - size / 2;
        int top = centerY - size / 2;
        graphics.blit(RenderPipelines.GUI_TEXTURED, icon.texture, left, top, size, size,
                8, 8, 48, 48, 64, 64, tint);
    }

    public static void drawCompactTitleIcon(
            GuiGraphicsExtractor graphics,
            Icon icon,
            int centerX,
            int centerY,
            int size
    ) {
        int color = UiTheme.TEXT;
        int unit = Math.max(2, size / 7);
        switch (icon) {
            case MODULES -> {
                int gap = Math.max(2, size / 10);
                int cell = (size - gap) / 2;
                int left = centerX - size / 2;
                int top = centerY - size / 2;
                for (int row = 0; row < 2; row++) {
                    for (int column = 0; column < 2; column++) {
                        int x = left + column * (cell + gap);
                        int y = top + row * (cell + gap);
                        graphics.fill(x, y, x + cell, y + cell, color);
                    }
                }
            }
            case GEAR -> {
                graphics.fill(centerX - unit, centerY - size / 2, centerX + unit, centerY + size / 2, color);
                graphics.fill(centerX - size / 2, centerY - unit, centerX + size / 2, centerY + unit, color);
                graphics.fill(centerX - size / 3, centerY - size / 3,
                        centerX + size / 3, centerY + size / 3, color);
                graphics.fill(centerX - unit, centerY - unit,
                        centerX + unit, centerY + unit, UiTheme.BUTTON_FILL);
            }
            case THEME -> {
                graphics.fill(centerX - size / 2, centerY - size / 3,
                        centerX + size / 3, centerY + size / 3, color);
                graphics.fill(centerX - size / 3, centerY - size / 2,
                        centerX + size / 2, centerY + size / 3, color);
                graphics.fill(centerX + size / 6, centerY - size / 3,
                        centerX + size / 3, centerY - size / 6, color);
                graphics.fill(centerX - size / 3, centerY - size / 6,
                        centerX - size / 6, centerY + size / 12, color);
                graphics.fill(centerX, centerY + size / 12,
                        centerX + size / 6, centerY + size / 3, UiTheme.TEXT_SECONDARY);
                graphics.fill(centerX + size / 3, centerY - size / 6,
                        centerX + size / 2, centerY + size / 3, UiTheme.BUTTON_FILL);
            }
            default -> drawIcon(graphics, icon, centerX, centerY, size, color);
        }
    }

    public static void drawModule(GuiGraphicsExtractor graphics, String id, int centerX, int centerY, int size) {
        if (id.equals("keybinds-overlay") || id.equals("clip-recorder")
                || id.equals("resource-pack-quick-switcher")) {
            drawCustomModuleIcon(graphics, id, centerX, centerY, size);
            return;
        }
        int iconSize = size > 32 ? 48 : 24;
        int index = moduleIconIndex(id);
        int x = centerX - iconSize / 2;
        int y = centerY - iconSize / 2;
        int u = (index % COLUMNS) * iconSize;
        int v = (index / COLUMNS) * iconSize;
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                iconSize == 48 ? ICONS_48 : ICONS_24,
                x,
                y,
                u,
                v,
                iconSize,
                iconSize,
                COLUMNS * iconSize,
                ROWS * iconSize,
                UiTheme.TEXT
        );
    }

    public static boolean hasModuleIcon(String id) {
        return id.equals("keybinds-overlay") || id.equals("clip-recorder")
                || id.equals("resource-pack-quick-switcher") || MODULE_ICONS.containsKey(id);
    }

    private static void drawCustomModuleIcon(
            GuiGraphicsExtractor graphics, String id, int centerX, int centerY, int size
    ) {
        int color = UiTheme.ACCENT;
        int thickness = Math.max(1, size / 24);
        int left = centerX - size / 2 + size / 8;
        int top = centerY - size / 2 + size / 8;
        int right = centerX + size / 2 - size / 8;
        if (id.equals("clip-recorder")) {
            int bottom = centerY + size / 2 - size / 8;
            graphics.fill(left, top + thickness, left + size / 2, bottom - thickness, color);
            graphics.fill(left + size / 2, top + size / 4, right, centerY, color);
            graphics.fill(left + size / 2, centerY, right, bottom - size / 4, color);
            graphics.fill(left + size / 2, top + size / 4, left + size / 2 + thickness, bottom - size / 4, color);
            graphics.fill(centerX - thickness, centerY - thickness, centerX + thickness, centerY + thickness,
                    UiTheme.TEXT);
            return;
        }
        if (id.equals("resource-pack-quick-switcher")) {
            int rowHeight = Math.max(thickness * 3, size / 5);
            for (int row = 0; row < 3; row++) {
                int rowTop = top + row * (rowHeight + thickness);
                graphics.fill(left + row * thickness, rowTop, right - row * thickness, rowTop + thickness, color);
                graphics.fill(left + row * thickness, rowTop + thickness, left + row * thickness + thickness,
                        rowTop + rowHeight, color);
                graphics.fill(right - row * thickness - thickness, rowTop + thickness,
                        right - row * thickness, rowTop + rowHeight, color);
                graphics.fill(left + row * thickness, rowTop + rowHeight,
                        right - row * thickness, rowTop + rowHeight + thickness, color);
            }
            return;
        }
        int rowHeight = Math.max(thickness * 3, size / 5);
        int capWidth = Math.max(thickness * 5, size / 3);
        for (int row = 0; row < 3; row++) {
            int y = top + row * (rowHeight + thickness);
            graphics.fill(left, y, left + capWidth, y + thickness, color);
            graphics.fill(left, y + rowHeight - thickness, left + capWidth, y + rowHeight, color);
            graphics.fill(left, y, left + thickness, y + rowHeight, color);
            graphics.fill(left + capWidth - thickness, y, left + capWidth, y + rowHeight, color);
            int lineLeft = left + capWidth + size / 10;
            graphics.fill(lineLeft, y + rowHeight / 2, right, y + rowHeight / 2 + thickness, color);
        }
    }

    static int moduleIconIndex(String id) {
        return MODULE_ICONS.getOrDefault(id, FALLBACK_INDEX);
    }

    public static void drawGear(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        drawIcon(graphics, Icon.GEAR, centerX, centerY, size);
    }

    public static void drawBack(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        drawIcon(graphics, Icon.BACK, centerX, centerY, size);
    }

    public static void drawStar(GuiGraphicsExtractor graphics, int centerX, int centerY, boolean filled) {
        int index = filled ? FILLED_STAR_INDEX : OUTLINE_STAR_INDEX;
        int iconSize = 48;
        int drawSize = 16;
        int x = centerX - drawSize / 2;
        int y = centerY - drawSize / 2;
        int u = (index % COLUMNS) * iconSize;
        int v = (index / COLUMNS) * iconSize;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        float scale = drawSize / (float) iconSize;
        graphics.pose().scale(scale, scale);
        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                ICONS_48,
                0,
                0,
                u,
                v,
                iconSize,
                iconSize,
                COLUMNS * iconSize,
                ROWS * iconSize,
                filled ? UiTheme.ACCENT : UiTheme.TEXT
        );
        graphics.pose().popMatrix();
    }

    private static void drawTheme(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        int unit = Math.max(2, size / 5);
        graphics.fill(centerX - unit * 2, centerY - unit * 2, centerX + unit * 2, centerY + unit * 2,
                UiTheme.ACCENT);
        graphics.fill(centerX - unit, centerY - unit, centerX + unit, centerY + unit, UiTheme.PANEL);
        graphics.fill(centerX + unit, centerY - unit * 2, centerX + unit * 2, centerY - unit, UiTheme.TEXT);
        graphics.fill(centerX + unit, centerY - unit / 2, centerX + unit * 2, centerY + unit / 2,
                UiTheme.TEXT_SECONDARY);
        graphics.fill(centerX + unit, centerY + unit, centerX + unit * 2, centerY + unit * 2,
                UiTheme.TEXT_MUTED);
    }

    private static void drawSkin(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        int unit = Math.max(2, size / 5);
        graphics.fill(centerX - unit, centerY - unit * 2, centerX + unit, centerY, UiTheme.TEXT);
        graphics.fill(centerX - unit * 2, centerY + unit, centerX + unit * 2, centerY + unit * 2,
                UiTheme.TEXT);
        graphics.fill(centerX - unit * 2, centerY, centerX - unit, centerY + unit, UiTheme.TEXT);
        graphics.fill(centerX + unit, centerY, centerX + unit * 2, centerY + unit, UiTheme.TEXT);
    }

    private static void drawModules(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        int unit = Math.max(2, size / 5);
        int gap = Math.max(1, unit / 2);
        int left = centerX - unit - gap / 2;
        int top = centerY - unit - gap / 2;
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 2; column++) {
                int x = left + column * (unit + gap);
                int y = top + row * (unit + gap);
                graphics.fill(x, y, x + unit, y + unit, UiTheme.ACCENT);
            }
        }
    }

    private static void drawAccount(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        int unit = Math.max(1, size / 7);
        graphics.fill(centerX - unit * 2, centerY - unit * 3, centerX + unit * 2, centerY - unit,
                UiTheme.ACCENT_2);
        graphics.fill(centerX - unit * 2, centerY - unit, centerX + unit * 2, centerY + unit * 2,
                UiTheme.TEXT_SECONDARY);
        graphics.fill(centerX - unit * 3, centerY + unit, centerX + unit * 3, centerY + unit * 4,
                UiTheme.TEXT_SECONDARY);
    }

    private static void drawPlayer(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        int unit = Math.max(1, size / 7);
        graphics.fill(centerX - unit, centerY - unit * 3, centerX + unit + 1, centerY - unit,
                UiTheme.ACCENT_2);
        graphics.fill(centerX - unit * 2, centerY, centerX + unit * 2, centerY + unit * 3,
                UiTheme.TEXT);
        graphics.fill(centerX - unit * 3, centerY + unit, centerX - unit * 2, centerY + unit * 3,
                UiTheme.TEXT);
        graphics.fill(centerX + unit * 2, centerY + unit, centerX + unit * 3, centerY + unit * 3,
                UiTheme.TEXT);
    }

    private static void drawPlayers(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        int unit = Math.max(1, size / 9);
        graphics.fill(centerX - unit * 4, centerY - unit * 3, centerX - unit * 2, centerY - unit,
                UiTheme.ACCENT_2);
        graphics.fill(centerX + unit * 2, centerY - unit * 3, centerX + unit * 4, centerY - unit,
                UiTheme.ACCENT_2);
        graphics.fill(centerX - unit * 5, centerY, centerX - unit, centerY + unit * 3, UiTheme.TEXT);
        graphics.fill(centerX + unit, centerY, centerX + unit * 5, centerY + unit * 3, UiTheme.TEXT);
        graphics.fill(centerX - unit, centerY - unit, centerX + unit, centerY + unit * 3,
                UiTheme.TEXT_SECONDARY);
    }

    private static void drawExit(GuiGraphicsExtractor graphics, int centerX, int centerY, int size) {
        int unit = Math.max(1, size / 7);
        graphics.fill(centerX - unit * 3, centerY - unit * 4, centerX - unit * 2, centerY + unit * 4,
                UiTheme.TEXT);
        graphics.fill(centerX - unit * 3, centerY - unit * 4, centerX + unit, centerY - unit * 3,
                UiTheme.TEXT);
        graphics.fill(centerX - unit * 3, centerY + unit * 3, centerX + unit, centerY + unit * 4,
                UiTheme.TEXT);
        graphics.fill(centerX, centerY - unit, centerX + unit * 4, centerY + unit,
                UiTheme.ACCENT);
        graphics.fill(centerX + unit * 2, centerY - unit * 3, centerX + unit * 4, centerY - unit,
                UiTheme.ACCENT);
        graphics.fill(centerX + unit * 2, centerY + unit, centerX + unit * 4, centerY + unit * 3,
                UiTheme.ACCENT);
    }
}
