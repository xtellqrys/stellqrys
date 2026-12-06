package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ShareToLanScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;

public final class HtrPauseScreen extends Screen {
    private int menuTop;
    private int menuGap;

    public HtrPauseScreen() {
        super(Component.literal("Game Menu"));
    }

    @Override
    protected void init() {
        Minecraft client = Minecraft.getInstance();
        int contentWidth = Math.max(1, Math.min(220, this.width - 24));
        int left = (this.width - contentWidth) / 2;
        int buttonHeight = Math.max(18,
                Math.min(UiButtonRenderer.BUTTON_HEIGHT, (this.height - 100) / 7));
        menuGap = Math.min(UiTheme.SPACE_1, Math.max(4, this.height / 90));
        int halfWidth = Math.max(1, (contentWidth - menuGap) / 2);
        menuTop = menuTop(this.height, this.font.lineHeight, buttonHeight, menuGap);

        addRenderableWidget(Button.builder(UiTheme.text("Back to Game"), button -> client.setScreen(null))
                .bounds(left, menuTop, contentWidth, buttonHeight).build());
        addRenderableWidget(Button.builder(UiTheme.text("Advancements"), button -> {
                    if (client.player != null) {
                        client.setScreen(new AdvancementsScreen(
                                client.player.connection.getAdvancements(), this));
                    }
                }).bounds(left, menuTop + buttonHeight + menuGap, halfWidth, buttonHeight).build());
        addRenderableWidget(Button.builder(UiTheme.text("Statistics"), button -> {
                    if (client.player != null) {
                        client.setScreen(new StatsScreen(this, client.player.getStats()));
                    }
                }).bounds(left + halfWidth + menuGap, menuTop + buttonHeight + menuGap,
                        halfWidth, buttonHeight).build());
        addRenderableWidget(Button.builder(UiTheme.text("Mods"), button ->
                        ModMenuScreenOpener.open(this))
                .bounds(left, menuTop + (buttonHeight + menuGap) * 2, contentWidth, buttonHeight).build());
        addRenderableWidget(Button.builder(UiTheme.text("Options"), button ->
                        client.setScreen(new OptionsScreen(this, client.options)))
                .bounds(left, menuTop + (buttonHeight + menuGap) * 3, halfWidth, buttonHeight).build());
        addRenderableWidget(Button.builder(UiTheme.text("HTR Client"), button ->
                client.setScreen(new ModuleMenuScreen(
                        this, TansClient.modules(), TansClient::saveModuleConfig, "settings")))
                .bounds(left + halfWidth + menuGap, menuTop + (buttonHeight + menuGap) * 3,
                        halfWidth, buttonHeight).build());
        Button lanButton = Button.builder(UiTheme.text("Open to LAN"), button ->
                        client.setScreen(new ShareToLanScreen(this)))
                .bounds(left, menuTop + (buttonHeight + menuGap) * 4, contentWidth, buttonHeight).build();
        lanButton.active = client.isLocalServer();
        addRenderableWidget(lanButton);
        addRenderableWidget(Button.builder(UiTheme.text("Save and Quit to Title"), button ->
                        client.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE))
                .bounds(left, menuTop + (buttonHeight + menuGap) * 5, contentWidth, buttonHeight).build());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, UiTheme.text("Game Menu"), this.width / 2,
                menuTop - menuGap - this.font.lineHeight, UiTheme.TEXT);
        graphics.drawString(this.font, UiTheme.text(SharedConstants.getCurrentVersion().name()),
                8, this.height - this.font.lineHeight - 4, UiTheme.TEXT_SECONDARY);
    }

    static int menuTop(int screenHeight, int fontHeight, int buttonHeight, int gap) {
        int footerReserve = fontHeight + 16;
        int groupHeight = buttonHeight * 6 + gap * 5;
        int availableHeight = Math.max(groupHeight, screenHeight - footerReserve);
        int top = (availableHeight - groupHeight) / 2;
        return Math.max(16, top);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
