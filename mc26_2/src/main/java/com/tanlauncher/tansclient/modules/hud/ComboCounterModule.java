package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

public final class ComboCounterModule extends HudModule {
    private static ComboCounterModule instance;
    private final NumberSetting timeoutSeconds = addSetting(
            new NumberSetting("timeout", "Combo reset time", "Seconds before an inactive combo resets.",
                    2.0, 0.5, 5.0, 0.5)
    );
    private final ColorSetting color = addSetting(new ColorSetting("text-color", "Text color", "", 0xFFF0F0F2));
    private int targetId = -1;
    private int combo;
    private long lastHitAt;
    private String text = "Combo: 0";

    public ComboCounterModule() {
        super("combo-counter", "Combo Counter", "Counts consecutive server-confirmed hits on the same target.",
                ModuleCategory.COMBAT, false);
        instance = this;
    }

    public static ComboCounterModule instance() {
        return instance;
    }

    public void recordConfirmedHit(int hitTargetId, long timestampMillis) {
        if (!isEnabled()) {
            return;
        }
        long timeoutMillis = Math.round(timeoutSeconds.value() * 1_000);
        if (combo == 0 || targetId != hitTargetId || timestampMillis < lastHitAt
                || timestampMillis - lastHitAt > timeoutMillis) {
            combo = 1;
        } else {
            combo++;
        }
        targetId = hitTargetId;
        lastHitAt = timestampMillis;
        updateText();
    }

    @Override
    protected void onDisable() {
        targetId = -1;
        combo = 0;
        lastHitAt = 0;
        updateText();
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateExpiredCombo(System.currentTimeMillis());
        return client.font.width(text) + 8;
    }

    public int comboCount(long timestampMillis) {
        updateExpiredCombo(timestampMillis);
        return combo;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return client.font.lineHeight + 6;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateExpiredCombo(System.currentTimeMillis());
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), true);
        HudDrawing.drawText(this, client, graphics, text, 4, 3, color.value(), false);
    }

    private void updateExpiredCombo(long now) {
        if (combo > 0 && now - lastHitAt > timeoutSeconds.value() * 1_000) {
            combo = 0;
            targetId = -1;
            updateText();
        }
    }

    private void updateText() {
        text = String.format(Locale.ROOT, "Combo: %d", combo);
    }
}
