package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphics;

public interface ThemedButtonContent {
    void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float partialTick);

    default boolean isSelected() {
        return false;
    }

    default int buttonFillColor() {
        return 0;
    }

    default boolean circularButton() {
        return false;
    }
}
