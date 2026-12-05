package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;

public final class HtrOptionsScreen extends MenuScaledScreen {
    private final Screen parent;

    public HtrOptionsScreen(Screen parent) {
        super(UiTheme.text("HTR settings"));
        this.parent = parent;
    }

    @Override
    protected void initMenu() {
        Minecraft client = Minecraft.getInstance();
        HtrScreenChrome.Panel panel = HtrScreenChrome.layout(
                this.width, this.height, 760, 430);
        int columns = panel.width() >= 280 ? 2 : 1;
        int gap = panel.height() < 200 ? UiTheme.SPACE_1 : UiTheme.SPACE_2;
        int buttonWidth = columns == 2 ? (panel.width() - 32 - gap) / 2 : panel.width() - 32;
        int buttonHeight = panel.height() < 200 ? 18 : UiTheme.CONTROL_HEIGHT;
        int startX = panel.left() + 16;
        int startY = panel.top() + (panel.height() < 200 ? 68 : 88);
        Button[] buttons = {
                Button.builder(UiTheme.text("HTR Client"), button ->
                        MinecraftScreenAdapter.setScreen(client, new ModuleMenuScreen(
                                this, TansClient.modules(), TansClient::saveModuleConfig)))
                        .bounds(0, 0, buttonWidth, buttonHeight).build(),
                Button.builder(UiTheme.text("Edit theme"), button ->
                                MinecraftScreenAdapter.setScreen(client, new ThemeEditorScreen(this)))
                        .bounds(0, 0, buttonWidth, buttonHeight).build(),
                Button.builder(UiTheme.text("HTR game UI settings"), button ->
                                MinecraftScreenAdapter.setScreen(client, new UiPreferencesScreen(this)))
                        .bounds(0, 0, buttonWidth, buttonHeight).build(),
                Button.builder(UiTheme.text(loadingScreenLabel()), button -> {
                            var setting = TansClient.preferences().htrLoadingScreen();
                            setting.setValue(!setting.value());
                            button.setMessage(UiTheme.text(loadingScreenLabel()));
                            TansClient.saveModuleConfig();
                        })
                        .bounds(0, 0, buttonWidth, buttonHeight).build(),
                Button.builder(UiTheme.text("Title/loading background"), button ->
                                MinecraftScreenAdapter.setScreen(
                                        client, new BackgroundEditorScreen(this)))
                        .bounds(0, 0, buttonWidth, buttonHeight).build()
        };
        for (int index = 0; index < buttons.length; index++) {
            int column = index % columns;
            int row = index / columns;
            buttons[index].setPosition(startX + column * (buttonWidth + gap),
                    startY + row * (buttonHeight + gap));
            addRenderableWidget(buttons[index]);
        }
        addRenderableWidget(Button.builder(UiTheme.text("Done"), button -> onClose())
                .bounds(panel.left() + panel.width() - 108, panel.top() + panel.height() - 30, 92,
                        UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    private static String loadingScreenLabel() {
        return "HTR loading screen: "
                + (TansClient.preferences().htrLoadingScreen().value() ? "On" : "Off");
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        prepareMenuBackground(graphics);
        beginMenuContent(graphics);
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                760, 430, "HTR SETTINGS", "CLIENT, THEME, AND GAME UI");
        endMenuContent(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        beginMenuContent(graphics);
        super.extractRenderState(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), partialTick);
        endMenuContent(graphics);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().options.save();
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }
}
