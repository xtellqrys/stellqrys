package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.MultiplayerOptionsScreen;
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
        int contentWidth = Math.max(1, Math.min(200, this.width - 24));
        int left = (this.width - contentWidth) / 2;
        int buttonHeight = Math.max(10,
                Math.min(UiButtonRenderer.BUTTON_HEIGHT, (this.height - 70) / 7));
        menuGap = Math.min(UiTheme.SPACE_1, Math.max(1, this.height / 90));
        int halfWidth = Math.max(1, (contentWidth - menuGap) / 2);
        menuTop = menuTop(this.height, this.font.lineHeight, buttonHeight, menuGap);

        addRenderableWidget(Button.builder(UiTheme.text("Back to Game"), button ->
                        MinecraftScreenAdapter.setScreen(client, null))
                .bounds(left, menuTop, contentWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Advancements"), button -> {
                    if (client.player != null) {
                        MinecraftScreenAdapter.setScreen(client, new AdvancementsScreen(
                                client.player.connection.getAdvancements(), this));
                    }
                })
                .bounds(left, menuTop + buttonHeight + menuGap, halfWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Statistics"), button -> {
                    if (client.player != null) {
                        MinecraftScreenAdapter.setScreen(client, new StatsScreen(this, client.player.getStats()));
                    }
                })
                .bounds(left + halfWidth + menuGap,
                        menuTop + buttonHeight + menuGap, halfWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Mods"), button ->
                        ModMenuScreenOpener.open(this))
                .bounds(left, menuTop + (buttonHeight + menuGap) * 2, contentWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Options"), button ->
                        MinecraftScreenAdapter.setScreen(client, new OptionsScreen(this, client.options, true)))
                .bounds(left, menuTop + (buttonHeight + menuGap) * 3, halfWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("HTR Options"), button ->
                        MinecraftScreenAdapter.setScreen(client, new HtrOptionsScreen(this)))
                .bounds(left + halfWidth + menuGap, menuTop + (buttonHeight + menuGap) * 3,
                        halfWidth, buttonHeight)
                .build());
        Button lanButton = Button.builder(UiTheme.text("Open to LAN"), button ->
                        MinecraftScreenAdapter.setScreen(client, new MultiplayerOptionsScreen(this)))
                .bounds(left, menuTop + (buttonHeight + menuGap) * 4, contentWidth, buttonHeight)
                .build();
        lanButton.active = client.isLocalServer();
        addRenderableWidget(lanButton);
        addRenderableWidget(Button.builder(UiTheme.text("Save and Quit to Title"), button ->
                        client.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE))
                .bounds(left, menuTop + (buttonHeight + menuGap) * 5, contentWidth, buttonHeight)
                .build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(this.font, UiTheme.text("Game Menu"), this.width / 2,
                menuTop - menuGap - this.font.lineHeight, UiTheme.TEXT);
        graphics.text(this.font, UiTheme.text(SharedConstants.getCurrentVersion().name()),
                8, this.height - this.font.lineHeight - 4, UiTheme.TEXT_SECONDARY);
        Component wordmark = UiTheme.wordmark();
        float wordmarkScale = 0.35F;
        int wordmarkWidth = Math.round(this.font.width(wordmark) * wordmarkScale);
        int wordmarkHeight = Math.round(UiTheme.WORDMARK_HEIGHT * wordmarkScale);
        graphics.pose().pushMatrix();
        graphics.pose().translate(this.width - wordmarkWidth - 8,
                this.height - wordmarkHeight - 8);
        graphics.pose().scale(wordmarkScale, wordmarkScale);
        graphics.text(this.font, wordmark, 0, 0, UiTheme.TEXT_SECONDARY);
        graphics.pose().popMatrix();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    static int menuTop(int screenHeight, int fontHeight, int buttonHeight, int gap) {
        int footerHeight = fontHeight + 4;
        int buttonGroupHeight = buttonHeight * 6 + gap * 5;
        int maxTop = Math.max(0, screenHeight - footerHeight - buttonGroupHeight);
        int preferredTop = screenHeight / 4 + 48;
        return Math.min(preferredTop, maxTop);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), null);
    }
}
