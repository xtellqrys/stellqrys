package com.tanlauncher.tansclient.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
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
        SAVE("file-down"),
        CHECK("arrow-left"),
        COPY("file-up"),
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

    public static void drawIcon(GuiGraphics graphics, Icon icon, int centerX, int centerY, int size) {
        drawIcon(graphics, icon, centerX, centerY, size, UiTheme.TEXT);
    }

    public static void drawIcon(
            GuiGraphics graphics,
            Icon icon,
            int centerX,
            int centerY,
            int size,
            int tint
    ) {
        if (icon == null || size <= 0) {
            return;
        }
        int sourceSize = isVectorIcon(icon) ? 16 : 24;
        drawSnappedBox(graphics, centerX, centerY, size, sourceSize, () -> {
            if (drawVectorIcon(graphics, icon, tint)) {
                return;
            }
            graphics.blit(RenderPipelines.GUI_TEXTURED, icon.texture,
                    0, 0, 0, 0, sourceSize, sourceSize, 24, 24, tint);
        });
    }

    public static void drawCompactTitleIcon(
            GuiGraphics graphics,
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
                        centerX + size / 3, centerY + size / 3, UiTheme.ACCENT);
                graphics.fill(centerX - size / 3, centerY - size / 2,
                        centerX + size / 2, centerY + size / 3, UiTheme.ACCENT);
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

    public static void drawModule(GuiGraphics graphics, String id, int centerX, int centerY, int size) {
        if (size <= 0) {
            return;
        }
        if (id.equals("keybinds-overlay") || id.equals("clip-recorder")
                || id.equals("resource-pack-quick-switcher")) {
            drawSnappedBox(graphics, centerX, centerY, size, 16, () -> {
                int color = UiTheme.ACCENT;
                if (id.equals("clip-recorder")) {
                    graphics.fill(2, 3, 9, 13, color);
                    graphics.fill(9, 5, 14, 8, color);
                    graphics.fill(9, 8, 14, 11, color);
                    graphics.fill(9, 5, 10, 11, color);
                    graphics.fill(7, 7, 8, 8, UiTheme.TEXT);
                } else if (id.equals("resource-pack-quick-switcher")) {
                    for (int row = 0; row < 3; row++) {
                        int left = 2 + row;
                        int top = 2 + row * 4;
                        int right = 14 - row;
                        graphics.fill(left, top, right, top + 1, color);
                        graphics.fill(left, top + 1, left + 1, top + 4, color);
                        graphics.fill(right - 1, top + 1, right, top + 4, color);
                        graphics.fill(left, top + 4, right, top + 5, color);
                    }
                } else {
                    for (int row = 0; row < 3; row++) {
                        int top = 2 + row * 5;
                        graphics.fill(2, top, 7, top + 1, color);
                        graphics.fill(2, top + 3, 7, top + 4, color);
                        graphics.fill(2, top, 3, top + 4, color);
                        graphics.fill(6, top, 7, top + 4, color);
                        graphics.fill(9, top + 2, 14, top + 3, color);
                    }
                }
            });
            return;
        }
        int iconSize = size > 32 ? 48 : 24;
        int index = moduleIconIndex(id);
        int u = (index % COLUMNS) * iconSize;
        int v = (index / COLUMNS) * iconSize;
        Identifier texture = iconSize == 48 ? ICONS_48 : ICONS_24;
        drawSnappedBox(graphics, centerX, centerY, size, iconSize, () -> graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                texture,
                0,
                0,
                u,
                v,
                iconSize,
                iconSize,
                COLUMNS * iconSize,
                ROWS * iconSize,
                UiTheme.TEXT
        ));
    }

    public static boolean hasModuleIcon(String id) {
        return id.equals("keybinds-overlay") || id.equals("clip-recorder")
                || id.equals("resource-pack-quick-switcher") || MODULE_ICONS.containsKey(id);
    }

    static int moduleIconIndex(String id) {
        return MODULE_ICONS.getOrDefault(id, FALLBACK_INDEX);
    }

    public static void drawGear(GuiGraphics graphics, int centerX, int centerY, int size) {
        drawIcon(graphics, Icon.GEAR, centerX, centerY, size);
    }

    public static void drawBack(GuiGraphics graphics, int centerX, int centerY, int size) {
        drawIcon(graphics, Icon.BACK, centerX, centerY, size);
    }

    public static void drawStar(GuiGraphics graphics, int centerX, int centerY, boolean filled) {
        int index = filled ? FILLED_STAR_INDEX : OUTLINE_STAR_INDEX;
        int iconSize = 48;
        int drawSize = 16;
        int u = (index % COLUMNS) * iconSize;
        int v = (index / COLUMNS) * iconSize;
        drawSnappedBox(graphics, centerX, centerY, drawSize, iconSize, () -> graphics.blit(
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
        ));
    }

    private static boolean isVectorIcon(Icon icon) {
        return icon == Icon.SAVE || icon == Icon.CHECK || icon == Icon.COPY;
    }

    private static boolean drawVectorIcon(GuiGraphics graphics, Icon icon, int color) {
        if (icon == Icon.SAVE) {
            graphics.fill(2, 1, 14, 2, color);
            graphics.fill(1, 2, 2, 14, color);
            graphics.fill(14, 2, 15, 14, color);
            graphics.fill(2, 14, 14, 15, color);
            graphics.fill(4, 2, 6, 6, color);
            graphics.fill(7, 2, 12, 4, color);
            graphics.fill(4, 8, 12, 9, color);
            graphics.fill(4, 9, 5, 13, color);
            graphics.fill(11, 9, 12, 13, color);
            graphics.fill(5, 12, 11, 13, color);
            return true;
        }
        if (icon == Icon.CHECK) {
            graphics.fill(2, 8, 5, 11, color);
            graphics.fill(4, 10, 7, 13, color);
            graphics.fill(6, 8, 9, 11, color);
            graphics.fill(8, 6, 11, 9, color);
            graphics.fill(10, 4, 13, 7, color);
            graphics.fill(12, 2, 14, 5, color);
            return true;
        }
        if (icon == Icon.COPY) {
            graphics.fill(5, 2, 14, 3, color);
            graphics.fill(13, 3, 14, 13, color);
            graphics.fill(5, 13, 13, 14, color);
            graphics.fill(4, 4, 5, 13, color);
            graphics.fill(2, 5, 11, 6, color);
            graphics.fill(10, 6, 11, 15, color);
            graphics.fill(2, 14, 10, 15, color);
            return true;
        }
        return false;
    }

    private static void drawSnappedBox(
            GuiGraphics graphics,
            int centerX,
            int centerY,
            int targetSize,
            int sourceSize,
            Runnable drawAtOrigin
    ) {
        float pixelScale = effectivePixelScale();
        float left = Math.round((centerX - targetSize / 2.0F) * pixelScale) / pixelScale;
        float top = Math.round((centerY - targetSize / 2.0F) * pixelScale) / pixelScale;
        float snappedSize = Math.max(1.0F, Math.round(targetSize * pixelScale) / pixelScale);
        graphics.pose().pushMatrix();
        graphics.pose().translate(left, top);
        float transformScale = snappedSize / sourceSize;
        graphics.pose().scale(transformScale, transformScale);
        drawAtOrigin.run();
        graphics.pose().popMatrix();
    }

    private static float effectivePixelScale() {
        Minecraft client = Minecraft.getInstance();
        float scale = (float) client.getWindow().getGuiScale();
        Screen screen = client.screen;
        if (screen instanceof MenuScaledScreen
                || screen instanceof ModuleMenuScreen
                || screen instanceof ModuleOptionsScreen) {
            scale *= MenuScale.valueX();
        }
        return Math.max(0.1F, scale);
    }

    private static void drawTheme(GuiGraphics graphics, int centerX, int centerY, int size) {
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

    private static void drawSkin(GuiGraphics graphics, int centerX, int centerY, int size) {
        int unit = Math.max(2, size / 5);
        graphics.fill(centerX - unit, centerY - unit * 2, centerX + unit, centerY, UiTheme.TEXT);
        graphics.fill(centerX - unit * 2, centerY + unit, centerX + unit * 2, centerY + unit * 2,
                UiTheme.TEXT);
        graphics.fill(centerX - unit * 2, centerY, centerX - unit, centerY + unit, UiTheme.TEXT);
        graphics.fill(centerX + unit, centerY, centerX + unit * 2, centerY + unit, UiTheme.TEXT);
    }

    private static void drawModules(GuiGraphics graphics, int centerX, int centerY, int size) {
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

    private static void drawAccount(GuiGraphics graphics, int centerX, int centerY, int size) {
        int unit = Math.max(1, size / 7);
        graphics.fill(centerX - unit * 2, centerY - unit * 3, centerX + unit * 2, centerY - unit,
                UiTheme.ACCENT_2);
        graphics.fill(centerX - unit * 2, centerY - unit, centerX + unit * 2, centerY + unit * 2,
                UiTheme.TEXT_SECONDARY);
        graphics.fill(centerX - unit * 3, centerY + unit, centerX + unit * 3, centerY + unit * 4,
                UiTheme.TEXT_SECONDARY);
    }

    private static void drawPlayer(GuiGraphics graphics, int centerX, int centerY, int size) {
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

    private static void drawPlayers(GuiGraphics graphics, int centerX, int centerY, int size) {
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

    private static void drawExit(GuiGraphics graphics, int centerX, int centerY, int size) {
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
