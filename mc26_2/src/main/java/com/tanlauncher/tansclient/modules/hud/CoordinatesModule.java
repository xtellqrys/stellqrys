package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CoordinatesModule extends HudModule {
    private final NumberSetting decimals = addSetting(new NumberSetting("decimals", "Decimals", "", 0, 0, 3, 1));
    private final ColorSetting color = addSetting(new ColorSetting("color", "Text color", "", 0xFFF0F0F2));
    private final EnumSetting<Orientation> orientation = addSetting(
            new EnumSetting<>("orientation", "Orientation", "", Orientation.class, Orientation.HORIZONTAL)
    );
    private final BooleanSetting showFacing = addSetting(
            new BooleanSetting("show-facing", "Show facing", "", true)
    );
    private final BooleanSetting showBiome = addSetting(
            new BooleanSetting("show-biome", "Show biome", "", false)
    );
    private final BooleanSetting background = addSetting(
            new BooleanSetting("background", "Background", "", true)
    );

    private List<String> cachedLines = List.of("X: 0 Y: 0 Z: 0");
    private String cachedHorizontal = "X: 0 Y: 0 Z: 0";
    private int cachedWidth = 72;
    private long nextUpdateAt;

    public CoordinatesModule() {
        super("coordinates", "Coordinates", "Displays position, facing, and optional biome.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateText(client);
        return (orientation.value() == Orientation.HORIZONTAL ? cachedWidth : widestLine(client)) + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        updateText(client);
        return (orientation.value() == Orientation.HORIZONTAL ? 1 : cachedLines.size()) * (client.font.lineHeight + 2) + 4;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateText(client);
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), background.value());
        int y = 2;
        if (orientation.value() == Orientation.HORIZONTAL) {
            HudDrawing.drawText(this, client, graphics, cachedHorizontal, 4, y, color.value(), false);
        } else {
            for (String line : cachedLines) {
                HudDrawing.drawText(this, client, graphics, line, 4, y, color.value(), false);
                y += client.font.lineHeight + 2;
            }
        }
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        nextUpdateAt = now + 200;
        if (client.player == null || client.level == null) {
            cachedLines = List.of("Waiting for world");
            cachedHorizontal = "Waiting for world";
            cachedWidth = client.font.width(cachedHorizontal);
            return;
        }

        int precision = decimals.value().intValue();
        String format = "%." + precision + "f";
        List<String> lines = new ArrayList<>();
        lines.add(String.format(Locale.ROOT, "X: " + format, client.player.getX()));
        lines.add(String.format(Locale.ROOT, "Y: " + format, client.player.getY()));
        lines.add(String.format(Locale.ROOT, "Z: " + format, client.player.getZ()));
        if (showFacing.value()) {
            lines.add("Facing: " + client.player.getDirection().getName());
        }
        if (showBiome.value()) {
            lines.add("Biome: " + client.level.getBiome(client.player.blockPosition()).getRegisteredName());
        }
        cachedLines = List.copyOf(lines);
        cachedHorizontal = String.join("  ", lines);
        cachedWidth = client.font.width(cachedHorizontal);
    }

    private int widestLine(Minecraft client) {
        int width = 0;
        for (String line : cachedLines) {
            width = Math.max(width, client.font.width(line));
        }
        return width;
    }

    private enum Orientation {
        HORIZONTAL,
        VERTICAL
    }
}
