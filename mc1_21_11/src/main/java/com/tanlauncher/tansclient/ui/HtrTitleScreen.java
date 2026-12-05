package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

public final class HtrTitleScreen extends Screen {
    private static final int TITLE_LOGO_BUTTON_GAP = 16;
    private static final Component TITLE_WORDMARK = UiTheme.wordmark();

    private long openedAtNanos;
    private int titleLogoY;
    private float titleLogoScale = 1.0F;

    public HtrTitleScreen() {
        super(UiTheme.text("HTR Client"));
    }

    @Override
    protected void init() {
        openedAtNanos = System.nanoTime();
        Minecraft client = Minecraft.getInstance();
        int contentWidth = Math.max(1, Math.min(220, this.width - 40));
        int left = (this.width - contentWidth) / 2;
        int buttonHeight = Math.max(18, Math.min(UiButtonRenderer.BUTTON_HEIGHT,
                (this.height - 160) / 7));
        int gap = 4;
        int logoHeight = Math.round(UiTheme.WORDMARK_HEIGHT * titleLogoScale);
        int stackHeight = buttonHeight * 5 + gap * 4;
        int groupHeight = logoHeight + TITLE_LOGO_BUTTON_GAP + stackHeight;
        int availableTop = 16;
        int availableBottom = Math.max(availableTop + groupHeight, this.height - 48);
        int groupTop = availableTop + Math.max(0, (availableBottom - availableTop - groupHeight) / 2);
        titleLogoY = groupTop;
        int firstY = groupTop + logoHeight + TITLE_LOGO_BUTTON_GAP;

        addMenuButton(left, firstY, contentWidth, buttonHeight, "Singleplayer",
                button -> client.setScreen(new HtrWorldSelectScreen(this)));
        addMenuButton(left, firstY + buttonHeight + gap, contentWidth, buttonHeight, "Multiplayer",
                button -> client.setScreen(new HtrMultiplayerScreen(this)));
        addMenuButton(left, firstY + (buttonHeight + gap) * 2, contentWidth, buttonHeight, "Mods",
                button -> ModMenuScreenOpener.open(this));
        addMenuButton(left, firstY + (buttonHeight + gap) * 3, contentWidth, buttonHeight, "Options",
                button -> client.setScreen(new OptionsScreen(this, client.options)));
        addMenuButton(left, firstY + (buttonHeight + gap) * 4, contentWidth, buttonHeight, "Quit Game",
                button -> client.stop());

        int iconSize = 36;
        int iconGap = 12;
        int iconY = Math.max(8, this.height - 50);
        int iconLeft = (this.width - iconSize * 3 - iconGap * 2) / 2;
        addRenderableWidget(new HtrMenuButton(iconLeft, iconY, iconSize, iconSize,
                UiTheme.text("Mods"), IconTexture.Icon.MODULES, true,
                button -> ModMenuScreenOpener.open(this)));
        addRenderableWidget(new HtrMenuButton(iconLeft + iconSize + iconGap, iconY, iconSize, iconSize,
                UiTheme.text("Settings"), IconTexture.Icon.GEAR, true,
                button -> client.setScreen(new HtrOptionsScreen(this))));
        addRenderableWidget(new HtrMenuButton(iconLeft + (iconSize + iconGap) * 2, iconY,
                iconSize, iconSize, UiTheme.text("HTR Client"), IconTexture.Icon.THEME, true,
                button -> client.setScreen(new ModuleMenuScreen(
                        this, TansClient.modules(), TansClient::saveModuleConfig))));
    }

    private void addMenuButton(int x, int y, int width, int height, String label, Button.OnPress action) {
        addRenderableWidget(new HtrMenuButton(
                x, y, width, height, UiTheme.text(label), null, false, false, false, action));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        BackgroundManager.renderTitleBackground(graphics, this.width, this.height);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().pushMatrix();
        graphics.pose().translate(this.width / 2.0F, titleLogoY);
        graphics.pose().scale(titleLogoScale, titleLogoScale);
        graphics.drawCenteredString(this.font, TITLE_WORDMARK, 0, 0, UiTheme.TEXT);
        graphics.pose().popMatrix();
        graphics.drawString(this.font, UiTheme.text(SharedConstants.getCurrentVersion().name()),
                12, this.height - 18, UiTheme.TEXT_SECONDARY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
