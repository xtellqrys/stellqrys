package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;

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

    static void push(GuiGraphics graphics, int width, int height) {
        int viewportWidth = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int viewportHeight = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        graphics.pose().pushMatrix();
        graphics.pose().translate(viewportWidth / 2.0f, viewportHeight / 2.0f);
        graphics.pose().scale(valueX(), valueY());
        graphics.pose().translate(-width / 2.0f, -height / 2.0f);
    }

    static void pop(GuiGraphics graphics) {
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

    static MouseButtonEvent map(MouseButtonEvent event, int width, int height) {
        return new MouseButtonEvent(mapX(event.x(), width), mapY(event.y(), height), event.buttonInfo());
    }

    static int withAlpha(int rgb, double opacity) {
        int alpha = Math.max(0, Math.min(255, (int) Math.round(opacity * 255.0)));
        return (alpha << 24) | (rgb & 0x00FFFFFF);
    }
}
