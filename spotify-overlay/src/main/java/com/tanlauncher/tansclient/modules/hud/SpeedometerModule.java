package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

public final class SpeedometerModule extends HudModule {
    public enum Unit {
        MPS,
        KMH,
        MPH
    }

    private static SpeedometerModule instance;
    private final EnumSetting<Unit> unit = addSetting(
            new EnumSetting<>("unit", "Unit", "", Unit.class, Unit.MPS), OptionSection.DISPLAY);
    private final BooleanSetting showLabel = addSetting(
            new BooleanSetting("show-label", "Show label", "", true), OptionSection.DISPLAY);
    private final BooleanSetting textShadow = addSetting(
            new BooleanSetting("text-shadow", "Text shadow", "", false), OptionSection.DISPLAY);
    private final ColorSetting color = addSetting(
            new ColorSetting("color", "Text color", "", 0xFFF0F0F2), OptionSection.COLORS);
    private final BooleanSetting background = addSetting(
            new BooleanSetting("background", "Background", "", true), OptionSection.DISPLAY);
    private Vec3 lastPosition;
    private long lastUpdateAt;
    private double speed;
    private String cachedText = "0.00 m/s";
    private int cachedWidth = 56;

    public SpeedometerModule() {
        super("speedometer", "Speedometer", "Displays your live horizontal movement speed.",
                true);
        instance = this;
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateSpeed(client);
        return cachedWidth + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return client.font.lineHeight + 6;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphics graphics, float tickDelta) {
        updateSpeed(client);
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), background.value());
        HudDrawing.drawText(this, client, graphics, cachedText, 4, 3, color.value(), textShadow.value());
    }

    private void updateSpeed(Minecraft client) {
        long now = System.currentTimeMillis();
        if (client.player == null) {
            return;
        }
        Vec3 position = client.player.position();
        if (lastPosition == null || lastUpdateAt == 0) {
            lastPosition = position;
            lastUpdateAt = now;
            return;
        }
        long elapsed = Math.max(1, now - lastUpdateAt);
        double distance = Math.sqrt(
                (position.x - lastPosition.x) * (position.x - lastPosition.x)
                        + (position.z - lastPosition.z) * (position.z - lastPosition.z));
        speed = speed * 0.55 + (distance * 1000.0 / elapsed) * 0.45;
        lastPosition = position;
        lastUpdateAt = now;
        double displayed = switch (unit.value()) {
            case MPS -> speed;
            case KMH -> speed * 3.6;
            case MPH -> speed * 2.236936;
        };
        String suffix = switch (unit.value()) {
            case MPS -> "m/s";
            case KMH -> "km/h";
            case MPH -> "mph";
        };
        cachedText = (showLabel.value() ? "Speed: " : "")
                + String.format(Locale.ROOT, "%.2f", displayed) + " " + suffix;
        cachedWidth = client.font.width(cachedText);
    }
}
