package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.joml.Vector2i;

final class MenuScale {
    private MenuScale() {}

    static float valueX() {
        return value();
    }

    static float valueY() {
        return value();
    }

    private static float value() {
        float fitScale = UiMetrics.viewportScale();
        float preferredScale = fitScale
                * TansClient.preferences().menuScale().value().floatValue();
        return Math.min(preferredScale, fitScale);
    }

    static void push(GuiGraphicsExtractor graphics, int width, int height) {
        int viewportWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int viewportHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        graphics.pose().pushMatrix();
        graphics.pose().translate(viewportWidth / 2.0f, viewportHeight / 2.0f);
        graphics.pose().scale(valueX(), valueY());
        graphics.pose().translate(-width / 2.0f, -height / 2.0f);
    }

    static void pop(GuiGraphicsExtractor graphics) {
        graphics.pose().popMatrix();
    }

    static double mapX(double x, int width) {
        return UiMetrics.toVirtualCoordinate(
                x, Minecraft.getInstance().getWindow().getGuiScaledWidth(), width, valueX());
    }

    static double mapY(double y, int height) {
        return UiMetrics.toVirtualCoordinate(
                y, Minecraft.getInstance().getWindow().getGuiScaledHeight(), height, valueY());
    }

    static ClientTooltipPositioner tooltipOutside(
            int left,
            int top,
            int width,
            int height,
            int virtualWidth,
            int virtualHeight
    ) {
        int controlLeft = toScreenX(left, virtualWidth);
        int controlTop = toScreenY(top, virtualHeight);
        int controlRight = toScreenX(left + width, virtualWidth);
        int controlBottom = toScreenY(top + height, virtualHeight);
        return (screenWidth, screenHeight, mouseX, mouseY, tooltipWidth, tooltipHeight) -> {
            int margin = 6;
            int maxX = Math.max(margin, screenWidth - tooltipWidth - margin);
            int maxY = Math.max(margin, screenHeight - tooltipHeight - margin);
            int centeredX = (controlLeft + controlRight - tooltipWidth) / 2;
            int centeredY = (controlTop + controlBottom - tooltipHeight) / 2;
            int[][] candidates = {
                    {mouseX + margin, mouseY + margin},
                    {mouseX + margin, mouseY - tooltipHeight - margin},
                    {mouseX - tooltipWidth - margin, mouseY + margin},
                    {mouseX - tooltipWidth - margin, mouseY - tooltipHeight - margin},
                    {centeredX, controlTop - tooltipHeight - margin},
                    {centeredX, controlBottom + margin},
                    {controlLeft - tooltipWidth - margin, centeredY},
                    {controlRight + margin, centeredY},
                    {margin, margin},
                    {maxX, margin},
                    {margin, maxY},
                    {maxX, maxY}
            };
            for (int[] candidate : candidates) {
                if (candidate[0] >= margin && candidate[0] <= maxX
                        && candidate[1] >= margin && candidate[1] <= maxY
                        && !intersects(candidate[0], candidate[1], tooltipWidth, tooltipHeight,
                                controlLeft, controlTop, controlRight, controlBottom)) {
                    return new Vector2i(candidate[0], candidate[1]);
                }
            }
            for (int[] candidate : candidates) {
                int x = Math.clamp(candidate[0], margin, maxX);
                int y = Math.clamp(candidate[1], margin, maxY);
                if (!intersects(x, y, tooltipWidth, tooltipHeight,
                        controlLeft, controlTop, controlRight, controlBottom)) {
                    return new Vector2i(x, y);
                }
            }
            return new Vector2i(margin, margin);
        };
    }

    private static boolean intersects(
            int left,
            int top,
            int width,
            int height,
            int otherLeft,
            int otherTop,
            int otherRight,
            int otherBottom
    ) {
        return left < otherRight && left + width > otherLeft
                && top < otherBottom && top + height > otherTop;
    }

    private static int toScreenX(int coordinate, int virtualWidth) {
        int viewportWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        return Math.round(viewportWidth / 2.0f + (coordinate - virtualWidth / 2.0f) * valueX());
    }

    private static int toScreenY(int coordinate, int virtualHeight) {
        int viewportHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        return Math.round(viewportHeight / 2.0f + (coordinate - virtualHeight / 2.0f) * valueY());
    }

    static MouseButtonEvent map(MouseButtonEvent event, int width, int height) {
        return new MouseButtonEvent(mapX(event.x(), width), mapY(event.y(), height), event.buttonInfo());
    }

    static int withAlpha(int rgb, double opacity) {
        int alpha = Math.max(0, Math.min(255, (int) Math.round(opacity * 255.0)));
        return (alpha << 24) | (rgb & 0x00FFFFFF);
    }
}
