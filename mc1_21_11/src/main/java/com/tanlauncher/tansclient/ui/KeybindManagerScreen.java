package com.tanlauncher.tansclient.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleKeybind;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class KeybindManagerScreen extends Screen {
    private static final int ROW_HEIGHT = 28;
    private static final int HEADER_HEIGHT = 24;

    private final Screen parent;
    private final List<Binding> globalBindings = new ArrayList<>();
    private final List<Binding> moduleToggleBindings = new ArrayList<>();
    private final List<Binding> moduleActionBindings = new ArrayList<>();
    private final List<Binding> allBindings = new ArrayList<>();
    private final List<Button> headers = new ArrayList<>();
    private Binding awaiting;
    private boolean togglesExpanded;
    private boolean actionsExpanded;
    private int panelLeft;
    private int panelWidth;
    private int viewportTop;
    private int viewportBottom;
    private int contentHeight;
    private int scrollPixels;
    private int rowLeft;
    private int labelWidth;
    private int captureWidth;
    private int resetWidth;
    private boolean draggingScrollbar;

    public KeybindManagerScreen(Screen parent) {
        super(Component.literal("HTR Keybinds"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        UiMetrics.setMenuViewport(this);
        globalBindings.clear();
        moduleToggleBindings.clear();
        moduleActionBindings.clear();
        allBindings.clear();
        headers.clear();
        globalBindings.add(new Binding("Global", "Open HTR Client", TansClient.menuKey(), null));
        globalBindings.add(new Binding("Global", "Edit HUD layout", TansClient.hudEditorKey(), null));
        for (Module module : TansClient.modules().all()) {
            for (ModuleKeybind keybind : module.keybinds()) {
                Binding binding = new Binding(module.name(), keybind.label(), keybind.mapping(), keybind);
                (keybind.isModuleToggle() ? moduleToggleBindings : moduleActionBindings).add(binding);
            }
        }
        allBindings.addAll(globalBindings);
        allBindings.addAll(moduleToggleBindings);
        allBindings.addAll(moduleActionBindings);

        panelWidth = Math.min(640, this.width - UiMetrics.PANEL_MARGIN * 2);
        panelLeft = (this.width - panelWidth) / 2;
        viewportTop = 108;
        viewportBottom = this.height - 48;
        rowLeft = panelLeft + HtrMenuSpacing.MD;
        int contentWidth = panelWidth - HtrMenuSpacing.MD * 2;
        resetWidth = 52;
        captureWidth = 148;
        labelWidth = Math.max(80, contentWidth - captureWidth - resetWidth - HtrMenuSpacing.SM * 2);

        Button toggleHeader = Button.builder(Component.empty(), button -> {
                    togglesExpanded = !togglesExpanded;
                    updateLayout();
                })
                .bounds(0, 0, 1, HEADER_HEIGHT)
                .build();
        Button actionHeader = Button.builder(Component.empty(), button -> {
                    actionsExpanded = !actionsExpanded;
                    updateLayout();
                })
                .bounds(0, 0, 1, HEADER_HEIGHT)
                .build();
        headers.add(toggleHeader);
        headers.add(actionHeader);
        addRenderableWidget(toggleHeader);
        addRenderableWidget(actionHeader);

        for (Binding binding : allBindings) {
            Button capture = Button.builder(keyText(binding), button -> {
                        awaiting = binding;
                        refreshButtons();
                    })
                    .bounds(0, 0, captureWidth, UiMetrics.CONTROL_HEIGHT)
                    .build();
            Button reset = UiActionButtons.withIcon(Button.builder(UiTheme.text("Reset"), button -> {
                        binding.key().setKey(binding.key().getDefaultKey());
                        KeyMapping.resetMapping();
                        saveKeys();
                        refreshButtons();
                    })
                    .bounds(0, 0, resetWidth, UiMetrics.CONTROL_HEIGHT)
                    .build(), IconTexture.Icon.RESET);
            binding.setWidgets(capture, reset);
            addRenderableWidget(capture);
            addRenderableWidget(reset);
        }
        addRenderableWidget(UiActionButtons.withIcon(Button.builder(UiTheme.text("Done"), button -> onClose())
                .bounds(this.width / 2 - 48, this.height - 42, 96, 22)
                .build(), IconTexture.Icon.CHECK));
        updateLayout();
        refreshButtons();
    }

    private void updateLayout() {
        int visibleHeight = viewportBottom - viewportTop;
        contentHeight = globalBindings.size() * ROW_HEIGHT + HEADER_HEIGHT + HEADER_HEIGHT
                + (togglesExpanded ? moduleToggleBindings.size() * ROW_HEIGHT : 0)
                + (actionsExpanded ? moduleActionBindings.size() * ROW_HEIGHT : 0);
        scrollPixels = Math.max(0, Math.min(scrollPixels, Math.max(0, contentHeight - visibleHeight)));
        int y = viewportTop - scrollPixels;
        for (Binding binding : allBindings) {
            binding.capture().visible = false;
            binding.reset().visible = false;
        }
        for (Binding binding : globalBindings) {
            positionBinding(binding, y);
            y += ROW_HEIGHT;
        }
        Button toggleHeader = headers.get(0);
        positionHeader(toggleHeader, y, "Module toggles", moduleToggleBindings.size());
        y += HEADER_HEIGHT;
        if (togglesExpanded) {
            for (Binding binding : moduleToggleBindings) {
                positionBinding(binding, y);
                y += ROW_HEIGHT;
            }
        }
        Button actionHeader = headers.get(1);
        positionHeader(actionHeader, y, "Module actions", moduleActionBindings.size());
        y += HEADER_HEIGHT;
        if (actionsExpanded) {
            for (Binding binding : moduleActionBindings) {
                positionBinding(binding, y);
                y += ROW_HEIGHT;
            }
        }
    }

    private void positionHeader(Button header, int y, String title, int count) {
        header.setPosition(panelLeft + HtrMenuSpacing.MD, y);
        header.setWidth(panelWidth - HtrMenuSpacing.MD * 2);
        header.visible = y >= viewportTop && y + HEADER_HEIGHT <= viewportBottom;
        header.setMessage(UiTheme.text(title + " (" + count + ")"));
    }

    private void positionBinding(Binding binding, int y) {
        boolean visible = y >= viewportTop && y + ROW_HEIGHT <= viewportBottom;
        int controlY = y + (ROW_HEIGHT - UiMetrics.CONTROL_HEIGHT) / 2;
        binding.capture().setPosition(rowLeft + labelWidth + HtrMenuSpacing.SM, controlY);
        binding.capture().setWidth(captureWidth);
        binding.reset().setPosition(rowLeft + labelWidth + HtrMenuSpacing.SM * 2 + captureWidth, controlY);
        binding.reset().setWidth(resetWidth);
        binding.capture().visible = visible;
        binding.reset().visible = visible;
        binding.setLayoutY(y);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        UiScreenTheme.applyBackground(graphics);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        int mappedMouseX = (int) Math.round(MenuScale.mapX(mouseX, this.width));
        int mappedMouseY = (int) Math.round(MenuScale.mapY(mouseY, this.height));
        MenuScale.push(graphics, this.width, this.height);
        UiShape.rounded(graphics, UiMetrics.PANEL_MARGIN, UiMetrics.PANEL_MARGIN,
                this.width - UiMetrics.PANEL_MARGIN, this.height - UiMetrics.PANEL_MARGIN,
                UiTheme.PANEL, UiTheme.RADIUS_PANEL);
        graphics.drawCenteredString(this.font, UiTheme.text("HTR keybinds"),
                this.width / 2, 33, UiTheme.TEXT);
        graphics.drawString(this.font, UiTheme.text("Global"),
                rowLeft, 94, UiTheme.TEXT_MUTED);
        graphics.enableScissor(panelLeft + 1, viewportTop, panelLeft + panelWidth - 1, viewportBottom);
        for (Binding binding : allBindings) {
            int y = binding.layoutY();
            if (binding.capture().visible) {
                UiShape.glassPanel(graphics, panelLeft + HtrMenuSpacing.SM, y + 1,
                        panelLeft + panelWidth - HtrMenuSpacing.SM, y + ROW_HEIGHT - 1,
                        UiTheme.RADIUS_SMALL);
                String label = binding.keybind() == null
                        ? binding.label()
                        : binding.moduleName() + " - " + binding.label();
                graphics.drawString(this.font, UiTheme.text(UiText.clamp(
                                this.font, label, Math.max(1, labelWidth - HtrMenuSpacing.SM))),
                        rowLeft + HtrMenuSpacing.SM, y + (ROW_HEIGHT - this.font.lineHeight) / 2,
                        UiTheme.TEXT);
            }
        }
        graphics.disableScissor();
        int viewportHeight = viewportBottom - viewportTop;
        if (contentHeight > viewportHeight) {
            int trackX = panelLeft + panelWidth - 4;
            int thumbHeight = Math.max(24, viewportHeight * viewportHeight / contentHeight);
            int maximumScroll = contentHeight - viewportHeight;
            int thumbTop = viewportTop + (viewportHeight - thumbHeight) * scrollPixels / maximumScroll;
            graphics.fill(trackX, viewportTop, trackX + 2, viewportBottom, UiTheme.BORDER);
            graphics.fill(trackX - 1, thumbTop, trackX + 3, thumbTop + thumbHeight, UiTheme.ACCENT);
        }
        super.render(graphics, mappedMouseX, mappedMouseY, delta);
        IconTexture.drawIcon(graphics, IconTexture.Icon.KEYBOARD,
                this.width / 2 - 52, 33 + this.font.lineHeight / 2, 12);
        drawHeaderChevron(graphics, headers.get(0), togglesExpanded);
        drawHeaderChevron(graphics, headers.get(1), actionsExpanded);
        MenuScale.pop(graphics);
    }

    private void drawHeaderChevron(GuiGraphics graphics, Button header, boolean expanded) {
        if (header.visible) {
            IconTexture.drawIcon(graphics,
                    expanded ? IconTexture.Icon.CHEVRON_DOWN : IconTexture.Icon.CHEVRON_RIGHT,
                    header.getX() + 12, header.getY() + HEADER_HEIGHT / 2, 12);
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        double mappedX = MenuScale.mapX(mouseX, this.width);
        double mappedY = MenuScale.mapY(mouseY, this.height);
        if (mappedX >= panelLeft && mappedX <= panelLeft + panelWidth
                && mappedY >= viewportTop && mappedY < viewportBottom) {
            scrollPixels = Math.max(0, Math.min(
                    Math.max(0, contentHeight - (viewportBottom - viewportTop)),
                    scrollPixels + (verticalAmount < 0 ? 1 : -1) * ROW_HEIGHT * 2));
            updateLayout();
            return true;
        }
        return super.mouseScrolled(mappedX, mappedY, horizontalAmount, verticalAmount);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(MenuScale.mapX(mouseX, this.width), MenuScale.mapY(mouseY, this.height));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (awaiting != null) {
            setCapturedKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        if (contentHeight > viewportBottom - viewportTop
                && mapped.x() >= panelLeft + panelWidth - 10
                && mapped.y() >= viewportTop && mapped.y() < viewportBottom) {
            updateScrollFromY(mapped.y());
            draggingScrollbar = true;
            return true;
        }
        return super.mouseClicked(mapped, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingScrollbar) {
            MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
            updateScrollFromY(mapped.y());
            return true;
        }
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        return super.mouseDragged(mapped, dragX / MenuScale.valueX(), dragY / MenuScale.valueY());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingScrollbar = false;
        return super.mouseReleased(MenuScale.map(event, this.width, this.height));
    }

    private void updateScrollFromY(double y) {
        double progress = (y - viewportTop) / Math.max(1, viewportBottom - viewportTop);
        int maximum = Math.max(0, contentHeight - (viewportBottom - viewportTop));
        scrollPixels = Math.max(0, Math.min(maximum, (int) Math.round(progress * maximum)));
        updateLayout();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (awaiting == null) {
            return super.keyPressed(event);
        }
        setCapturedKey(event.key() == GLFW.GLFW_KEY_ESCAPE
                ? InputConstants.UNKNOWN
                : InputConstants.getKey(event));
        return true;
    }

    private void setCapturedKey(InputConstants.Key key) {
        if (awaiting == null) {
            return;
        }
        awaiting.key().setKey(key);
        KeyMapping.resetMapping();
        saveKeys();
        awaiting = null;
        refreshButtons();
    }

    private void refreshButtons() {
        for (Binding binding : allBindings) {
            Button button = binding.capture();
            button.setMessage(binding == awaiting
                    ? UiTheme.text("Press key (Esc clears)")
                    : keyText(binding));
            String conflicts = KeybindConflicts.describe(binding.key());
            button.setTooltip(Tooltip.create(UiTheme.text(conflicts.isEmpty()
                    ? "Press Esc while binding to clear it."
                    : "Conflict: " + conflicts + ". Binding is allowed.")));
        }
    }

    private static Component keyText(Binding binding) {
        return UiTheme.text(binding.key().isUnbound()
                ? "NONE"
                : binding.key().getTranslatedKeyMessage().getString());
    }

    private static void saveKeys() {
        Minecraft.getInstance().options.save();
        TansClient.saveModuleConfig();
    }

    @Override
    public void onClose() {
        awaiting = null;
        Minecraft.getInstance().setScreen(parent);
    }

    private static final class Binding {
        private final String moduleName;
        private final String label;
        private final KeyMapping key;
        private final ModuleKeybind keybind;
        private Button capture;
        private Button reset;
        private int layoutY;

        private Binding(String moduleName, String label, KeyMapping key, ModuleKeybind keybind) {
            this.moduleName = moduleName;
            this.label = label;
            this.key = key;
            this.keybind = keybind;
        }

        private String moduleName() {
            return moduleName;
        }

        private String label() {
            return label;
        }

        private KeyMapping key() {
            return key;
        }

        private ModuleKeybind keybind() {
            return keybind;
        }

        private Button capture() {
            return capture;
        }

        private Button reset() {
            return reset;
        }

        private int layoutY() {
            return layoutY;
        }

        private void setWidgets(Button capture, Button reset) {
            this.capture = capture;
            this.reset = reset;
        }

        private void setLayoutY(int layoutY) {
            this.layoutY = layoutY;
        }
    }
}
