package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.List;

public final class PotionEffectsModule extends HudModule {
    private final BooleanSetting blinkWhenExpiring = addSetting(
            new BooleanSetting("blink-expiring", "Blink when expiring", "", true)
    );
    private final BooleanSetting showHiddenEffects = addSetting(
            new BooleanSetting("show-hidden", "Show hidden effects", "", false)
    );
    private final EnumSetting<Orientation> orientation = addSetting(
            new EnumSetting<>("orientation", "Orientation", "", Orientation.class, Orientation.VERTICAL)
    );
    private final List<EffectRow> rows = new ArrayList<>();
    private long nextUpdateAt;
    private int cachedWidth = 72;
    private int cachedHorizontalWidth;

    public PotionEffectsModule() {
        super("potion-effects", "Potion Effects", "Shows active effects and remaining time.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateRows(client);
        return orientation.value() == Orientation.HORIZONTAL ? cachedHorizontalWidth : cachedWidth;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        updateRows(client);
        return orientation.value() == Orientation.HORIZONTAL
                ? client.font.lineHeight + 8
                : Math.max(1, rows.size()) * (client.font.lineHeight + 4) + 4;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateRows(client);
        int width = contentWidth(client);
        int height = contentHeight(client);
        HudDrawing.background(this, graphics, width, height, true);
        if (rows.isEmpty()) {
            HudDrawing.drawText(this, client, graphics, "No active effects", 4, 3, 0xFFA8AFBA, false);
            return;
        }

        long worldTick = client.level == null ? 0 : client.level.getGameTime();
        int x = 4;
        int y = 2;
        for (EffectRow row : rows) {
            boolean blink = blinkWhenExpiring.value() && row.ticksRemaining <= 100 && (worldTick / 5) % 2 == 0;
            if (!blink) {
                graphics.fill(x, y + 2, x + 7, y + 9, styledColor(0xFF000000 | row.color));
                HudDrawing.drawText(this, client, graphics, row.text, x + 11, y, 0xFFF0F0F2, false);
            }
            if (orientation.value() == Orientation.HORIZONTAL) {
                x += row.textWidth + 20;
            } else {
                y += client.font.lineHeight + 4;
                x = 4;
            }
        }
    }

    private void updateRows(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        nextUpdateAt = now + 250;
        rows.clear();
        cachedWidth = 72;
        cachedHorizontalWidth = 0;
        if (client.player == null) {
            return;
        }

        for (MobEffectInstance effect : client.player.getActiveEffects()) {
            if (!showHiddenEffects.value() && !effect.showIcon()) {
                continue;
            }
            String name = effect.getEffect().value().getDisplayName().getString();
            int amplifier = effect.getAmplifier() + 1;
            int ticks = effect.getDuration();
            String duration = effect.isInfiniteDuration() ? "inf" : formatDuration(ticks);
            String text = name + " " + amplifier + "  " + duration;
            int effectColor = effect.getEffect().value().getColor();
            EffectRow row = new EffectRow(text, client.font.width(text), effectColor, ticks);
            rows.add(row);
            cachedWidth = Math.max(cachedWidth, row.textWidth + 18);
            cachedHorizontalWidth += row.textWidth + 20;
        }
    }

    private static String formatDuration(int ticks) {
        int totalSeconds = Math.max(0, ticks) / 20;
        return String.format("%d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private enum Orientation {
        VERTICAL,
        HORIZONTAL
    }

    private record EffectRow(String text, int textWidth, int color, int ticksRemaining) {}
}
