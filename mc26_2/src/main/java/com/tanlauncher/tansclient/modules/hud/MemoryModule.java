package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

public final class MemoryModule extends HudModule {
    private final BooleanSetting showMaximum = addSetting(
            new BooleanSetting("show-maximum", "Show maximum memory", "", true)
    );
    private final ColorSetting color = addSetting(new ColorSetting("text-color", "Text color", "", 0xFFF0F0F2));
    private String text = "Memory: --";
    private int cachedWidth = 70;
    private long nextUpdateAt;

    public MemoryModule() {
        super("memory", "Memory", "Shows JVM memory usage and the configured maximum.", false);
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
        HudDrawing.drawText(this, client, graphics, text, 4, 3, color.value(), false);
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        Runtime runtime = Runtime.getRuntime();
        long usedMiB = (runtime.totalMemory() - runtime.freeMemory()) / 1_048_576;
        long maximumMiB = runtime.maxMemory() / 1_048_576;
        text = showMaximum.value()
                ? String.format(Locale.ROOT, "Memory: %d / %d MiB", usedMiB, maximumMiB)
                : String.format(Locale.ROOT, "Memory: %d MiB", usedMiB);
        cachedWidth = client.font.width(text);
        nextUpdateAt = now + 1_000;
    }
}
