package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class UiShape {
    private static final long MENU_GRADIENT_CYCLE_NANOS = 30_000_000_000L;

    private UiShape() {}

    public static void gradient(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int startColor,
            int endColor,
            int alpha
    ) {
        graphics.fillGradient(
                left,
                top,
                right,
                bottom,
                UiTheme.withAlpha(startColor, alpha),
                UiTheme.withAlpha(endColor, alpha)
        );
    }

    public static void themeGradient(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int alpha
    ) {
        drawThemeGradient(graphics, left, top, right, bottom, alpha, 0.0);
    }

    public static void animatedThemeGradient(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int alpha
    ) {
        if (UiTheme.REDUCE_MOTION) {
            themeGradient(graphics, left, top, right, bottom, alpha);
            return;
        }
        double progress = Math.floorMod(System.nanoTime(), MENU_GRADIENT_CYCLE_NANOS)
                / (double) MENU_GRADIENT_CYCLE_NANOS;
        drawThemeGradient(graphics, left, top, right, bottom, alpha, progress * 2.0);
    }

    private static void drawThemeGradient(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int alpha,
            double positionOffset
    ) {
        int width = right - left;
        int height = bottom - top;
        if (width <= 0 || height <= 0) {
            return;
        }
        double directionX = UiTheme.GRADIENT_DIRECTION_X;
        double directionY = UiTheme.GRADIENT_DIRECTION_Y;
        double extent = Math.abs(directionX) * width / 2.0 + Math.abs(directionY) * height / 2.0;
        int slices = Math.min(32, Math.max(1, width));
        for (int slice = 0; slice < slices; slice++) {
            int sliceLeft = left + width * slice / slices;
            int sliceRight = left + width * (slice + 1) / slices;
            double centerX = (sliceLeft + sliceRight) / 2.0 - (left + width / 2.0);
            double topPosition = 0.5 + (centerX * directionX - height / 2.0 * directionY) / extent;
            double bottomPosition = 0.5 + (centerX * directionX + height / 2.0 * directionY) / extent;
            if (positionOffset != 0.0) {
                topPosition = reflectedGradientPosition(topPosition + positionOffset);
                bottomPosition = reflectedGradientPosition(bottomPosition + positionOffset);
            }
            graphics.fillGradient(sliceLeft, top, sliceRight, bottom,
                    UiTheme.withAlpha(sampleThemeGradient(topPosition), alpha),
                    UiTheme.withAlpha(sampleThemeGradient(bottomPosition), alpha));
        }
    }

    private static double reflectedGradientPosition(double position) {
        double wrapped = position - 2.0 * Math.floor(position / 2.0);
        return wrapped <= 1.0 ? wrapped : 2.0 - wrapped;
    }

    public static void rounded(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int color,
            int radius
    ) {
        int corner = Math.max(0, Math.min(radius, Math.min(right - left, bottom - top) / 2));
        if (corner == 0) {
            graphics.fill(left, top, right, bottom, color);
            return;
        }
        graphics.fill(left + corner, top, right - corner, bottom, color);
        graphics.fill(left, top + corner, left + corner, bottom - corner, color);
        graphics.fill(right - corner, top + corner, right, bottom - corner, color);
        for (int row = 0; row < corner; row++) {
            int inset = corner - (int) Math.sqrt(corner * corner - (corner - row) * (corner - row));
            if (inset > 0) {
                graphics.fill(left + inset, top + row, left + corner, top + row + 1, color);
                graphics.fill(right - corner, top + row, right - inset, top + row + 1, color);
                graphics.fill(left + inset, bottom - row - 1, left + corner, bottom - row, color);
                graphics.fill(right - corner, bottom - row - 1, right - inset, bottom - row, color);
            }
        }
    }

    public static void glassPanel(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int radius
    ) {
        accentBorder(graphics, left, top, right, bottom, radius, 0.34F);
        rounded(graphics, left + 1, top + 1, right - 1, bottom - 1,
                UiTheme.PANEL, Math.max(0, radius - 1));
    }

    public static void gradientButton(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int radius,
            float hover
    ) {
        interactiveButton(graphics, left, top, right, bottom, radius,
                true, false, false, hover);
    }

    public static void interactiveButton(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int radius,
            boolean enabled,
            boolean selected,
            boolean pressed,
            float hover
    ) {
        int corner = Math.max(0, Math.min(radius, Math.min(right - left, bottom - top) / 2));
        float hoverAmount = enabled ? clamp(hover, 0.0F, 1.0F) : 0.0F;
        if (hoverAmount > 0.0F) {
            glow(graphics, left, top, right, bottom, corner, hoverAmount);
        }

        int fill = interactiveFillColor(
                sampleThemeGradient(0.5), enabled, selected, pressed, hoverAmount);
        rounded(graphics, left, top, right, bottom, fill, corner);
        roundedOutline(graphics, left, top, right, bottom,
                interactiveBorderColor(enabled, selected, hoverAmount), corner);
    }

    public static void flatMenuButton(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            boolean enabled,
            boolean selected,
            boolean pressed,
            float hover
    ) {
        int fill = flatMenuButtonFillColor(enabled, selected, pressed, hover);
        int border = flatMenuButtonBorderColor(enabled, selected, hover);
        graphics.fill(left, top, right, bottom, border);
        if (right - left > 2 && bottom - top > 2) {
            graphics.fill(left + 1, top + 1, right - 1, bottom - 1, fill);
        }
    }

    static int flatMenuButtonFillColor(boolean enabled, boolean selected, boolean pressed, float hover) {
        float hoverAmount = enabled ? clamp(hover, 0.0F, 1.0F) : 0.0F;
        if (!enabled) {
            return UiTheme.BUTTON_DISABLED_FILL;
        }
        int fill = selected ? UiTheme.BUTTON_SELECTED_FILL : UiTheme.BUTTON_FILL;
        int hoverFill = selected ? UiTheme.BUTTON_SELECTED_HOVER_FILL : UiTheme.BUTTON_HOVER_FILL;
        fill = blend(fill, hoverFill, hoverAmount);
        return pressed ? blend(fill, UiTheme.BUTTON_PRESSED_FILL, 0.45) : fill;
    }

    static int flatMenuButtonBorderColor(boolean enabled, boolean selected, float hover) {
        if (!enabled) {
            return UiTheme.BUTTON_DISABLED_BORDER;
        }
        int border = selected ? UiTheme.BUTTON_SELECTED_BORDER : UiTheme.BUTTON_BORDER;
        return blend(border, UiTheme.BUTTON_HOVER_BORDER, clamp(hover, 0.0F, 1.0F));
    }

    static int interactiveFillColor(
            int gradientColor,
            boolean enabled,
            boolean selected,
            boolean pressed,
            float hover
    ) {
        float hoverAmount = enabled ? clamp(hover, 0.0F, 1.0F) : 0.0F;
        double gradientStrength = selected ? 0.42 : enabled ? 0.28 + hoverAmount * 0.18 : 0.08;
        int fill = blend(UiTheme.CARD, gradientColor, gradientStrength);
        if (!enabled) {
            return blend(fill, UiTheme.BG, 0.28);
        }
        return pressed ? blend(fill, UiTheme.BG, 0.16) : fill;
    }

    static int interactiveBorderColor(boolean enabled, boolean selected, float hover) {
        int border = selected
                ? blend(UiTheme.BORDER, UiTheme.ACCENT, 0.52)
                : UiTheme.BORDER;
        return enabled
                ? blend(border, UiTheme.ACCENT, clamp(hover, 0.0F, 1.0F) * 0.76)
                : blend(border, UiTheme.BG, 0.35);
    }

    public static void accentBorder(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int radius,
            float strength
    ) {
        int accent = UiTheme.withAlpha(UiTheme.ACCENT, Math.round(255 * clamp(strength, 0.0F, 1.0F)));
        rounded(graphics, left, top, right, bottom, accent, radius);
        rounded(graphics, left + 1, top + 1, right - 1, bottom - 1,
                UiTheme.PANEL, Math.max(0, radius - 1));
    }

    public static void glow(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int radius,
            float strength
    ) {
        float hover = clamp(strength, 0.0F, 1.0F);
        int spread = 2;
        int alpha = Math.round(32 * hover);
        roundedOutline(graphics, left - spread, top - spread, right + spread, bottom + spread,
                UiTheme.withAlpha(UiTheme.ACCENT, alpha), radius + spread);
    }

    private static void roundedOutline(
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int right,
            int bottom,
            int color,
            int radius
    ) {
        int corner = Math.max(0, Math.min(radius, Math.min(right - left, bottom - top) / 2));
        if (corner == 0) {
            graphics.fill(left, top, right, top + 1, color);
            graphics.fill(left, bottom - 1, right, bottom, color);
            graphics.fill(left, top, left + 1, bottom, color);
            graphics.fill(right - 1, top, right, bottom, color);
            return;
        }
        for (int row = 0; row < corner; row++) {
            int inset = cornerInset(corner, row);
            graphics.fill(left + inset, top + row, right - inset, top + row + 1, color);
            graphics.fill(left + inset, bottom - row - 1, right - inset, bottom - row, color);
        }
        graphics.fill(left, top + corner, left + 1, bottom - corner, color);
        graphics.fill(right - 1, top + corner, right, bottom - corner, color);
    }

    private static int cornerInset(int radius, int distanceFromEdge) {
        if (radius <= 0 || distanceFromEdge >= radius) {
            return 0;
        }
        int distanceFromCenter = radius - Math.max(0, distanceFromEdge);
        return radius - (int) Math.sqrt(radius * radius - distanceFromCenter * distanceFromCenter);
    }

    private static int blend(int first, int second, double amount) {
        double mix = Math.max(0.0, Math.min(1.0, amount));
        int alpha = (int) (((first >>> 24) & 0xFF) * (1 - mix) + ((second >>> 24) & 0xFF) * mix);
        int red = (int) (((first >>> 16) & 0xFF) * (1 - mix) + ((second >>> 16) & 0xFF) * mix);
        int green = (int) (((first >>> 8) & 0xFF) * (1 - mix) + ((second >>> 8) & 0xFF) * mix);
        int blue = (int) ((first & 0xFF) * (1 - mix) + (second & 0xFF) * mix);
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    private static int sampleThemeGradient(double position) {
        return UiTheme.gradientColorAt(position);
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
