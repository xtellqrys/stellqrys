package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ThemeConfig;
import com.tanlauncher.tansclient.config.ThemeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ThemeEditorScreen extends MenuScaledScreen {
    private static final Pattern HEX_COLOR = Pattern.compile("^#?([0-9a-fA-F]{6})$");
    private static final int SV_STEPS = 48;
    private static final int PREVIEW_WIDTH = 320;
    private static final int PREVIEW_HEIGHT = 100;
    private static final Identifier HUE_WHEEL = Identifier.fromNamespaceAndPath(
            "tansclient", "textures/gui/hue-wheel.png");

    private final Screen parent;
    private final List<Button> presetButtons = new ArrayList<>();
    private EditBox accentField;
    private EditBox gradientStartField;
    private EditBox gradientEndField;
    private ThemeNumberBox radiusField;
    private ThemeNumberBox opacityField;
    private EditBox selectedColorField;
    private int[] saturationColors = new int[SV_STEPS];
    private int radius;
    private int panelOpacity;
    private float hue;
    private float saturation;
    private float brightness;
    private String resetPresetId = "purple";
    private String status = "";
    private int contentLeft;
    private int contentWidth;
    private int pickerLeft;
    private int pickerTop;
    private int pickerWidth;
    private int pickerHeight;
    private int wheelLeft;
    private int wheelTop;
    private int wheelSize;
    private int colorControlsLeft;
    private int colorLabelLeft;
    private int previewLeft;
    private int previewTop;
    private boolean dirty;
    private DragTarget dragTarget = DragTarget.NONE;

    public ThemeEditorScreen(Screen parent) {
        super(UiTheme.text("HTR Client theme"));
        this.parent = parent;
        ThemeConfig theme = TansClient.currentTheme();
        radius = theme.cornerRadius();
        panelOpacity = theme.designTokens().glass().surfaceOpacity();
        resetPresetId = ThemeRegistry.CUSTOM_ID.equals(theme.presetId()) ? "purple" : theme.presetId();
        setPickerColor(theme.accentColor());
    }

    @Override
    protected void initMenu() {
        contentWidth = this.width - 32;
        contentLeft = (this.width - contentWidth) / 2;
        int presetGap = 4;
        int presetCount = ThemeRegistry.presets().size() + 1;
        int presetWidth = (contentWidth - 32 - presetGap * (presetCount - 1)) / presetCount;
        for (int index = 0; index < presetCount; index++) {
            String id = index == ThemeRegistry.presets().size()
                    ? ThemeRegistry.CUSTOM_ID
                    : ThemeRegistry.presets().get(index).id();
            Button button = Button.builder(UiTheme.text(""), ignored -> selectPreset(id))
                    .bounds(contentLeft + 16 + index * (presetWidth + presetGap), 76,
                            presetWidth, UiButtonRenderer.SMALL_BUTTON_HEIGHT)
                    .build();
            presetButtons.add(addRenderableWidget(button));
        }
        updatePresetButtons();
        wheelLeft = contentLeft + 12;
        wheelTop = 120;
        wheelSize = 180;
        pickerWidth = 152;
        pickerHeight = 152;
        pickerLeft = wheelLeft + wheelSize + 12;
        pickerTop = wheelTop + (wheelSize - pickerHeight) / 2;

        colorControlsLeft = contentLeft + contentWidth - 136;
        colorLabelLeft = colorControlsLeft - 92;
        gradientStartField = createColorField(
                colorControlsLeft, 110, TansClient.currentTheme().gradientStartColor());
        accentField = createColorField(colorControlsLeft, 134, TansClient.currentTheme().accentColor());
        gradientEndField = createColorField(colorControlsLeft, 158, TansClient.currentTheme().gradientEndColor());
        selectedColorField = accentField;
        addRenderableWidget(gradientStartField);
        addRenderableWidget(accentField);
        addRenderableWidget(gradientEndField);

        addRenderableWidget(new HtrIconButton(colorControlsLeft, 190, 18,
                UiTheme.text("Decrease corner radius"),
                IconTexture.Icon.MINUS, button -> {
                    radius = Math.max(2, radius - 1);
                    radiusField.resetText();
                    previewFromFields();
                }));
        radiusField = new ThemeNumberBox(colorControlsLeft + 22, 190, false);
        addRenderableWidget(radiusField);
        addRenderableWidget(new HtrIconButton(colorControlsLeft + 94, 190, 18,
                UiTheme.text("Increase corner radius"),
                IconTexture.Icon.PLUS, button -> {
                    radius = Math.min(20, radius + 1);
                    radiusField.resetText();
                    previewFromFields();
                }));

        addRenderableWidget(new HtrIconButton(colorControlsLeft, 214, 18,
                UiTheme.text("Decrease panel opacity"),
                IconTexture.Icon.MINUS, button -> {
                    panelOpacity = Math.max(60, panelOpacity - 5);
                    opacityField.resetText();
                    previewFromFields();
                }));
        opacityField = new ThemeNumberBox(colorControlsLeft + 22, 214, true);
        addRenderableWidget(opacityField);
        addRenderableWidget(new HtrIconButton(colorControlsLeft + 94, 214, 18,
                UiTheme.text("Increase panel opacity"),
                IconTexture.Icon.PLUS, button -> {
                    panelOpacity = Math.min(100, panelOpacity + 5);
                    opacityField.resetText();
                    previewFromFields();
                }));
        previewLeft = contentLeft + 12;
        previewTop = wheelTop + wheelSize + 16;
        int actionY = this.height - UiButtonRenderer.BUTTON_HEIGHT - 20;
        addRenderableWidget(UiActionButtons.withIcon(Button.builder(UiTheme.text("RESET"), button -> resetToPreset())
                .bounds(contentLeft, actionY, 72, UiButtonRenderer.BUTTON_HEIGHT)
                .build(), IconTexture.Icon.RESET));
        addRenderableWidget(UiActionButtons.withIcon(Button.builder(UiTheme.text("Apply"), button -> persistPreview())
                .bounds(contentLeft + contentWidth - 152, actionY, 70, UiButtonRenderer.BUTTON_HEIGHT)
                .build(), IconTexture.Icon.CHECK));
        addRenderableWidget(UiActionButtons.withIcon(Button.builder(UiTheme.text("Back"), button -> onClose())
                .bounds(contentLeft + contentWidth - 70, actionY, 70, UiButtonRenderer.BUTTON_HEIGHT)
                .build(), IconTexture.Icon.BACK));
        rebuildSaturationColors();
    }

    private EditBox createColorField(int x, int y, int color) {
        EditBox field = new EditBox(this.font, x, y, 120, 22, UiTheme.text("Hex color")) {
            @Override
            public void setFocused(boolean focused) {
                super.setFocused(focused);
                if (focused) {
                    selectColorField(this);
                }
            }
        };
        field.setMaxLength(7);
        field.setValue(formatColor(color));
        field.setHint(UiTheme.text("#RRGGBB"));
        return field;
    }

    private void selectColorField(EditBox field) {
        selectedColorField = field;
        Integer color = parseColor(field.getValue());
        if (color != null) {
            setPickerColor(color);
        }
    }

    private final class ThemeNumberBox extends EditBox {
        private final boolean opacity;

        private ThemeNumberBox(int x, int y, boolean opacity) {
            super(ThemeEditorScreen.this.font, x, y, 66, UiButtonRenderer.BUTTON_HEIGHT,
                    UiTheme.text(opacity ? "Panel opacity" : "Corner radius"));
            this.opacity = opacity;
            setMaxLength(8);
            setTooltip(Tooltip.create(UiTheme.text("Type a whole number and press Enter")));
            resetText();
        }

        private void resetText() {
            setValue(opacity ? panelOpacity + "%" : Integer.toString(radius));
        }

        private boolean commit() {
            int value;
            try {
                value = NumericInput.parseWholeNumber(getValue(), opacity ? 60 : 2,
                        opacity ? 100 : 20, opacity);
            } catch (IllegalArgumentException error) {
                status = "Could not set " + (opacity ? "opacity" : "radius") + ": " + error.getMessage();
                resetText();
                return false;
            }
            if (opacity) {
                panelOpacity = value;
            } else {
                radius = value;
            }
            resetText();
            previewFromFields();
            return true;
        }

        @Override
        public void setFocused(boolean focused) {
            if (!focused && isFocused()) {
                commit();
            }
            super.setFocused(focused);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (isFocused() && (event.key() == GLFW.GLFW_KEY_ENTER
                    || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
                commit();
                return true;
            }
            return super.keyPressed(event);
        }
    }

    private void selectPreset(String id) {
        ThemeConfig theme = TansClient.currentTheme().withPreset(id);
        if (!ThemeRegistry.CUSTOM_ID.equals(id)) {
            resetPresetId = id;
        }
        radius = theme.cornerRadius();
        syncFields(theme);
        persistTheme(theme);
    }

    private void resetToPreset() {
        ThemeConfig theme = TansClient.currentTheme().withPreset(resetPresetId);
        radius = theme.cornerRadius();
        syncFields(theme);
        persistTheme(theme);
    }

    private void previewFromFields() {
        Integer start = parseColor(gradientStartField.getValue());
        Integer accent = parseColor(accentField.getValue());
        Integer end = parseColor(gradientEndField.getValue());
        if (start == null || accent == null || end == null) {
            return;
        }
        ThemeConfig current = TansClient.currentTheme();
        if (start == current.gradientStartColor()
                && accent == current.accentColor()
                && end == current.gradientEndColor()
                && panelOpacity == current.designTokens().glass().surfaceOpacity()
                && radius == current.cornerRadius()) {
            return;
        }
        ThemeConfig next = current.withThemeEditorValues(accent, start, end, panelOpacity, radius);
        if (!next.equals(current)) {
            TansClient.previewThemeOverride(next);
            dirty = true;
            status = "Custom theme preview.";
            updatePresetButtons();
            Integer selected = parseColor(selectedColorField.getValue());
            if (selected != null) {
                setPickerColor(selected);
            }
        }
    }

    private void previewPickerColor() {
        int color = ThemeRegistry.hsvToColor(hue, saturation, brightness);
        selectedColorField.setValue(formatColor(color));
        previewFromFields();
    }

    private void persistPreview() {
        if (!validColorFields()) {
            return;
        }
        previewFromFields();
        persistTheme(TansClient.currentTheme());
    }

    private boolean validColorFields() {
        if (parseColor(gradientStartField.getValue()) == null
                || parseColor(accentField.getValue()) == null
                || parseColor(gradientEndField.getValue()) == null) {
            status = "Could not apply theme: enter colors as #RRGGBB.";
            return false;
        }
        return true;
    }

    private void persistTheme(ThemeConfig theme) {
        try {
            TansClient.saveThemeOverride(theme);
            dirty = false;
            status = "Theme applied and saved.";
            updatePresetButtons();
        } catch (IOException error) {
            status = "Could not save theme: " + error.getMessage();
        }
    }

    private boolean persistIfDirty() {
        if (!dirty) {
            return true;
        }
        try {
            TansClient.saveThemeOverride(TansClient.currentTheme());
            dirty = false;
            return true;
        } catch (IOException error) {
            status = "Could not save theme: " + error.getMessage();
            return false;
        }
    }

    private void syncFields(ThemeConfig theme) {
        gradientStartField.setValue(formatColor(theme.gradientStartColor()));
        accentField.setValue(formatColor(theme.accentColor()));
        gradientEndField.setValue(formatColor(theme.gradientEndColor()));
        radius = theme.cornerRadius();
        panelOpacity = theme.designTokens().glass().surfaceOpacity();
        radiusField.resetText();
        opacityField.resetText();
        selectColorField(selectedColorField);
        updatePresetButtons();
    }

    private void updatePresetButtons() {
        if (presetButtons.isEmpty()) {
            return;
        }
        String selected = TansClient.currentTheme().presetId();
        for (int index = 0; index < presetButtons.size(); index++) {
            String id = index == ThemeRegistry.presets().size()
                    ? ThemeRegistry.CUSTOM_ID
                    : ThemeRegistry.presets().get(index).id();
            String label = id.equals(ThemeRegistry.CUSTOM_ID)
                    ? "Custom"
                    : ThemeRegistry.preset(id).label();
            presetButtons.get(index).setMessage(UiTheme.text(
                    id.equals(selected) ? "[" + label.toUpperCase(Locale.ROOT) + "]" : label.toUpperCase(Locale.ROOT)));
        }
    }

    private void setPickerColor(int color) {
        float red = ((color >> 16) & 0xFF) / 255.0F;
        float green = ((color >> 8) & 0xFF) / 255.0F;
        float blue = (color & 0xFF) / 255.0F;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float delta = max - min;
        if (delta == 0) {
            hue = 0;
        } else if (max == red) {
            hue = 60.0F * (((green - blue) / delta) % 6.0F);
        } else if (max == green) {
            hue = 60.0F * ((blue - red) / delta + 2.0F);
        } else {
            hue = 60.0F * ((red - green) / delta + 4.0F);
        }
        if (hue < 0) {
            hue += 360.0F;
        }
        saturation = max == 0 ? 0 : delta / max;
        brightness = max;
        rebuildSaturationColors();
    }

    private void rebuildSaturationColors() {
        for (int index = 0; index < SV_STEPS; index++) {
            float value = index / (float) (SV_STEPS - 1);
            saturationColors[index] = ThemeRegistry.hsvToColor(hue, value, 1.0F);
        }
    }

    private void updatePickerFromPointer(double mouseX, double mouseY, DragTarget target) {
        if (target == DragTarget.HUE) {
            double centerX = wheelLeft + wheelSize / 2.0;
            double centerY = wheelTop + wheelSize / 2.0;
            double angle = Math.toDegrees(Math.atan2(mouseY - centerY, mouseX - centerX)) + 90.0;
            hue = (float) ((angle % 360.0 + 360.0) % 360.0);
            rebuildSaturationColors();
        } else {
            saturation = (float) clamp((mouseX - pickerLeft) / pickerWidth, 0.0, 1.0);
            brightness = 1.0F - (float) clamp((mouseY - pickerTop) / pickerHeight, 0.0, 1.0);
        }
        previewPickerColor();
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private boolean isInHueRing(double mouseX, double mouseY) {
        double centerX = wheelLeft + wheelSize / 2.0;
        double centerY = wheelTop + wheelSize / 2.0;
        double normalizedDistance = Math.hypot(mouseX - centerX, mouseY - centerY) / (wheelSize / 2.0);
        return normalizedDistance >= 0.75 && normalizedDistance <= 0.98;
    }

    private static Integer parseColor(String value) {
        Matcher matcher = HEX_COLOR.matcher(value.trim());
        if (!matcher.matches()) {
            return null;
        }
        return 0xFF000000 | Integer.parseInt(matcher.group(1), 16);
    }

    private static String formatColor(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0x00FFFFFF);
    }

    @Override
    protected boolean handleMouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();
        if (getFocused() instanceof ThemeNumberBox box && !box.isMouseOver(mouseX, mouseY)) {
            if (!box.commit()) {
                return true;
            }
            box.setFocused(false);
        }
        if (event.button() == 0 && mouseX >= colorControlsLeft - 24 && mouseX < colorControlsLeft - 4) {
            EditBox field = mouseY >= 111 && mouseY < 131 ? gradientStartField
                    : mouseY >= 135 && mouseY < 155 ? accentField
                    : mouseY >= 159 && mouseY < 179 ? gradientEndField : null;
            if (field != null) {
                setFocused(field);
                selectColorField(field);
                return true;
            }
        }
        if (event.button() == 0 && mouseX >= pickerLeft && mouseX < pickerLeft + pickerWidth
                && mouseY >= pickerTop && mouseY < pickerTop + pickerHeight) {
            dragTarget = DragTarget.SATURATION_BRIGHTNESS;
            updatePickerFromPointer(mouseX, mouseY, dragTarget);
            return true;
        }
        if (event.button() == 0 && isInHueRing(mouseX, mouseY)) {
            dragTarget = DragTarget.HUE;
            updatePickerFromPointer(mouseX, mouseY, dragTarget);
            return true;
        }
        return super.handleMouseClicked(event, doubleClick);
    }

    @Override
    protected boolean handleMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragTarget != DragTarget.NONE) {
            updatePickerFromPointer(event.x(), event.y(), dragTarget);
            return true;
        }
        return super.handleMouseDragged(event, dragX, dragY);
    }

    @Override
    protected boolean handleMouseReleased(MouseButtonEvent event) {
        if (dragTarget != DragTarget.NONE) {
            dragTarget = DragTarget.NONE;
            persistPreview();
            return true;
        }
        return super.handleMouseReleased(event);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        beginMenuContent(graphics);
        previewFromFields();
        HtrScreenChrome.draw(graphics, this.font, this.width, this.height,
                UiMetrics.MENU_VIRTUAL_WIDTH, UiMetrics.MENU_VIRTUAL_HEIGHT,
                "HTR CLIENT THEME", "PRESETS, COLORS, AND SURFACE DETAILS");

        graphics.drawString(this.font, UiTheme.text("HUE PALETTE - " + selectedColorName()),
                wheelLeft, wheelTop - 12, UiTheme.TEXT_MUTED);
        graphics.pose().pushMatrix();
        graphics.pose().translate(wheelLeft, wheelTop);
        float wheelScale = wheelSize / 128.0F;
        graphics.pose().scale(wheelScale, wheelScale);
        graphics.blit(RenderPipelines.GUI_TEXTURED, HUE_WHEEL,
                0, 0, 0, 0, 128, 128, 128, 128);
        graphics.pose().popMatrix();
        double hueAngle = Math.toRadians(hue - 90.0F);
        double hueMarkerRadius = wheelSize * 0.435;
        int hueMarkerX = wheelLeft + wheelSize / 2
                + (int) Math.round(Math.cos(hueAngle) * hueMarkerRadius);
        int hueMarkerY = wheelTop + wheelSize / 2
                + (int) Math.round(Math.sin(hueAngle) * hueMarkerRadius);
        graphics.fill(hueMarkerX - 3, hueMarkerY - 3, hueMarkerX + 4, hueMarkerY + 4, UiTheme.BORDER);
        graphics.fill(hueMarkerX - 2, hueMarkerY - 2, hueMarkerX + 3, hueMarkerY + 3, UiTheme.TEXT);
        graphics.drawString(this.font, UiTheme.text("SATURATION / BRIGHTNESS"),
                pickerLeft, pickerTop - 12, UiTheme.TEXT_MUTED);
        for (int index = 0; index < SV_STEPS; index++) {
            int left = pickerLeft + pickerWidth * index / SV_STEPS;
            int right = pickerLeft + pickerWidth * (index + 1) / SV_STEPS;
            graphics.fillGradient(left, pickerTop, right, pickerTop + pickerHeight,
                    saturationColors[index], 0xFF000000);
        }
        int markerX = pickerLeft + Math.round(saturation * pickerWidth);
        int markerY = pickerTop + Math.round((1.0F - brightness) * pickerHeight);
        graphics.fill(markerX - 3, markerY - 3, markerX + 4, markerY + 4, UiTheme.BORDER);
        graphics.fill(markerX - 2, markerY - 2, markerX + 3, markerY + 3, UiTheme.TEXT);

        drawColorRow(graphics, "Gradient start", gradientStartField, 110);
        drawColorRow(graphics, "Accent", accentField, 134);
        drawColorRow(graphics, "Gradient end", gradientEndField, 158);
        graphics.drawString(this.font, UiTheme.text("Corner radius"), colorLabelLeft,
                196, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, UiTheme.text("Panel opacity"), colorLabelLeft,
                220, UiTheme.TEXT_SECONDARY);
        UiShape.rounded(graphics, previewLeft, previewTop,
                previewLeft + PREVIEW_WIDTH, previewTop + PREVIEW_HEIGHT,
                UiTheme.BORDER, UiTheme.RADIUS_SMALL);
        UiShape.rounded(graphics, previewLeft + 1, previewTop + 1,
                previewLeft + PREVIEW_WIDTH - 1, previewTop + PREVIEW_HEIGHT - 1,
                UiTheme.withAlpha(UiTheme.PANEL, panelOpacity * 255 / 100), UiTheme.RADIUS_SMALL);
        graphics.drawString(this.font, UiTheme.text("LIVE PREVIEW"),
                previewLeft + 12, previewTop + 8, UiTheme.TEXT);
        graphics.fillGradient(previewLeft + 12, previewTop + 30,
                previewLeft + PREVIEW_WIDTH - 12, previewTop + 36,
                TansClient.currentTheme().gradientStartColor(), TansClient.currentTheme().gradientEndColor());
        UiShape.rounded(graphics, previewLeft + 12, previewTop + 50,
                previewLeft + 170, previewTop + 82, UiTheme.ACCENT, UiTheme.RADIUS_SMALL);
        UiShape.rounded(graphics, previewLeft + 13, previewTop + 51,
                previewLeft + 169, previewTop + 81, UiTheme.BUTTON_FILL, UiTheme.RADIUS_SMALL - 1);
        graphics.drawCenteredString(this.font, UiTheme.text("SAMPLE BUTTON"),
                previewLeft + 91, previewTop + 61, UiTheme.TEXT);
        graphics.drawString(this.font, UiTheme.text("HTR CLIENT PANEL"),
                previewLeft + 186, previewTop + 52, UiTheme.TEXT);
        graphics.drawString(this.font, UiTheme.text("Gradient and surface preview"),
                previewLeft + 186, previewTop + 68, UiTheme.TEXT_SECONDARY);
        if (!status.isBlank()) {
            graphics.drawString(this.font, UiTheme.text(UiText.clamp(
                            this.font, status, this.width - colorLabelLeft - 12)),
                    colorLabelLeft,
                    this.height - UiButtonRenderer.BUTTON_HEIGHT - 20 - this.font.lineHeight - 8,
                    status.startsWith("Could not") ? UiTheme.DANGER : UiTheme.TEXT_SECONDARY);
        }
        super.render(graphics, mappedMouseX(mouseX), mappedMouseY(mouseY), delta);
        endMenuContent(graphics);
    }

    private void drawColorRow(GuiGraphics graphics, String label, EditBox field, int y) {
        graphics.drawString(this.font, UiTheme.text(label), colorLabelLeft, y + 7,
                UiTheme.TEXT_SECONDARY);
        Integer color = parseColor(field.getValue());
        int swatchLeft = colorControlsLeft - 24;
        int swatchTop = y + 1;
        UiShape.rounded(graphics, swatchLeft, swatchTop,
                swatchLeft + 20, swatchTop + 20, UiTheme.ACCENT, UiTheme.RADIUS_SMALL);
        UiShape.rounded(graphics, swatchLeft + 2, swatchTop + 2,
                swatchLeft + 18, swatchTop + 18,
                color == null ? UiTheme.CARD : color, Math.max(0, UiTheme.RADIUS_SMALL - 2));
    }

    @Override
    public void onClose() {
        if (getFocused() instanceof ThemeNumberBox box && !box.commit()) {
            return;
        }
        if (!validColorFields()) {
            return;
        }
        previewFromFields();
        if (!persistIfDirty()) {
            return;
        }

        Minecraft.getInstance().setScreen(parent);
    }

    private String selectedColorName() {
        return selectedColorField == gradientStartField ? "GRADIENT START"
                : selectedColorField == gradientEndField ? "GRADIENT END" : "ACCENT";
    }

    private enum DragTarget {
        NONE,
        HUE,
        SATURATION_BRIGHTNESS
    }
}
