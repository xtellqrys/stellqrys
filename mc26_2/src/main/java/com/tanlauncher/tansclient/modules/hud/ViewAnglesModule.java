package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.Locale;

public final class ViewAnglesModule extends HudModule {
    private final NumberSetting decimals = addSetting(
            new NumberSetting("decimals", "Decimal places", "", 1, 0, 2, 1)
    );
    private final ColorSetting color = addSetting(new ColorSetting("color", "Text color", "", 0xFFF0F0F2));
    private String cachedText = "Yaw: 0.0  Pitch: 0.0";
    private int cachedWidth = 100;
    private long nextUpdateAt;

    public ViewAnglesModule() {
        super("view-angles", "View Angles", "Displays player yaw and pitch.", true);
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
        HudDrawing.drawText(this, client, graphics, cachedText, 4, 3, color.value(), false);
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        if (client.player == null) {
            cachedText = "Yaw: --  Pitch: --";
        } else {
            String format = "%." + decimals.value().intValue() + "f";
            cachedText = String.format(Locale.ROOT, "Yaw: " + format + "  Pitch: " + format,
                    client.player.getYRot(), client.player.getXRot());
        }
        cachedWidth = client.font.width(cachedText);
        nextUpdateAt = now + 100;
    }
}
