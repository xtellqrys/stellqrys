package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class DayCounterModule extends HudModule {
    private final StringSetting prefix = addSetting(new StringSetting("prefix", "Prefix", "", "Day", 24));
    private final ColorSetting color = addSetting(new ColorSetting("color", "Text color", "", 0xFFF0F0F2));
    private final BooleanSetting background = addSetting(new BooleanSetting("background", "Background", "", true));
    private String cachedText = "Day: 1";
    private int cachedWidth = 40;
    private long nextUpdateAt;

    public DayCounterModule() {
        super("day-counter", "Day Counter", "Shows the current in-game day.", false);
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
        HudDrawing.drawText(this, client, graphics, cachedText, 4, 3, color.value(), false);
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        long day = client.level == null ? 0 : client.level.getOverworldClockTime() / 24_000L + 1;
        cachedText = prefix.value() + ": " + day;
        cachedWidth = client.font.width(cachedText);
        nextUpdateAt = now + 500;
    }
}
