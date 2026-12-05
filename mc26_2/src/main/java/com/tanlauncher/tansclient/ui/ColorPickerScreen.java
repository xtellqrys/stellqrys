package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.config.ThemeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class ColorPickerScreen extends MenuScaledScreen {
    private static final int FAVORITES_PER_PAGE = 8;
    private final Screen parent;
    private final ColorSetting setting;
    private final Runnable save;
    private final List<FavoriteSwatchButton> favoriteSwatches = new ArrayList<>();
    private EditBox hexInput;
    private HtrIconButton previousFavorites;
    private HtrIconButton nextFavorites;
    private int favoritePageOffset;
    private String errorMessage = "";

    public ColorPickerScreen(Screen parent, ColorSetting setting, Runnable save) {
        super(Component.literal("Choose " + setting.label()));
        this.parent = parent;
        this.setting = Objects.requireNonNull(setting, "setting");
        this.save = Objects.requireNonNull(save, "save");
    }

    @Override
    protected void initMenu() {
        favoriteSwatches.clear();
        int panelWidth = Math.min(560, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - 220) / 2;
        int swatchWidth = Math.min(40, Math.max(20, (panelWidth - 96) / FAVORITES_PER_PAGE));
        int swatchGap = 4;
        hexInput = new EditBox(this.font, left + 18, top + 44,
                Math.min(260, panelWidth - 132), 20, Component.literal("Hex color"));
        hexInput.setMaxLength(9);
        hexInput.setValue(String.format(Locale.ROOT, "#%08X", setting.value()));
        addRenderableWidget(hexInput);

        for (int index = 0; index < FAVORITES_PER_PAGE; index++) {
            int slot = index;
            FavoriteSwatchButton button = new FavoriteSwatchButton(
                    this,
                    left + 32 + index * (swatchWidth + swatchGap),
                    top + 82,
                    swatchWidth,
                    slot);
            favoriteSwatches.add(button);
            addRenderableWidget(button);
        }
        previousFavorites = new HtrIconButton(left + 18, top + 82, 14,
                Component.literal("Previous favorite colors"), IconTexture.Icon.CHEVRON_LEFT,
                button -> changeFavoritePage(-FAVORITES_PER_PAGE));
        nextFavorites = new HtrIconButton(left + panelWidth - 32, top + 82, 14,
                Component.literal("Next favorite colors"), IconTexture.Icon.CHEVRON_RIGHT,
                button -> changeFavoritePage(FAVORITES_PER_PAGE));
        addRenderableWidget(previousFavorites);
        addRenderableWidget(nextFavorites);
        updateFavoritePage();

        int[] palette = palette();
        for (int index = 0; index < palette.length; index++) {
            int x = left + 18 + index * (swatchWidth + swatchGap);
            int y = top + 122;
            int color = palette[index];
            addRenderableWidget(new ColorSwatchButton(x, y, swatchWidth, color, color == setting.value(),
                    button -> apply(color)));
        }

        addRenderableWidget(Button.builder(Component.literal("Apply"), button -> applyHex())
                .bounds(left + 18, top + 174, 70, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), button ->
                        apply(setting.defaultValue()))
                .bounds(left + 96, top + 174, 82, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
                .bounds(left + panelWidth - 88, top + 174, 70, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        prepareMenuBackground(graphics);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        beginMenuContent(graphics);
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                UiMetrics.MENU_VIRTUAL_WIDTH, UiMetrics.MENU_VIRTUAL_HEIGHT,
                "COLOR PICKER", "SELECT A COLOR OR ENTER A HEX VALUE");
        int panelWidth = Math.min(560, this.width - 24);
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - 220) / 2;
        UiShape.rounded(graphics, left, top, left + panelWidth, top + 220, UiTheme.PANEL, 8);
        graphics.fill(left + 12, top, left + panelWidth - 12, top + 1, UiTheme.ACCENT);
        graphics.text(this.font, setting.label(), left + 18, top + 18, UiTheme.TEXT);
        graphics.text(this.font, "Enter #RRGGBB or #AARRGGBB", left + 18, top + 32, UiTheme.TEXT_MUTED);
        graphics.text(this.font, "FAVORITES", left + 18, top + 72, UiTheme.TEXT_SECONDARY);
        graphics.text(this.font, "PRESETS", left + 18, top + 112, UiTheme.TEXT_SECONDARY);
        graphics.fill(left + panelWidth - 44, top + 42, left + panelWidth - 20, top + 66, setting.value());
        graphics.text(this.font, String.format(Locale.ROOT, "#%08X", setting.value()),
                left + panelWidth - 112, top + 50, UiTheme.TEXT_SECONDARY);
        if (!errorMessage.isBlank()) {
            graphics.text(this.font, errorMessage, left + 18, top + 151, UiTheme.DANGER);
        }
        super.extractRenderState(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), delta);
        endMenuContent(graphics);
    }

    @Override
    public void onClose() {
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private void applyHex() {
        try {
            apply(parseHexColor(hexInput.getValue()));
        } catch (IllegalArgumentException error) {
            errorMessage = error.getMessage();
        }
    }

    static int parseHexColor(String input) {
        String value = input == null ? "" : input.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        }
        if (value.length() == 6) {
            value = "FF" + value;
        }
        if (value.length() != 8) {
            throw new IllegalArgumentException("Use exactly 6 or 8 hexadecimal digits.");
        }
        try {
            return (int) Long.parseLong(value, 16);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("The color contains a non-hexadecimal character.", error);
        }
    }

    private void apply(int color) {
        setting.setValue(color);
        save.run();
        MinecraftScreenAdapter.setScreen(Minecraft.getInstance(), parent);
    }

    private Integer favoriteColor(int slot) {
        List<Integer> colors = TansClient.preferences().favoriteColors();
        int index = favoritePageOffset + slot;
        return index < colors.size() ? colors.get(index) : null;
    }

    private void selectFavorite(int slot) {
        Integer color = favoriteColor(slot);
        if (color != null) {
            apply(color);
        }
    }

    private void changeFavoritePage(int amount) {
        List<Integer> colors = TansClient.preferences().favoriteColors();
        int maximumOffset = colors.isEmpty()
                ? 0
                : ((colors.size() - 1) / FAVORITES_PER_PAGE) * FAVORITES_PER_PAGE;
        favoritePageOffset = Math.max(0, Math.min(maximumOffset, favoritePageOffset + amount));
        updateFavoritePage();
    }

    private void updateFavoritePage() {
        List<Integer> colors = TansClient.preferences().favoriteColors();
        int maximumOffset = colors.isEmpty()
                ? 0
                : ((colors.size() - 1) / FAVORITES_PER_PAGE) * FAVORITES_PER_PAGE;
        favoritePageOffset = Math.min(favoritePageOffset, maximumOffset);
        for (int index = 0; index < favoriteSwatches.size(); index++) {
            Integer color = favoriteColor(index);
            favoriteSwatches.get(index).setColor(color, color != null && color == setting.value());
        }
        boolean hasMultiplePages = colors.size() > FAVORITES_PER_PAGE;
        previousFavorites.visible = hasMultiplePages;
        previousFavorites.active = hasMultiplePages && favoritePageOffset > 0;
        nextFavorites.visible = hasMultiplePages;
        nextFavorites.active = hasMultiplePages && favoritePageOffset < maximumOffset;
    }

    private static int[] palette() {
        return new int[] {
                UiTheme.TEXT,
                UiTheme.ACCENT,
                UiTheme.SUCCESS,
                ThemeRegistry.preset("sunset").accent(),
                ThemeRegistry.preset("ocean").accent(),
                ThemeRegistry.preset("forest").accent(),
                ThemeRegistry.preset("mono").accent(),
                UiTheme.TEXT_MUTED
        };
    }

    private static final class ColorSwatchButton extends Button implements ThemedButtonContent {
        private final int color;
        private final boolean selected;

        private ColorSwatchButton(int x, int y, int width, int color, boolean selected, OnPress onPress) {
            super(x, y, width, UiButtonRenderer.SMALL_BUTTON_HEIGHT,
                    Component.literal(String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF)),
                    onPress, DEFAULT_NARRATION);
            this.color = color;
            this.selected = selected;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        }

        @Override
        public int buttonFillColor() {
            return color;
        }

        @Override
        public boolean isSelected() {
            return selected;
        }
    }

    private static final class FavoriteSwatchButton extends Button implements ThemedButtonContent {
        private Integer color;
        private boolean selected;

        private FavoriteSwatchButton(
                ColorPickerScreen owner,
                int x,
                int y,
                int width,
                int slot
        ) {
            super(x, y, width, UiButtonRenderer.SMALL_BUTTON_HEIGHT,
                    Component.literal("Favorite color"), button -> owner.selectFavorite(slot), DEFAULT_NARRATION);
            this.color = owner.favoriteColor(slot);
            this.active = this.color != null;
            this.visible = this.color != null;
        }

        private void setColor(Integer color, boolean selected) {
            this.color = color;
            this.selected = selected;
            this.visible = color != null;
            this.active = color != null;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(
                GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        }

        @Override
        public int buttonFillColor() {
            return color == null ? 0 : color;
        }

        @Override
        public boolean isSelected() {
            return selected;
        }
    }
}
