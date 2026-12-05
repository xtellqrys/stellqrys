package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.time.LocalTime;
import java.util.Locale;

public final class ClockModule extends HudModule {
    private final EnumSetting<ClockSource> source = addSetting(
            new EnumSetting<>("source", "Clock source", "Choose local or in-game time.",
                    ClockSource.class, ClockSource.LOCAL)
    );
    private final BooleanSetting useTwentyFourHour = addSetting(
            new BooleanSetting("twenty-four-hour", "24-hour format", "", true)
    );
    private String text = "00:00";
    private int cachedWidth = 34;
    private long nextUpdateAt;

    public ClockModule() {
        super("clock", "Clock", "Shows local time or the current world's day time.", false);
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
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), true);
        HudDrawing.drawText(this, client, graphics, text, 4, 3, 0xFFF0F0F2, false);
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        LocalTime time;
        if (source.value() == ClockSource.WORLD && client.level != null) {
            long dayTicks = Math.floorMod(client.level.getOverworldClockTime() + 6_000L, 24_000L);
            time = LocalTime.of((int) (dayTicks / 1_000), (int) (dayTicks % 1_000 * 60 / 1_000));
        } else {
            time = LocalTime.now();
        }
        int hour = time.getHour();
        String suffix = "";
        if (!useTwentyFourHour.value()) {
            suffix = hour < 12 ? " AM" : " PM";
            hour = hour % 12 == 0 ? 12 : hour % 12;
        }
        text = String.format(Locale.ROOT, "%02d:%02d%s", hour, time.getMinute(), suffix);
        cachedWidth = client.font.width(text);
        nextUpdateAt = now + 1_000;
    }

    private enum ClockSource {
        LOCAL,
        WORLD
    }
}
