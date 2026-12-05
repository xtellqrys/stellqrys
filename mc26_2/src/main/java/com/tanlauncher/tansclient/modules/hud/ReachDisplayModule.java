package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

public final class ReachDisplayModule extends HudModule {
    private final NumberSetting decimals = addSetting(
            new NumberSetting("decimals", "Decimal places", "", 2, 0, 4, 1), OptionSection.DISPLAY);
    private final BooleanSetting showLabel = addSetting(
            new BooleanSetting("show-label", "Show label", "", true), OptionSection.DISPLAY);
    private final NumberSetting hitTimeout = addSetting(
            new NumberSetting("hit-timeout", "Last hit timeout", "", 10, 1, 60, 1, " s"),
            OptionSection.BEHAVIOR);
    private final BooleanSetting hideWhenEmpty = addSetting(
            new BooleanSetting("hide-when-empty", "Hide when nothing was hit", "", false), OptionSection.DISPLAY);
    private final BooleanSetting colorByRange = addSetting(
            new BooleanSetting("color-by-range", "Color by range", "", true), OptionSection.COLORS);
    private final NumberSetting closeThreshold = addSetting(
            new NumberSetting("close-threshold", "Close range", "", 3.0, 0.1, 10.0, 0.1, " m"),
            OptionSection.COLORS);
    private final NumberSetting midThreshold = addSetting(
            new NumberSetting("mid-threshold", "Mid range", "", 5.0, 0.2, 20.0, 0.1, " m"),
            OptionSection.COLORS);
    private final ColorSetting closeColor = addSetting(
            new ColorSetting("close-color", "Close color", "", 0xFF72C99B), OptionSection.COLORS);
    private final ColorSetting midColor = addSetting(
            new ColorSetting("mid-color", "Mid color", "", 0xFFE3B341), OptionSection.COLORS);
    private final ColorSetting farColor = addSetting(
            new ColorSetting("far-color", "Far color", "", 0xFFEA6A6A), OptionSection.COLORS);
    private final BooleanSetting textShadow = addSetting(
            new BooleanSetting("text-shadow", "Text shadow", "", false), OptionSection.DISPLAY);
    private final ColorSetting color = addSetting(
            new ColorSetting("color", "Text color", "", 0xFFF0F0F2), OptionSection.COLORS);
    private final BooleanSetting background = addSetting(
            new BooleanSetting("background", "Background", "", true), OptionSection.DISPLAY);

    private static volatile double lastConfirmedDistance = -1;
    private static volatile long lastConfirmedAt;
    private static volatile boolean active;
    private String cachedText = "Reach: --";
    private int cachedWidth = 56;
    private long nextUpdateAt;

    public ReachDisplayModule() {
        super("reach-display", "Reach Display", "Shows the distance to the last server-confirmed hit.", ModuleCategory.SERVER, false);
    }

    public static void recordConfirmedHit(double distance) {
        if (active && Double.isFinite(distance) && distance >= 0) {
            lastConfirmedDistance = distance;
            lastConfirmedAt = System.currentTimeMillis();
        }
    }

    @Override
    protected void onEnable() {
        lastConfirmedDistance = -1;
        lastConfirmedAt = 0;
        active = true;
    }

    @Override
    protected void onDisable() {
        active = false;
        lastConfirmedDistance = -1;
        lastConfirmedAt = 0;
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
        if (hideWhenEmpty.value() && !hasRecentHit()) {
            return;
        }
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), background.value());
        int textColor = colorByRange.value() && lastConfirmedDistance >= 0
                ? lastConfirmedDistance <= closeThreshold.value() ? closeColor.value()
                        : lastConfirmedDistance <= midThreshold.value() ? midColor.value() : farColor.value()
                : color.value();
        HudDrawing.drawText(this, client, graphics, cachedText, 4, 3, textColor, textShadow.value());
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        double distance = hasRecentHit() ? lastConfirmedDistance : -1;
        String label = showLabel.value() ? "Last hit: " : "";
        cachedText = distance < 0
                ? label + "--"
                : label + String.format(Locale.ROOT, "%." + decimals.value().intValue() + "f", distance);
        cachedWidth = client.font.width(cachedText);
        nextUpdateAt = now + 250;
    }

    private boolean hasRecentHit() {
        return lastConfirmedDistance >= 0
                && System.currentTimeMillis() - lastConfirmedAt <= hitTimeout.value().longValue() * 1000;
    }
}
