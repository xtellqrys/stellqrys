package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public abstract class MenuScaledScreen extends Screen {
    protected MenuScaledScreen(Component title) {
        super(title);
    }

    @Override
    protected final void init() {
        super.init();
        UiMetrics.setMenuViewport(this);
        initMenu();
    }

    protected abstract void initMenu();

    protected final void prepareMenuBackground(GuiGraphicsExtractor graphics) {
        UiScreenTheme.applyBackground(graphics);
    }

    protected final void beginMenuContent(GuiGraphicsExtractor graphics) {
        MenuScale.push(graphics, this.width, this.height);
    }

    protected final void endMenuContent(GuiGraphicsExtractor graphics) {
        MenuScale.pop(graphics);
    }

    protected final int mappedMouseX(int mouseX) {
        return (int) Math.round(MenuScale.mapX(mouseX, this.width));
    }

    protected final int mappedMouseY(int mouseY) {
        return (int) Math.round(MenuScale.mapY(mouseY, this.height));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return handleMouseClicked(MenuScale.map(event, this.width, this.height), doubleClick);
    }

    protected boolean handleMouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return handleMouseReleased(MenuScale.map(event, this.width, this.height));
    }

    protected boolean handleMouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return handleMouseDragged(MenuScale.map(event, this.width, this.height),
                dragX / MenuScale.valueX(), dragY / MenuScale.valueY());
    }

    protected boolean handleMouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        return handleMouseScrolled(MenuScale.mapX(mouseX, this.width), MenuScale.mapY(mouseY, this.height),
                horizontalAmount, verticalAmount);
    }

    protected boolean handleMouseScrolled(
            double mouseX,
            double mouseY,
            double horizontalAmount,
            double verticalAmount
    ) {
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(MenuScale.mapX(mouseX, this.width), MenuScale.mapY(mouseY, this.height));
    }
}
