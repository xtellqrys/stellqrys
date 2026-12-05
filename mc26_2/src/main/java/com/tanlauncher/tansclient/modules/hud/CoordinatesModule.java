package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.util.PerformanceFormatting;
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
    private int cachedVerticalWidth = 72;
    private long nextUpdateAt;
    private double cachedX = Double.NaN;
    private double cachedY = Double.NaN;
    private double cachedZ = Double.NaN;
    private int cachedDecimals = -1;
    private String cachedFacing = "";
    private String cachedBiome = "";
    private boolean cachedShowFacing;
    private boolean cachedShowBiome;

    public CoordinatesModule() {
        super("coordinates", "Coordinates", "Displays position, facing, and optional biome.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateText(client);
        return (orientation.value() == Orientation.HORIZONTAL ? cachedWidth : cachedVerticalWidth) + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        updateText(client);
        return (orientation.value() == Orientation.HORIZONTAL ? 1 : cachedLines.size()) * (client.font.lineHeight + 2) + 4;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateText(client);
        int contentWidth = (orientation.value() == Orientation.HORIZONTAL ? cachedWidth : cachedVerticalWidth) + 8;
        int contentHeight = (orientation.value() == Orientation.HORIZONTAL ? 1 : cachedLines.size())
                * (client.font.lineHeight + 2) + 4;
        HudDrawing.background(this, graphics, contentWidth, contentHeight, background.value());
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
            cachedVerticalWidth = cachedWidth;
            cachedX = Double.NaN;
            cachedY = Double.NaN;
            cachedZ = Double.NaN;
            return;
        }

        int precision = decimals.value().intValue();
        double x = client.player.getX();
        double y = client.player.getY();
        double z = client.player.getZ();
        String facing = showFacing.value() ? client.player.getDirection().getName() : "";
        String biome = showBiome.value()
                ? client.level.getBiome(client.player.blockPosition()).getRegisteredName()
                : "";
        if (sameCoordinate(x, cachedX, precision)
                && sameCoordinate(y, cachedY, precision)
                && sameCoordinate(z, cachedZ, precision)
                && precision == cachedDecimals
                && facing.equals(cachedFacing)
                && biome.equals(cachedBiome)
                && showFacing.value() == cachedShowFacing
                && showBiome.value() == cachedShowBiome) {
            return;
        }
        cachedX = x;
        cachedY = y;
        cachedZ = z;
        cachedDecimals = precision;
        cachedFacing = facing;
        cachedBiome = biome;
        cachedShowFacing = showFacing.value();
        cachedShowBiome = showBiome.value();

        List<String> lines = new ArrayList<>(5);
        lines.add("X: " + PerformanceFormatting.coordinate(x, precision));
        lines.add("Y: " + PerformanceFormatting.coordinate(y, precision));
        lines.add("Z: " + PerformanceFormatting.coordinate(z, precision));
        if (cachedShowFacing) {
            lines.add("Facing: " + cachedFacing);
        }
        if (cachedShowBiome) {
            lines.add("Biome: " + cachedBiome);
        }
        cachedLines = List.copyOf(lines);
        cachedHorizontal = String.join("  ", lines);
        cachedWidth = client.font.width(cachedHorizontal);
        cachedVerticalWidth = widestLine(client);
    }

    private int widestLine(Minecraft client) {
        int width = 0;
        for (String line : cachedLines) {
            width = Math.max(width, client.font.width(line));
        }
        return width;
    }

    private static boolean sameCoordinate(double first, double second, int precision) {
        if (Double.isNaN(second)) {
            return false;
        }
        double scale = Math.pow(10.0, precision);
        return Math.round(first * scale) == Math.round(second * scale);
    }

    private enum Orientation {
        HORIZONTAL,
        VERTICAL
    }
}
