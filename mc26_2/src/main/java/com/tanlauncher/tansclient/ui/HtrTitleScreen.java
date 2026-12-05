package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.util.WorldLeaveDiagnostics;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SkinCustomizationScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.function.Supplier;

public final class HtrTitleScreen extends Screen {
    private static final int TITLE_LOGO_BUTTON_GAP = 16;
    private static final int TITLE_LOGO_HEIGHT = UiTheme.WORDMARK_HEIGHT;
    private static final Component TITLE_WORDMARK = UiTheme.wordmark();

    private long openedAtNanos;
    private int titleLogoY;
    private float titleLogoScale = 1.0F;

    public HtrTitleScreen() {
        super(UiTheme.text("HTR Client"));
        WorldLeaveDiagnostics.titleScreenCreation("started");
        WorldLeaveDiagnostics.titleScreenCreation("finished");
    }

    @Override
    protected void init() {
        WorldLeaveDiagnostics.titleScreenCreation("init started");
        openedAtNanos = System.nanoTime();
        Minecraft client = Minecraft.getInstance();
        int contentWidth = Math.max(1, Math.min(200, this.width - 40));
        int left = (this.width - contentWidth) / 2;
        int buttonHeight = Math.max(18, Math.min(UiButtonRenderer.BUTTON_HEIGHT, (this.height - 130) / 8));
        int gap = 4;
        float logoScale = 1.0F;
        int logoGap = TITLE_LOGO_BUTTON_GAP;
        int logoHeight = Math.round(TITLE_LOGO_HEIGHT * logoScale);
        int stackHeight = buttonHeight * 5 + gap * 4;
        int availableBottom = Math.max(1, this.height - 48);
        int availableHeight = Math.max(1, availableBottom - 16);
        int groupHeight = logoHeight + logoGap + stackHeight;
        if (groupHeight > availableHeight) {
            logoGap = Math.max(6, logoGap - (groupHeight - availableHeight));
            groupHeight = logoHeight + logoGap + stackHeight;
        }
        if (groupHeight > availableHeight) {
            float scale = availableHeight / (float) groupHeight;
            buttonHeight = Math.max(12, Math.round(buttonHeight * scale));
            gap = Math.max(3, Math.round(gap * scale));
            logoScale = Math.max(0.75F, logoScale * scale);
            logoHeight = Math.round(TITLE_LOGO_HEIGHT * logoScale);
            logoGap = Math.max(6, Math.round(logoGap * scale));
            stackHeight = buttonHeight * 5 + gap * 4;
            groupHeight = logoHeight + logoGap + stackHeight;
        }
        int groupTop = Math.max(8, (availableBottom - groupHeight) / 2);
        titleLogoY = groupTop;
        titleLogoScale = logoScale;
        int firstY = groupTop + logoHeight + logoGap;

        addMenuButton(left, firstY, contentWidth, buttonHeight, "Singleplayer",
                button -> MinecraftScreenAdapter.setScreen(client, new HtrWorldSelectScreen(this)));
        addMenuButton(left, firstY + buttonHeight + gap, contentWidth, buttonHeight, "Multiplayer",
                button -> MinecraftScreenAdapter.setScreen(client, new HtrMultiplayerScreen(this)));
        addMenuButton(left, firstY + (buttonHeight + gap) * 2, contentWidth, buttonHeight, "Mods",
                button -> ModMenuScreenOpener.open(this));
        addMenuButton(left, firstY + (buttonHeight + gap) * 3, contentWidth, buttonHeight, "Options",
                button -> MinecraftScreenAdapter.setScreen(client, new OptionsScreen(this, client.options, false)));
        addMenuButton(left, firstY + (buttonHeight + gap) * 4, contentWidth, buttonHeight, "Quit Game",
                button -> client.stop());

        String username = client.getUser() == null ? "Offline account" : client.getUser().getName();
        Supplier<PlayerSkin> playerSkin = client.getUser() == null
                ? null
                : client.getSkinManager().createLookup(client.getGameProfile(), true);
        int accountWidth = Math.min(Math.max(80,
                        40 + this.font.width(username)),
                Math.max(1, this.width - 32));
        HtrMenuButton accountButton = new HtrMenuButton(
                16, 16, accountWidth, UiButtonRenderer.BUTTON_HEIGHT,
                UiTheme.text(username),
                IconTexture.Icon.ACCOUNT,
                false,
                true,
                true,
                playerSkin,
                button -> { }
        );
        addRenderableWidget(accountButton);

        int iconSize = 36;
        int iconGap = 12;
        int iconY = Math.max(8, this.height - 50);
        int iconLeft = (this.width - iconSize * 3 - iconGap * 2) / 2;
        addRenderableWidget(new HtrMenuButton(iconLeft, iconY, iconSize, iconSize,
                UiTheme.text("Mods"), IconTexture.Icon.MODULES, true,
                button -> ModMenuScreenOpener.open(this)));
        addRenderableWidget(new HtrMenuButton(iconLeft + iconSize + iconGap, iconY, iconSize, iconSize,
                UiTheme.text("Settings"), IconTexture.Icon.GEAR, true,
                button -> MinecraftScreenAdapter.setScreen(client, new HtrOptionsScreen(this))));
        addRenderableWidget(new HtrMenuButton(iconLeft + (iconSize + iconGap) * 2, iconY,
                iconSize, iconSize, UiTheme.text("HTR Client"), IconTexture.Icon.THEME, true,
                button -> MinecraftScreenAdapter.setScreen(client, new ModuleMenuScreen(
                        this, TansClient.modules(), TansClient::saveModuleConfig))));
        WorldLeaveDiagnostics.titleScreenCreation("init finished");
    }

    private void addMenuButton(
            int x,
            int y,
            int width,
            int height,
            String label,
            Button.OnPress action
    ) {
        addRenderableWidget(new HtrMenuButton(
                x, y, width, height, UiTheme.text(label), null, false, false, false, action));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        BackgroundManager.renderTitleBackground(graphics, this.width, this.height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.pose().pushMatrix();
        graphics.pose().translate(this.width / 2.0F, titleLogoY);
        graphics.pose().scale(titleLogoScale, titleLogoScale);
        graphics.centeredText(this.font, TITLE_WORDMARK, 0, 0, UiTheme.TEXT);
        graphics.pose().popMatrix();

        graphics.text(this.font, UiTheme.text(SharedConstants.getCurrentVersion().name()),
                12, this.height - 18, UiTheme.TEXT_SECONDARY);

        double progress = UiTheme.REDUCE_MOTION ? 1.0
                : Math.min(1.0, (System.nanoTime() - openedAtNanos)
                        / (UiTheme.MOTION_SLOW_MILLIS * 1_000_000.0));
        int fadeAlpha = (int) Math.round((1.0 - progress) * 100.0);
        if (fadeAlpha > 0) {
            graphics.fill(0, 0, this.width, this.height,
                    UiTheme.withAlpha(UiTheme.BG, fadeAlpha));
        }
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
