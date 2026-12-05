package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

public final class UiButtonRenderer {
    public static final Identifier BUTTON_FONT =
            Identifier.fromNamespaceAndPath("tansclient", "button");
    public static final int BUTTON_CORNER_RADIUS = UiMetrics.BUTTON_CORNER_RADIUS;
    public static final int BUTTON_HEIGHT = UiMetrics.CONTROL_HEIGHT;
    public static final int SMALL_BUTTON_HEIGHT = UiMetrics.SMALL_CONTROL_HEIGHT;
    public static final float BUTTON_FONT_SIZE = UiMetrics.BUTTON_FONT_SIZE;
    public static final int BUTTON_LABEL_TRACKING = UiMetrics.BUTTON_LABEL_TRACKING;
    public static int BUTTON_TEXT = UiTheme.TEXT;
    public static int BUTTON_TEXT_HOVER = UiTheme.TEXT;
    public static int BUTTON_TEXT_DISABLED = UiTheme.TEXT_MUTED;
    public static int BUTTON_FILL = UiTheme.BUTTON_FILL;
    public static int BUTTON_FILL_HOVER = UiTheme.BUTTON_HOVER_FILL;
    public static int BUTTON_FILL_PRESSED = UiTheme.BUTTON_PRESSED_FILL;
    public static int BUTTON_FILL_DISABLED = UiTheme.BUTTON_DISABLED_FILL;
    public static int BUTTON_FILL_SELECTED = UiTheme.BUTTON_SELECTED_FILL;
    public static int BUTTON_FILL_SELECTED_HOVER = UiTheme.BUTTON_SELECTED_HOVER_FILL;
    public static int BUTTON_BORDER = UiTheme.BUTTON_BORDER;
    public static int BUTTON_BORDER_HOVER = UiTheme.BUTTON_HOVER_BORDER;
    public static int BUTTON_BORDER_DISABLED = UiTheme.BUTTON_DISABLED_BORDER;
    public static int BUTTON_BORDER_SELECTED = UiTheme.BUTTON_SELECTED_BORDER;

    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final long HOVER_TRANSITION_NANOS = 120_000_000L;
    private static final float MINIMUM_LABEL_SCALE = UiMetrics.TEXT_MINIMUM_SCALE_PERCENT / 100.0F;
    private static final Identifier BUTTON_FONT_JSON =
            Identifier.fromNamespaceAndPath("tansclient", "font/button.json");
    private static final Identifier BUTTON_FONT_FILE =
            Identifier.fromNamespaceAndPath("tansclient", "font/roboto-medium.ttf");
    private static final FontDescription BUTTON_FONT_DESCRIPTION = new FontDescription.Resource(BUTTON_FONT);
    private static final Map<AbstractWidget, HoverState> HOVER_STATES = new WeakHashMap<>();
    private static final Map<AbstractWidget, ButtonLabel> BUTTON_LABELS = new WeakHashMap<>();
    private static Screen trackedScreen;
    private static boolean keyboardNavigation;
    private static boolean buttonFontChecked;
    private static boolean buttonFontAvailable;
    private static boolean buttonFontWarningLogged;

    private UiButtonRenderer() {}

    static void applyThemeColors() {
        BUTTON_TEXT = UiTheme.TEXT;
        BUTTON_TEXT_HOVER = UiTheme.TEXT;
        BUTTON_TEXT_DISABLED = UiTheme.TEXT_MUTED;
        BUTTON_FILL = UiTheme.BUTTON_FILL;
        BUTTON_FILL_HOVER = UiTheme.BUTTON_HOVER_FILL;
        BUTTON_FILL_PRESSED = UiTheme.BUTTON_PRESSED_FILL;
        BUTTON_FILL_DISABLED = UiTheme.BUTTON_DISABLED_FILL;
        BUTTON_FILL_SELECTED = UiTheme.BUTTON_SELECTED_FILL;
        BUTTON_FILL_SELECTED_HOVER = UiTheme.BUTTON_SELECTED_HOVER_FILL;
        BUTTON_BORDER = UiTheme.BUTTON_BORDER;
        BUTTON_BORDER_HOVER = UiTheme.BUTTON_HOVER_BORDER;
        BUTTON_BORDER_DISABLED = UiTheme.BUTTON_DISABLED_BORDER;
        BUTTON_BORDER_SELECTED = UiTheme.BUTTON_SELECTED_BORDER;
    }

    public static void markMouseInput(Screen screen) {
        trackScreen(screen);
        keyboardNavigation = false;
    }

    public static void markKeyboardInput(Screen screen, int key) {
        trackScreen(screen);
        if (key == GLFW.GLFW_KEY_TAB
                || key == GLFW.GLFW_KEY_UP
                || key == GLFW.GLFW_KEY_DOWN
                || key == GLFW.GLFW_KEY_LEFT
                || key == GLFW.GLFW_KEY_RIGHT
                || key == GLFW.GLFW_KEY_HOME
                || key == GLFW.GLFW_KEY_END
                || key == GLFW.GLFW_KEY_PAGE_UP
                || key == GLFW.GLFW_KEY_PAGE_DOWN
                || key == GLFW.GLFW_KEY_ENTER
                || key == GLFW.GLFW_KEY_SPACE) {
            keyboardNavigation = true;
        }
    }

    public static float hoverProgress(AbstractWidget widget, int mouseX, int mouseY) {
        trackScreen(MinecraftScreenAdapter.getScreen(Minecraft.getInstance()));
        long now = System.nanoTime();
        HoverState state = HOVER_STATES.get(widget);
        if (state == null) {
            state = new HoverState(now);
            HOVER_STATES.put(widget, state);
        }
        boolean pointerOver = isPointerOver(widget, mouseX, mouseY);
        boolean keyboardFocused = keyboardNavigation && widget.isFocused();
        float target = widget.active && widget.visible && (pointerOver || keyboardFocused)
                ? 1.0F
                : 0.0F;
        if (UiTheme.REDUCE_MOTION) {
            state.progress = target;
            state.target = target;
            state.startProgress = target;
            state.transitionStartedAt = now;
        } else {
            if (state.target != target) {
                state.target = target;
                state.startProgress = state.progress;
                state.transitionStartedAt = now;
            }
            float elapsed = Math.min(1.0F,
                    Math.max(0, now - state.transitionStartedAt) / (float) HOVER_TRANSITION_NANOS);
            float eased = elapsed * elapsed * (3.0F - 2.0F * elapsed);
            state.progress = state.startProgress + (target - state.startProgress) * eased;
        }
        return state.progress;
    }

    public static boolean isPointerOver(AbstractWidget widget, int mouseX, int mouseY) {
        if (isRoundedWidget(widget) && isButtonStyleTarget(MinecraftScreenAdapter.getScreen(Minecraft.getInstance()))) {
            return containsRounded(widget, mouseX, mouseY);
        }
        return mouseX >= widget.getX() && mouseX < widget.getX() + widget.getWidth()
                && mouseY >= widget.getY() && mouseY < widget.getY() + widget.getHeight();
    }

    public static boolean containsRounded(AbstractWidget widget, double x, double y) {
        return containsRounded(x, y, widget.getX(), widget.getY(),
                widget.getWidth(), widget.getHeight(), cornerRadius(widget));
    }

    static boolean containsRounded(
            double x,
            double y,
            int left,
            int top,
            int width,
            int height
    ) {
        return containsRounded(x, y, left, top, width, height, BUTTON_CORNER_RADIUS);
    }

    public static boolean isPressed(AbstractWidget widget) {
        return widget.active
                && widget.isHovered()
                && Minecraft.getInstance().mouseHandler.isLeftPressed();
    }

    public static boolean shouldShowFocusRing(AbstractWidget widget) {
        trackScreen(MinecraftScreenAdapter.getScreen(Minecraft.getInstance()));
        return keyboardNavigation && widget.active && widget.visible && widget.isFocused();
    }

    public static boolean isButtonStyleTarget(Screen screen) {
        if (screen == null) {
            return false;
        }
        if (screen instanceof InstalledModsScreen
                || screen.getClass().getPackageName().startsWith("com.tanlauncher.tansclient.")) {
            return true;
        }
        String screenName = screen.getClass().getName();
        if (screenName.endsWith(".KeyBindsScreen") || screenName.endsWith(".ControlsScreen")) {
            return true;
        }
        return supportsThemedScreenChrome(screen)
                && TansClient.preferences().vanillaUiEnabled().value();
    }

    public static void drawInteractiveButton(
            GuiGraphicsExtractor graphics,
            AbstractButton button,
            float hover,
            boolean pressed
    ) {
        boolean selected = button instanceof ThemedButtonContent content && content.isSelected();
        int customFill = button instanceof ThemedButtonContent content
                ? content.buttonFillColor()
                : 0;
        drawButtonSurface(graphics, button, hover, pressed, selected, customFill);
    }

    public static void drawButtonSurface(
            GuiGraphicsExtractor graphics,
            AbstractWidget widget,
            float hover,
            boolean pressed,
            boolean selected,
            int customFill
    ) {
        float hoverAmount = widget.active ? clamp01(hover) : 0.0F;
        int fill = buttonFillColor(widget.active, selected, pressed, hoverAmount, customFill);
        int border = buttonBorderColor(widget.active, selected, pressed, hoverAmount);
        int x = widget.getX();
        int y = widget.getY();
        int width = widget.getWidth();
        int height = widget.getHeight();
        int radius = cornerRadius(widget);
        boolean translucentPauseMenu = MinecraftScreenAdapter.getScreen(Minecraft.getInstance())
                instanceof HtrPauseScreen;
        if (translucentPauseMenu) {
            fill = withOpacity(fill, 0.80);
            border = withOpacity(border, 0.72);
        }
        drawRoundedRect(graphics, x, y, width, height, radius, border, translucentPauseMenu);
        if (width > 2 && height > 2) {
            drawRoundedRect(graphics, x + 1, y + 1, width - 2, height - 2,
                    Math.max(0, radius - 1), fill, translucentPauseMenu);
        }
    }

    public static void drawCardSurface(
            GuiGraphicsExtractor graphics,
            int x,
            int y,
            int width,
            int height,
            float hover
    ) {
        int radius = Math.min(UiTheme.RADIUS_LARGE, Math.min(width, height) / 2);
        int fill = opaque(blend(UiTheme.CARD, UiTheme.CARD_HOVER, clamp01(hover)));
        int border = opaque(blend(UiTheme.BORDER, UiTheme.ACCENT, clamp01(hover) * 0.45));
        drawRoundedRect(graphics, x, y, width, height, radius, border);
        if (width > 2 && height > 2) {
            drawRoundedRect(graphics, x + 1, y + 1, width - 2, height - 2,
                    Math.max(0, radius - 1), fill);
        }
    }

    public static int buttonFillColor(
            boolean enabled,
            boolean selected,
            boolean pressed,
            float hover,
            int customFill
    ) {
        int base = customFill != 0
                ? opaque(customFill)
                : selected ? BUTTON_FILL_SELECTED : BUTTON_FILL;
        if (!enabled) {
            return customFill != 0
                    ? opaque(blend(base, BUTTON_FILL_DISABLED, 0.42))
                    : BUTTON_FILL_DISABLED;
        }
        if (pressed) {
            return BUTTON_FILL_PRESSED;
        }
        int hovered = customFill != 0
                ? opaque(blend(base, UiTheme.ACCENT, 0.12))
                : selected ? BUTTON_FILL_SELECTED_HOVER : BUTTON_FILL_HOVER;
        return opaque(blend(base, hovered, clamp01(hover)));
    }

    public static int buttonBorderColor(boolean enabled, boolean selected, boolean pressed, float hover) {
        if (!enabled) {
            return BUTTON_BORDER_DISABLED;
        }
        int base = selected ? BUTTON_BORDER_SELECTED : BUTTON_BORDER;
        if (pressed) {
            return opaque(blend(base, BUTTON_FILL_PRESSED, 0.30));
        }
        int hovered = selected ? BUTTON_BORDER_HOVER : BUTTON_BORDER_HOVER;
        return opaque(blend(base, hovered, clamp01(hover)));
    }

    public static void drawRoundedRect(
            GuiGraphicsExtractor graphics,
            int x,
            int y,
            int width,
            int height,
            int radius,
            int color
    ) {
        drawRoundedRect(graphics, x, y, width, height, radius, color, false);
    }

    private static void drawRoundedRect(
            GuiGraphicsExtractor graphics,
            int x,
            int y,
            int width,
            int height,
            int radius,
            int color,
            boolean preserveAlpha
    ) {
        if (width <= 0 || height <= 0) {
            return;
        }
        int boundedRadius = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        if (boundedRadius == 0) {
            graphics.fill(x, y, x + width, y + height, preserveAlpha ? color : opaque(color));
            return;
        }
        int fillColor = preserveAlpha ? color : opaque(color);
        double squaredRadius = (double) boundedRadius * boundedRadius;
        for (int row = 0; row < height; row++) {
            int distanceFromEdge = Math.min(row, height - 1 - row);
            if (distanceFromEdge >= boundedRadius) {
                graphics.fill(x, y + row, x + width, y + row + 1, fillColor);
                continue;
            }
            double offsetFromCornerCenter = boundedRadius - distanceFromEdge - 0.5;
            double inset = boundedRadius - Math.sqrt(
                    Math.max(0.0, squaredRadius - offsetFromCornerCenter * offsetFromCornerCenter));
            int wholeInset = (int) Math.floor(inset);
            double coverage = 1.0 - (inset - wholeInset);
            if (coverage >= 0.999) {
                graphics.fill(x + wholeInset, y + row,
                        x + width - wholeInset, y + row + 1, fillColor);
                continue;
            }
            int leftEdge = x + wholeInset;
            int rightEdge = x + width - wholeInset - 1;
            if (coverage > 0.0) {
                graphics.fill(leftEdge, y + row, leftEdge + 1, y + row + 1,
                        withOpacity(fillColor, coverage));
                if (rightEdge != leftEdge) {
                    graphics.fill(rightEdge, y + row, rightEdge + 1, y + row + 1,
                            withOpacity(fillColor, coverage));
                }
            }
            int innerLeft = leftEdge + 1;
            int innerRight = rightEdge;
            if (innerLeft < innerRight) {
                graphics.fill(innerLeft, y + row, innerRight, y + row + 1, fillColor);
            }
        }
    }

    public static void drawButtonLabel(GuiGraphicsExtractor graphics, AbstractButton button) {
        drawWidgetLabel(graphics, button, button.getMessage());
    }

    public static int drawWidgetLabel(GuiGraphicsExtractor graphics, AbstractWidget widget, Component message) {
        return drawWidgetLabel(graphics, widget, message,
                widget.getX() + widget.getWidth() / 2,
                widget.getY() + widget.getHeight() / 2,
                Math.max(1, widget.getWidth() - 16),
                true);
    }

    public static int drawWidgetLabel(
            GuiGraphicsExtractor graphics,
            AbstractWidget widget,
            Component message,
            int horizontalPosition,
            int centerY,
            int maxWidth,
            boolean centered
    ) {
        int availableWidth = Math.max(1, maxWidth);
        ButtonLabel label = BUTTON_LABELS.get(widget);
        double guiScale = currentGuiScale();
        if (label == null || label.sourceMessage != message
                || label.maxWidth != availableWidth || label.guiScale != guiScale) {
            label = createLabel(message.getString(), message, availableWidth);
            BUTTON_LABELS.put(widget, label);
        }
        return drawLabel(graphics, widget, label, horizontalPosition, centerY, availableWidth, centered);
    }

    public static int drawIconLabelGroup(
            GuiGraphicsExtractor graphics,
            AbstractWidget widget,
            Component label,
            IconTexture.Icon icon,
            int centerX,
            int centerY,
            int maxWidth,
            int iconSize,
            int gap
    ) {
        int availableWidth = Math.max(1, maxWidth);
        int fittedIconSize = Math.min(iconSize, Math.max(1, availableWidth / 3));
        int fittedGap = Math.min(gap, Math.max(0, availableWidth - fittedIconSize - 1));
        int labelWidth = Math.min(
                Math.max(1, availableWidth - fittedIconSize - fittedGap),
                measureLabel(label.getString())
        );
        int groupWidth = fittedIconSize + fittedGap + labelWidth;
        int groupLeft = centerX - groupWidth / 2;
        IconTexture.drawIcon(
                graphics,
                icon,
                groupLeft + fittedIconSize / 2,
                centerY,
                fittedIconSize
        );
        drawWidgetLabel(
                graphics,
                widget,
                label,
                groupLeft + fittedIconSize + fittedGap,
                centerY,
                Math.max(1, availableWidth - fittedIconSize - fittedGap),
                false
        );
        return groupWidth;
    }

    public static int measureLabel(String text) {
        return createLabel(text, null, Integer.MAX_VALUE).trackedWidth;
    }

    public static int drawSpacedLabel(
            GuiGraphicsExtractor graphics,
            AbstractWidget widget,
            String text,
            int horizontalPosition,
            int centerY,
            int maxWidth,
            boolean centered
    ) {
        int availableWidth = Math.max(1, maxWidth);
        ButtonLabel label = BUTTON_LABELS.get(widget);
        if (label == null || label.sourceMessage != null
                || !label.sourceText.equals(text) || label.maxWidth != availableWidth
                || label.guiScale != currentGuiScale()) {
            label = createLabel(text, null, availableWidth);
            BUTTON_LABELS.put(widget, label);
        }
        return drawLabel(graphics, widget, label, horizontalPosition, centerY, availableWidth, centered);
    }

    public static int drawSpacedLabel(GuiGraphicsExtractor graphics, AbstractWidget widget, String text) {
        return drawSpacedLabel(graphics, widget, text,
                widget.getX() + widget.getWidth() / 2,
                widget.getY() + widget.getHeight() / 2,
                Math.max(1, widget.getWidth() - 16),
                true);
    }

    private static int drawLabel(
            GuiGraphicsExtractor graphics,
            AbstractWidget widget,
            ButtonLabel label,
            int horizontalPosition,
            int centerY,
            int maxWidth,
            boolean centered
    ) {
        if (label.codePoints.length == 0) {
            return 0;
        }
        int spacing = label.trackedWidth <= maxWidth ? BUTTON_LABEL_TRACKING : 0;
        int visibleGlyphs = label.codePoints.length;
        boolean ellipsis = false;
        float scale = 1.0F;
        int unscaledWidth = label.width(spacing);
        if (unscaledWidth > maxWidth) {
            spacing = 0;
            unscaledWidth = label.plainWidth;
            if (unscaledWidth > maxWidth) {
                scale = Math.max(MINIMUM_LABEL_SCALE, maxWidth / (float) unscaledWidth);
                if (unscaledWidth * scale > maxWidth) {
                    ellipsis = true;
                    scale = MINIMUM_LABEL_SCALE;
                    int scaledLimit = (int) Math.floor(maxWidth / scale);
                    int ellipsisWidth = label.dotWidth * 3;
                    int prefixWidth = 0;
                    visibleGlyphs = 0;
                    while (visibleGlyphs < label.codePoints.length
                            && prefixWidth + label.glyphWidths[visibleGlyphs] + ellipsisWidth <= scaledLimit) {
                        prefixWidth += label.glyphWidths[visibleGlyphs];
                        visibleGlyphs++;
                    }
                    unscaledWidth = prefixWidth + ellipsisWidth;
                }
            }
        }

        int lineHeight = Minecraft.getInstance().font.lineHeight;
        int y = -lineHeight / 2;
        boolean pressed = isPressed(widget);
        int textColor = widget.active
                ? opaque(blend(BUTTON_TEXT, BUTTON_TEXT_HOVER, currentHoverProgress(widget)))
                : BUTTON_TEXT_DISABLED;
        int drawnWidth = Math.round(unscaledWidth * scale);
        int startX = centered ? horizontalPosition - drawnWidth / 2 : horizontalPosition;
        graphics.pose().pushMatrix();
        graphics.pose().translate(startX, centerY + (pressed ? 1 : 0));
        graphics.pose().scale(scale, scale);
        int cursor = 0;
        for (int index = 0; index < visibleGlyphs; index++) {
            graphics.text(Minecraft.getInstance().font, label.glyphs[index],
                    cursor, y, textColor, false);
            cursor += label.glyphWidths[index] + spacing;
        }
        if (ellipsis) {
            for (int index = 0; index < 3; index++) {
                graphics.text(Minecraft.getInstance().font, label.dotGlyph,
                        cursor, y, textColor, false);
                cursor += label.dotWidth;
            }
        }
        graphics.pose().popMatrix();
        return drawnWidth;
    }

    private static ButtonLabel createLabel(String sourceText, Component sourceMessage, int maxWidth) {
        String uppercase = sourceText.toUpperCase(Locale.ROOT);
        int[] codePoints = uppercase.codePoints().toArray();
        ensureButtonFont();
        Minecraft client = Minecraft.getInstance();
        boolean useButtonFont = buttonFontAvailable;
        Component[] glyphs = new Component[codePoints.length];
        Component dotGlyph;
        int[] glyphWidths = new int[codePoints.length];
        int plainWidth = 0;
        int dotWidth;
        try {
            for (int index = 0; index < codePoints.length; index++) {
                glyphs[index] = glyphComponent(codePoints[index], useButtonFont);
                glyphWidths[index] = client.font.width(glyphs[index]);
                plainWidth += glyphWidths[index];
            }
            dotGlyph = glyphComponent('.', useButtonFont);
            dotWidth = client.font.width(dotGlyph);
        } catch (RuntimeException exception) {
            disableButtonFont(exception);
            plainWidth = 0;
            for (int index = 0; index < codePoints.length; index++) {
                glyphs[index] = glyphComponent(codePoints[index], false);
                glyphWidths[index] = client.font.width(glyphs[index]);
                plainWidth += glyphWidths[index];
            }
            dotGlyph = glyphComponent('.', false);
            dotWidth = client.font.width(dotGlyph);
        }
        int trackedWidth = plainWidth + BUTTON_LABEL_TRACKING * Math.max(0, codePoints.length - 1);
        return new ButtonLabel(sourceText, uppercase, sourceMessage, maxWidth, currentGuiScale(),
                codePoints, glyphs, glyphWidths, dotGlyph, dotWidth, plainWidth, trackedWidth);
    }

    private static Component glyphComponent(int codePoint, boolean useButtonFont) {
        return textComponent(new String(Character.toChars(codePoint)), useButtonFont);
    }

    private static Component textComponent(String text, boolean useButtonFont) {
        return useButtonFont
                ? Component.literal(text).withStyle(style -> style.withFont(BUTTON_FONT_DESCRIPTION))
                : Component.literal(text);
    }

    private static void ensureButtonFont() {
        if (buttonFontChecked) {
            return;
        }
        buttonFontChecked = true;
        Minecraft client = Minecraft.getInstance();
        buttonFontAvailable = client.getResourceManager().getResource(BUTTON_FONT_JSON).isPresent()
                && client.getResourceManager().getResource(BUTTON_FONT_FILE).isPresent();
        if (!buttonFontAvailable) {
            warnButtonFont(null);
        }
    }

    private static void disableButtonFont(RuntimeException exception) {
        buttonFontAvailable = false;
        warnButtonFont(exception);
    }

    private static void warnButtonFont(RuntimeException exception) {
        if (buttonFontWarningLogged) {
            return;
        }
        buttonFontWarningLogged = true;
        if (exception == null) {
            LOGGER.warn("Configured button font is missing; using the default Minecraft font.");
        } else {
            LOGGER.warn("Configured button font could not be measured; using the default Minecraft font.", exception);
        }
    }

    private static double currentGuiScale() {
        return Minecraft.getInstance().getWindow().getGuiScale();
    }

    private static float currentHoverProgress(AbstractWidget widget) {
        HoverState state = HOVER_STATES.get(widget);
        return state == null ? 0.0F : state.progress;
    }

    private static void trackScreen(Screen screen) {
        if (trackedScreen != screen) {
            trackedScreen = screen;
            keyboardNavigation = false;
            HOVER_STATES.clear();
            BUTTON_LABELS.clear();
        }
    }

    public static int stateColor(int baseColor, boolean enabled, boolean hovered, boolean pressed) {
        int color = enabled ? baseColor : blend(baseColor, UiTheme.TEXT_MUTED, 0.28);
        if (pressed) {
            return opaque(blend(color, UiTheme.PANEL, 0.12));
        }
        return opaque(hovered ? blend(color, UiTheme.TEXT, 0.10) : color);
    }

    public static void draw(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height,
            int color,
            int radius
    ) {
        UiShape.rounded(graphics, left, top, left + width, top + height,
                opaque(color), Math.min(radius, height / 2));
    }

    public static void drawFocusRing(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom) {
        int accent = UiTheme.ACCENT;
        graphics.fill(left - 2, top - 2, right + 2, top - 1, accent);
        graphics.fill(left - 2, bottom + 1, right + 2, bottom + 2, accent);
        graphics.fill(left - 2, top - 1, left - 1, bottom + 1, accent);
        graphics.fill(right + 1, top - 1, right + 2, bottom + 1, accent);
    }

    public static boolean isHtrClientUi(Screen screen) {
        return screen instanceof HtrOptionsScreen
                || screen instanceof UiPreferencesScreen
                || screen instanceof ModuleMenuScreen
                || screen instanceof ModuleOptionsScreen
                || screen instanceof ThemeEditorScreen
                || screen instanceof BackgroundEditorScreen
                || screen instanceof HtrPauseScreen
                || screen instanceof HudEditorScreen
                || screen instanceof KeybindManagerScreen
                || screen instanceof ColorPickerScreen
                || screen instanceof WaypointRenameScreen
                || screen instanceof PerformanceBenchmarkScreen;
    }

    public static boolean usesFlatMenuButtons(Screen screen) {
        return screen instanceof ModuleMenuScreen || screen instanceof ModuleOptionsScreen;
    }

    public static boolean supportsThemedScreenChrome(Screen screen) {
        if (screen == null) {
            return false;
        }
        String packageName = screen.getClass().getPackageName();
        return packageName.startsWith("net.minecraft.client.gui.screens")
                || packageName.startsWith("com.tanlauncher.tansclient.");
    }

    private static boolean isRoundedWidget(AbstractWidget widget) {
        return widget instanceof AbstractButton || widget instanceof AbstractSliderButton;
    }

    private static int cornerRadius(AbstractWidget widget) {
        if (widget instanceof ThemedButtonContent content && content.circularButton()) {
            return Math.min(widget.getWidth(), widget.getHeight()) / 2;
        }
        return BUTTON_CORNER_RADIUS;
    }

    private static boolean containsRounded(
            double x,
            double y,
            int left,
            int top,
            int width,
            int height,
            int radius
    ) {
        if (x < left || x >= left + width || y < top || y >= top + height) {
            return false;
        }
        int boundedRadius = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        if (boundedRadius == 0
                || x >= left + boundedRadius && x < left + width - boundedRadius
                || y >= top + boundedRadius && y < top + height - boundedRadius) {
            return true;
        }
        double centerX = x < left + boundedRadius
                ? left + boundedRadius
                : left + width - boundedRadius;
        double centerY = y < top + boundedRadius
                ? top + boundedRadius
                : top + height - boundedRadius;
        double dx = x - centerX;
        double dy = y - centerY;
        return dx * dx + dy * dy <= (double) boundedRadius * boundedRadius;
    }

    private static int withOpacity(int color, double opacity) {
        int alpha = (int) Math.round(((color >>> 24) & 0xFF) * clamp01((float) opacity));
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    private static int opaque(int color) {
        return color | 0xFF000000;
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static int blend(int first, int second, double amount) {
        double boundedAmount = Math.max(0.0, Math.min(1.0, amount));
        int alpha = (first >>> 24) & 0xFF;
        int red = (int) (((first >>> 16) & 0xFF) * (1 - boundedAmount)
                + ((second >>> 16) & 0xFF) * boundedAmount);
        int green = (int) (((first >>> 8) & 0xFF) * (1 - boundedAmount)
                + ((second >>> 8) & 0xFF) * boundedAmount);
        int blue = (int) ((first & 0xFF) * (1 - boundedAmount) + (second & 0xFF) * boundedAmount);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static final class HoverState {
        private float progress;
        private float target;
        private float startProgress;
        private long transitionStartedAt;

        private HoverState(long now) {
            transitionStartedAt = now;
        }
    }

    private static final class ButtonLabel {
        private final String sourceText;
        private final String uppercaseText;
        private final Component sourceMessage;
        private final int maxWidth;
        private final double guiScale;
        private final int[] codePoints;
        private final Component[] glyphs;
        private final int[] glyphWidths;
        private final Component dotGlyph;
        private final int dotWidth;
        private final int plainWidth;
        private final int trackedWidth;

        private ButtonLabel(
                String sourceText,
                String uppercaseText,
                Component sourceMessage,
                int maxWidth,
                double guiScale,
                int[] codePoints,
                Component[] glyphs,
                int[] glyphWidths,
                Component dotGlyph,
                int dotWidth,
                int plainWidth,
                int trackedWidth
        ) {
            this.sourceText = sourceText;
            this.uppercaseText = uppercaseText;
            this.sourceMessage = sourceMessage;
            this.maxWidth = maxWidth;
            this.guiScale = guiScale;
            this.codePoints = codePoints;
            this.glyphs = glyphs;
            this.glyphWidths = glyphWidths;
            this.dotGlyph = dotGlyph;
            this.dotWidth = dotWidth;
            this.plainWidth = plainWidth;
            this.trackedWidth = trackedWidth;
        }

        private int width(int spacing) {
            return plainWidth + spacing * Math.max(0, codePoints.length - 1);
        }
    }
}
