package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import com.tanlauncher.tansclient.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class FpsModule extends HudModule {
    public enum Alignment {
        LEFT,
        CENTER,
        RIGHT
    }

    private final StringSetting label = addSetting(
            new StringSetting("label", "Label", "", "FPS", 24), OptionSection.DISPLAY);
    private final BooleanSetting showLabel = addSetting(
            new BooleanSetting("show-label", "Show label", "", true), OptionSection.DISPLAY);
    private final BooleanSetting showAverage = addSetting(
            new BooleanSetting("show-average", "Show average", "", false), OptionSection.DISPLAY);
    private final BooleanSetting showMinimum = addSetting(
            new BooleanSetting("show-minimum", "Show minimum", "", false), OptionSection.DISPLAY);
    private final BooleanSetting showMaximum = addSetting(
            new BooleanSetting("show-maximum", "Show maximum", "", false), OptionSection.DISPLAY);
    private final NumberSetting updateRate = addSetting(
            new NumberSetting("update-rate", "Update rate", "", 250, 50, 1000, 50, " ms"),
            OptionSection.BEHAVIOR);
    private final NumberSetting greenThreshold = addSetting(
            new NumberSetting("green-threshold", "Green threshold", "", 60, 1, 500, 1, " FPS"),
            OptionSection.COLORS);
    private final NumberSetting yellowThreshold = addSetting(
            new NumberSetting("yellow-threshold", "Yellow threshold", "", 30, 0, 499, 1, " FPS"),
            OptionSection.COLORS);
    private final ColorSetting greenColor = addSetting(
            new ColorSetting("green-color", "High FPS color", "", 0xFF72C99B), OptionSection.COLORS);
    private final ColorSetting yellowColor = addSetting(
            new ColorSetting("yellow-color", "Medium FPS color", "", 0xFFE3B341), OptionSection.COLORS);
    private final ColorSetting redColor = addSetting(
            new ColorSetting("red-color", "Low FPS color", "", 0xFFEA6A6A), OptionSection.COLORS);
    private final BooleanSetting colorByThreshold = addSetting(
            new BooleanSetting("color-by-threshold", "Color by FPS", "", true), OptionSection.COLORS);
    private final BooleanSetting textShadow = addSetting(
            new BooleanSetting("text-shadow", "Text shadow", "", false), OptionSection.DISPLAY);
    private final EnumSetting<Alignment> alignment = addSetting(
            new EnumSetting<>("alignment", "Alignment", "", Alignment.class, Alignment.LEFT),
            OptionSection.DISPLAY);
    private final ColorSetting color = addSetting(
            new ColorSetting("color", "Text color", "", 0xFFF0F0F2), OptionSection.COLORS);
    private final BooleanSetting background = addSetting(
            new BooleanSetting("background", "Background", "", true), OptionSection.DISPLAY);
    private final BooleanSetting showMinAverage = addSetting(
            new BooleanSetting("show-min-average", "Legacy min/average", "", false), OptionSection.DISPLAY);

    private long sampleWindowStartedAt;
    private long nextSampleAt;
    private long nextTextAt;
    private int sampleCount;
    private int sampleTotal;
    private int sampleMinimum = Integer.MAX_VALUE;
    private int sampleMaximum;
    private String cachedText = "FPS";
    private int cachedWidth = 28;

    public FpsModule() {
        super("fps", "FPS", "Shows the current frame rate.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateText(client);
        return cachedWidth + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return client.font.lineHeight + 6;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateText(client);
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), background.value());
        int textWidth = client.font.width(cachedText);
        int textX = switch (alignment.value()) {
            case LEFT -> 4;
            case CENTER -> Math.max(4, (contentWidth(client) - textWidth) / 2);
            case RIGHT -> Math.max(4, contentWidth(client) - textWidth - 4);
        };
        int fps = client.getFps();
        int textColor = colorByThreshold.value()
                ? fps >= greenThreshold.value() ? greenColor.value()
                        : fps >= yellowThreshold.value() ? yellowColor.value() : redColor.value()
                : color.value();
        HudDrawing.drawText(this, client, graphics, cachedText, textX, 3, textColor, textShadow.value());
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        int fps = client.getFps();
        if (sampleWindowStartedAt == 0 || now - sampleWindowStartedAt >= 1_000) {
            sampleWindowStartedAt = now;
            sampleCount = 0;
            sampleTotal = 0;
            sampleMinimum = Integer.MAX_VALUE;
            sampleMaximum = 0;
        }
        if (now >= nextSampleAt) {
            sampleCount++;
            sampleTotal += fps;
            sampleMinimum = Math.min(sampleMinimum, fps);
            sampleMaximum = Math.max(sampleMaximum, fps);
            nextSampleAt = now + updateRate.value().longValue();
        }
        if (now < nextTextAt) {
            return;
        }
        StringBuilder text = new StringBuilder();
        if (showLabel.value() && !label.value().isBlank()) {
            text.append(label.value()).append(": ");
        }
        text.append(fps);
        if (showMinAverage.value()) {
            text.append("  ").append(sampleMinimum).append('/')
                    .append(sampleCount == 0 ? fps : sampleTotal / sampleCount);
        } else if (sampleCount > 0) {
            if (showMinimum.value()) {
                text.append("  min ").append(sampleMinimum);
            }
            if (showAverage.value()) {
                text.append("  avg ").append(sampleTotal / sampleCount);
            }
        }
        if (showMaximum.value() && sampleCount > 0) {
            text.append("  max ").append(sampleMaximum);
        }
        cachedText = text.toString();
        cachedWidth = client.font.width(cachedText);
        nextTextAt = now + updateRate.value().longValue();
    }
}
