package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.util.PerformanceFormatting;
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
        int rowIndex = 0;
        cachedWidth = 72;
        cachedHorizontalWidth = 0;
        if (client.player == null) {
            rows.clear();
            return;
        }

        for (MobEffectInstance effect : client.player.getActiveEffects()) {
            if (!showHiddenEffects.value() && !effect.showIcon()) {
                continue;
            }
            String name = effect.getEffect().value().getDisplayName().getString();
            int amplifier = effect.getAmplifier() + 1;
            int ticks = effect.getDuration();
            int effectColor = effect.getEffect().value().getColor();
            EffectRow row;
            if (rowIndex < rows.size()) {
                row = rows.get(rowIndex);
            } else {
                row = new EffectRow();
                rows.add(row);
            }
            row.update(name, amplifier, ticks, effect.isInfiniteDuration(), effectColor, client);
            rowIndex++;
            cachedWidth = Math.max(cachedWidth, row.textWidth + 18);
            cachedHorizontalWidth += row.textWidth + 20;
        }
        if (rowIndex < rows.size()) {
            rows.subList(rowIndex, rows.size()).clear();
        }
    }

    private enum Orientation {
        VERTICAL,
        HORIZONTAL
    }

    private static final class EffectRow {
        private String name = "";
        private int amplifier;
        private int durationSecond = -1;
        private boolean infinite;
        private String text = "";
        private int textWidth;
        private int color;
        private int ticksRemaining;

        private void update(
                String name,
                int amplifier,
                int ticks,
                boolean infinite,
                int color,
                Minecraft client
        ) {
            int durationSecond = Math.max(0, ticks) / 20;
            if (!name.equals(this.name) || amplifier != this.amplifier
                    || durationSecond != this.durationSecond || infinite != this.infinite) {
                this.name = name;
                this.amplifier = amplifier;
                this.durationSecond = durationSecond;
                this.infinite = infinite;
                text = name + " " + amplifier + "  "
                        + (infinite ? "inf" : PerformanceFormatting.minutesSeconds(durationSecond));
                textWidth = client.font.width(text);
            }
            this.color = color;
            ticksRemaining = ticks;
        }
    }
}
