package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class HtrIconButton extends Button implements ThemedButtonContent {
    private final IconTexture.Icon icon;

    public HtrIconButton(
            int x,
            int y,
            int size,
            Component narration,
            IconTexture.Icon icon,
            OnPress onPress
    ) {
        super(x, y, size, size, narration, onPress, DEFAULT_NARRATION);
        this.icon = icon;
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        renderThemedContent(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderThemedContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int iconSize = Math.min(16, Math.max(10, Math.min(width, height) - 2));
        IconTexture.drawIcon(graphics, icon, getX() + width / 2, getY() + height / 2, iconSize);
    }
}
