package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ServerAddressModule extends HudModule {
    private final BooleanSetting hide = addSetting(new BooleanSetting("hide", "Hide server address", "", false));
    private final StringSetting singleplayerLabel = addSetting(
            new StringSetting("singleplayer-label", "Singleplayer label", "", "World", 24)
    );
    private String cachedText = "";
    private int cachedWidth = 1;
    private long nextUpdateAt;

    public ServerAddressModule() {
        super("server-address", "Server Address", "Shows the current server address or local world label.", ModuleCategory.SERVER, false);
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
        if (hide.value() || cachedText.isBlank()) {
            return;
        }
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), true);
        HudDrawing.drawText(this, client, graphics, cachedText, 4, 3, 0xFFF0F0F2, false);
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        nextUpdateAt = now + 1_000;
        if (hide.value()) {
            cachedText = "";
        } else if (client.getCurrentServer() != null) {
            cachedText = client.getCurrentServer().ip;
        } else if (client.getSingleplayerServer() != null) {
            cachedText = singleplayerLabel.value() + ": " + client.getSingleplayerServer().getWorldData().getLevelName();
        } else {
            cachedText = "";
        }
        cachedWidth = client.font.width(cachedText);
    }
}
