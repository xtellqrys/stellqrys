package com.tanlauncher.tansclient.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class HtrActionErrorScreen extends MenuScaledScreen {
    private final Screen parent;
    private final String errorType;
    private final String errorMessage;

    public HtrActionErrorScreen(Screen parent, RuntimeException error) {
        super(Component.literal("HTR action error"));
        this.parent = parent;
        this.errorType = error.getClass().getSimpleName();
        this.errorMessage = error.getMessage() == null ? "No additional details." : error.getMessage();
    }

    @Override
    protected void initMenu() {
        int buttonWidth = 120;
        addRenderableWidget(UiActionButtons.withIcon(Button.builder(Component.literal("Back"), button ->
                        Minecraft.getInstance().setScreen(parent))
                .bounds((width - buttonWidth) / 2, height / 2 + 38, buttonWidth, 20)
                .build(), IconTexture.Icon.BACK));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        beginMenuContent(graphics);
        HtrScreenChrome.draw(graphics, font, width, height,
                UiMetrics.MENU_VIRTUAL_WIDTH, UiMetrics.MENU_VIRTUAL_HEIGHT,
                "ACTION ERROR", "THE GAME IS STILL RUNNING");
        graphics.drawCenteredString(font, "That action couldn't be completed.",
                width / 2, height / 2 - 24, UiTheme.TEXT);
        graphics.drawCenteredString(font, "See latest.log for details.",
                width / 2, height / 2 - 8, UiTheme.TEXT_SECONDARY);
        graphics.drawCenteredString(font, "Error: " + UiText.clamp(font, errorType, width - 32),
                width / 2, height / 2 + 8, UiTheme.TEXT_MUTED);
        graphics.drawCenteredString(font, UiText.clamp(font, errorMessage, width - 32),
                width / 2, height / 2 + 22, UiTheme.TEXT_MUTED);
        super.render(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), delta);
        endMenuContent(graphics);
    }
}
