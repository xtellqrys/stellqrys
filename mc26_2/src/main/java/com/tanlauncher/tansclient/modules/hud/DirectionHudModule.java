package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class DirectionHudModule extends HudModule {
    private static final String[] DIRECTIONS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private static final int MARK_WIDTH = 20;

    public DirectionHudModule() {
        super("direction-hud", "Direction HUD", "Shows cardinal directions around the current heading.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        return MARK_WIDTH * 9;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return client.font.lineHeight + 8;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        int heading = client.player == null
                ? 0
                : Math.floorMod(Math.round(client.player.getYRot() / 45.0f) + 4, DIRECTIONS.length);
        int width = contentWidth(client);
        int height = contentHeight(client);
        HudDrawing.background(this, graphics, width, height, true);
        for (int offset = -4; offset <= 4; offset++) {
            int index = Math.floorMod(heading + offset, DIRECTIONS.length);
            int center = width / 2 + offset * MARK_WIDTH;
            int color = offset == 0 ? UiTheme.ACCENT : 0xFFE0E2E7;
            HudDrawing.drawCenteredText(this, client, graphics, DIRECTIONS[index], center, 3, color);
            if (offset == 0) {
                graphics.fill(center - 1, height - 3, center + 2, height - 1, styledColor(color));
            }
        }
    }
}
