package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleKeybind;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.modules.utility.ResourcePackQuickSwitcherModule;
import com.tanlauncher.tansclient.setting.OptionSection;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.Setting;
import com.tanlauncher.tansclient.setting.StringListSetting;
import com.tanlauncher.tansclient.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class ModuleOptionsScreen extends Screen {
    private static final int ROW_HEIGHT = 18;
    private static final int ROW_GAP = 3;
    private static final int SECTION_HEADER_HEIGHT = 20;

    private final Screen parent;
    private final Module module;
    private final Runnable save;
    private final List<SettingWidgets> settingWidgets = new ArrayList<>();
    private final List<SettingWidgets> visibleSettingWidgets = new ArrayList<>();
    private List<String> moduleDescriptionLines = List.of();
    private String errorMessage = "";
    private String searchQuery = "";
    private int scrollPixels;
    private int panelLeft;
    private int panelWidth;
    private int cardWidth;
    private int viewportTop;
    private int viewportBottom;
    private int contentHeight;
    private int sidebarWidth;
    private int searchTop;
    private int hudScaleTop;
    private int hudScaleTrackLeft;
    private int hudScaleTrackRight;
    private Button hudVisibilityButton;
    private Button designerButton;
    private HtrIconButton resetAllButton;
    private Button backButton;
    private EditBox searchBox;
    private NumberSetting draggingSliderSetting;
    private Button sidebarExport;
    private Button sidebarImport;
    private boolean draggingHudScale;
    private boolean sliderChanged;
    private boolean draggingScrollbar;
    private ModuleKeybind awaitingKeybind;
    private final Map<OptionSection, Boolean> collapsedSections = new EnumMap<>(OptionSection.class);
    private final Map<OptionSection, SectionWidgets> sectionControls = new EnumMap<>(OptionSection.class);
    private final long openedAtNanos = System.nanoTime();

    public ModuleOptionsScreen(Screen parent, Module module, Runnable save) {
        super(UiTheme.text(module.name() + " options"));
        this.parent = parent;
        this.module = Objects.requireNonNull(module, "module");
        this.save = Objects.requireNonNull(save, "save");
    }

    static boolean hasHudControls(Module module) {
        return module instanceof HudModule;
    }

    @Override
    protected void init() {
        UiMetrics.setMenuViewport(this);
        settingWidgets.clear();
        visibleSettingWidgets.clear();
        sectionControls.clear();
        sidebarWidth = (int) Math.round(this.width * 0.21);
        panelLeft = 4 + sidebarWidth + HtrMenuSpacing.MD;
        panelWidth = this.width - panelLeft - 8;
        int descriptionWidth = panelWidth - (hasHudControls(module) ? 84 : 28);
        moduleDescriptionLines = UiText.wrap(this.font, module.description(), descriptionWidth, 1);
        cardWidth = panelWidth;
        collapsedSections.putIfAbsent(OptionSection.HUD, true);

        int tabGap = HtrMenuSpacing.XS;
        int closeWidth = 24;
        boolean inGame = Minecraft.getInstance().player != null;
        int toastReserve = inGame ? 300 : 0;
        int tabsEnd = this.width - closeWidth - HtrMenuSpacing.SM - toastReserve;
        int tabsStart = panelLeft;
        int tabWidth = Math.max(1,
                (tabsEnd - tabsStart - tabGap * 4) / ModuleMenuScreen.Tab.values().length);
        int tabsLeft = tabsStart;
        for (int index = 0; index < ModuleMenuScreen.Tab.values().length; index++) {
            ModuleMenuScreen.Tab tab = ModuleMenuScreen.Tab.values()[index];
            ModuleMenuScreen.MenuChipButton tabButton = new ModuleMenuScreen.MenuChipButton(
                    tabsLeft + index * (tabWidth + tabGap), 9, tabWidth, UiButtonRenderer.SMALL_BUTTON_HEIGHT,
                    UiTheme.text(ModuleMenuScreen.tabDisplayTitle(tab, tabWidth)),
                    button -> navigateToTab(tab),
                    () -> tab == ModuleMenuScreen.Tab.MODS, tab.icon());
            tabButton.setTooltip(Tooltip.create(UiTheme.text(tab.title())));
            addRenderableWidget(tabButton);
        }
        HtrIconButton closeButton = new HtrIconButton(
                inGame
                        ? Math.max(8, panelLeft - closeWidth - HtrMenuSpacing.XS)
                        : this.width - closeWidth - HtrMenuSpacing.SM,
                9, closeWidth,
                UiTheme.text("Close"), IconTexture.Icon.CLOSE, button -> onClose());
        closeButton.setTooltip(Tooltip.create(UiTheme.text("Close")));
        addRenderableWidget(closeButton);

        backButton = new BackButton(button -> onClose());
        backButton.setPosition(panelLeft, 42);
        addRenderableWidget(backButton);
        boolean hudModule = hasHudControls(module);
        int resetX = panelLeft + panelWidth - 18;
        resetAllButton = new HtrIconButton(
                resetX, 41, 16, UiTheme.text("Reset module options"),
                IconTexture.Icon.RESET, button -> resetModuleOptions());
        resetAllButton.setTooltip(Tooltip.create(UiTheme.text("Reset this module's options")));
        addRenderableWidget(resetAllButton);
        int designerWidth = hudModule ? 70 : 0;
        int moveX = resetX - designerWidth - HtrMenuSpacing.XS;
        if (hudModule) {
            int settingsWidth = 62;
            int settingsX = moveX - settingsWidth - HtrMenuSpacing.XS;
            ModuleMenuScreen.MenuChipButton settingsButton = new ModuleMenuScreen.MenuChipButton(
                    settingsX, 41, settingsWidth, 18, UiTheme.text("SETTINGS"),
                    button -> {}, () -> true, null);
            designerButton = Button.builder(UiTheme.text("DESIGNER"), button ->
                            Minecraft.getInstance().setScreen(new HudEditorScreen(
                                    this, TansClient.modules(), TansClient.preferences(), save,
                                    TansClient.hudProfiles())))
                    .bounds(moveX, 41, designerWidth, 18)
                    .tooltip(Tooltip.create(UiTheme.text("Open the HUD designer for this element.")))
                    .build();
            addRenderableWidget(settingsButton);
            addRenderableWidget(designerButton);
            hudVisibilityButton = Button.builder(UiTheme.text(module.isEnabled() ? "ON" : "OFF"), button -> {
                        try {
                            module.setEnabled(!module.isEnabled());
                            updateHudVisibilityLabel();
                            save.run();
                        } catch (IllegalStateException error) {
                            errorMessage = error.getMessage();
                        }
                    })
                    .bounds(panelLeft + panelWidth - 38, 90, 34, 14)
                    .tooltip(Tooltip.create(UiTheme.text("Show this HUD element")))
                    .build();
            addRenderableWidget(hudVisibilityButton);
            hudScaleTop = 104;
            hudScaleTrackLeft = panelLeft + 82;
            hudScaleTrackRight = panelLeft + panelWidth - 48;
        }
        int searchWidth = Math.min(104, Math.max(78, panelWidth / 3));
        int searchRight = (hudModule
                ? moveX - 62 - HtrMenuSpacing.XS
                : resetX) - HtrMenuSpacing.XS;
        searchTop = 42;
        searchBox = new EditBox(this.font, searchRight - searchWidth + 14, searchTop,
                searchWidth - 14, 16, UiTheme.text("Search settings"));
        searchBox.setHint(UiTheme.text("Search settings"));
        searchBox.setValue(searchQuery);
        searchBox.setResponder(value -> {
            searchQuery = value;
            scrollPixels = 0;
            rebuildFilteredSettings();
            updateSettingLayout();
        });
        addRenderableWidget(searchBox);
        int configButtonHeight = UiTheme.SMALL_CONTROL_HEIGHT;
        int configButtonGap = HtrMenuSpacing.XS;
        int configButtonWidth = Math.max(1,
                Math.min(120, (panelWidth - 16 - configButtonGap) / 2));
        int configButtonY = this.height - 68;
        sidebarExport = UiActionButtons.withIcon(Button.builder(UiTheme.text("EXPORT CONFIG"), button -> {
                    try {
                        errorMessage = "Exported " + TansClient.exportModuleConfig().getFileName();
                    } catch (java.io.IOException error) {
                        errorMessage = "Could not export config: " + error.getMessage();
                    }
                })
                .bounds(panelLeft + 8, configButtonY,
                        configButtonWidth, configButtonHeight)
                .build(), IconTexture.Icon.DOWNLOAD);
        sidebarImport = UiActionButtons.withIcon(Button.builder(UiTheme.text("IMPORT CONFIG"), button -> {
                    try {
                        TansClient.importExportedModuleConfig();
                        errorMessage = "Imported module configuration.";
                    } catch (java.io.IOException error) {
                        errorMessage = "Could not import config: " + error.getMessage();
                    }
                })
                .bounds(panelLeft + 8 + configButtonWidth + configButtonGap, configButtonY,
                        configButtonWidth, configButtonHeight)
                .build(), IconTexture.Icon.UPLOAD);
        addRenderableWidget(sidebarExport);
        addRenderableWidget(sidebarImport);
        if (module.id().equals("waypoints")) {
            addRenderableWidget(UiActionButtons.withIcon(Button.builder(UiTheme.text("MANAGE WAYPOINTS"), button -> {
                        if (parent instanceof ModuleMenuScreen menu) {
                            menu.showTab(ModuleMenuScreen.Tab.WAYPOINTS);
                        } else {
                            Minecraft.getInstance().setScreen(
                                    new ModuleMenuScreen(this, TansClient.modules(), save));
                        }
                    })
                    .bounds(panelLeft + panelWidth - 144, 80, 132, configButtonHeight)
                    .tooltip(Tooltip.create(UiTheme.text("Open the waypoint list and management tools.")))
                    .build(), IconTexture.Icon.WAYPOINT));
        }
        if (module instanceof ResourcePackQuickSwitcherModule) {
            addRenderableWidget(UiActionButtons.withIcon(
                    Button.builder(UiTheme.text("OPEN PACK SWITCHER"), button ->
                                    ResourcePackQuickSwitcherModule.open(this))
                            .bounds(panelLeft + panelWidth - 144, 80, 132, configButtonHeight)
                            .tooltip(Tooltip.create(UiTheme.text(
                                    "Search, reorder, and apply installed resource packs.")))
                            .build(),
                    IconTexture.Icon.MODULES
            ));
        }

        viewportTop = hudModule
                ? Math.max(138, hudScaleTop + 24)
                : Math.max(120, 96 + moduleDescriptionLines.size() * (this.font.lineHeight + 2) + 4);
        viewportBottom = this.height - 74;

        for (Setting<?> setting : module.settings()) {
            if (hasHudControls(module) || setting.section() != OptionSection.HUD) {
                settingWidgets.add(createSettingWidgets(setting));
            }
        }
        for (ModuleKeybind keybind : module.keybinds()) {
            settingWidgets.add(createKeybindWidgets(keybind));
        }
        for (OptionSection section : OptionSection.values()) {
            if (settingWidgets.stream().noneMatch(row -> row.section() == section)) {
                continue;
            }
            Button header = Button.builder(sectionLabel(section), button -> {
                        collapsedSections.put(section, !collapsedSections.getOrDefault(section, false));
                        updateSectionLabel(section);
                        updateSettingLayout();
                    })
                    .bounds(0, 0, 1, SECTION_HEADER_HEIGHT)
                    .build();
            Button sectionReset = new HtrIconButton(
                    0, 0, 16, UiTheme.text("Reset this section"),
                    IconTexture.Icon.RESET, button -> resetSection(section));
            sectionReset.setTooltip(Tooltip.create(UiTheme.text("Reset this section")));
            sectionControls.put(section, new SectionWidgets(header, sectionReset));
            addRenderableWidget(header);
            addRenderableWidget(sectionReset);
        }

        rebuildFilteredSettings();
        updateSettingLayout();
        updateControlLabels();
    }

    private void resetModuleOptions() {
        module.resetOptions();
        for (ModuleKeybind keybind : module.keybinds()) {
            keybind.reset();
        }
        if (module instanceof HudModule hudModule) {
            hudModule.setScale(1.0f);
        }
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        awaitingKeybind = null;
        errorMessage = "";
        refreshEditors();
        rebuildFilteredSettings();
        updateControlLabels();
        updateSettingLayout();
        save.run();
    }

    private SettingWidgets createSettingWidgets(Setting<?> setting) {
        List<AbstractWidget> widgets = new ArrayList<>();
        if (setting instanceof BooleanSetting booleanSetting) {
            Button toggle = new SettingToggleButton(booleanSetting, button -> {
                        booleanSetting.setValue(!booleanSetting.value());
                        updateControlLabels();
                        rebuildFilteredSettings();
                        updateSettingLayout();
                        save.run();
                    });
            widgets.add(toggle);
            addRenderableWidget(toggle);
        } else if (setting instanceof NumberSetting numberSetting) {
            widgets.add(createOptionReset(setting));
        } else if (setting instanceof EnumSetting<?> enumSetting) {
            Button previous = new HtrIconButton(0, 0, 14, UiTheme.text("Previous option"),
                    IconTexture.Icon.CHEVRON_LEFT, button -> {
                        previousEnumValue(enumSetting);
                        updateControlLabels();
                        rebuildFilteredSettings();
                        updateSettingLayout();
                        save.run();
                    });
            Button value = Button.builder(Component.empty(), button -> {})
                    .bounds(0, 0, 80, 14)
                    .build();
            Button next = new HtrIconButton(0, 0, 14, UiTheme.text("Next option"),
                    IconTexture.Icon.CHEVRON_RIGHT, button -> {
                        nextEnumValue(enumSetting);
                        updateControlLabels();
                        rebuildFilteredSettings();
                        updateSettingLayout();
                        save.run();
                    });
            widgets.add(previous);
            widgets.add(value);
            widgets.add(next);
            addRenderableWidget(previous);
            addRenderableWidget(value);
            addRenderableWidget(next);
        } else if (setting instanceof ColorSetting colorSetting) {
            Button color = Button.builder(Component.empty(), button -> {
                        Minecraft.getInstance().setScreen(new ColorPickerScreen(this, colorSetting, () -> {
                            updateControlLabels();
                            rebuildFilteredSettings();
                            updateSettingLayout();
                            save.run();
                        }));
                    })
                    .bounds(0, 0, 82, 14)
                    .build();
            EditBox hex = new EditBox(this.font, 0, 0, 76, 14, UiTheme.text("Hex color"));
            hex.setMaxLength(9);
            hex.setValue(String.format(Locale.ROOT, "#%08X", colorSetting.value()));
            Button apply = Button.builder(UiTheme.text("OK"), button -> {
                        try {
                            String value = hex.getValue().trim();
                            if (value.startsWith("#")) {
                                value = value.substring(1);
                            }
                            if (value.length() == 6) {
                                value = "FF" + value;
                            }
                            if (value.length() != 8) {
                                throw new IllegalArgumentException("Expected 6 or 8 hex digits.");
                            }
                            colorSetting.setValue((int) Long.parseLong(value, 16));
                            errorMessage = "";
                            updateControlLabels();
                            save.run();
                        } catch (IllegalArgumentException error) {
                            errorMessage = "Enter a valid 8-digit hex color.";
                        }
                    })
                    .bounds(0, 0, 34, 14)
                    .build();
            Button favorite = new ColorFavoriteButton(colorSetting, button -> {
                TansClient.preferences().toggleColorFavorite(colorSetting.value());
                save.run();
                updateControlLabels();
            });
            favorite.setTooltip(Tooltip.create(UiTheme.text("Save this color to favorites")));
            widgets.add(color);
            widgets.add(hex);
            widgets.add(apply);
            widgets.add(favorite);
            addRenderableWidget(color);
            addRenderableWidget(hex);
            addRenderableWidget(apply);
            addRenderableWidget(favorite);
        } else if (setting instanceof StringSetting stringSetting) {
            EditBox editBox = new EditBox(this.font, 0, 0, Math.max(72, cardWidth - 104), 14,
                    UiTheme.text(stringSetting.label()));
            editBox.setMaxLength(stringSetting.maximumLength());
            editBox.setValue(stringSetting.value());
            Button apply = Button.builder(UiTheme.text("OK"), button -> {
                        try {
                            stringSetting.setValue(editBox.getValue());
                            errorMessage = "";
                            rebuildFilteredSettings();
                            updateSettingLayout();
                            save.run();
                        } catch (IllegalArgumentException error) {
                            errorMessage = error.getMessage();
                        }
                    })
                    .bounds(0, 0, 42, 14)
                    .build();
            widgets.add(editBox);
            widgets.add(apply);
            addRenderableWidget(editBox);
            addRenderableWidget(apply);
        } else if (setting instanceof StringListSetting listSetting) {
            EditBox editBox = new EditBox(this.font, 0, 0, Math.max(72, cardWidth - 104), 14,
                    UiTheme.text(listSetting.label()));
            editBox.setMaxLength(512);
            editBox.setValue(String.join(", ", listSetting.value()));
            Button apply = Button.builder(UiTheme.text("OK"), button -> {
                        try {
                            listSetting.setValue(parseList(editBox.getValue()));
                            errorMessage = "";
                            rebuildFilteredSettings();
                            updateSettingLayout();
                            save.run();
                        } catch (IllegalArgumentException error) {
                            errorMessage = error.getMessage();
                        }
                    })
                    .bounds(0, 0, 42, 14)
                    .build();
            widgets.add(editBox);
            widgets.add(apply);
            addRenderableWidget(editBox);
            addRenderableWidget(apply);
        }
        if (!(setting instanceof NumberSetting)) {
            widgets.add(createOptionReset(setting));
        }
        return new SettingWidgets(setting, null, setting.section(), widgets);
    }

    private Button createOptionReset(Setting<?> setting) {
        Button reset = new HtrIconButton(
                0, 0, 14, UiTheme.text("Reset " + setting.label()),
                IconTexture.Icon.RESET, button -> resetSetting(setting, List.of()));
        reset.setTooltip(Tooltip.create(UiTheme.text("Reset " + setting.label())));
        reset.visible = !setting.isDefault();
        addRenderableWidget(reset);
        return reset;
    }

    private SettingWidgets createKeybindWidgets(ModuleKeybind keybind) {
        List<AbstractWidget> widgets = new ArrayList<>();
        Button capture = Button.builder(keyText(keybind), button -> {
                    awaitingKeybind = keybind;
                    refreshKeybindControls();
                })
                .bounds(0, 0, 110, 20)
                .build();
        widgets.add(capture);
        addRenderableWidget(capture);
        Button reset = new HtrIconButton(0, 0, 14, UiTheme.text("Reset " + keybind.label()),
                IconTexture.Icon.RESET, button -> {
                    keybind.reset();
                    KeyMapping.resetMapping();
                    Minecraft.getInstance().options.save();
                    awaitingKeybind = null;
                    refreshKeybindControls();
                    save.run();
                });
        reset.visible = !isDefaultKeybind(keybind);
        widgets.add(reset);
        addRenderableWidget(reset);
        return new SettingWidgets(null, keybind, OptionSection.KEYBINDS, widgets);
    }

    private void updateSettingLayout() {
        contentHeight = calculateContentHeight();
        int maximumScroll = Math.max(0, contentHeight - (viewportBottom - viewportTop));
        scrollPixels = Math.max(0, Math.min(scrollPixels, maximumScroll));
        for (SettingWidgets row : settingWidgets) {
            row.setLayoutVisible(false);
            for (AbstractWidget widget : row.widgets()) {
                widget.visible = false;
            }
        }
        int contentY = viewportTop;
        for (OptionSection section : OptionSection.values()) {
            List<SettingWidgets> sectionRows = visibleSettingWidgets.stream()
                    .filter(row -> row.section() == section)
                    .toList();
            SectionWidgets controls = sectionControls.get(section);
            if (controls == null) {
                continue;
            }
            if (sectionRows.isEmpty()) {
                controls.header().visible = false;
                controls.reset().visible = false;
                continue;
            }
            int headerY = contentY - scrollPixels;
            controls.header().setPosition(panelLeft, headerY);
            int headerWidth = Math.max(1, Math.min(160, panelWidth - 22));
            controls.header().setWidth(headerWidth);
            controls.header().setHeight(SECTION_HEADER_HEIGHT);
            controls.reset().setPosition(panelLeft + headerWidth + 4, headerY);
            controls.reset().setHeight(SECTION_HEADER_HEIGHT);
            controls.header().visible = headerY >= viewportTop
                    && headerY + SECTION_HEADER_HEIGHT <= viewportBottom;
            controls.reset().visible = controls.header().visible;
            updateSectionLabel(section);
            contentY += SECTION_HEADER_HEIGHT + HtrMenuSpacing.XS;
            if (collapsedSections.getOrDefault(section, false)) {
                contentY += HtrMenuSpacing.SM;
                continue;
            }

            int visualRow = 0;
            for (int index = 0; index < sectionRows.size();) {
                SettingWidgets row = sectionRows.get(index);
                boolean toggle = row.setting() instanceof BooleanSetting;
                int rowLeft = panelLeft + HtrMenuSpacing.SM;
                int availableWidth = panelWidth - HtrMenuSpacing.LG;
                int rowWidth = availableWidth;
                if (toggle) {
                    rowWidth = Math.max(1, (availableWidth - ROW_GAP) / 2);
                }
                int top = contentY + visualRow * (ROW_HEIGHT + ROW_GAP) - scrollPixels;
                layoutOptionRow(row, rowLeft, top, rowWidth);
                boolean visible = top >= viewportTop && top + ROW_HEIGHT <= viewportBottom;
                setRowWidgetsVisible(row, visible);
                if (visible) {
                    positionControl(row, rowLeft, top, rowWidth);
                }
                index++;
                if (toggle && index < sectionRows.size()
                        && sectionRows.get(index).setting() instanceof BooleanSetting) {
                    SettingWidgets second = sectionRows.get(index);
                    int secondLeft = rowLeft + rowWidth + ROW_GAP;
                    layoutOptionRow(second, secondLeft, top, rowWidth);
                    setRowWidgetsVisible(second, visible);
                    if (visible) {
                        positionControl(second, secondLeft, top, rowWidth);
                    }
                    index++;
                }
                visualRow++;
            }
            contentY += visualRow * (ROW_HEIGHT + ROW_GAP) + HtrMenuSpacing.SM;
        }
    }

    private void layoutOptionRow(SettingWidgets row, int left, int top, int width) {
        row.setLayout(left, top, width);
    }

    private void setRowWidgetsVisible(SettingWidgets row, boolean visible) {
        row.setLayoutVisible(visible);
        for (AbstractWidget widget : row.widgets()) {
            widget.visible = visible;
        }
        if (!row.widgets().isEmpty() && row.setting() != null
                && row.widgets().get(row.widgets().size() - 1) instanceof Button reset) {
            reset.visible = visible && !row.setting().isDefault();
        } else if (!row.widgets().isEmpty() && row.keybind() != null) {
            AbstractWidget reset = row.widgets().get(row.widgets().size() - 1);
            reset.visible = visible && !isDefaultKeybind(row.keybind());
        }
    }

    private int calculateContentHeight() {
        int height = 0;
        for (OptionSection section : OptionSection.values()) {
            int count = 0;
            for (SettingWidgets row : visibleSettingWidgets) {
                if (row.section() == section) {
                    count++;
                }
            }
            if (count == 0) {
                continue;
            }
            height += SECTION_HEADER_HEIGHT + HtrMenuSpacing.XS;
            if (!collapsedSections.getOrDefault(section, false)) {
                List<SettingWidgets> sectionRows = visibleSettingWidgets.stream()
                        .filter(row -> row.section() == section)
                        .toList();
                height += sectionVisualRows(sectionRows) * (ROW_HEIGHT + ROW_GAP);
            }
            height += HtrMenuSpacing.SM;
        }
        return height;
    }

    private int sectionVisualRows(List<SettingWidgets> rows) {
        int visualRows = 0;
        for (int index = 0; index < rows.size();) {
            boolean toggle = rows.get(index).setting() instanceof BooleanSetting;
            index++;
            if (toggle && index < rows.size() && rows.get(index).setting() instanceof BooleanSetting) {
                index++;
            }
            visualRows++;
        }
        return visualRows;
    }

    private void rebuildFilteredSettings() {
        visibleSettingWidgets.clear();
        String query = searchQuery.toLowerCase(Locale.ROOT).trim();
        for (SettingWidgets row : settingWidgets) {
            if (row.isVisible() && (query.isEmpty()
                    || row.label().toLowerCase(Locale.ROOT).contains(query)
                    || row.description().toLowerCase(Locale.ROOT).contains(query)
                    || row.section().title().toLowerCase(Locale.ROOT).contains(query))) {
                visibleSettingWidgets.add(row);
            }
        }
    }

    private void positionControl(SettingWidgets row, int left, int top, int width) {
        List<AbstractWidget> widgets = row.widgets();
        int y = top;
        int right = left + width - 2;
        AbstractWidget reset = widgets.get(widgets.size() - 1);
        reset.setWidth(14);
        reset.setPosition(right - 14, y);
        int controlsRight = right - 18;
        if (row.keybind() != null) {
            widgets.get(0).setPosition(controlsRight - 58, y);
            widgets.get(0).setWidth(58);
        } else if (row.setting() instanceof BooleanSetting) {
            widgets.get(0).setWidth(34);
            widgets.get(0).setPosition(controlsRight - 34, y);
        } else if (row.setting() instanceof EnumSetting<?> enumSetting) {
            int maxValueWidth = Math.max(1, Math.min(112, width - 178));
            int labelWidth = UiButtonRenderer.measureLabel(formatEnumValue(enumSetting.value().name()));
            int valueWidth = Math.min(maxValueWidth, Math.max(56, labelWidth + 16));
            int nextLeft = controlsRight - 14;
            int valueLeft = nextLeft - HtrMenuSpacing.XS - valueWidth;
            widgets.get(0).setPosition(valueLeft - 14 - HtrMenuSpacing.XS, y);
            widgets.get(1).setPosition(valueLeft, y);
            widgets.get(1).setWidth(valueWidth);
            widgets.get(2).setPosition(nextLeft, y);
        } else if (row.setting() instanceof ColorSetting) {
            int favoriteLeft = controlsRight - 18;
            int applyLeft = favoriteLeft - 34 - HtrMenuSpacing.XS;
            int hexLeft = applyLeft - 76 - HtrMenuSpacing.XS;
            widgets.get(0).setPosition(hexLeft - 18 - HtrMenuSpacing.XS, y);
            widgets.get(0).setWidth(18);
            widgets.get(1).setPosition(hexLeft, y);
            widgets.get(1).setWidth(76);
            widgets.get(2).setPosition(applyLeft, y);
            widgets.get(2).setWidth(34);
            widgets.get(3).setPosition(favoriteLeft, y);
            widgets.get(3).setWidth(18);
        } else if (row.setting() instanceof NumberSetting) {
            reset.setPosition(right - 14, y);
        } else if (row.setting() instanceof StringSetting || row.setting() instanceof StringListSetting) {
            AbstractWidget apply = widgets.get(1);
            apply.setWidth(34);
            int applyX = controlsRight - 34;
            apply.setPosition(applyX, y);
            widgets.get(0).setPosition(applyX - 112, y);
            widgets.get(0).setWidth(108);
        }
    }

    private void resetSetting(Setting<?> setting, List<AbstractWidget> widgets) {
        setting.reset();
        refreshEditors();
        errorMessage = "";
        updateControlLabels();
        rebuildFilteredSettings();
        updateSettingLayout();
        save.run();
    }

    private void resetSection(OptionSection section) {
        for (SettingWidgets row : settingWidgets) {
            if (row.section() != section) {
                continue;
            }
            if (row.setting() != null) {
                row.setting().reset();
            } else if (row.keybind() != null) {
                row.keybind().reset();
            }
        }
        if (section == OptionSection.HUD && module instanceof HudModule hudModule) {
            hudModule.setScale(1.0f);
        }
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        awaitingKeybind = null;
        errorMessage = "";
        refreshEditors();
        rebuildFilteredSettings();
        updateControlLabels();
        updateSettingLayout();
        save.run();
    }

    private void refreshEditors() {
        for (SettingWidgets row : settingWidgets) {
            if (row.setting() instanceof StringSetting stringSetting
                    && row.widgets().get(0) instanceof EditBox editBox) {
                editBox.setValue(stringSetting.value());
            } else if (row.setting() instanceof StringListSetting listSetting
                    && row.widgets().get(0) instanceof EditBox editBox) {
                editBox.setValue(String.join(", ", listSetting.value()));
            } else if (row.setting() instanceof ColorSetting colorSetting) {
                for (AbstractWidget widget : row.widgets()) {
                    if (widget instanceof EditBox editBox) {
                        editBox.setValue(String.format(Locale.ROOT, "#%08X", colorSetting.value()));
                    }
                }
            }
        }
    }

    private void updateControlLabels() {
        for (SettingWidgets row : settingWidgets) {
            if (row.keybind() != null) {
                Button button = (Button) row.widgets().get(0);
                button.setMessage(keyText(row.keybind()));
                String conflicts = KeybindConflicts.describe(row.keybind().mapping());
                String prompt = "Click to bind; Esc clears it.";
                button.setTooltip(Tooltip.create(UiTheme.text(conflicts.isEmpty()
                        ? prompt
                        : "Conflict: " + conflicts + ". " + prompt)));
            } else if (row.setting() instanceof BooleanSetting booleanSetting) {
                ((Button) row.widgets().get(0)).setMessage(UiTheme.text(booleanSetting.value() ? "ON" : "OFF"));
            } else if (row.setting() instanceof EnumSetting<?> enumSetting) {
                ((Button) row.widgets().get(1)).setMessage(
                        UiTheme.text(formatEnumValue(enumSetting.value().name())));
            } else if (row.setting() instanceof ColorSetting) {
                ((Button) row.widgets().get(0)).setMessage(Component.empty());
                ColorSetting colorSetting = (ColorSetting) row.setting();
                ((Button) row.widgets().get(3)).setTooltip(Tooltip.create(UiTheme.text(
                        TansClient.preferences().isColorFavorite(colorSetting.value())
                                ? "Remove this color from favorites"
                                : "Save this color to favorites")));
            }
        }
        updateHudVisibilityLabel();
    }

    private void refreshKeybindControls() {
        updateControlLabels();
    }

    private void updateSectionLabel(OptionSection section) {
        SectionWidgets controls = sectionControls.get(section);
        if (controls != null) {
            controls.header().setMessage(UiTheme.text(section.title().toUpperCase(Locale.ROOT)));
        }
    }

    private static Component sectionLabel(OptionSection section) {
        return UiTheme.text(section.title().toUpperCase(Locale.ROOT));
    }

    private static Component keyText(ModuleKeybind keybind) {
        return UiTheme.text(keybind.mapping().isUnbound()
                ? "NONE"
                : keybind.mapping().getTranslatedKeyMessage().getString());
    }

    private static boolean isDefaultKeybind(ModuleKeybind keybind) {
        return keybind.serializedKey().equals(keybind.mapping().getDefaultKey().getName());
    }

    private void adjustHudScale(float amount) {
        if (module instanceof HudModule hudModule) {
            hudModule.setScale(Math.max(0.5f, Math.min(2.0f, hudModule.scale() + amount)));
            save.run();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        double opacity = TansClient.preferences().menuOpacity().value();
        int mappedMouseX = (int) Math.round(MenuScale.mapX(mouseX, this.width));
        int mappedMouseY = (int) Math.round(MenuScale.mapY(mouseY, this.height));
        UiScreenTheme.applyBackground(graphics);
        float progress = transitionProgress();
        int fadeAlpha = Math.round((1.0F - progress) * 96);
        MenuScale.push(graphics, this.width, this.height);
        if (fadeAlpha > 0) {
            graphics.fill(0, 0, this.width, this.height, UiTheme.withAlpha(UiTheme.BG, fadeAlpha));
        }

        int panelRight = this.width - UiMetrics.PANEL_MARGIN;
        int panelBottom = this.height - UiMetrics.PANEL_MARGIN;
        UiShape.rounded(graphics, UiMetrics.PANEL_MARGIN, UiMetrics.PANEL_MARGIN,
                panelRight, panelBottom, UiTheme.BORDER, UiMetrics.PANEL_CORNER_RADIUS);
        UiShape.rounded(graphics, UiMetrics.PANEL_MARGIN + 1, UiMetrics.PANEL_MARGIN + 1,
                panelRight - 1, panelBottom - 1,
                MenuScale.withAlpha(UiTheme.PANEL, opacity), UiMetrics.PANEL_CORNER_RADIUS - 1);
        UiShape.rounded(graphics, UiMetrics.PANEL_MARGIN + 1, UiMetrics.PANEL_MARGIN + 1,
                panelRight - 1, 70, MenuScale.withAlpha(UiTheme.HEADER, opacity), 15);
        graphics.fill(UiMetrics.PANEL_MARGIN + 1, 69, panelRight - 1, 70, UiTheme.ACCENT);
        int sidebarLeft = UiMetrics.PANEL_MARGIN;
        int sidebarRight = sidebarLeft + sidebarWidth;
        UiShape.rounded(graphics, sidebarLeft, 70, sidebarRight, panelBottom,
                MenuScale.withAlpha(UiTheme.SIDEBAR, opacity), 6);
        graphics.fill(sidebarRight - 1, 70, sidebarRight, panelBottom, UiTheme.BORDER);
        IconTexture.drawIcon(graphics, IconTexture.Icon.MODULES, 43, 44, 16);
        UiText.drawTracked(graphics, this.font, "HTR CLIENT", 56, 31, UiTheme.TEXT, 1);
        graphics.drawString(this.font, UiTheme.text("MODULE OPTIONS"),
                56, 46, UiTheme.TEXT_MUTED, false);
        graphics.fill(sidebarLeft + 16, 84, sidebarLeft + 44, 112, UiTheme.CARD_HOVER);
        IconTexture.drawModule(graphics, module.id(), sidebarLeft + 30, 98, 18);
        UiText.drawTracked(graphics, this.font, "DEFAULT PROFILE", sidebarLeft + 52, 88, UiTheme.TEXT, 1);
        graphics.drawString(this.font, UiTheme.text(module.category().name()),
                sidebarLeft + 52, 102, UiTheme.TEXT_MUTED, false);
        graphics.fill(sidebarLeft + 16, 128, sidebarRight - 12, 129, UiTheme.BORDER);

        UiShape.rounded(graphics, panelLeft, 74, panelLeft + panelWidth, this.height - 46,
                MenuScale.withAlpha(UiTheme.CARD, opacity + 0.15), 6);
        graphics.fill(panelLeft, 74, panelLeft + panelWidth, 76, TansClient.preferences().themeColor().value());
        UiText.drawTracked(graphics, this.font,
                UiText.clamp(this.font, module.name().toUpperCase(Locale.ROOT), Math.max(1, panelWidth - 180)),
                panelLeft + 34, 82, UiTheme.TEXT, 1);
        for (int line = 0; line < moduleDescriptionLines.size(); line++) {
            graphics.drawString(this.font, UiTheme.text(moduleDescriptionLines.get(line)),
                    panelLeft + 34, 96 + line * (this.font.lineHeight + 2),
                    UiTheme.TEXT_SECONDARY, false);
        }

        if (module instanceof HudModule hudModule) {
            graphics.drawString(this.font, UiTheme.text("SCALE"), panelLeft + 12,
                    hudScaleTop + 3, UiTheme.TEXT, false);
            graphics.drawString(this.font, UiTheme.text(String.format(Locale.ROOT, "%.2f", hudModule.scale())),
                    hudScaleTrackRight + 6, hudScaleTop + 3, UiTheme.TEXT, false);
            int scaleLeft = hudScaleTrackLeft;
            int scaleRight = hudScaleTrackRight;
            int scaleY = hudScaleTop + 8;
            double scaleProgress = (hudModule.scale() - 0.5) / 1.5;
            int scaleFilledTo = scaleLeft + (int) ((scaleRight - scaleLeft) * scaleProgress);
            graphics.fill(scaleLeft, scaleY, scaleRight, scaleY + 3, UiTheme.BORDER);
            graphics.fill(scaleLeft, scaleY, scaleFilledTo, scaleY + 3, UiTheme.ACCENT);
            graphics.fill(scaleFilledTo - 3, scaleY - 3, scaleFilledTo + 3, scaleY + 6, UiTheme.TEXT);
        }

        graphics.enableScissor(panelLeft, viewportTop, panelLeft + panelWidth, viewportBottom);
        Component hoveredSettingTooltip = null;
        for (SettingWidgets row : visibleSettingWidgets) {
            int left = row.layoutLeft();
            int top = row.layoutTop();
            if (row.widgets().isEmpty() || !row.layoutVisible()
                    || top + ROW_HEIGHT <= viewportTop || top >= viewportBottom) {
                continue;
            }
            int rowWidth = row.layoutWidth();
            if ((row.setting() != null || row.keybind() != null)
                    && mappedMouseX >= left && mappedMouseX < left + rowWidth
                    && mappedMouseY >= top && mappedMouseY < top + ROW_HEIGHT) {
                hoveredSettingTooltip = UiTheme.text(row.label()
                        + (row.description().isBlank() ? "" : "\n" + row.description()));
            }
            graphics.drawString(this.font, UiTheme.text(UiText.clamp(
                            this.font, row.label(), settingLabelWidth(row))),
                    left + 2, top + 3, UiTheme.TEXT, false);
            if (row.setting() instanceof NumberSetting numberSetting) {
                int trackLeft = numberTrackLeft(row);
                int trackRight = numberTrackRight(row);
                int trackY = top + 6;
                double range = numberSetting.maximum() - numberSetting.minimum();
                double sliderProgress = range == 0 ? 0
                        : (numberSetting.value() - numberSetting.minimum()) / range;
                int filledTo = trackLeft + (int) ((trackRight - trackLeft) * sliderProgress);
                graphics.fill(trackLeft, trackY, trackRight, trackY + 3, UiTheme.BORDER);
                graphics.fill(trackLeft, trackY, filledTo, trackY + 3, UiTheme.ACCENT);
                graphics.fill(filledTo - 3, trackY - 3, filledTo + 3, trackY + 6, UiTheme.TEXT);
                String formattedNumber = formatNumber(numberSetting);
                graphics.drawString(this.font, UiTheme.text(formattedNumber),
                        trackRight + 4,
                        top + 3,
                        UiTheme.TEXT_SECONDARY, false);
            } else if (row.keybind() != null) {
                String conflicts = KeybindConflicts.describe(row.keybind().mapping());
                if (!conflicts.isEmpty()) {
                    hoveredSettingTooltip = UiTheme.text(row.keybind().label() + "\nConflict: " + conflicts
                            + "\n" + row.keybind().description());
                }
            }
        }
        graphics.disableScissor();

        int viewportHeight = viewportBottom - viewportTop;
        if (contentHeight > viewportHeight) {
            int trackX = panelLeft + panelWidth - 5;
            int trackTop = viewportTop;
            int trackHeight = viewportHeight;
            int thumbHeight = Math.max(24, trackHeight * viewportHeight / contentHeight);
            int maximum = contentHeight - viewportHeight;
            int thumbTop = trackTop + (trackHeight - thumbHeight) * scrollPixels / maximum;
            graphics.fill(trackX, trackTop, trackX + 2, trackTop + trackHeight, UiTheme.BORDER);
            graphics.fill(trackX - 1, thumbTop, trackX + 3, thumbTop + thumbHeight, UiTheme.ACCENT);
        }
        if (visibleSettingWidgets.isEmpty()) {
            graphics.drawCenteredString(this.font, UiTheme.text("No settings match this search."),
                    panelLeft + panelWidth / 2, viewportTop + 18, UiTheme.TEXT_SECONDARY);
        }
        if (!errorMessage.isBlank()) {
            graphics.drawString(this.font, UiTheme.text(trim(errorMessage, 70)), panelLeft + 150,
                    this.height - 28, UiTheme.DANGER);
        }

        super.render(
                graphics,
                mappedMouseX,
                mappedMouseY,
                delta
        );
        for (SettingWidgets row : visibleSettingWidgets) {
            if (row.setting() instanceof ColorSetting colorSetting
                    && row.layoutVisible() && !row.widgets().isEmpty()) {
                AbstractWidget swatch = row.widgets().get(0);
                int top = row.layoutTop();
                if (top + ROW_HEIGHT > viewportTop && top < viewportBottom) {
                    graphics.fill(swatch.getX() + 2, top + 2,
                            swatch.getX() + swatch.getWidth() - 2, top + 12,
                            colorSetting.value());
                }
            }
        }
        for (Map.Entry<OptionSection, SectionWidgets> entry : sectionControls.entrySet()) {
            Button header = entry.getValue().header();
            if (header.visible) {
                IconTexture.drawIcon(graphics,
                        collapsedSections.getOrDefault(entry.getKey(), false)
                                ? IconTexture.Icon.CHEVRON_RIGHT
                                : IconTexture.Icon.CHEVRON_DOWN,
                        header.getX() + 9, header.getY() + header.getHeight() / 2, 8);
            }
        }
        IconTexture.drawIcon(graphics, IconTexture.Icon.SEARCH,
                searchBox.getX() - 8, searchBox.getY() + searchBox.getHeight() / 2, 10);
        MenuScale.pop(graphics);
        if (hoveredSettingTooltip != null) {
            graphics.setTooltipForNextFrame(hoveredSettingTooltip, mouseX, mouseY);
        }
    }

    private float transitionProgress() {
        if (UiTheme.REDUCE_MOTION) {
            return 1.0F;
        }
        float elapsed = (System.nanoTime() - openedAtNanos) / 180_000_000.0F;
        float progress = Math.max(0.0F, Math.min(1.0F, elapsed));
        return 1.0F - (float) Math.pow(1.0F - progress, 3.0);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        double mappedX = MenuScale.mapX(mouseX, this.width);
        double mappedY = MenuScale.mapY(mouseY, this.height);
        if (mappedX >= panelLeft && mappedX <= panelLeft + panelWidth
                && mappedY >= viewportTop && mappedY < viewportBottom) {
            int steps = CursorScrollModule.instance() != null
                    && CursorScrollModule.instance().isEnabled()
                    ? CursorScrollModule.instance().scrollSteps(verticalAmount)
                    : 1;
            scrollPixels = Math.max(0, Math.min(
                    Math.max(0, contentHeight - (viewportBottom - viewportTop)),
                    scrollPixels + (verticalAmount < 0 ? steps : -steps) * 40
            ));
            updateSettingLayout();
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
        if (awaitingKeybind != null) {
            setCapturedKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        if (module instanceof HudModule && mapped.y() >= hudScaleTop + 3 && mapped.y() <= hudScaleTop + 18
                && mapped.x() >= hudScaleTrackLeft && mapped.x() <= hudScaleTrackRight) {
            draggingHudScale = true;
            updateHudScaleFromMouse(mapped.x());
            return true;
        }
        if (contentHeight > viewportBottom - viewportTop && mapped.x() >= panelLeft + panelWidth - 10
                && mapped.y() >= viewportTop && mapped.y() < viewportBottom) {
            updateScrollFromY(mapped.y());
            draggingScrollbar = true;
            return true;
        }
        NumberSetting slider = numberSliderAt(mapped.x(), mapped.y());
        if (slider != null) {
            draggingSliderSetting = slider;
            updateNumberSlider(slider, mapped.x());
            return true;
        }
        return super.mouseClicked(mapped, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingHudScale = false;
        draggingScrollbar = false;
        draggingSliderSetting = null;
        if (sliderChanged) {
            sliderChanged = false;
            rebuildFilteredSettings();
            updateSettingLayout();
            save.run();
        }
        return super.mouseReleased(MenuScale.map(event, this.width, this.height));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        if (draggingHudScale) {
            updateHudScaleFromMouse(mapped.x());
            return true;
        }
        if (draggingScrollbar) {
            updateScrollFromY(mapped.y());
            return true;
        }
        if (draggingSliderSetting != null) {
            updateNumberSlider(draggingSliderSetting, mapped.x());
            return true;
        }
        return super.mouseDragged(
                mapped,
                dragX / MenuScale.valueX(),
                dragY / MenuScale.valueY()
        );
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (awaitingKeybind == null) {
            return super.keyPressed(event);
        }
        InputConstants.Key key = event.key() == GLFW.GLFW_KEY_ESCAPE
                ? InputConstants.UNKNOWN
                : InputConstants.getKey(event);
        setCapturedKey(key);
        return true;
    }

    private void setCapturedKey(InputConstants.Key key) {
        if (awaitingKeybind == null) {
            return;
        }
        awaitingKeybind.mapping().setKey(key);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        awaitingKeybind = null;
        refreshKeybindControls();
        save.run();
    }

    private NumberSetting numberSliderAt(double x, double y) {
        for (SettingWidgets row : visibleSettingWidgets) {
            if (!(row.setting() instanceof NumberSetting numberSetting)) {
                continue;
            }
            int left = row.layoutLeft();
            int top = row.layoutTop();
            if (x >= numberTrackLeft(row) && x <= numberTrackRight(row)
                    && y >= top && y <= top + ROW_HEIGHT) {
                return numberSetting;
            }
        }
        return null;
    }

    private void updateNumberSlider(NumberSetting setting, double x) {
        SettingWidgets row = visibleSettingWidgets.stream()
                .filter(item -> item.setting() == setting)
                .findFirst()
                .orElse(null);
        if (row == null) {
            return;
        }
        int trackLeft = numberTrackLeft(row);
        double progress = (x - trackLeft) / Math.max(1, numberTrackRight(row) - trackLeft);
        progress = Math.max(0.0, Math.min(1.0, progress));
        double stepCount = Math.round((setting.maximum() - setting.minimum()) * progress / setting.step());
        double value = Math.min(setting.maximum(), setting.minimum() + stepCount * setting.step());
        setting.setValue(value);
        sliderChanged = true;
    }

    private void updateScrollFromY(double y) {
        double progress = (y - viewportTop) / Math.max(1, viewportBottom - viewportTop);
        int maximum = Math.max(0, contentHeight - (viewportBottom - viewportTop));
        scrollPixels = Math.max(0, Math.min(maximum, (int) Math.round(progress * maximum)));
        updateSettingLayout();
    }

    private void updateHudScaleFromMouse(double x) {
        if (module instanceof HudModule hudModule) {
            double progress = (x - hudScaleTrackLeft) / Math.max(1, hudScaleTrackRight - hudScaleTrackLeft);
            hudModule.setScale((float) (0.5 + Math.max(0.0, Math.min(1.0, progress)) * 1.5));
            sliderChanged = true;
        }
    }

    private int numberTrackLeft(SettingWidgets row) {
        return row.layoutLeft() + Math.max(72, row.layoutWidth() / 2);
    }

    private int numberTrackRight(SettingWidgets row) {
        int valueWidth = this.font.width(formatNumber((NumberSetting) row.setting()));
        return Math.max(numberTrackLeft(row) + 12,
                row.layoutLeft() + row.layoutWidth() - 24 - valueWidth);
    }

    private int settingLabelWidth(SettingWidgets row) {
        int width = row.layoutWidth();
        if (row.keybind() != null) {
            return Math.max(1, width - 80);
        }
        if (row.setting() instanceof NumberSetting) {
            return Math.max(1, numberTrackLeft(row) - row.layoutLeft() - HtrMenuSpacing.SM);
        }
        if (row.setting() instanceof BooleanSetting) {
            return Math.max(1, width - 58);
        }
        if (row.setting() instanceof EnumSetting<?>) {
            int valueWidth = Math.max(56, Math.min(140, width - 178));
            return Math.max(1, width - valueWidth - 62);
        }
        if (row.setting() instanceof ColorSetting) {
            return Math.max(1, width - 178);
        }
        if (row.setting() instanceof StringSetting || row.setting() instanceof StringListSetting) {
            return Math.max(1, width - 170);
        }
        return Math.max(1, width - 24);
    }

    @Override
    public void onClose() {
        save.run();
        Minecraft.getInstance().setScreen(parent);
    }

    private void navigateToTab(ModuleMenuScreen.Tab tab) {
        if (parent instanceof ModuleMenuScreen menu) {
            menu.showTab(tab);
        } else {
            onClose();
        }
    }

    private static <E extends Enum<E>> void nextEnumValue(EnumSetting<E> setting) {
        List<E> values = setting.options();
        int index = values.indexOf(setting.value());
        setting.setValue(values.get((index + 1) % values.size()));
    }

    private static <E extends Enum<E>> void previousEnumValue(EnumSetting<E> setting) {
        List<E> values = setting.options();
        int index = values.indexOf(setting.value());
        setting.setValue(values.get((index + values.size() - 1) % values.size()));
    }

    private void updateHudVisibilityLabel() {
        if (hudVisibilityButton != null) {
            hudVisibilityButton.setMessage(UiTheme.text(module.isEnabled() ? "ON" : "OFF"));
        }
    }

    private static String formatEnumValue(String value) {
        if (value.equals("PERCENT")) {
            return "Percentage";
        }
        String normalized = value.replace('_', ' ').toLowerCase(Locale.ROOT);
        return normalized.isEmpty()
                ? normalized
                : Character.toUpperCase(normalized.charAt(0)) + normalized.substring(1);
    }

    private static List<String> parseList(String text) {
        List<String> values = new ArrayList<>();
        for (String item : text.split(",")) {
            String value = item.trim();
            if (!value.isEmpty()) {
                values.add(value);
            }
        }
        return values;
    }

    private String trimToWidth(String value, int maximumWidth) {
        return UiText.clamp(this.font, value, maximumWidth);
    }

    private static String trim(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength - 1) + "...";
    }

    private static String formatNumber(NumberSetting setting) {
        String number = Math.abs(setting.value() - Math.rint(setting.value())) < 0.000001
                ? String.format(Locale.ROOT, "%.0f", setting.value())
                : String.format(Locale.ROOT, "%.2f", setting.value()).replaceAll("0+$", "")
                        .replaceAll("\\.$", "");
        return number + setting.unit();
    }

    private record SectionWidgets(Button header, Button reset) {}

    private static final class SettingWidgets {
        private final Setting<?> setting;
        private final ModuleKeybind keybind;
        private final OptionSection section;
        private final List<AbstractWidget> widgets;
        private int layoutLeft;
        private int layoutTop;
        private int layoutWidth;
        private boolean layoutVisible;

        private SettingWidgets(
                Setting<?> setting,
                ModuleKeybind keybind,
                OptionSection section,
                List<AbstractWidget> widgets
        ) {
            this.setting = setting;
            this.keybind = keybind;
            this.section = section;
            this.widgets = widgets;
        }

        private Setting<?> setting() {
            return setting;
        }

        private ModuleKeybind keybind() {
            return keybind;
        }

        private OptionSection section() {
            return section;
        }

        private List<AbstractWidget> widgets() {
            return widgets;
        }

        private boolean layoutVisible() {
            return layoutVisible;
        }

        private void setLayoutVisible(boolean visible) {
            layoutVisible = visible;
        }

        private String label() {
            return setting != null ? setting.label() : keybind.label();
        }

        private String description() {
            return setting != null ? setting.description() : keybind.description();
        }

        private boolean isVisible() {
            return setting == null || setting.isVisible();
        }

        private int layoutLeft() {
            return layoutLeft;
        }

        private int layoutTop() {
            return layoutTop;
        }

        private int layoutWidth() {
            return layoutWidth;
        }

        private void setLayout(int left, int top, int width) {
            layoutLeft = left;
            layoutTop = top;
            layoutWidth = width;
        }
    }

    private static final class SettingToggleButton extends Button implements ThemedButtonContent {
        private final BooleanSetting setting;

        private SettingToggleButton(BooleanSetting setting, OnPress onPress) {
            super(0, 0, 34, 14, Component.empty(), onPress, DEFAULT_NARRATION);
            this.setting = setting;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            UiButtonRenderer.drawSpacedLabel(graphics, this, setting.value() ? "ON" : "OFF");
        }

        @Override
        public boolean isSelected() {
            return setting.value();
        }

    }

    private static final class ColorFavoriteButton extends Button implements ThemedButtonContent {
        private final ColorSetting setting;

        private ColorFavoriteButton(ColorSetting setting, OnPress onPress) {
            super(0, 0, 18, 14, UiTheme.text("Toggle color favorite"), onPress, DEFAULT_NARRATION);
            this.setting = setting;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            IconTexture.drawStar(graphics, getX() + width / 2, getY() + height / 2,
                    TansClient.preferences().isColorFavorite(setting.value()));
        }

        @Override
        public boolean isSelected() {
            return TansClient.preferences().isColorFavorite(setting.value());
        }
    }

    private static final class BackButton extends Button implements ThemedButtonContent {
        private BackButton(OnPress onPress) {
            super(0, 0, 24, UiButtonRenderer.BUTTON_HEIGHT,
                    UiTheme.text("Back to module list"), onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            IconTexture.drawBack(graphics, getX() + width / 2, getY() + height / 2, 12);
        }

    }
}
