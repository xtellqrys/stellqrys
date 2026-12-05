package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;

public final class HtrScreenChrome {
    public record Panel(int left, int top, int width, int height) {}

    public static Panel draw(
            GuiGraphicsExtractor graphics,
            Font font,
            int screenWidth,
            int screenHeight,
            int panelWidth,
            int panelHeight,
            String title,
            String subtitle
    ) {
        Panel panel = layout(screenWidth, screenHeight, panelWidth, panelHeight);
        int left = panel.left();
        int top = panel.top();
        int width = panel.width();
        int height = panel.height();
        UiShape.rounded(graphics, left, top, left + width, top + height,
                UiTheme.PANEL, UiTheme.RADIUS_PANEL);
        graphics.fill(left + 16, top + 64, left + width - 16, top + 65, UiTheme.ACCENT);
        graphics.text(font, UiTheme.text(title), left + 24, top + 20, UiTheme.TEXT);
        graphics.text(font, UiTheme.text(subtitle), left + 24, top + 40, UiTheme.TEXT_SECONDARY);
        return panel;
    }

    public static Panel layout(int screenWidth, int screenHeight, int panelWidth, int panelHeight) {
        int width = Math.max(1, Math.min(panelWidth, screenWidth - 8));
        int height = Math.max(1, Math.min(panelHeight, screenHeight - 8));
        int left = (screenWidth - width) / 2;
        int top = (screenHeight - height) / 2;
        return new Panel(left, top, width, height);
    }

    private HtrScreenChrome() {}
}
