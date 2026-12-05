package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ClientPreferences;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;

public final class UiPreferencesScreen extends MenuScaledScreen {
    private static final int PANEL_WIDTH = 760;
    private static final int PANEL_HEIGHT = 430;
    private static final int CONTROL_WIDTH = 300;
    private static final int ROW_GAP = 24;

    private final Screen parent;
    private final boolean advancedOpen;
    private HtrScreenChrome.Panel panel;
    private int contentTop;
    private int controlLeft;

    public UiPreferencesScreen(Screen parent) {
        this(parent, false);
    }

    private UiPreferencesScreen(Screen parent, boolean advancedOpen) {
        super(UiTheme.text("HTR UI settings"));
        this.parent = parent;
        this.advancedOpen = advancedOpen;
    }

    @Override
    protected void initMenu() {
        panel = HtrScreenChrome.layout(this.width, this.height, PANEL_WIDTH, PANEL_HEIGHT);
        contentTop = panel.top() + 78;
        controlLeft = panel.left() + panel.width() - CONTROL_WIDTH - UiTheme.SPACE_3;
        int controlWidth = Math.min(CONTROL_WIDTH, panel.width() - UiTheme.SPACE_4 * 2);
        ClientPreferences preferences = TansClient.preferences();

        addRenderableWidget(Button.builder(UiTheme.text(buttonStyleLabel()), button -> {
                    preferences.vanillaUiEnabled().setValue(!preferences.vanillaUiEnabled().value());
                    button.setMessage(UiTheme.text(buttonStyleLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(0), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(blurLabel()), button -> {
                    preferences.vanillaUiBlurEnabled().setValue(!preferences.vanillaUiBlurEnabled().value());
                    button.setMessage(UiTheme.text(blurLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(1), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(launcherThemeLabel()), button -> {
                    preferences.useLauncherTheme().setValue(!preferences.useLauncherTheme().value());
                    TansClient.applyConfiguredTheme();
                    button.setMessage(UiTheme.text(launcherThemeLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(2), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text(animatedBackgroundLabel()), button -> {
                    preferences.animatedBackground().setValue(!preferences.animatedBackground().value());
                    button.setMessage(UiTheme.text(animatedBackgroundLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(3), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());

        addRenderableWidget(new HtrIconButton(controlLeft + 11, rowY(4), 20,
                UiTheme.text("Decrease tint opacity"), IconTexture.Icon.MINUS,
                button -> adjust(preferences.vanillaUiOpacity(), -1)));
        Button opacityValue = Button.builder(UiTheme.text(opacityLabel()), button -> {})
                .bounds(controlLeft + 48, rowY(4), 68, UiTheme.CONTROL_HEIGHT)
                .build();
        opacityValue.active = false;
        addRenderableWidget(opacityValue);
        addRenderableWidget(new HtrIconButton(controlLeft + 133, rowY(4), 20,
                UiTheme.text("Increase tint opacity"), IconTexture.Icon.PLUS,
                button -> adjust(preferences.vanillaUiOpacity(), 1)));

        addRenderableWidget(new HtrIconButton(controlLeft + 11, rowY(5), 20,
                UiTheme.text("Decrease text size"), IconTexture.Icon.MINUS,
                button -> adjust(preferences.vanillaUiTextScale(), -1)));
        Button textScaleValue = Button.builder(UiTheme.text(textScaleLabel()), button -> {})
                .bounds(controlLeft + 48, rowY(5), 68, UiTheme.CONTROL_HEIGHT)
                .build();
        textScaleValue.active = false;
        addRenderableWidget(textScaleValue);
        addRenderableWidget(new HtrIconButton(controlLeft + 133, rowY(5), 20,
                UiTheme.text("Increase text size"), IconTexture.Icon.PLUS,
                button -> adjust(preferences.vanillaUiTextScale(), 1)));

        addRenderableWidget(Button.builder(UiTheme.text(advancedOpen ? "ADVANCED -" : "ADVANCED +"), button ->
                        MinecraftScreenAdapter.setScreen(
                                Minecraft.getInstance(), new UiPreferencesScreen(parent, !advancedOpen)))
                .bounds(controlLeft, rowY(6), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        if (advancedOpen) {
            addRenderableWidget(Button.builder(UiTheme.text(shadowLabel()), button -> {
                    preferences.vanillaUiTextShadow().setValue(!preferences.vanillaUiTextShadow().value());
                    button.setMessage(UiTheme.text(shadowLabel()));
                    TansClient.saveModuleConfig();
                })
                .bounds(controlLeft, rowY(7), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
            addRenderableWidget(Button.builder(UiTheme.text(unicodeFontLabel()), button -> {
                    Minecraft client = Minecraft.getInstance();
                    client.options.forceUnicodeFont().set(!client.options.forceUnicodeFont().get());
                    client.options.save();
                    button.setMessage(UiTheme.text(unicodeFontLabel()));
                })
                .bounds(controlLeft, rowY(8), controlWidth, UiTheme.CONTROL_HEIGHT)
                .build());
        }
        addRenderableWidget(Button.builder(UiTheme.text("Back"), button -> onClose())
                .bounds(panel.left() + panel.width() - 96, panel.top() + panel.height() - 26,
                        76, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    private int rowY(int row) {
        return contentTop + row * ROW_GAP;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        prepareMenuBackground(graphics);
    }

    private void adjust(NumberSetting setting, int direction) {
        setting.setValue(Math.max(
                setting.minimum(),
                Math.min(setting.maximum(), setting.value() + setting.step() * direction)
        ));
        TansClient.saveModuleConfig();
        MinecraftScreenAdapter.setScreen(
                Minecraft.getInstance(), new UiPreferencesScreen(parent, advancedOpen));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        beginMenuContent(graphics);
        panel = HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                PANEL_WIDTH, PANEL_HEIGHT, "HTR GAME UI", "APPEARANCE, ACCESSIBILITY, AND MENU LAYOUT");
        String[] labels = {
                "Button style",
                "Menu background blur",
                "Use launcher theme",
                "Animated background",
                "Tint opacity",
                "Text size",
                "Advanced",
                "Screen text shadow",
                "Unicode font"
        };
        int visibleLabels = advancedOpen ? labels.length : 7;
        for (int index = 0; index < visibleLabels; index++) {
            graphics.text(this.font, UiTheme.text(labels[index]),
                    panel.left() + UiTheme.SPACE_4, rowY(index) + UiTheme.SPACE_2, UiTheme.TEXT_SECONDARY);
        }
        super.extractRenderState(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), delta);
        endMenuContent(graphics);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private static String buttonStyleLabel() {
        return "BUTTON STYLE: "
                + (TansClient.preferences().vanillaUiEnabled().value() ? "HTR" : "VANILLA");
    }

    private static String blurLabel() {
        return "Blur menu backgrounds: "
                + (TansClient.preferences().vanillaUiBlurEnabled().value() ? "On" : "Off");
    }

    private static String launcherThemeLabel() {
        return "Use launcher theme: "
                + (TansClient.preferences().useLauncherTheme().value() ? "On" : "Off");
    }

    private static String animatedBackgroundLabel() {
        return "Animated background: "
                + (TansClient.preferences().animatedBackground().value() ? "On" : "Off");
    }

    private static String opacityLabel() {
        return String.format(Locale.ROOT, "%.0f%%", TansClient.preferences().vanillaUiOpacity().value() * 100);
    }

    private static String textScaleLabel() {
        return String.format(Locale.ROOT, "%.0f%%", TansClient.preferences().vanillaUiTextScale().value() * 100);
    }

    private static String shadowLabel() {
        return "Screen text shadow: "
                + (TansClient.preferences().vanillaUiTextShadow().value() ? "On" : "Off");
    }

    private static String unicodeFontLabel() {
        return "Unicode font: "
                + (Minecraft.getInstance().options.forceUnicodeFont().get() ? "On" : "Off");
    }

}
