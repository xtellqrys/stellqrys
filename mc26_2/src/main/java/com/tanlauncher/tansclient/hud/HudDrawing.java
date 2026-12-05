package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.ui.UiShape;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HudDrawing {
    private HudDrawing() {}

    public static void background(HudModule module, GuiGraphicsExtractor graphics, int width, int height, boolean enabled) {
        background(module, graphics, 0, 0, width, height, enabled);
    }

    public static void background(
            HudModule module,
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height,
            boolean enabled
    ) {
        if (module.backgroundStyle() == HudModule.BackgroundStyle.MODULE_DEFAULT && enabled) {
            drawPanel(module, graphics, left, top, width, height);
        }
    }

    public static void solidBackground(HudModule module, GuiGraphicsExtractor graphics, int width, int height) {
        drawPanel(module, graphics, 0, 0, width, height);
    }

    private static void drawPanel(
            HudModule module,
            GuiGraphicsExtractor graphics,
            int left,
            int top,
            int width,
            int height
    ) {
        int border = Math.min(module.borderThickness(), Math.min(width, height) / 2);
        int radius = module.cornerRadius();
        if (border > 0) {
            UiShape.rounded(
                    graphics,
                    left,
                    top,
                    left + width,
                    top + height,
                    module.styledColor(module.borderColor()),
                    radius
            );
        }
        UiShape.rounded(
                graphics,
                left + border,
                top + border,
                left + width - border,
                top + height - border,
                module.styledBackgroundColor(),
                Math.max(0, radius - border)
        );
    }

    public static int textColor(HudModule module, int color) {
        return module.styledTextColor(module.styledColor(color));
    }

    public static void drawText(
            HudModule module,
            net.minecraft.client.Minecraft client,
            GuiGraphicsExtractor graphics,
            String text,
            int x,
            int y,
            int color,
            boolean shadow
    ) {
        graphics.text(
                client.font,
                module.formattedText(text),
                x,
                y,
                textColor(module, color),
                shadow || module.textShadow()
        );
    }

    public static void drawCenteredText(
            HudModule module,
            net.minecraft.client.Minecraft client,
            GuiGraphicsExtractor graphics,
            String text,
            int x,
            int y,
            int color
    ) {
        var formatted = module.formattedText(text);
        int left = x - client.font.width(formatted) / 2;
        graphics.text(
                client.font,
                formatted,
                left,
                y,
                textColor(module, color),
                module.textShadow()
        );
    }

    public static int blend(int from, int to, float amount) {
        float progress = Math.max(0.0f, Math.min(1.0f, amount));
        int alpha = channel(from, to, 24, progress);
        int red = channel(from, to, 16, progress);
        int green = channel(from, to, 8, progress);
        int blue = channel(from, to, 0, progress);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int channel(int from, int to, int shift, float amount) {
        int first = from >>> shift & 0xFF;
        int second = to >>> shift & 0xFF;
        return Math.round(first + (second - first) * amount);
    }
}
