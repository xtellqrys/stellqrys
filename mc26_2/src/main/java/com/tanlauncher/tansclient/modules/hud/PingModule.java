package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;

public final class PingModule extends HudModule {
    private final NumberSetting goodThreshold = addSetting(
            new NumberSetting("good-threshold", "Good ping threshold", "", 80, 0, 1_000, 10)
    );
    private final NumberSetting warningThreshold = addSetting(
            new NumberSetting("warning-threshold", "Warning ping threshold", "", 160, 1, 2_000, 10)
    );
    private final ColorSetting goodColor = addSetting(new ColorSetting("good-color", "Good color", "", 0xFF72C99B));
    private final ColorSetting warningColor = addSetting(new ColorSetting("warning-color", "Warning color", "", 0xFFE3B341));
    private final ColorSetting badColor = addSetting(new ColorSetting("bad-color", "Bad color", "", 0xFFEA6A6A));
    private final BooleanSetting background = addSetting(new BooleanSetting("background", "Background", "", true));

    private String cachedText = "Ping: --";
    private int cachedWidth = 48;
    private int cachedPing = -1;
    private long nextUpdateAt;

    public PingModule() {
        super("ping", "Ping", "Shows the latency already reported by the connected client.", ModuleCategory.SERVER, false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updatePing(client);
        return cachedWidth + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return client.font.lineHeight + 6;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updatePing(client);
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), background.value());
        int color = cachedPing < 0 ? 0xFFB2B7C2
                : cachedPing <= goodThreshold.value() ? goodColor.value()
                : cachedPing <= warningThreshold.value() ? warningColor.value()
                : badColor.value();
        HudDrawing.drawText(this, client, graphics, cachedText, 4, 3, color, false);
    }

    private void updatePing(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        nextUpdateAt = now + 1_000;
        cachedPing = -1;
        if (client.player != null && client.getConnection() != null) {
            PlayerInfo playerInfo = client.getConnection().getPlayerInfo(client.player.getUUID());
            if (playerInfo != null) {
                cachedPing = Math.max(0, playerInfo.getLatency());
            }
        }
        cachedText = cachedPing < 0 ? "Ping: --" : "Ping: " + cachedPing + " ms";
        cachedWidth = client.font.width(cachedText);
    }
}
