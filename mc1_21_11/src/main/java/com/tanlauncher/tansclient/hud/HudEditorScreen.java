package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.config.ClientPreferences;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.ui.UiShape;
import com.tanlauncher.tansclient.ui.IconTexture;
import com.tanlauncher.tansclient.ui.UiActionButtons;
import com.tanlauncher.tansclient.ui.UiScreenTheme;
import com.tanlauncher.tansclient.ui.UiText;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.ui.HtrIconButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.HashSet;

public final class HudEditorScreen extends Screen {
    private static final int SNAP_DISTANCE = 6;
    private static final int GRID_SIZE = 8;
    private static final int HANDLE_SIZE = 8;

    private final Screen parent;
    private final ClientPreferences preferences;
    private final Runnable save;
    private final HudProfileStore profiles;
    private final List<HudModule> hudModules;
    private final List<AbstractWidget> toolbarWidgets = new ArrayList<>();
    private final List<AbstractWidget> toolbarActionWidgets = new ArrayList<>();
    private HudModule selected;
    private HudModule dragging;
    private HudModule resizing;
    private EditBox profileName;
    private Button profileButton;
    private Button renameProfileButton;
    private Button deleteProfileButton;
    private int panelLeft;
    private int panelWidth;
    private int panelHeight;
    private int toolbarTop;
    private int profileButtonWidth;
    private double dragOffsetX;
    private double dragOffsetY;
    private double resizeStartX;
    private double resizeStartY;
    private float resizeStartScale;
    private int resizeStartWidth;
    private int resizeStartHeight;
    private boolean gridSnap = true;
    private boolean profileDropdownOpen;
    private boolean toolbarHidden;
    private boolean toolbarDockAvailable;
    private boolean forceToolbarVisible;
    private boolean pendingLayoutChanges;
    private String statusMessage = "";
    private final long openedAtNanos = System.nanoTime();
    private int actionsPerRow = 9;
    private boolean studioDesignerTab;
    private Button studioSettingsButton;
    private Button studioDesignerButton;
    private HtrIconButton selectedSettingsButton;
    private HtrIconButton selectedVisibilityButton;
    private HtrIconButton selectedLockButton;
    private HtrIconButton selectedDeleteButton;
    private final Set<String> lockedModules = new HashSet<>();
    private int studioPanelWidth = 220;

    public HudEditorScreen(
            Screen parent,
            ModuleManager modules,
            ClientPreferences preferences,
            Runnable save,
            HudProfileStore profiles
    ) {
        super(Component.literal("HTR HUD Editor"));
        this.parent = parent;
        Objects.requireNonNull(modules, "modules");
        this.preferences = Objects.requireNonNull(preferences, "preferences");
        this.save = Objects.requireNonNull(save, "save");
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.preferences.hudEditMode().setValue(true);
        this.hudModules = modules.hudModules().stream()
                .filter(HudModule.class::isInstance)
                .map(HudModule.class::cast)
                .toList();
    }

    @Override
    protected void init() {
        toolbarWidgets.clear();
        toolbarActionWidgets.clear();
        studioPanelWidth = Math.max(180, Math.min(220, this.width / 5));
        panelWidth = studioPanelWidth;
        panelLeft = Math.max(4, this.width - panelWidth - UiTheme.SPACE_3);
        int actionAreaWidth = Math.max(1, panelWidth - UiTheme.SPACE_2 * 2);
        actionsPerRow = Math.max(1, Math.min(9,
                (actionAreaWidth + UiTheme.SPACE_1) / (60 + UiTheme.SPACE_1)));
        int actionRows = (9 + actionsPerRow - 1) / actionsPerRow;
        panelHeight = UiTheme.SPACE_6 + actionRows
                * (UiTheme.SMALL_CONTROL_HEIGHT + UiTheme.SPACE_1) + UiTheme.SPACE_4;
        toolbarTop = findToolbarTop();

        int rowOneY = toolbarTop + UiTheme.SPACE_3 * 2;
        profileButtonWidth = Math.min(160, Math.max(72, actionAreaWidth / 3));
        profileButton = UiActionButtons.withIcon(Button.builder(profileLabel(), button -> {
                    profileDropdownOpen = !profileDropdownOpen;
                    updateToolbarWidgetVisibility();
                })
                .bounds(panelLeft + UiTheme.SPACE_2, rowOneY, profileButtonWidth, UiTheme.SMALL_CONTROL_HEIGHT)
                .build(), IconTexture.Icon.CHEVRON_DOWN);
        profileButton.active = true;
        addToolbarWidget(profileButton);

        int nameLeft = panelLeft + UiTheme.SPACE_2 * 2 + profileButtonWidth;
        int nameWidth = Math.max(32, panelLeft + panelWidth - UiTheme.SPACE_2 - nameLeft);
        profileName = new EditBox(this.font, nameLeft, rowOneY, nameWidth, UiTheme.SMALL_CONTROL_HEIGHT,
                Component.literal("Profile name"));
        profileName.setMaxLength(32);
        profileName.setValue(profiles.activeProfile());
        profileName.setHint(Component.literal("Profile name"));
        addToolbarWidget(profileName);
        int studioTabY = toolbarTop + UiTheme.SPACE_1;
        int tabWidth = Math.max(1, (panelWidth - UiTheme.SPACE_2 * 3) / 2);
        studioSettingsButton = Button.builder(UiTheme.text("SETTINGS"), button -> studioDesignerTab = false)
                .bounds(panelLeft + UiTheme.SPACE_2, studioTabY, tabWidth, UiTheme.SMALL_CONTROL_HEIGHT)
                .build();
        studioDesignerButton = Button.builder(UiTheme.text("DESIGNER"), button -> studioDesignerTab = true)
                .bounds(panelLeft + UiTheme.SPACE_2 * 2 + tabWidth, studioTabY, tabWidth,
                        UiTheme.SMALL_CONTROL_HEIGHT)
                .build();
        addToolbarWidget(studioSettingsButton);
        addToolbarWidget(studioDesignerButton);
        int selectedToolbarY = toolbarTop + 74;
        selectedSettingsButton = new HtrIconButton(panelLeft + UiTheme.SPACE_2, selectedToolbarY, 18,
                UiTheme.text("Settings"), IconTexture.Icon.GEAR,
                button -> statusMessage = selected == null ? "Select a HUD element." : "Settings for " + selected.name());
        selectedVisibilityButton = new HtrIconButton(panelLeft + UiTheme.SPACE_2 + 22, selectedToolbarY, 18,
                UiTheme.text("Show or hide"), IconTexture.Icon.CHECK, button -> toggleSelected());
        selectedLockButton = new HtrIconButton(panelLeft + UiTheme.SPACE_2 + 44, selectedToolbarY, 18,
                UiTheme.text("Lock position"), IconTexture.Icon.MOVE,
                button -> toggleSelectedLock());
        selectedDeleteButton = new HtrIconButton(panelLeft + UiTheme.SPACE_2 + 66, selectedToolbarY, 18,
                UiTheme.text("Delete"), IconTexture.Icon.DELETE,
                button -> {
                    if (selected != null) {
                        selected.setEnabled(false);
                        selected = null;
                        save.run();
                    }
                });
        addToolbarWidget(selectedSettingsButton);
        addToolbarWidget(selectedVisibilityButton);
        addToolbarWidget(selectedLockButton);
        addToolbarWidget(selectedDeleteButton);
        String[] actions = {
                "New", "Duplicate", "Rename", "Delete",
                "Import", "Export", gridLabel(), "Reset", "Done"
        };
        int actionStartX = panelLeft + UiTheme.SPACE_2;
        int actionWidth = actionAreaWidth;
        int firstActionY = toolbarTop + UiTheme.SPACE_6 + UiTheme.SPACE_3;
        for (int start = 0, row = 0; start < actions.length; start += actionsPerRow, row++) {
            int end = Math.min(actions.length, start + actionsPerRow);
            addActionGroup(java.util.Arrays.copyOfRange(actions, start, end),
                    actionStartX, firstActionY + row * (UiTheme.SMALL_CONTROL_HEIGHT + UiTheme.SPACE_1),
                    actionWidth);
        }
        updateProfileActions();
        updateToolbarWidgetVisibility();
    }

    private void addActionGroup(String[] actions, int left, int top, int availableWidth) {
        int gap = UiTheme.SPACE_1;
        int buttonWidth = Math.max(1,
                (availableWidth - (actionsPerRow - 1) * gap) / actionsPerRow);
        int groupWidth = actions.length * buttonWidth + Math.max(0, actions.length - 1) * gap;
        int x = left + Math.max(0, (availableWidth - groupWidth) / 2);
        for (int index = 0; index < actions.length; index++) {
            String action = actions[index];
            int width = buttonWidth;
            if (action.equals("New") || action.equals("Duplicate")
                    || action.equals("Rename") || action.equals("Delete")) {
                addProfileAction(action, x, top, width);
            } else {
                addToolbarAction(action, x, top, width);
            }
            x += width + gap;
        }
    }

    private void addToolbarWidget(AbstractWidget widget) {
        addRenderableWidget(widget);
        toolbarWidgets.add(widget);
    }

    private void addProfileAction(String action, int x, int y, int width) {
        Button button = UiActionButtons.withIcon(Button.builder(
                        Component.literal(action), clicked -> {
                    switch (action) {
                        case "New" -> createProfile();
                        case "Duplicate" -> duplicateProfile();
                        case "Rename" -> renameProfile();
                        case "Delete" -> deleteProfile();
                        default -> throw new IllegalStateException("Unknown HUD profile action: " + action);
                    }
                })
                .bounds(x, y, width, UiTheme.SMALL_CONTROL_HEIGHT)
                .build(), profileActionIcon(action));
        if (action.equals("Rename")) {
            renameProfileButton = button;
        } else if (action.equals("Delete")) {
            deleteProfileButton = button;
        }
        addToolbarWidget(button);
        toolbarActionWidgets.add(button);
    }

    private void addToolbarAction(String action, int x, int y, int width) {
        Button button = UiActionButtons.withIcon(Button.builder(
                        Component.literal(action), clicked -> {
                    switch (action) {
                        case "Import" -> importProfile();
                        case "Export" -> exportProfile();
                        case "Grid: On", "Grid: Off" -> {
                            gridSnap = !gridSnap;
                            clicked.setMessage(Component.literal(gridLabel()));
                        }
                        case "Reset" -> resetLayout();
                        case "Done" -> onClose();
                        default -> throw new IllegalStateException("Unknown HUD editor action: " + action);
                    }
                })
                .bounds(x, y, width, UiTheme.SMALL_CONTROL_HEIGHT)
                .build(), toolbarActionIcon(action));
        addToolbarWidget(button);
        toolbarActionWidgets.add(button);
    }

    private static IconTexture.Icon profileActionIcon(String action) {
        return switch (action) {
            case "New" -> IconTexture.Icon.PLUS;
            case "Duplicate" -> IconTexture.Icon.COPY;
            case "Rename" -> IconTexture.Icon.EDIT;
            case "Delete" -> IconTexture.Icon.DELETE;
            default -> null;
        };
    }

    private static IconTexture.Icon toolbarActionIcon(String action) {
        return switch (action) {
            case "Import" -> IconTexture.Icon.UPLOAD;
            case "Export" -> IconTexture.Icon.DOWNLOAD;
            case "Reset" -> IconTexture.Icon.RESET;
            case "Done" -> IconTexture.Icon.CHECK;
            default -> null;
        };
    }

    private String gridLabel() {
        return "Grid: " + (gridSnap ? "On" : "Off");
    }

    private int findToolbarTop() {
        int top = UiTheme.SPACE_2;
        int bottom = Math.max(top, this.height - panelHeight - UiTheme.SPACE_2);
        boolean topAvailable = toolbarAreaIsClear(top);
        boolean bottomAvailable = bottom != top && toolbarAreaIsClear(bottom);
        toolbarDockAvailable = topAvailable || bottomAvailable;
        return topAvailable ? top : bottomAvailable ? bottom : top;
    }

    private boolean toolbarAreaIsClear(int top) {
        Minecraft client = Minecraft.getInstance();
        float globalScale = HudModule.apparentScale(client, preferences.globalHudScale().value().floatValue());
        int right = panelLeft + panelWidth;
        int bottom = top + panelHeight;
        for (HudModule module : hudModules) {
            if (!module.isEnabled()) {
                continue;
            }
            int moduleLeft = module.screenX(client, globalScale);
            int moduleTop = module.screenY(client, globalScale);
            int moduleRight = moduleLeft + module.renderedWidth(client, globalScale);
            int moduleBottom = moduleTop + module.renderedHeight(client, globalScale);
            if (panelLeft < moduleRight && right > moduleLeft && top < moduleBottom && bottom > moduleTop) {
                return false;
            }
        }
        return true;
    }

    private boolean toolbarVisible() {
        return dragging == null && resizing == null && !toolbarHidden
                && (toolbarDockAvailable || forceToolbarVisible);
    }

    private void updateToolbarWidgetVisibility() {
        boolean visible = toolbarVisible();
        for (AbstractWidget widget : toolbarWidgets) {
            widget.visible = visible;
        }
        if (profileDropdownOpen) {
            for (AbstractWidget widget : toolbarActionWidgets) {
                widget.visible = false;
            }
        }
    }

    private int profileDropdownTop(int rowCount) {
        int menuHeight = rowCount * UiTheme.CONTROL_HEIGHT;
        int below = profileButton.getY() + profileButton.getHeight() + UiTheme.SPACE_1;
        return below + menuHeight <= this.height - UiTheme.SPACE_2
                ? below
                : Math.max(UiTheme.SPACE_2, profileButton.getY() - menuHeight - UiTheme.SPACE_1);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        UiScreenTheme.applyBackground(graphics);
        float progress = entranceProgress();
        int fadeAlpha = Math.round((1.0F - progress) * 96);
        if (fadeAlpha > 0) {
            graphics.fill(0, 0, this.width, this.height, UiTheme.withAlpha(UiTheme.BG, fadeAlpha));
        }

        Minecraft client = Minecraft.getInstance();
        float globalScale = HudModule.apparentScale(client, preferences.globalHudScale().value().floatValue());
        if (client.player != null
                && dragging == null && resizing == null
                && HudLayoutResolver.resolveOverlaps(hudModules, client, globalScale)) {
            save.run();
        }
        clearDisabledSelection();
        if (dragging != null) {
            int guideX = dragging.screenX(client, globalScale);
            int guideY = dragging.screenY(client, globalScale);
            int guide = UiTheme.withAlpha(UiTheme.ACCENT, 72);
            graphics.fill(guideX, 0, guideX + 1, this.height, guide);
            graphics.fill(0, guideY, this.width, guideY + 1, guide);
        }
        for (HudModule module : hudModules) {
            if (!module.isEnabled()) {
                continue;
            }
            module.render(client, graphics, delta, globalScale);
            if (module == selected) {
                int left = module.screenX(client, globalScale);
                int top = module.screenY(client, globalScale);
                int right = left + module.renderedWidth(client, globalScale);
                int bottom = top + module.renderedHeight(client, globalScale);
                int highlightAlpha = UiTheme.currentTheme().designTokens().glass().highlightOpacity() * 255 / 100;
                graphics.fill(left, top, right, bottom, UiTheme.withAlpha(UiTheme.ACCENT, highlightAlpha));
                graphics.fill(left, top, right, top + 1, UiTheme.ACCENT);
                graphics.fill(left, bottom - 1, right, bottom, UiTheme.ACCENT);
                graphics.fill(left, top, left + 1, bottom, UiTheme.ACCENT);
                graphics.fill(right - 1, top, right, bottom, UiTheme.ACCENT);
                graphics.fill(right - HANDLE_SIZE, bottom - HANDLE_SIZE, right, bottom, UiTheme.ACCENT);
                int toolbarY = Math.max(UiTheme.SPACE_2, top - UiTheme.SMALL_CONTROL_HEIGHT - UiTheme.SPACE_1);
                int toolbarWidth = UiTheme.SMALL_CONTROL_HEIGHT * 4 + UiTheme.SPACE_1 * 3;
                int toolbarLeft = Math.max(UiTheme.SPACE_2, Math.min(this.width - toolbarWidth - UiTheme.SPACE_2,
                        left));
                for (int iconIndex = 0; iconIndex < 4; iconIndex++) {
                    int iconLeft = toolbarLeft + iconIndex * (UiTheme.SMALL_CONTROL_HEIGHT + UiTheme.SPACE_1);
                    UiShape.rounded(graphics, iconLeft, toolbarY,
                            iconLeft + UiTheme.SMALL_CONTROL_HEIGHT,
                            toolbarY + UiTheme.SMALL_CONTROL_HEIGHT,
                            UiTheme.PANEL, UiTheme.RADIUS_SMALL);
                }
            }
        }

        updateToolbarWidgetVisibility();
        float slideOffset = toolbarSlideOffset();
        int toolbarMouseY = Math.round(mouseY + slideOffset);
        graphics.pose().pushMatrix();
        graphics.pose().translate(0.0F, -slideOffset);
        if (toolbarVisible()) {
            graphics.fill(panelLeft, toolbarTop, panelLeft + panelWidth,
                    toolbarTop + panelHeight, UiTheme.BORDER);
            graphics.fill(panelLeft + 1, toolbarTop + 1,
                    panelLeft + panelWidth - 1, toolbarTop + panelHeight - 1, UiTheme.PANEL);
            graphics.drawString(this.font, UiTheme.text("HUD EDITOR"),
                    panelLeft + UiTheme.SPACE_2, toolbarTop + UiTheme.SPACE_1, UiTheme.TEXT);
            int hintX = panelLeft + this.font.width(UiTheme.text("HUD EDITOR")) + UiTheme.SPACE_3;
            graphics.drawString(this.font,
                    UiTheme.text(UiText.clamp(this.font,
                            "Drag / arrows nudge / Space hides / G grid / H toolbar",
                            Math.max(1, panelLeft + panelWidth - UiTheme.SPACE_2 - hintX))),
                    hintX, toolbarTop + UiTheme.SPACE_1, UiTheme.TEXT_SECONDARY);
            int sectionY = toolbarTop + 42;
            for (String section : new String[]{
                    "POSITION", "GUI SCALE", "BACKGROUND", "APPEARANCE", "VISIBILITY", "GENERAL"
            }) {
                graphics.drawString(this.font, UiTheme.text(section),
                        panelLeft + UiTheme.SPACE_2, sectionY, UiTheme.TEXT_MUTED, false);
                sectionY += UiTheme.SPACE_4 + UiTheme.SPACE_2;
            }
        }

        if (!statusMessage.isEmpty()) {
            graphics.drawCenteredString(this.font, UiTheme.text(UiText.clamp(
                            this.font, statusMessage, Math.max(1, this.width - UiTheme.SPACE_4))),
                    this.width / 2, this.height - UiTheme.SPACE_5, UiTheme.TEXT_SECONDARY);
        }
        super.render(graphics, mouseX, toolbarMouseY, delta);
        if (profileDropdownOpen && toolbarVisible()) {
            renderProfileDropdown(graphics, mouseX, toolbarMouseY);
        }
        graphics.pose().popMatrix();
    }

    private float entranceProgress() {
        if (UiTheme.REDUCE_MOTION) {
            return 1.0F;
        }
        float elapsed = (System.nanoTime() - openedAtNanos) / 180_000_000.0F;
        float progress = Math.max(0.0F, Math.min(1.0F, elapsed));
        return 1.0F - (float) Math.pow(1.0F - progress, 3.0);
    }

    private float toolbarSlideOffset() {
        return UiTheme.REDUCE_MOTION ? 0.0F : (1.0F - entranceProgress()) * 8.0F;
    }

    private void renderProfileDropdown(GuiGraphics graphics, int mouseX, int mouseY) {
        List<String> names = profiles.profileNames();
        int rowHeight = UiTheme.CONTROL_HEIGHT;
        int visibleRows = Math.min(names.size(), Math.max(1, (this.height - 16) / rowHeight));
        int left = profileButton.getX();
        int top = profileDropdownTop(visibleRows);
        int width = profileButton.getWidth();
        UiShape.rounded(graphics, left, top, left + width, top + visibleRows * rowHeight,
                UiTheme.BORDER, UiTheme.RADIUS_SMALL);
        UiShape.rounded(graphics, left + 1, top + 1, left + width - 1,
                top + visibleRows * rowHeight - 1, UiTheme.PANEL, Math.max(0, UiTheme.RADIUS_SMALL - 1));
        for (int index = 0; index < visibleRows; index++) {
            String name = names.get(index);
            int rowTop = top + index * rowHeight;
            boolean active = name.equals(profiles.activeProfile());
            if (active || (mouseX >= left && mouseX < left + width
                    && mouseY >= rowTop && mouseY < rowTop + rowHeight)) {
                graphics.fill(left + 1, rowTop, left + width - 1, rowTop + rowHeight,
                        active ? UiTheme.CARD_HOVER : UiTheme.CARD);
            }
            String label = (active ? "> " : "  ") + UiText.clamp(this.font, name, width - 28);
            graphics.drawString(this.font, UiTheme.text(label),
                    left + UiTheme.SPACE_2, rowTop + UiTheme.SPACE_2, active ? UiTheme.ACCENT : UiTheme.TEXT);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double toolbarY = event.y() + toolbarSlideOffset();
        MouseButtonEvent toolbarEvent = new MouseButtonEvent(event.x(), toolbarY, event.buttonInfo());
        if (profileDropdownOpen && toolbarVisible()) {
            List<String> names = profiles.profileNames();
            int rowHeight = UiTheme.CONTROL_HEIGHT;
            int visibleRows = Math.min(names.size(), Math.max(1, (this.height - 16) / rowHeight));
            int left = profileButton.getX();
            int top = profileDropdownTop(visibleRows);
            int right = left + profileButton.getWidth();
            int bottom = top + visibleRows * rowHeight;
            if (event.button() == 0 && event.x() >= left && event.x() < right
                    && toolbarY >= top && toolbarY < bottom) {
                int index = (int) ((toolbarY - top) / rowHeight);
                selectProfile(names.get(index));
                return true;
            }
            if (event.x() >= profileButton.getX() && event.x() < profileButton.getX() + profileButton.getWidth()
                    && toolbarY >= profileButton.getY()
                    && toolbarY < profileButton.getY() + profileButton.getHeight()) {
                return super.mouseClicked(toolbarEvent, doubleClick);
            }
            profileDropdownOpen = false;
            updateToolbarWidgetVisibility();
        }
        if (super.mouseClicked(toolbarEvent, doubleClick)) {
            return true;
        }
        if (event.button() != 0) {
            return false;
        }
        Minecraft client = Minecraft.getInstance();
        float globalScale = HudModule.apparentScale(client, preferences.globalHudScale().value().floatValue());
        for (int index = hudModules.size() - 1; index >= 0; index--) {
            HudModule module = hudModules.get(index);
            if (!module.isEnabled()) {
                continue;
            }
            int left = module.screenX(client, globalScale);
            int top = module.screenY(client, globalScale);
            int right = left + module.renderedWidth(client, globalScale);
            int bottom = top + module.renderedHeight(client, globalScale);
            if (event.x() >= right - HANDLE_SIZE && event.x() <= right + 2
                    && event.y() >= bottom - HANDLE_SIZE && event.y() <= bottom + 2) {
                if (lockedModules.contains(module.id())) {
                    statusMessage = module.name() + " is locked.";
                    selected = module;
                    return true;
                }
                selected = module;
                resizing = module;
                resizeStartX = event.x();
                resizeStartY = event.y();
                resizeStartScale = module.scale();
                resizeStartWidth = Math.max(1, right - left);
                resizeStartHeight = Math.max(1, bottom - top);
                return true;
            }
            if (module.contains(client, event.x(), event.y(), globalScale)) {
                if (lockedModules.contains(module.id())) {
                    statusMessage = module.name() + " is locked.";
                    selected = module;
                    return true;
                }
                selected = module;
                dragging = module;
                dragOffsetX = event.x() - left;
                dragOffsetY = event.y() - top;
                return true;
            }
        }
        selected = null;
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
        if (event.button() != 0 || (dragging == null && resizing == null)) {
            return super.mouseDragged(
                    new MouseButtonEvent(event.x(), event.y() + toolbarSlideOffset(), event.buttonInfo()),
                    deltaX,
                    deltaY
            );
        }
        if ((dragging != null && lockedModules.contains(dragging.id()))
                || (resizing != null && lockedModules.contains(resizing.id()))) {
            statusMessage = "This HUD element is locked.";
            return true;
        }
        Minecraft client = Minecraft.getInstance();
        float globalScale = HudModule.apparentScale(client, preferences.globalHudScale().value().floatValue());
        if (resizing != null) {
            double change = (event.x() - resizeStartX + event.y() - resizeStartY)
                    / (resizeStartWidth + (double) resizeStartHeight);
            resizing.setScale(Math.clamp(resizeStartScale * (1.0f + (float) change), 0.5f, 2.0f));
            pendingLayoutChanges = true;
            return true;
        }

        int elementWidth = dragging.renderedWidth(client, globalScale);
        int elementHeight = dragging.renderedHeight(client, globalScale);
        int maxX = Math.max(0, this.width - elementWidth);
        int maxY = Math.max(0, this.height - elementHeight);
        int nextX = (int) Math.round(event.x() - dragOffsetX);
        int nextY = (int) Math.round(event.y() - dragOffsetY);
        if (gridSnap) {
            nextX = Math.round(nextX / (float) GRID_SIZE) * GRID_SIZE;
            nextY = Math.round(nextY / (float) GRID_SIZE) * GRID_SIZE;
        }
        nextX = snap(nextX, elementWidth, maxX, true, dragging, client, globalScale);
        nextY = snap(nextY, elementHeight, maxY, false, dragging, client, globalScale);
        dragging.moveToScreen(nextX, nextY, client, globalScale);
        pendingLayoutChanges = true;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (pendingLayoutChanges) {
            save.run();
            pendingLayoutChanges = false;
        }
        dragging = null;
        resizing = null;
        toolbarTop = findToolbarTop();
        updateToolbarWidgetVisibility();
        return super.mouseReleased(
                new MouseButtonEvent(event.x(), event.y() + toolbarSlideOffset(), event.buttonInfo()));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        double toolbarY = mouseY + toolbarSlideOffset();
        if (profileDropdownOpen && toolbarVisible()) {
            int rowHeight = UiTheme.CONTROL_HEIGHT;
            int visibleRows = Math.min(profiles.profileNames().size(), Math.max(1, (this.height - 16) / rowHeight));
            int left = profileButton.getX();
            int top = profileDropdownTop(visibleRows);
            int right = left + profileButton.getWidth();
            int bottom = top + visibleRows * rowHeight;
            if (mouseX >= left && mouseX < right && toolbarY >= top && toolbarY < bottom) {
                return true;
            }
        }
        Minecraft client = Minecraft.getInstance();
        float globalScale = HudModule.apparentScale(client, preferences.globalHudScale().value().floatValue());
        for (HudModule module : hudModules) {
            if (!module.isEnabled()) {
                continue;
            }
            if (module.contains(client, mouseX, mouseY, globalScale)) {
                selected = module;
                float nextScale = module.scale() + (verticalAmount > 0 ? 0.1f : -0.1f);
                module.setScale(Math.clamp(nextScale, 0.5f, 2.0f));
                save.run();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, toolbarY, horizontalAmount, verticalAmount);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(mouseX, mouseY + toolbarSlideOffset());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (profileDropdownOpen && event.key() == GLFW.GLFW_KEY_ESCAPE) {
            profileDropdownOpen = false;
            updateToolbarWidgetVisibility();
            return true;
        }
        if (super.keyPressed(event)) {
            return true;
        }
        if (getFocused() instanceof EditBox) {
            return false;
        }
        clearDisabledSelection();
        if (event.key() == GLFW.GLFW_KEY_G) {
            gridSnap = !gridSnap;
            rebuildWidgets();
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_H) {
            if (toolbarDockAvailable) {
                toolbarHidden = !toolbarHidden;
            } else {
                forceToolbarVisible = !forceToolbarVisible;
            }
            profileDropdownOpen = false;
            updateToolbarWidgetVisibility();
            return true;
        }
        if (selected == null) {
            return false;
        }
        if (event.key() == GLFW.GLFW_KEY_SPACE) {
            toggleSelected();
            return true;
        }
        int nudge = 1;
        int deltaX = event.key() == GLFW.GLFW_KEY_LEFT ? -nudge
                : event.key() == GLFW.GLFW_KEY_RIGHT ? nudge : 0;
        int deltaY = event.key() == GLFW.GLFW_KEY_UP ? -nudge
                : event.key() == GLFW.GLFW_KEY_DOWN ? nudge : 0;
        if (deltaX != 0 || deltaY != 0) {
            Minecraft client = Minecraft.getInstance();
            float globalScale = HudModule.apparentScale(
                    client, preferences.globalHudScale().value().floatValue());
            selected.moveToScreen(
                    selected.screenX(client, globalScale) + deltaX,
                    selected.screenY(client, globalScale) + deltaY,
                    client,
                    globalScale
            );
            save.run();
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        preferences.hudEditMode().setValue(false);
        save.run();
        Minecraft.getInstance().setScreen(parent);
    }

    private void selectProfile(String name) {
        profiles.select(name);
        profileName.setValue(name);
        profileButton.setMessage(profileLabel());
        profileDropdownOpen = false;
        statusMessage = "Selected " + name;
        save.run();
        updateToolbarWidgetVisibility();
    }

    private void createProfile() {
        runProfileAction(() -> profiles.create(profileName.getValue()));
    }

    private void duplicateProfile() {
        runProfileAction(() -> profiles.duplicate(profiles.activeProfile(), profileName.getValue()));
    }

    private void renameProfile() {
        runProfileAction(() -> profiles.rename(profiles.activeProfile(), profileName.getValue()));
    }

    private void deleteProfile() {
        runProfileAction(() -> profiles.delete(profiles.activeProfile()));
    }

    private void runProfileAction(Runnable action) {
        try {
            action.run();
            profileName.setValue(profiles.activeProfile());
            profileButton.setMessage(profileLabel());
            statusMessage = "Active profile: " + profiles.activeProfile();
            save.run();
            updateProfileActions();
        } catch (IllegalArgumentException error) {
            statusMessage = error.getMessage();
        }
    }

    private void importProfile() {
        try {
            String imported = profiles.importProfile(Minecraft.getInstance().keyboardHandler.getClipboard());
            profileName.setValue(imported);
            profileButton.setMessage(profileLabel());
            statusMessage = "Imported " + imported;
            save.run();
            updateProfileActions();
        } catch (IllegalArgumentException error) {
            statusMessage = error.getMessage();
        }
    }

    private void exportProfile() {
        Minecraft.getInstance().keyboardHandler.setClipboard(profiles.exportProfile(profiles.activeProfile()));
        statusMessage = "Copied profile JSON to clipboard.";
    }

    private void resetLayout() {
        for (HudModule module : hudModules) {
            module.setAnchor(HudModule.Anchor.TOP_LEFT);
            module.setNormalizedLayout(0.01F, 0.01F, 1.0F);
        }
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) {
            HudLayoutResolver.resolveOverlaps(
                    hudModules, client,
                    HudModule.apparentScale(client, preferences.globalHudScale().value().floatValue()));
        }
        statusMessage = "HUD positions, anchors, and scales reset.";
        save.run();
    }

    private void toggleSelectedLock() {
        if (selected == null) {
            statusMessage = "Select a HUD element first.";
            return;
        }
        if (lockedModules.remove(selected.id())) {
            statusMessage = selected.name() + " unlocked.";
        } else {
            lockedModules.add(selected.id());
            statusMessage = selected.name() + " locked.";
        }
        save.run();
    }

    private void toggleSelected() {
        if (selected == null) {
            return;
        }
        try {
            selected.setEnabled(!selected.isEnabled());
            statusMessage = selected.name() + (selected.isEnabled() ? " shown." : " hidden.");
            if (!selected.isEnabled()) {
                clearDisabledSelection();
            }
            save.run();
        } catch (IllegalStateException error) {
            statusMessage = error.getMessage();
        }
    }

    private void clearDisabledSelection() {
        if (selected != null && !selected.isEnabled()) {
            selected = null;
            dragging = null;
            resizing = null;
        }
    }

    private void updateProfileActions() {
        boolean builtIn = List.of("Default", "PvP", "Minimal").stream()
                .anyMatch(name -> name.equalsIgnoreCase(profiles.activeProfile()));
        if (renameProfileButton != null) {
            renameProfileButton.active = !builtIn;
        }
        if (deleteProfileButton != null) {
            deleteProfileButton.active = !builtIn;
        }
    }

    private Component profileLabel() {
        int labelWidth = Math.max(1, profileButtonWidth - this.font.width("Profile: "));
        return Component.literal("Profile: " + UiText.clamp(this.font, profiles.activeProfile(), labelWidth));
    }

    private int snap(
            int position,
            int elementSize,
            int maxPosition,
            boolean horizontal,
            HudModule moving,
            Minecraft client,
            float globalScale
    ) {
        int best = Math.clamp(position, 0, maxPosition);
        int bestDistance = SNAP_DISTANCE + 1;
        int screenExtent = horizontal
                ? client.getWindow().getGuiScaledWidth()
                : client.getWindow().getGuiScaledHeight();
        int[] snapCandidates = {0, maxPosition, Math.max(0, (screenExtent - elementSize) / 2)};
        for (int candidate : snapCandidates) {
            int distance = Math.abs(position - candidate);
            if (distance <= SNAP_DISTANCE && distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        for (HudModule other : hudModules) {
            if (!other.isEnabled() || other == moving) {
                continue;
            }
            int otherPosition = horizontal ? other.screenX(client, globalScale) : other.screenY(client, globalScale);
            int otherSize = horizontal
                    ? other.renderedWidth(client, globalScale)
                    : other.renderedHeight(client, globalScale);
            int[] candidates = {
                    otherPosition,
                    otherPosition + otherSize - elementSize,
                    otherPosition + otherSize,
                    otherPosition - elementSize,
                    otherPosition + (otherSize - elementSize) / 2
            };
            for (int candidate : candidates) {
                int bounded = Math.clamp(candidate, 0, maxPosition);
                int distance = Math.abs(position - bounded);
                if (distance <= SNAP_DISTANCE && distance < bestDistance) {
                    best = bounded;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }
}
