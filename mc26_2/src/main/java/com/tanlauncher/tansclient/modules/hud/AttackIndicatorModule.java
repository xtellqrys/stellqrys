package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class AttackIndicatorModule extends HudModule {
    private final EnumSetting<Style> style = addSetting(
            new EnumSetting<>("style", "Style", "", Style.class, Style.BAR)
    );
    private final ColorSetting color = addSetting(new ColorSetting("color", "Indicator color", "", UiTheme.ACCENT));
    private String cachedText = "Attack 0%";
    private long nextTextAt;

    public AttackIndicatorModule() {
        super("attack-indicator", "Attack Indicator", "Shows vanilla attack cooldown without changing combat.", true);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        return style.value() == Style.BAR ? 84 : 96;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return 18;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        float cooldown = client.player == null ? 0.0f : client.player.getAttackStrengthScale(0.0f);
        int width = contentWidth(client);
        if (style.value() == Style.BAR) {
            HudDrawing.background(this, graphics, width, 14, true);
            graphics.fill(3, 5, width - 3, 10, styledColor(0xFF303541));
            graphics.fill(3, 5, 3 + Math.round((width - 6) * cooldown), 10,
                    styledColor(themeAwareColor(color)));
        } else if (style.value() == Style.CROSSHAIR) {
            int center = width / 2;
            HudDrawing.background(this, graphics, center - 2, 0, 4, 14, true);
            graphics.fill(center - 1, 2, center + 1, 2 + Math.round(10 * cooldown),
                    styledColor(themeAwareColor(color)));
        } else {
            HudDrawing.background(this, graphics, width, 18, true);
            updateText(cooldown);
            HudDrawing.drawCenteredText(this, client, graphics, cachedText, width / 2, 4,
                    themeAwareColor(color));
        }
    }

    private void updateText(float cooldown) {
        long now = System.currentTimeMillis();
        if (now >= nextTextAt) {
            cachedText = "Attack " + Math.round(cooldown * 100) + "%";
            nextTextAt = now + 100;
        }
    }

    private enum Style {
        BAR,
        CROSSHAIR,
        HOTBAR
    }
}
