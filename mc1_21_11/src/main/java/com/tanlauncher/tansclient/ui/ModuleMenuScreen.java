package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ThemeRegistry;
import com.tanlauncher.tansclient.config.ThemeConfig;
import com.tanlauncher.tansclient.modules.visual.FullbrightModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.lwjgl.glfw.GLFW;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.function.BooleanSupplier;

public final class ModuleMenuScreen extends Screen {
    private static final int CARD_GAP = HtrMenuSpacing.MD;
    private static final int CONTENT_TOP = 80;
    private static final int CONTENT_BOTTOM = 12;
    private static final int TAB_CONTENT_TOP = 46;
    private static final int TAB_CONTENT_BOTTOM = 12;
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final Set<String> COMBAT_FILTER_IDS =
            Set.of("reach-display", "cooldowns", "attack-indicator");

    private final Screen parent;
    private final ModuleManager modules;
    private final Runnable save;
    private final Map<Module, CardWidgets> cardWidgets = new LinkedHashMap<>();
    private final List<CardWidgets> visibleCardWidgets = new ArrayList<>();
    private final Map<Module, String> moduleTitles = new LinkedHashMap<>();
    private final Map<Module, String> moduleDescriptions = new LinkedHashMap<>();
    private final Map<Module, String> cardTitles = new LinkedHashMap<>();
    private final Map<Module, List<String>> cardDescriptionLines = new LinkedHashMap<>();
    private int cardTextWidth = -1;
    private final Map<Module, Integer> filteredModuleIndices = new LinkedHashMap<>();
    private float[] cardHoverStrength = new float[0];
    private final List<Module> filteredModules = new ArrayList<>();
    private final List<WidgetPosition> tabWidgets = new ArrayList<>();
    private int sidebarWidth = 230;
    private int contentLeft = 250;
    private int cardHeight;
    private int moduleControlsBottom;
    private Tab selectedTab;
    private String selectedFilter = "All";
    private String searchText = "";
    private double scrollOffset;
    private double displayedScrollOffset;
    private long lastScrollFrameNanos;
    private boolean sortByCategory;
    private EditBox headerSearchBox;
    private HtrIconButton headerBackButton;
    private HtrIconButton headerForwardButton;
    private HtrIconButton headerCloseButton;
    private Button headerMenuSizeButton;
    private Button serverCompatibleModeButton;
    private Button sidebarEditHud;
    private Button sidebarExport;
    private Button sidebarImport;
    private Button sidebarSaveProfile;
    private Button profileButton;
    private HtrIconButton profileEditButton;
    private boolean profileDropdownOpen;
    private int profileDropdownScroll;
    private boolean draggingScrollbar;
    private String statusMessage = "";
    private int tabContentScroll;
    private int tabContentMaxScroll;
    private int tabContentHeight;
    private int settingsIntroY;
    private int settingsScaleLabelY;
    private int settingsMenuSummaryY;
    private int settingsOpacitySummaryY;
    private int settingsServerDescriptionY;
    private int settingsToolsBottomY;
    private int profilesListY;
    private int themeDescriptionY;
    private int themeOverrideDescriptionY;
    private int themePickerX;
    private int themePickerY;
    private int themePickerSize = 96;
    private String themePickerTarget = "Accent";
    private boolean draggingThemePicker;
    private long lastCardHoverFrameNanos;

    public ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save) {
        this(parent, modules, save, Tab.MODS);
    }

    public ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save, String tab) {
        this(parent, modules, save, switch (tab.toLowerCase(Locale.ROOT)) {
            case "htr", "htr client", "general" -> Tab.SETTINGS;
            case "settings" -> Tab.SETTINGS;
            case "themes" -> Tab.THEME;
            case "mods", "library" -> Tab.MODS;
            default -> Tab.MODS;
        });
    }

    private void renderProfiles(GuiGraphics graphics) {
        drawTabHeading(graphics, "HUD PROFILES", 54);
        drawTabParagraph(graphics,
                "Profile positions, visibility, scale, and module settings are stored independently.", 70);
        List<String> names = TansClient.hudProfiles().profileNames();
        int y = profilesListY - tabContentScroll;
        for (String name : names) {
            UiShape.rounded(graphics, contentLeft, y, this.width - 20, y + 30,
                    name.equals(TansClient.hudProfiles().activeProfile()) ? UiTheme.CARD_HOVER : UiTheme.CARD, 4);
            graphics.drawString(this.font, UiTheme.text(name), contentLeft + 10, y + 10,
                    name.equals(TansClient.hudProfiles().activeProfile()) ? UiTheme.TEXT : UiTheme.TEXT_SECONDARY);
            if (name.equals(TansClient.hudProfiles().activeProfile())) {
                graphics.drawString(this.font, UiTheme.text("ACTIVE"),
                        this.width - 74, y + 10, UiTheme.ACCENT);
            }
            y += 38;
        }
    }

    private static boolean containsProfileIgnoreCase(List<String> names, String candidate) {
        for (String name : names) {
            if (name.equalsIgnoreCase(candidate)) {
                return true;
            }
        }
        return false;
    }


    private void renderTheme(GuiGraphics graphics) {
        drawTabHeading(graphics, "HTR THEME", 54);
        drawTabParagraph(graphics,
                "Choose a coordinated preset or customize the palette; changes apply immediately.",
                themeDescriptionY);
        drawTabParagraph(graphics,
                "The theme is shared by HUD profiles and saved with this Minecraft instance.",
                themeOverrideDescriptionY);
        renderThemeColorWheel(graphics);
    }

    private void renderThemeColorWheel(GuiGraphics graphics) {
        int left = themePickerX;
        int top = themePickerY - tabContentScroll;
        int size = themePickerSize;
        int centerX = left + size / 2;
        int centerY = top + size / 2;
        int radius = size / 2;
        for (int pixelY = 0; pixelY < size; pixelY += 2) {
            for (int pixelX = 0; pixelX < size; pixelX += 2) {
                double dx = pixelX + 1.0 - radius;
                double dy = pixelY + 1.0 - radius;
                double distance = Math.sqrt(dx * dx + dy * dy);
                if (distance > radius) {
                    continue;
                }
                float hue = (float) ((Math.toDegrees(Math.atan2(dy, dx)) + 360.0) % 360.0);
                float saturation = (float) Math.min(1.0, distance / radius);
                int color = ThemeRegistry.hsvToColor(hue, saturation, 1.0F);
                graphics.fill(left + pixelX, top + pixelY,
                        left + pixelX + 2, top + pixelY + 2, color);
            }
        }
        graphics.drawCenteredString(this.font, UiTheme.text("Editing " + themePickerTarget),
                centerX, top - this.font.lineHeight - HtrMenuSpacing.XS,
                UiTheme.TEXT_SECONDARY);
    }

    private void renderChangelog(GuiGraphics graphics) {
        drawTabHeading(graphics, "CHANGELOG", 54);
        int y = 76;
        drawTabParagraph(graphics, "HTR Client " + ownModVersion(), y);
        drawTabParagraph(graphics,
                "- Responsive client navigation with direct access to HUD, module, profile, "
                        + "keybind, theme, and preference screens.", y + 30);
        drawTabParagraph(graphics,
                "- Unified module discovery using category chips and local name/description search.", y + 66);
        drawTabParagraph(graphics,
                "- Compact per-module option sections and HUD design navigation.", y + 102);
    }

    private void renderCredits(GuiGraphics graphics) {
        drawTabHeading(graphics, "BUNDLED MODS", 54);
        int bundledY = 76;
        for (BundledPerformanceMods.Entry entry : BundledPerformanceMods.list()) {
            drawTabParagraph(graphics,
                    entry.name() + " " + entry.version() + " - " + entry.category()
                            + " - " + (entry.loaded() ? "Loaded" : "Failed"),
                    bundledY);
            bundledY += 24;
            if (!entry.loaded()) {
                drawTabParagraph(graphics, entry.reason(), bundledY);
                bundledY += 24;
            }
        }
    }

    private static String ownModVersion() {
        return FabricLoader.getInstance().getModContainer("tansclient")
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("development build");
    }

    private ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save, Tab selectedTab) {
        super(UiTheme.text("HTR Client"));
        this.parent = parent;
        this.modules = Objects.requireNonNull(modules, "modules");
        this.save = Objects.requireNonNull(save, "save");
        this.selectedTab = selectedTab;
        this.sortByCategory = TansClient.preferences().moduleSortByCategory().value();
    }

    @Override
    protected void init() {
        UiMetrics.setMenuViewport(this);
        tabContentScroll = 0;
        tabWidgets.clear();
        cardHeight = calculateCardHeight();
        sidebarWidth = ClientMenuPhase3.sidebarLayout(this.width, this.height).width();
        contentLeft = 4 + sidebarWidth + HtrMenuSpacing.MD;
        int closeWidth = 24;
        int headerLeft = 12;
        headerBackButton = new HtrIconButton(headerLeft, 9, 24,
                UiTheme.text("Back"), IconTexture.Icon.CHEVRON_LEFT, button -> onClose());
        headerForwardButton = new HtrIconButton(headerLeft + 28, 9, 24,
                UiTheme.text("Forward"), IconTexture.Icon.CHEVRON_RIGHT, button -> {});
        headerForwardButton.active = false;
        int searchWidth = Math.max(120, Math.min(280, this.width / 4));
        int searchX = this.width - searchWidth - closeWidth - HtrMenuSpacing.SM - 72;
        headerSearchBox = new EditBox(this.font, searchX, 7,
                searchWidth, UiTheme.SMALL_CONTROL_HEIGHT, UiTheme.text("Search"));
        headerSearchBox.setHint(UiTheme.text("Search"));
        headerSearchBox.setValue(searchText);
        headerSearchBox.setResponder(search -> {
            searchText = search;
            if (selectedTab == Tab.MODS) {
                refreshCards();
            }
        });
        headerCloseButton = new HtrIconButton(
                this.width - closeWidth - HtrMenuSpacing.SM, 9, closeWidth,
                UiTheme.text("Close"), IconTexture.Icon.CLOSE, button -> onClose());
        headerMenuSizeButton = Button.builder(
                        UiTheme.text("SIZE " + Math.round(TansClient.preferences().menuScale().value() * 100) + "%"),
                        button -> {
                            var setting = TansClient.preferences().menuScale();
                            double next = setting.value() >= 1.0 ? 0.75 : 1.0;
                            setting.setValue(next);
                            save.run();
                            Minecraft.getInstance().setScreen(
                                    new ModuleMenuScreen(parent, modules, save, selectedTab));
                        })
                .bounds(this.width - closeWidth - HtrMenuSpacing.SM - 64, 9, 64,
                        UiTheme.SMALL_CONTROL_HEIGHT)
                .tooltip(Tooltip.create(UiTheme.text("Toggle menu size")))
                .build();
        headerBackButton.setTooltip(Tooltip.create(UiTheme.text("Back")));
        headerForwardButton.setTooltip(Tooltip.create(UiTheme.text("Forward")));
        headerCloseButton.setTooltip(Tooltip.create(UiTheme.text("Close")));
        addRenderableWidget(headerBackButton);
        addRenderableWidget(headerForwardButton);
        addRenderableWidget(headerSearchBox);
        addRenderableWidget(headerCloseButton);
        addRenderableWidget(headerMenuSizeButton);

        initSidebarControls();
        if (selectedTab == Tab.MODS) {
            initModuleControls();
        } else if (selectedTab == Tab.SETTINGS) {
            initSettingsControls();
        } else if (selectedTab == Tab.PROFILES) {
            initProfileControls();
        } else if (selectedTab == Tab.THEME) {
            initThemeControls();
        }
        if (selectedTab != Tab.MODS) {
            initScrollableTabContent();
        }
    }

    private void initSidebarControls() {
        int controlHeight = Math.min(UiTheme.CONTROL_HEIGHT,
                Math.max(16, (this.height - 220) / 4));
        int sidebarContentLeft = 8;
        int sidebarContentWidth = Math.max(1, sidebarWidth - 16);
        int controlGap = HtrMenuSpacing.SM;
        int firstActionY = this.height - 8 - controlHeight * 4 - controlGap * 3;
        int editY = this.height - 8 - controlHeight;
        sidebarEditHud = new AccentActionButton(
                sidebarContentLeft,
                editY,
                sidebarContentWidth,
                controlHeight,
                UiTheme.text("EDIT HUD"),
                button -> Minecraft.getInstance().setScreen(new HudEditorScreen(
                        this, modules, TansClient.preferences(), save, TansClient.hudProfiles()))
        );
        sidebarEditHud.setTooltip(Tooltip.create(UiTheme.text("Edit HUD layout")));
        sidebarSaveProfile = UiActionButtons.withIcon(Button.builder(UiTheme.text("SAVE PROFILE"), button ->
                        saveAsNewProfile())
                .tooltip(Tooltip.create(UiTheme.text("Save as new profile")))
                .bounds(sidebarContentLeft, firstActionY + (controlHeight + controlGap) * 2,
                        sidebarContentWidth, controlHeight)
                .build(), IconTexture.Icon.SAVE);
        sidebarImport = UiActionButtons.withIcon(Button.builder(UiTheme.text("IMPORT CONFIG"), button -> {
                    try {
                        TansClient.importExportedModuleConfig();
                        statusMessage = "Imported module configuration.";
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not import config: " + error.getMessage();
                    }
                })
                .tooltip(Tooltip.create(UiTheme.text("Import config")))
                .bounds(sidebarContentLeft, firstActionY + controlHeight + controlGap,
                        sidebarContentWidth, controlHeight)
                .build(), IconTexture.Icon.UPLOAD);
        sidebarExport = UiActionButtons.withIcon(Button.builder(UiTheme.text("EXPORT CONFIG"), button -> {
                    try {
                        statusMessage = "Exported to " + TansClient.exportModuleConfig().getFileName();
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not export config: " + error.getMessage();
                    }
                })
                .tooltip(Tooltip.create(UiTheme.text("Export config")))
                .bounds(sidebarContentLeft, firstActionY,
                        sidebarContentWidth, controlHeight)
                .build(), IconTexture.Icon.DOWNLOAD);

        int profileY = 52;
        int editSize = 18;
        int profileWidth = Math.max(1, sidebarContentWidth - editSize - HtrMenuSpacing.XS);
        profileButton = UiActionButtons.withIcon(Button.builder(profileLabel(),
                        button -> profileDropdownOpen = !profileDropdownOpen)
                .bounds(sidebarContentLeft, profileY, profileWidth, UiTheme.SMALL_CONTROL_HEIGHT)
                .tooltip(Tooltip.create(UiTheme.text("Choose the active HUD profile")))
                .build(), IconTexture.Icon.CHEVRON_DOWN);
        profileEditButton = new HtrIconButton(
                sidebarContentLeft + profileWidth + HtrMenuSpacing.XS,
                profileY,
                editSize,
                UiTheme.text("Edit HUD profiles"),
                IconTexture.Icon.GEAR,
                button -> showTab(Tab.PROFILES)
        );

        addRenderableWidget(profileButton);
        addRenderableWidget(profileEditButton);
        addRenderableWidget(sidebarExport);
        addRenderableWidget(sidebarImport);
        addRenderableWidget(sidebarSaveProfile);

        ClientMenuPhase3.SidebarLayout layout = ClientMenuPhase3.sidebarLayout(this.width, this.height);
        int navigationY = Math.max(72, layout.top());
        int navigationHeight = this.height < 300 ? 14 : this.width < 700 ? 16 : layout.rowHeight();
        int navigationGap = this.height < 300 ? 1 : this.width < 700 ? 2 : 3;
        for (String label : java.util.List.of(
                "Mods",
                "Profiles",
                "Keybinds",
                "Settings",
                "Themes",
                "Changelog",
                "Bundled Mods")) {
            String normalized = label.toLowerCase(Locale.ROOT);
            MenuChipButton navigation = new MenuChipButton(
                    sidebarContentLeft,
                    navigationY,
                    sidebarContentWidth,
                    navigationHeight,
                    UiTheme.text(label),
                    button -> navigateSidebar(normalized),
                    () -> sidebarDestinationSelected(normalized),
                    sidebarIcon(normalized));
            navigation.setTooltip(Tooltip.create(UiTheme.text(label)));
            addRenderableWidget(navigation);
            navigationY += navigationHeight + navigationGap;
        }
    }

    private void navigateSidebar(String destination) {
        switch (destination) {
            case "edit hud" -> Minecraft.getInstance().setScreen(new HudEditorScreen(
                    this, modules, TansClient.preferences(), save, TansClient.hudProfiles()));
            case "mods" -> showTab(Tab.MODS);
            case "profiles" -> showTab(Tab.PROFILES);
            case "keybinds" -> Minecraft.getInstance().setScreen(new KeybindManagerScreen(this));
            case "settings" -> showTab(Tab.SETTINGS);
            case "themes" -> showTab(Tab.THEME);
            case "changelog" -> showTab(Tab.CHANGELOG);
            case "bundled mods" -> showTab(Tab.CREDITS);
            default -> throw new IllegalArgumentException("Unknown sidebar destination: " + destination);
        }
    }

    private boolean sidebarDestinationSelected(String destination) {
        return switch (destination) {
            case "mods" -> selectedTab == Tab.MODS;
            case "profiles" -> selectedTab == Tab.PROFILES;
            case "settings" -> selectedTab == Tab.SETTINGS;
            case "changelog" -> selectedTab == Tab.CHANGELOG;
            case "bundled mods" -> selectedTab == Tab.CREDITS;
            default -> false;
        };
    }

    private static IconTexture.Icon sidebarIcon(String destination) {
        return switch (destination) {
            case "edit hud" -> IconTexture.Icon.MOVE;
            case "mods" -> IconTexture.Icon.MODULES;
            case "profiles" -> IconTexture.Icon.ACCOUNT;
            case "keybinds" -> IconTexture.Icon.KEYBOARD;
            case "settings" -> IconTexture.Icon.GEAR;
            case "changelog" -> IconTexture.Icon.EDIT;
            case "bundled mods" -> IconTexture.Icon.MODULES;
            default -> null;
        };
    }

    private void initModuleControls() {
        int contentWidth = moduleGridWidth();
        int toolbarY = Minecraft.getInstance().player != null ? 68 : 42;
        int sortWidth = Math.min(92, Math.max(40, contentWidth / 8));
        String[] filters = ClientMenuPhase3.MODULE_FILTER_LABELS.toArray(String[]::new);
        int filterGap = HtrMenuSpacing.XS;
        int[] widths = filterWidths(filters, contentWidth < 360 ? HtrMenuSpacing.XS : HtrMenuSpacing.SM);
        int filterWidth = sum(widths) + filterGap * (filters.length - 1);
        int toolbarGap = HtrMenuSpacing.XS;
        int filterX = contentLeft;
        int availableFilterWidth = Math.max(1, contentWidth - sortWidth - toolbarGap);
        int equalFilterWidth = Math.max(
                36,
                (availableFilterWidth - HtrMenuSpacing.XS * (filters.length - 1)) / filters.length
        );
        for (int index = 0; index < filters.length; index++) {
            addFilterButton(filters[index], filterX, toolbarY, equalFilterWidth);
            filterX += equalFilterWidth + filterGap;
        }
        addSortButton(contentLeft + availableFilterWidth + toolbarGap, toolbarY, sortWidth, contentWidth < 620);
        moduleControlsBottom = toolbarY + UiTheme.SMALL_CONTROL_HEIGHT + HtrMenuSpacing.SM;

        cardWidgets.clear();
        visibleCardWidgets.clear();
        moduleTitles.clear();
        moduleDescriptions.clear();
        for (Module module : modules.all()) {
            CardWidgets widgets = createCardWidgets(module);
            cardWidgets.put(module, widgets);
            addRenderableWidget(widgets.status);
            addRenderableWidget(widgets.gear);
            addRenderableWidget(widgets.favorite);
        }
        cardHeight = calculateCardHeight();
        refreshCards();
    }

    private EditBox createSearchBox(int x, int y, int width, String value) {
        EditBox box = new EditBox(this.font, x + 12, y,
                Math.max(1, width - 12), UiTheme.SMALL_CONTROL_HEIGHT, UiTheme.text("Search modules"));
        box.setHint(UiTheme.text("Search by name or description"));
        box.setValue(value);
        box.setResponder(search -> {
            searchText = search;
            refreshCards();
        });
        return box;
    }

    private int[] filterWidths(String[] labels, int horizontalPadding) {
        int[] widths = new int[labels.length];
        for (int index = 0; index < labels.length; index++) {
            widths[index] = Math.max(12,
                    UiButtonRenderer.measureLabel(labels[index]) + 16 + horizontalPadding);
        }
        return widths;
    }

    private static int sum(int[] values) {
        int total = 0;
        for (int value : values) {
            total += value;
        }
        return total;
    }

    private void addFilterButton(String label, int x, int y, int width) {
        String filter = label;
        MenuChipButton chip = new MenuChipButton(
                x, y, width, UiTheme.SMALL_CONTROL_HEIGHT, UiTheme.text(label), button -> {
                    selectedFilter = filter;
                    scrollOffset = 0;
                    displayedScrollOffset = 0;
                    refreshCards();
                }, () -> selectedFilter.equals(filter), null);
        addRenderableWidget(chip);
    }

    private void addSortButton(int x, int y, int width, boolean compact) {
        String sortLabel = compact
                ? (sortByCategory ? "CAT" : "A-Z")
                : (sortByCategory ? "Sort: Category" : "Sort: A-Z");
        addRenderableWidget(Button.builder(
                        UiTheme.text(sortLabel),
                        button -> {
                            sortByCategory = !sortByCategory;
                            TansClient.preferences().moduleSortByCategory().setValue(sortByCategory);
                            save.run();
                            button.setMessage(UiTheme.text(compact
                                    ? (sortByCategory ? "CAT" : "A-Z")
                                    : (sortByCategory ? "Sort: Category" : "Sort: A-Z")));
                            refreshCards();
                        })
                .bounds(x, y, width, UiTheme.SMALL_CONTROL_HEIGHT)
                .build());
    }

    private CardWidgets createCardWidgets(Module module) {
        int contentWidth = moduleGridWidth();
        int columns = columnsForContent(contentWidth);
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        updateCardTextLayout(cardWidth);
        moduleTitles.put(module, module.name());
        moduleDescriptions.put(module, module.description());
        Button status = new ModuleStatusButton(module, button -> {
                    if (module.isLocked()) {
                        statusMessage = "This module is locked in this build.";
                        return;
                    }
                    try {
                        module.setEnabled(!module.isEnabled());
                        statusMessage = "";
                        save.run();
                    } catch (IllegalStateException error) {
                        statusMessage = error.getMessage();
                    }
                    refreshCards();
                });
        Button gear = new ModuleOptionsButton(module, button ->
                Minecraft.getInstance().setScreen(new ModuleOptionsScreen(this, module, save)));
        gear.active = !module.isLocked();
        gear.setTooltip(Tooltip.create(UiTheme.text("Open settings for " + module.name())));
        Button favorite = new ModuleIconButton(module, true, button -> {
                    module.setFavorite(!module.isFavorite());
                    save.run();
                    refreshCards();
                });
        favorite.setTooltip(Tooltip.create(UiTheme.text("Toggle favorite for " + module.name())));
        status.visible = false;
        gear.visible = false;
        favorite.visible = false;
        status.active = false;
        gear.active = false;
        favorite.active = false;
        return new CardWidgets(module, status, gear, favorite);
    }

    private void initSettingsControls() {
        int left = contentLeft;
        int availableWidth = Math.max(112, this.width - contentLeft - 20);
        int pairWidth = Math.max(52, (availableWidth - HtrMenuSpacing.SM) / 2);
        int buttonHeight = UiButtonRenderer.BUTTON_HEIGHT;
        int y = 74 + this.font.lineHeight + HtrMenuSpacing.SM;
        settingsIntroY = y;
        y += paragraphHeight("The menu key can also be changed from Minecraft's Controls screen.")
                + HtrMenuSpacing.MD;
        addRenderableWidget(UiActionButtons.withIcon(Button.builder(UiTheme.text("Manage HTR keybinds"), button ->
                        Minecraft.getInstance().setScreen(new KeybindManagerScreen(this)))
                .bounds(left, y, availableWidth, buttonHeight)
                .build(), IconTexture.Icon.KEYBOARD));
        y += buttonHeight + HtrMenuSpacing.MD;
        addRenderableWidget(UiActionButtons.withIcon(Button.builder(UiTheme.text("Edit HUD layout"), button ->
                        Minecraft.getInstance().setScreen(new HudEditorScreen(
                                this, modules, TansClient.preferences(), save, TansClient.hudProfiles())))
                .bounds(left, y, pairWidth, buttonHeight)
                .build(), IconTexture.Icon.MOVE));
        addRenderableWidget(Button.builder(UiTheme.text(hudEditModeLabel()), button -> {
                    var setting = TansClient.preferences().hudEditMode();
                    setting.setValue(!setting.value());
                    button.setMessage(UiTheme.text(hudEditModeLabel()));
                    save.run();
                })
                .bounds(left + pairWidth + HtrMenuSpacing.SM, y, pairWidth, buttonHeight)
                .build());
        y += buttonHeight + HtrMenuSpacing.MD;
        int settingControlWidth = 124;
        int settingControlLeft = left + availableWidth - settingControlWidth;
        settingsScaleLabelY = y + Math.max(0, (buttonHeight - this.font.lineHeight) / 2);
        HtrIconButton decreaseHudScale = new HtrIconButton(settingControlLeft, y, buttonHeight,
                UiTheme.text("Decrease HUD scale"), IconTexture.Icon.MINUS, button -> {
                    var setting = TansClient.preferences().globalHudScale();
                    setting.setValue(Math.max(setting.minimum(), setting.value() - setting.step()));
                    save.run();
                    Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
                });
        positionCompactSettingButton(decreaseHudScale, settingControlLeft, y);
        decreaseHudScale.setTooltip(Tooltip.create(UiTheme.text("Decrease HUD scale")));
        addRenderableWidget(decreaseHudScale);
        addRenderableWidget(new NumericSettingBox(settingControlLeft + 28, y, 68, buttonHeight,
                TansClient.preferences().globalHudScale(), false));
        HtrIconButton increaseHudScale = new HtrIconButton(settingControlLeft + 100, y, buttonHeight,
                UiTheme.text("Increase HUD scale"), IconTexture.Icon.PLUS, button -> {
                    var setting = TansClient.preferences().globalHudScale();
                    setting.setValue(Math.min(setting.maximum(), setting.value() + setting.step()));
                    save.run();
                    Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
                });
        positionCompactSettingButton(increaseHudScale, settingControlLeft + 100, y);
        increaseHudScale.setTooltip(Tooltip.create(UiTheme.text("Increase HUD scale")));
        addRenderableWidget(increaseHudScale);
        y += buttonHeight + HtrMenuSpacing.XS;
        settingsMenuSummaryY = y + Math.max(0, (buttonHeight - this.font.lineHeight) / 2);
        HtrIconButton decreaseMenuSize = new HtrIconButton(settingControlLeft, y, buttonHeight,
                UiTheme.text("Decrease menu size"), IconTexture.Icon.MINUS,
                button -> adjustMenuSetting(TansClient.preferences().menuScale(), -1));
        positionCompactSettingButton(decreaseMenuSize, settingControlLeft, y);
        addRenderableWidget(decreaseMenuSize);
        addRenderableWidget(new NumericSettingBox(settingControlLeft + 28, y, 68, buttonHeight,
                TansClient.preferences().menuScale(), false));
        HtrIconButton increaseMenuSize = new HtrIconButton(settingControlLeft + 100, y, buttonHeight,
                UiTheme.text("Increase menu size"), IconTexture.Icon.PLUS,
                button -> adjustMenuSetting(TansClient.preferences().menuScale(), 1));
        positionCompactSettingButton(increaseMenuSize, settingControlLeft + 100, y);
        addRenderableWidget(increaseMenuSize);
        y += buttonHeight + HtrMenuSpacing.XS;
        settingsOpacitySummaryY = y + Math.max(0, (buttonHeight - this.font.lineHeight) / 2);
        HtrIconButton decreaseMenuOpacity = new HtrIconButton(settingControlLeft, y, buttonHeight,
                UiTheme.text("Decrease menu opacity"), IconTexture.Icon.MINUS,
                button -> adjustMenuSetting(TansClient.preferences().menuOpacity(), -1));
        positionCompactSettingButton(decreaseMenuOpacity, settingControlLeft, y);
        decreaseMenuOpacity.setTooltip(Tooltip.create(UiTheme.text("Decrease menu opacity")));
        addRenderableWidget(decreaseMenuOpacity);
        addRenderableWidget(new NumericSettingBox(settingControlLeft + 28, y, 68, buttonHeight,
                TansClient.preferences().menuOpacity(), true));
        HtrIconButton increaseMenuOpacity = new HtrIconButton(settingControlLeft + 100, y, buttonHeight,
                UiTheme.text("Increase menu opacity"), IconTexture.Icon.PLUS,
                button -> adjustMenuSetting(TansClient.preferences().menuOpacity(), 1));
        positionCompactSettingButton(increaseMenuOpacity, settingControlLeft + 100, y);
        increaseMenuOpacity.setTooltip(Tooltip.create(UiTheme.text("Increase menu opacity")));
        addRenderableWidget(increaseMenuOpacity);
        y += buttonHeight + HtrMenuSpacing.MD;
        settingsServerDescriptionY = y;
        y += paragraphHeight("Enabled by default; blocks optional features that may conflict with server rules.")
                + HtrMenuSpacing.SM;
        serverCompatibleModeButton = Button.builder(
                        UiTheme.text(serverCompatibleModeLabel()),
                        button -> {
                            var setting = TansClient.preferences().serverCompatibleMode();
                            setting.setValue(!setting.value());
                            if (setting.value()) {
                                FullbrightModule.enforceServerSafety();
                            }
                            button.setMessage(UiTheme.text(serverCompatibleModeLabel()));
                            save.run();
                        })
                .bounds(left, y, availableWidth, buttonHeight)
                .build();
        addRenderableWidget(serverCompatibleModeButton);
        y += buttonHeight + HtrMenuSpacing.MD;
        addRenderableWidget(Button.builder(UiTheme.text("Reset all modules"), button -> {
                    for (Module module : modules.all()) {
                        module.resetSettings();
                        if (!module.isLocked() && module.isEnabled()) {
                            module.setEnabled(false);
                        }
                        module.setFavorite(false);
                    }
                    TansClient.preferences().reset();
                    save.run();
                    statusMessage = "Modules restored to defaults.";
                })
                .bounds(left, y, availableWidth, buttonHeight)
                .build());
        y += buttonHeight + HtrMenuSpacing.SM;
        addRenderableWidget(Button.builder(UiTheme.text("Export config"), button -> {
                    try {
                        statusMessage = "Exported to " + TansClient.exportModuleConfig().getFileName();
                    } catch (java.io.IOException error) {
                        statusMessage = error.getMessage();
                    }
                })
                .bounds(left, y, pairWidth, buttonHeight)
                .build());
        addRenderableWidget(Button.builder(UiTheme.text("Import exported config"), button -> {
                    try {
                        TansClient.importExportedModuleConfig();
                        statusMessage = "Imported module configuration.";
                    } catch (java.io.IOException error) {
                        statusMessage = error.getMessage();
                    }
                })
                .bounds(left + pairWidth + HtrMenuSpacing.SM, y, pairWidth, buttonHeight)
                .build());
        y += buttonHeight + HtrMenuSpacing.SM;
        addRenderableWidget(Button.builder(UiTheme.text("FPS benchmark"), button ->
                        Minecraft.getInstance().setScreen(new PerformanceBenchmarkScreen(this)))
                .bounds(left, y, availableWidth, buttonHeight)
                .build());
        settingsToolsBottomY = y + buttonHeight + HtrMenuSpacing.MD;
    }

    private final class NumericSettingBox extends EditBox {
        private final NumberSetting setting;
        private final boolean percentage;

        private NumericSettingBox(int x, int y, int width, int height,
                                  NumberSetting setting, boolean percentage) {
            super(ModuleMenuScreen.this.font, x, y, width, height, UiTheme.text(setting.label()));
            this.setting = setting;
            this.percentage = percentage;
            setMaxLength(24);
            setTooltip(Tooltip.create(UiTheme.text("Type a value and press Enter")));
            resetText();
        }

        private void resetText() {
            BigDecimal value = BigDecimal.valueOf(setting.value());
            setValue((percentage ? value.movePointRight(2) : value)
                    .stripTrailingZeros().toPlainString() + (percentage ? "%" : ""));
        }

        private void commit() {
            double value;
            try {
                value = NumericInput.parse(getValue(), setting.minimum(), setting.maximum(), percentage);
            } catch (IllegalArgumentException error) {
                statusMessage = "Could not set " + setting.label() + ": " + error.getMessage();
                resetText();
                return;
            }
            if (Double.compare(value, setting.value()) != 0) {
                setting.setValue(value);
                save.run();
            }
            statusMessage = "";
            resetText();
        }

        @Override
        public void setFocused(boolean focused) {
            if (!focused && isFocused() && setting != null) {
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

    private static void positionCompactSettingButton(HtrIconButton button, int x, int y) {
        button.setPosition(x, y);
        button.setWidth(24);
        button.setHeight(UiButtonRenderer.BUTTON_HEIGHT);
    }

    private int paragraphHeight(String text) {
        int maxWidth = Math.max(1, this.width - contentLeft - 32);
        return UiText.wrap(this.font, text, maxWidth, 4).size()
                * (this.font.lineHeight + HtrMenuSpacing.XS);
    }

    private void adjustMenuSetting(com.tanlauncher.tansclient.setting.NumberSetting setting, int direction) {
        setting.setValue(Math.max(
                setting.minimum(),
                Math.min(setting.maximum(), setting.value() + setting.step() * direction)
        ));
        save.run();
        Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.SETTINGS));
    }


    private void initProfileControls() {
        String description = "Profile positions, visibility, scale, and module settings are stored independently.";
        int descriptionY = 52 + this.font.lineHeight + HtrMenuSpacing.SM;
        int y = descriptionY + paragraphHeight(description) + HtrMenuSpacing.MD;
        addRenderableWidget(Button.builder(
                        UiTheme.text(UiText.clamp(this.font,
                                "Active HUD profile: " + TansClient.hudProfiles().activeProfile(),
                                Math.max(1, this.width - contentLeft - 32))),
                        button -> {
                            List<String> names = TansClient.hudProfiles().profileNames();
                            int next = (names.indexOf(TansClient.hudProfiles().activeProfile()) + 1) % names.size();
                            TansClient.hudProfiles().select(names.get(next));
                            save.run();
                            Minecraft.getInstance().setScreen(
                                    new ModuleMenuScreen(parent, modules, save, Tab.PROFILES));
                        })
                .bounds(contentLeft, y, Math.min(250, this.width - contentLeft - 20),
                        UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        y += UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.SM;
        addRenderableWidget(Button.builder(UiTheme.text("Edit HUD layouts and profiles"), button ->
                        Minecraft.getInstance().setScreen(new HudEditorScreen(
                                this, modules, TansClient.preferences(), save, TansClient.hudProfiles())))
                .bounds(contentLeft, y, Math.min(250, this.width - contentLeft - 20),
                        UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        profilesListY = y + UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.MD;
    }

    private void initThemeControls() {
        String description = "Choose a coordinated preset or customize the palette; changes apply immediately.";
        themeDescriptionY = 52 + this.font.lineHeight + HtrMenuSpacing.SM;
        themeOverrideDescriptionY = themeDescriptionY + paragraphHeight(description) + HtrMenuSpacing.SM;
        int y = themeOverrideDescriptionY
                + paragraphHeight("The theme is shared by HUD profiles and saved with this Minecraft instance.")
                + HtrMenuSpacing.MD;
        int availableWidth = Math.max(112, this.width - contentLeft - 20);
        int presetWidth = Math.max(52, (availableWidth - HtrMenuSpacing.SM * 4) / 5);
        for (ThemeRegistry.Palette preset : ThemeRegistry.presets()) {
            ThemeConfig theme = new ThemeConfig(
                    preset.primary(), preset.accent(), preset.background(), 12,
                    preset.gradientStart(), preset.gradientMiddle(), preset.gradientEnd(), 135,
                    "tansclient:inter", true, false, ThemeConfig.defaults().designTokens(),
                    0xFF66D49B, 0xFFFF7A7A, preset.id());
            addRenderableWidget(Button.builder(UiTheme.text(preset.label()), button -> {
                        try {
                            TansClient.saveThemeOverride(theme);
                            statusMessage = preset.label() + " theme applied.";
                        } catch (java.io.IOException error) {
                            statusMessage = "Could not save theme: " + error.getMessage();
                        }
                    })
                    .bounds(contentLeft + ThemeRegistry.presets().indexOf(preset) * (presetWidth + HtrMenuSpacing.SM),
                            y, presetWidth, UiButtonRenderer.BUTTON_HEIGHT)
                    .build());
        }
        y += UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.MD;
        ThemeConfig current = TansClient.currentTheme();
        int colorWidth = Math.max(1, (availableWidth - HtrMenuSpacing.SM * 2) / 3);
        addThemeColorControl("Primary", current.primaryColor(), contentLeft, y, colorWidth);
        addThemeColorControl("Accent", current.accentColor(),
                contentLeft + colorWidth + HtrMenuSpacing.SM, y, colorWidth);
        addThemeColorControl("Background", current.backgroundColor(),
                contentLeft + (colorWidth + HtrMenuSpacing.SM) * 2, y, colorWidth);
        y += UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.MD;
        int targetWidth = Math.max(1, (availableWidth - HtrMenuSpacing.SM * 2) / 3);
        for (int index = 0; index < 3; index++) {
            String target = index == 0 ? "Primary" : index == 1 ? "Accent" : "Background";
            addRenderableWidget(Button.builder(UiTheme.text(target), button -> {
                        themePickerTarget = target;
                    })
                    .bounds(contentLeft + index * (targetWidth + HtrMenuSpacing.SM),
                            y, targetWidth, UiButtonRenderer.BUTTON_HEIGHT)
                    .build());
        }
        y += UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.MD;
        themePickerX = contentLeft;
        themePickerY = y;
        y += themePickerSize + HtrMenuSpacing.MD;
        int cornerLeft = contentLeft + availableWidth - 124;
        addRenderableWidget(Button.builder(UiTheme.text("Corner radius: " + current.cornerRadius()), button -> {
                    ThemeConfig next = new ThemeConfig(
                            current.primaryColor(), current.accentColor(), current.backgroundColor(),
                            Math.min(20, current.cornerRadius() + 1),
                            current.gradientStartColor(), current.gradientMiddleColor(), current.gradientEndColor(),
                            current.gradientAngle(), current.fontFamily(), current.blurEnabled(),
                            current.reduceMotion(), current.designTokens(), current.successColor(),
                            current.dangerColor(), current.presetId());
                    try {
                        TansClient.saveThemeOverride(next);
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not save corner radius: " + error.getMessage();
                    }
                })
                .bounds(cornerLeft, y, 124, UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        y += UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.MD;
        addRenderableWidget(Button.builder(UiTheme.text("Use launcher theme"), button -> {
                    try {
                        TansClient.resetThemeOverride();
                        statusMessage = "Launcher theme restored.";
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not restore launcher theme: " + error.getMessage();
                    }
                })
                .bounds(contentLeft, y, availableWidth,
                        UiButtonRenderer.BUTTON_HEIGHT)
                .build());
    }

    private void addThemeColorControl(String label, int color, int x, int y, int width) {
        EditBox field = new EditBox(this.font, x, y, width,
                UiButtonRenderer.BUTTON_HEIGHT, UiTheme.text(label));
        field.setMaxLength(7);
        field.setValue(String.format(Locale.ROOT, "#%06X", color & 0x00FFFFFF));
        field.setHint(UiTheme.text(label));
        field.setResponder(value -> {
            String hex = value.trim();
            if (hex.startsWith("#")) {
                hex = hex.substring(1);
            }
            if (!hex.matches("[0-9A-Fa-f]{6}")) {
                return;
            }
            ThemeConfig current = TansClient.currentTheme();
            int rgb = (int) Long.parseLong(hex, 16);
            ThemeConfig next = switch (label) {
                case "Primary" -> current.withCustomColors(
                        0xFF000000 | rgb, current.accentColor(), current.backgroundColor(),
                        current.cornerRadius());
                case "Accent" -> current.withCustomColors(
                        current.primaryColor(), 0xFF000000 | rgb, current.backgroundColor(),
                        current.cornerRadius());
                default -> current.withCustomColors(
                        current.primaryColor(), current.accentColor(), 0xFF000000 | rgb,
                        current.cornerRadius());
            };
            TansClient.previewThemeOverride(next);
            try {
                TansClient.saveThemeOverride(next);
                statusMessage = label + " theme color applied.";
            } catch (java.io.IOException error) {
                statusMessage = "Could not save " + label.toLowerCase(Locale.ROOT) + " color.";
            }
        });
        addRenderableWidget(field);
    }

    private void initScrollableTabContent() {
        tabWidgets.clear();
        int contentBottom = Math.max(TAB_CONTENT_TOP + 1, this.height - TAB_CONTENT_BOTTOM);
        for (GuiEventListener child : children()) {
            if (child instanceof AbstractWidget widget
                    && widget.getX() >= contentLeft
                    && widget.getY() >= TAB_CONTENT_TOP) {
                tabWidgets.add(new WidgetPosition(widget, widget.getY()));
            }
        }

        tabContentHeight = switch (selectedTab) {
            case SETTINGS -> tabWidgets.stream().mapToInt(position ->
                    position.baseY() + position.widget().getHeight()).max().orElse(TAB_CONTENT_TOP);
            case THEME -> TAB_CONTENT_TOP + 260;
            case PROFILES -> profilesListY + TansClient.hudProfiles().profileNames().size() * 38;
            case CHANGELOG -> TAB_CONTENT_TOP + 260;
            case CREDITS -> TAB_CONTENT_TOP + 520;
            case MODS -> contentBottom;
        };
        for (WidgetPosition position : tabWidgets) {
            tabContentHeight = Math.max(tabContentHeight, position.baseY() + position.widget().getHeight());
        }
        tabContentMaxScroll = Math.max(0, tabContentHeight - (contentBottom - TAB_CONTENT_TOP));
        tabContentScroll = Math.min(tabContentScroll, tabContentMaxScroll);
        updateScrollableTabWidgets();
    }

    private void updateScrollableTabWidgets() {
        int contentBottom = this.height - TAB_CONTENT_BOTTOM;
        for (WidgetPosition position : tabWidgets) {
            int y = position.baseY() - tabContentScroll;
            position.widget().setY(y);
            position.widget().visible = y >= TAB_CONTENT_TOP
                    && y + position.widget().getHeight() <= contentBottom;
        }
    }

    private void drawTabHeading(GuiGraphics graphics, String text, int y) {
        graphics.drawString(this.font, UiTheme.text(text), contentLeft, y - tabContentScroll, UiTheme.TEXT);
    }

    private void drawTabParagraph(GuiGraphics graphics, String text, int y) {
        int maxWidth = Math.max(1, this.width - contentLeft - 32);
        List<String> lines = UiText.wrap(this.font, text, maxWidth, 4);
        for (int index = 0; index < lines.size(); index++) {
            graphics.drawString(this.font, UiTheme.text(lines.get(index)), contentLeft,
                    y + index * (this.font.lineHeight + HtrMenuSpacing.XS) - tabContentScroll,
                    UiTheme.TEXT_SECONDARY);
        }
    }

    private void renderTabContentScrollbar(GuiGraphics graphics) {
        if (tabContentMaxScroll <= 0) {
            return;
        }
        int left = this.width - 8;
        int top = TAB_CONTENT_TOP;
        int trackHeight = this.height - TAB_CONTENT_TOP - TAB_CONTENT_BOTTOM;
        int thumbHeight = Math.max(20, trackHeight * trackHeight / tabContentHeight);
        int thumbTop = top + (trackHeight - thumbHeight) * tabContentScroll / tabContentMaxScroll;
        graphics.fill(left, top, left + 2, top + trackHeight, UiTheme.BORDER);
        graphics.fill(left - 1, thumbTop, left + 3, thumbTop + thumbHeight, UiTheme.ACCENT);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        double opacity = TansClient.preferences().menuOpacity().value();
        int mappedMouseX = (int) Math.round(MenuScale.mapX(mouseX, this.width));
        int mappedMouseY = (int) Math.round(MenuScale.mapY(mouseY, this.height));
        UiScreenTheme.applyBackground(graphics);
        MenuScale.push(graphics, this.width, this.height);
        graphics.pose().pushMatrix();
        int panelRight = this.width - 4;
        int panelBottom = this.height - 4;
        int panelAlpha = Math.round((float) (Math.max(0.85, Math.min(0.90, opacity)) * 255));
        UiShape.rounded(graphics, 4, 4, panelRight, panelBottom,
                UiTheme.BORDER, UiMetrics.RADIUS_SMALL + 2);
        UiShape.rounded(graphics, 5, 5, panelRight - 1, panelBottom - 1,
                MenuScale.withAlpha(UiTheme.PANEL, panelAlpha / 255.0), UiMetrics.RADIUS_SMALL + 1);
        UiShape.rounded(graphics, 5, 5, panelRight - 1, 36,
                MenuScale.withAlpha(UiTheme.HEADER, panelAlpha / 255.0), UiMetrics.RADIUS_SMALL + 1);
        graphics.fill(5, 35, panelRight - 1, 36, UiTheme.ACCENT);
        UiText.drawTracked(graphics, this.font, tabDisplayTitle(selectedTab, 120).toUpperCase(Locale.ROOT),
                92, 12, UiTheme.TEXT, 1);

        renderSidebar(graphics, opacity);
        if (selectedTab == Tab.MODS) {
            renderModuleCards(graphics, mappedMouseX, mappedMouseY);
        } else {
            graphics.enableScissor(contentLeft, TAB_CONTENT_TOP,
                    Math.max(contentLeft + 1, this.width - 16), this.height - TAB_CONTENT_BOTTOM);
            if (selectedTab == Tab.SETTINGS) {
                renderSettings(graphics);
            } else if (selectedTab == Tab.THEME) {
                renderTheme(graphics);
            } else if (selectedTab == Tab.PROFILES) {
                renderProfiles(graphics);
            } else if (selectedTab == Tab.CHANGELOG) {
                renderChangelog(graphics);
            } else {
                renderCredits(graphics);
            }
            graphics.disableScissor();
            renderTabContentScrollbar(graphics);
        }

        if (!statusMessage.isBlank()) {
            graphics.drawString(this.font, UiTheme.text(UiText.clamp(this.font,
                            statusMessage, Math.max(1, this.width - contentLeft - 24))),
                    contentLeft, this.height - 18,
                    statusMessage.startsWith("Could not") ? UiTheme.DANGER : UiTheme.TEXT_SECONDARY, false);
        }
        super.render(
                graphics,
                mappedMouseX,
                mappedMouseY,
                delta
        );
        if (profileDropdownOpen) {
            renderProfileDropdown(graphics, mappedMouseX, mappedMouseY);
        }
        graphics.pose().popMatrix();
        MenuScale.pop(graphics);
    }

    private Component profileLabel() {
        return UiTheme.text(UiText.clamp(
                this.font, TansClient.hudProfiles().activeProfile(),
                Math.max(1, sidebarWidth - 24)));
    }

    private int profileDropdownTop() {
        int dropdownHeight = profileDropdownVisibleRows() * UiTheme.CONTROL_HEIGHT;
        int below = profileButton.getY() + profileButton.getHeight() + HtrMenuSpacing.XS;
        return below + dropdownHeight <= this.height - HtrMenuSpacing.SM
                ? below
                : Math.max(HtrMenuSpacing.SM, profileButton.getY() - dropdownHeight - HtrMenuSpacing.XS);
    }

    private boolean profileDropdownContains(double x, double y) {
        if (profileButton == null) {
            return false;
        }
        int top = profileDropdownTop();
        int width = profileButton.getWidth();
        int height = profileDropdownVisibleRows() * UiTheme.CONTROL_HEIGHT;
        return x >= profileButton.getX() && x < profileButton.getX() + width
                && y >= top && y < top + height;
    }

    private int profileDropdownVisibleRows() {
        return Math.max(1, Math.min(TansClient.hudProfiles().profileNames().size(),
                Math.max(1, (this.height - HtrMenuSpacing.LG) / UiTheme.CONTROL_HEIGHT)));
    }

    private void renderProfileDropdown(GuiGraphics graphics, int mouseX, int mouseY) {
        int top = profileDropdownTop();
        int left = profileButton.getX();
        int width = profileButton.getWidth();
        List<String> names = TansClient.hudProfiles().profileNames();
        int visibleRows = profileDropdownVisibleRows();
        int bottom = top + visibleRows * UiTheme.CONTROL_HEIGHT;
        UiShape.glassPanel(graphics, left, top, left + width, bottom, UiTheme.RADIUS_SMALL);
        for (int row = 0; row < visibleRows; row++) {
            int index = profileDropdownScroll + row;
            if (index >= names.size()) {
                break;
            }
            int rowTop = top + row * UiTheme.CONTROL_HEIGHT;
            String name = names.get(index);
            boolean active = name.equals(TansClient.hudProfiles().activeProfile());
            boolean hovered = mouseX >= left && mouseX < left + width
                    && mouseY >= rowTop && mouseY < rowTop + UiTheme.CONTROL_HEIGHT;
            if (active || hovered) {
                graphics.fill(left + 1, rowTop, left + width - 1, rowTop + UiTheme.CONTROL_HEIGHT,
                        UiTheme.withAlpha(UiTheme.ACCENT, active ? 44 : 24));
            }
            graphics.drawString(this.font, UiTheme.text(UiText.clamp(this.font, name, width - 16)),
                    left + HtrMenuSpacing.SM, rowTop + HtrMenuSpacing.SM,
                    active ? UiTheme.ACCENT : UiTheme.TEXT);
        }
    }

    private void saveAsNewProfile() {
        List<String> names = TansClient.hudProfiles().profileNames();
        String base = TansClient.hudProfiles().activeProfile();
        int copyNumber = 1;
        String candidate = profileCopyName(base, copyNumber);
        while (containsProfileIgnoreCase(names, candidate)) {
            candidate = profileCopyName(base, ++copyNumber);
        }
        try {
            TansClient.hudProfiles().create(candidate);
            save.run();
            profileButton.setMessage(profileLabel());
            statusMessage = "Saved new HUD profile: " + candidate;
        } catch (IllegalArgumentException error) {
            statusMessage = "Could not save HUD profile: " + error.getMessage();
        }
    }

    private static String profileCopyName(String source, int copyNumber) {
        String suffix = copyNumber == 1 ? " Copy" : " Copy " + copyNumber;
        int baseLength = Math.max(1, 32 - suffix.length());
        return source.substring(0, Math.min(source.length(), baseLength)).trim() + suffix;
    }

    private void renderModuleCards(GuiGraphics graphics, int mouseX, int mouseY) {
        int contentWidth = moduleGridWidth();
        int columns = columnsForContent(contentWidth);
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        int top = moduleCardsTop();
        int viewportHeight = cardViewportHeight();
        animateCardScroll();
        updateCardWidgets(columns, viewportHeight);
        int stride = cardHeight + CARD_GAP;
        int firstRow = Math.max(0, (int) Math.floor(displayedScrollOffset / stride));
        int start = Math.min(filteredModules.size(), firstRow * columns);
        int lastRow = (int) Math.ceil((displayedScrollOffset + viewportHeight) / stride);
        int end = Math.min(filteredModules.size(),
                Math.max(start, lastRow * columns));
        long now = System.nanoTime();
        double hoverElapsed = lastCardHoverFrameNanos == 0
                ? 0.0
                : Math.min(0.05, Math.max(0.0, now - lastCardHoverFrameNanos) / 1_000_000_000.0);
        lastCardHoverFrameNanos = now;
        float hoverStep = UiTheme.REDUCE_MOTION
                ? 1.0F
                : (float) Math.min(1.0, hoverElapsed / 0.18);

        graphics.enableScissor(contentLeft, top, contentLeft + contentWidth, top + viewportHeight);
        for (int index = start; index < end; index++) {
            Module module = filteredModules.get(index);
            int rowIndex = index / columns;
            int column = index % columns;
            int left = contentLeft + column * (cardWidth + CARD_GAP);
            int cardTop = top + rowIndex * stride - (int) Math.round(displayedScrollOffset);
            boolean hovered = mouseX >= left && mouseX < left + cardWidth
                    && mouseY >= cardTop && mouseY < cardTop + cardHeight;
            float previousHover = cardHoverStrength[index];
            float targetHover = hovered ? 1.0F : 0.0F;
            float hoverStrength = previousHover + (targetHover - previousHover) * hoverStep;
            cardHoverStrength[index] = hoverStrength;
            UiButtonRenderer.drawCardSurface(graphics, left, cardTop, cardWidth, cardHeight, hoverStrength);

            int cardPadding = cardHorizontalPadding(cardWidth);
            int textGap = cardTextGap();
            int iconSize = cardIconSize();
            int iconCenterY = cardTop + cardPadding + iconSize / 2;
            IconTexture.drawModule(graphics, module.id(), left + cardWidth / 2, iconCenterY, iconSize);
            int titleY = cardTop + cardPadding + iconSize + textGap;
            graphics.drawCenteredString(this.font, UiTheme.text(cardTitles.getOrDefault(
                            module, moduleTitles.getOrDefault(module, module.name()))),
                    left + cardWidth / 2, titleY, UiTheme.TEXT);
            List<String> descriptionLines = cardDescriptionLines.getOrDefault(module, List.of());
            if (descriptionLines.isEmpty()) {
                descriptionLines = List.of("Configure " + cardTitles.getOrDefault(module, module.name()) + ".");
            }
            int descriptionY = titleY + this.font.lineHeight + HtrMenuSpacing.XS;
            for (int line = 0; line < descriptionLines.size(); line++) {
                graphics.drawCenteredString(this.font, UiTheme.text(descriptionLines.get(line)),
                        left + cardWidth / 2, descriptionY + line * (this.font.lineHeight + 1),
                        UiTheme.TEXT_SECONDARY);
            }
            if (module.isNew()) {
                UiShape.rounded(graphics, left + cardWidth - cardPadding - 36, cardTop + cardPadding,
                        left + cardWidth - cardPadding, cardTop + cardPadding + 14,
                        UiTheme.CARD_HOVER, UiTheme.RADIUS_SMALL);
                UiText.drawTrackedCentered(graphics, this.font, "NEW",
                        left + cardWidth - cardPadding - 18, cardTop + cardPadding + 3,
                        UiTheme.ACCENT, 0);
            }
        }

        graphics.disableScissor();

        if (filteredModules.isEmpty()) {
            graphics.drawCenteredString(this.font, UiTheme.text("No modules match this search."),
                    contentLeft + contentWidth / 2, top + viewportHeight / 2, UiTheme.TEXT_SECONDARY);
        }
        int totalRows = (filteredModules.size() + columns - 1) / columns;
        double maximumScroll = maximumCardScrollOffset(columns, viewportHeight);
        if (maximumScroll > 0) {
            int trackX = contentLeft + contentWidth + HtrMenuSpacing.XS;
            int trackTop = top;
            int trackHeight = viewportHeight;
            int contentHeight = totalRows * (cardHeight + CARD_GAP) - CARD_GAP;
            int thumbHeight = Math.min(trackHeight,
                    Math.max(24, trackHeight * trackHeight / Math.max(1, contentHeight)));
            int thumbTop = trackTop + (int) Math.round(
                    (trackHeight - thumbHeight) * displayedScrollOffset / maximumScroll);
            graphics.fill(trackX, trackTop, trackX + 2, trackTop + trackHeight, UiTheme.BORDER);
            graphics.fill(trackX - 1, thumbTop, trackX + 3, thumbTop + thumbHeight, UiTheme.ACCENT);
        }
    }

    private void updateCardTextLayout(int cardWidth) {
        int availableWidth = Math.max(1, cardWidth - cardHorizontalPadding(cardWidth) * 2);
        if (availableWidth == cardTextWidth) {
            return;
        }
        cardTextWidth = availableWidth;
        cardTitles.clear();
        cardDescriptionLines.clear();
        for (Module module : modules.all()) {
            cardTitles.put(module, UiText.clamp(this.font,
                    moduleTitles.getOrDefault(module, module.name()), availableWidth));
            cardDescriptionLines.put(module, UiText.wrap(this.font,
                    moduleDescriptions.getOrDefault(module, module.description()),
                    availableWidth, UiMetrics.CARD_DESCRIPTION_LINES));
        }
    }

    private int columnsForContent(int contentWidth) {
        return contentWidth >= 504 ? 3 : contentWidth >= 316 ? 2 : 1;
    }

    private int calculateCardHeight() {
        return this.width < 700 ? 104 : 112;
    }

    private int moduleGridWidth() {
        return Math.max(1, this.width - contentLeft - HtrMenuSpacing.XL - HtrMenuSpacing.MD);
    }

    private static int cardHorizontalPadding(int cardWidth) {
        return cardWidth >= 160 ? HtrMenuSpacing.MD : HtrMenuSpacing.SM;
    }

    private int cardTextGap() {
        return this.width < 700 ? 3 : HtrMenuSpacing.XS;
    }

    private int cardIconSize() {
        return this.width < 700 ? 14 : 16;
    }

    private int cardButtonHeight() {
        return cardHeight >= 88 ? 16 : 14;
    }

    private int cardViewportHeight() {
        return Math.max(1, this.height - moduleCardsTop() - CONTENT_BOTTOM);
    }

    private int moduleCardsTop() {
        int base = Math.max(Minecraft.getInstance().player != null ? 112 : CONTENT_TOP,
                moduleControlsBottom);
        return base;
    }

    private double maximumCardScrollOffset(int columns, int viewportHeight) {
        int totalRows = (filteredModules.size() + columns - 1) / columns;
        int contentHeight = Math.max(0, totalRows * (cardHeight + CARD_GAP) - CARD_GAP);
        return Math.max(0, contentHeight - viewportHeight);
    }

    private void renderSidebar(GuiGraphics graphics, double opacity) {
        int sidebarLeft = 4;
        int sidebarRight = sidebarLeft + sidebarWidth;
        int alpha = Math.round((float) (Math.max(0.85, Math.min(0.90, opacity)) * 255));
        UiShape.rounded(graphics, sidebarLeft, 36, sidebarRight, this.height - 4,
                MenuScale.withAlpha(UiTheme.SIDEBAR, alpha / 255.0), 6);
        graphics.fill(sidebarRight - 1, 36, sidebarRight, this.height - 4, UiTheme.BORDER);
        graphics.drawString(this.font, UiTheme.text("MODS & OPTIONS"),
                sidebarLeft + 8, 84, UiTheme.TEXT_MUTED, false);
        graphics.drawString(this.font, UiTheme.text("PERSONALIZATION"),
                sidebarLeft + 8, 178, UiTheme.TEXT_MUTED, false);
        graphics.drawString(this.font, UiTheme.text("INFO"),
                sidebarLeft + 8, 218, UiTheme.TEXT_MUTED, false);
        UiText.drawTracked(graphics, this.font, "PROFILE", sidebarLeft + 8, 41, UiTheme.TEXT_MUTED, 1);
        graphics.fill(sidebarLeft + 8, 74, sidebarRight - 8, 75, UiTheme.BORDER);
        graphics.drawString(this.font, UiTheme.text(sidebarWidth < 140 ? "CONFIG" : "CONFIGURATION"),
                sidebarLeft + 8, Math.max(88, this.height - HtrMenuSpacing.MD
                        - (sidebarEditHud.getHeight() + HtrMenuSpacing.SM) * 4
                        - this.font.lineHeight - HtrMenuSpacing.SM),
                UiTheme.TEXT_MUTED, false);
        graphics.drawString(this.font, UiTheme.text("HTR " + ownModVersion()),
                        sidebarLeft + 8, this.height - 18, UiTheme.TEXT_MUTED, false);
    }

    private static int surfaceColor(double opacity) {
        return MenuScale.withAlpha(UiTheme.CARD, Math.min(0.9, opacity + 0.18));
    }

    private void renderSettings(GuiGraphics graphics) {
        drawTabHeading(graphics, "MODULE SETTINGS", 74);
        drawTabParagraph(graphics,
                "The menu key can also be changed from Minecraft's Controls screen.", settingsIntroY);
        graphics.drawString(this.font, UiTheme.text("HUD scale"),
                contentLeft, settingsScaleLabelY - tabContentScroll, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, UiTheme.text("Menu size"),
                contentLeft, settingsMenuSummaryY - tabContentScroll, UiTheme.TEXT_SECONDARY);
        graphics.drawString(this.font, UiTheme.text("Menu opacity"),
                contentLeft, settingsOpacitySummaryY - tabContentScroll, UiTheme.TEXT_SECONDARY);
        drawTabParagraph(graphics,
                "Enabled by default; blocks optional features that may conflict with server rules.",
                settingsServerDescriptionY);
    }


    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        double mappedX = MenuScale.mapX(mouseX, this.width);
        double mappedY = MenuScale.mapY(mouseY, this.height);
        if (profileDropdownOpen && profileDropdownContains(mappedX, mappedY)) {
            int maximum = Math.max(0,
                    TansClient.hudProfiles().profileNames().size() - profileDropdownVisibleRows());
            profileDropdownScroll = Math.max(0, Math.min(maximum,
                    profileDropdownScroll + (verticalAmount < 0 ? 1 : -1)));
            return true;
        }
        if (selectedTab == Tab.MODS && !filteredModules.isEmpty()) {
            int contentWidth = moduleGridWidth();
            int columns = columnsForContent(contentWidth);
            int steps = CursorScrollModule.instance() != null
                    && CursorScrollModule.instance().isEnabled()
                    ? CursorScrollModule.instance().scrollSteps(verticalAmount)
                    : 1;
            int viewportHeight = cardViewportHeight();
            double maximum = maximumCardScrollOffset(columns, viewportHeight);
            scrollOffset = Math.max(0, Math.min(maximum,
                    scrollOffset - verticalAmount * 44.0 * steps));
            updateCardWidgets(columns, viewportHeight);
            return true;
        }
        if (selectedTab != Tab.MODS && tabContentMaxScroll > 0) {
            tabContentScroll = Math.max(0, Math.min(tabContentMaxScroll,
                    tabContentScroll + (verticalAmount < 0 ? 28 : -28)));
            updateScrollableTabWidgets();
            return true;
        }
        return super.mouseScrolled(
                mappedX,
                mappedY,
                horizontalAmount,
                verticalAmount
        );
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(
                MenuScale.mapX(mouseX, this.width),
                MenuScale.mapY(mouseY, this.height)
        );
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        MouseButtonEvent baseMapped = MenuScale.map(event, this.width, this.height);
        MouseButtonEvent mapped = baseMapped;
        if (getFocused() instanceof NumericSettingBox box && !box.isMouseOver(mapped.x(), mapped.y())) {
            box.setFocused(false);
        }
        if (event.button() == 0 && selectedTab == Tab.THEME
                && themeWheelContains(mapped.x(), mapped.y())) {
            draggingThemePicker = true;
            updateThemeFromWheel(mapped.x(), mapped.y());
            return true;
        }
        if (profileDropdownOpen) {
            if (event.button() == 0 && profileDropdownContains(mapped.x(), mapped.y())) {
                List<String> names = TansClient.hudProfiles().profileNames();
                int row = (int) ((mapped.y() - profileDropdownTop()) / UiTheme.CONTROL_HEIGHT);
                int index = profileDropdownScroll + row;
                if (index >= 0 && index < names.size()) {
                    TansClient.hudProfiles().select(names.get(index));
                    profileButton.setMessage(profileLabel());
                    profileDropdownOpen = false;
                    save.run();
                    return true;
                }
            }
            profileDropdownOpen = false;
        }
        int top = selectedTab == Tab.MODS ? moduleCardsTop() : TAB_CONTENT_TOP;
        int bottom = selectedTab == Tab.MODS
                ? moduleCardsTop() + cardViewportHeight()
                : this.height - TAB_CONTENT_BOTTOM;
        if (isScrollbarX(mapped.x()) && mapped.y() >= top && mapped.y() <= bottom
                && (selectedTab == Tab.MODS || tabContentMaxScroll > 0)) {
            draggingScrollbar = true;
            updateScrollFromY(mapped.y());
            return true;
        }
        return super.mouseClicked(mapped, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggingScrollbar = false;
        draggingThemePicker = false;
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        return super.mouseReleased(mapped);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        MouseButtonEvent baseMapped = MenuScale.map(event, this.width, this.height);
        MouseButtonEvent mapped = baseMapped;
        if (draggingThemePicker && selectedTab == Tab.THEME) {
            updateThemeFromWheel(mapped.x(), mapped.y());
            return true;
        }
        if (draggingScrollbar) {
            updateScrollFromY(mapped.y());
            return true;
        }
        return super.mouseDragged(
                mapped,
                dragX / MenuScale.valueX(),
                dragY / MenuScale.valueY()
        );
    }

    private boolean isScrollbarX(double x) {
        return selectedTab == Tab.MODS
                ? x >= this.width - 34 && x <= this.width - 18
                : x >= this.width - 16 && x <= this.width - 4;
    }

    private boolean themeWheelContains(double x, double y) {
        int top = themePickerY - tabContentScroll;
        int centerX = themePickerX + themePickerSize / 2;
        int centerY = top + themePickerSize / 2;
        double dx = x - centerX;
        double dy = y - centerY;
        return dx * dx + dy * dy <= (themePickerSize / 2.0) * (themePickerSize / 2.0);
    }

    private void updateThemeFromWheel(double x, double y) {
        int top = themePickerY - tabContentScroll;
        int centerX = themePickerX + themePickerSize / 2;
        int centerY = top + themePickerSize / 2;
        double dx = x - centerX;
        double dy = y - centerY;
        double distance = Math.sqrt(dx * dx + dy * dy);
        double radius = themePickerSize / 2.0;
        if (distance > radius) {
            return;
        }
        float hue = (float) ((Math.toDegrees(Math.atan2(dy, dx)) + 360.0) % 360.0);
        float saturation = (float) Math.min(1.0, distance / radius);
        int rgb = ThemeRegistry.hsvToColor(hue, saturation, 1.0F);
        ThemeConfig current = TansClient.currentTheme();
        ThemeConfig next = switch (themePickerTarget) {
            case "Primary" -> current.withCustomColors(rgb,
                    current.accentColor(), current.backgroundColor(), current.cornerRadius());
            case "Background" -> current.withCustomColors(
                    current.primaryColor(), current.accentColor(), rgb, current.cornerRadius());
            default -> current.withCustomColors(
                    current.primaryColor(), rgb, current.backgroundColor(), current.cornerRadius());
        };
        TansClient.previewThemeOverride(next);
        try {
            TansClient.saveThemeOverride(next);
            statusMessage = themePickerTarget + " theme color applied.";
        } catch (java.io.IOException error) {
            statusMessage = "Could not save " + themePickerTarget.toLowerCase(Locale.ROOT) + " color.";
        }
    }

    private void updateScrollFromY(double y) {
        if (selectedTab != Tab.MODS) {
            int trackTop = TAB_CONTENT_TOP;
            int trackHeight = this.height - TAB_CONTENT_TOP - TAB_CONTENT_BOTTOM;
            double progress = (y - trackTop) / Math.max(1, trackHeight);
            tabContentScroll = Math.max(0, Math.min(tabContentMaxScroll,
                    (int) Math.round(progress * tabContentMaxScroll)));
            updateScrollableTabWidgets();
            return;
        }
        int contentWidth = moduleGridWidth();
        int columns = columnsForContent(contentWidth);
        int viewportHeight = cardViewportHeight();
        double maximum = maximumCardScrollOffset(columns, viewportHeight);
        double progress = (y - moduleCardsTop()) / Math.max(1, viewportHeight);
        scrollOffset = Math.max(0, Math.min(maximum, progress * maximum));
        updateCardWidgets(columns, viewportHeight);
    }

    @Override
    public void onClose() {
        save.run();
        Minecraft.getInstance().setScreen(parent);
    }

    void showTab(Tab tab) {
        if (selectedTab == tab) {
            return;
        }
        Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, tab));
    }

    private void selectTab(Tab tab) {
        showTab(tab);
    }


    private void refreshCards() {
        filteredModules.clear();
        String query = searchText.toLowerCase(Locale.ROOT).trim();
        for (Module module : modules.all()) {
            if (!matchesFilter(module)
                    || !ModuleSearch.matches(query, module.name(), module.description())) {
                continue;
            }
            filteredModules.add(module);
        }
        LOGGER.debug("Module library displayed {} of {} registered modules (filter={}, query={})",
                filteredModules.size(), modules.all().size(), selectedFilter, query);
        Comparator<Module> comparator = Comparator
                .comparing((Module module) -> !module.isFavorite())
                .thenComparing(module -> sortByCategory ? module.category().ordinal() : 0)
                .thenComparing(Module::name, String.CASE_INSENSITIVE_ORDER);
        filteredModules.sort(comparator);
        filteredModuleIndices.clear();
        for (int index = 0; index < filteredModules.size(); index++) {
            filteredModuleIndices.put(filteredModules.get(index), index);
        }
        cardHoverStrength = new float[filteredModules.size()];
        for (CardWidgets widgets : cardWidgets.values()) {
            widgets.status.setMessage(UiTheme.text(statusText(widgets.module)));
            widgets.favorite.setTooltip(Tooltip.create(UiTheme.text(
                    (widgets.module.isFavorite() ? "Remove " : "Add ") + widgets.module.name()
                            + (widgets.module.isFavorite() ? " from" : " to") + " favorites")));
        }

        int contentWidth = moduleGridWidth();
        int columns = columnsForContent(contentWidth);
        int viewportHeight = cardViewportHeight();
        double maximum = maximumCardScrollOffset(columns, viewportHeight);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maximum));
        displayedScrollOffset = Math.max(0, Math.min(displayedScrollOffset, maximum));
        updateCardWidgets(columns, viewportHeight);
    }

    private void updateCardWidgets(int columns, int viewportHeight) {
        int contentWidth = moduleGridWidth();
        int cardWidth = Math.max(1, (contentWidth - CARD_GAP * (columns - 1)) / columns);
        int stride = cardHeight + CARD_GAP;
        int firstRow = Math.max(0, (int) Math.floor(displayedScrollOffset / stride));
        int start = Math.min(filteredModules.size(), firstRow * columns);
        int lastRow = (int) Math.ceil((displayedScrollOffset + viewportHeight) / stride);
        int end = Math.min(filteredModules.size(),
                Math.max(start, lastRow * columns));
        for (CardWidgets widgets : visibleCardWidgets) {
            widgets.status.visible = false;
            widgets.gear.visible = false;
            widgets.favorite.visible = false;
            widgets.status.active = false;
            widgets.gear.active = false;
            widgets.favorite.active = false;
            Integer index = filteredModuleIndices.get(widgets.module);
            if (index != null && index < cardHoverStrength.length) {
                cardHoverStrength[index] = 0.0F;
            }
        }
        visibleCardWidgets.clear();

        for (int index = start; index < end; index++) {
            Module module = filteredModules.get(index);
            CardWidgets widgets = cardWidgets.get(module);
            if (widgets == null) {
                continue;
            }
            int column = index % columns;
            int row = index / columns;
            int left = contentLeft + column * (cardWidth + CARD_GAP);
            int cardTop = moduleCardsTop() + row * stride - (int) Math.round(displayedScrollOffset);
            boolean fullyVisible = cardTop >= moduleCardsTop()
                    && cardTop + cardHeight <= moduleCardsTop() + viewportHeight;
            if (!fullyVisible) {
                cardHoverStrength[index] = 0.0F;
                continue;
            }

            int padding = cardHorizontalPadding(cardWidth);
            int controlHeight = cardButtonHeight();
            int controlGap = HtrMenuSpacing.SM;
            widgets.favorite.setPosition(left + padding, cardTop + padding);
            widgets.favorite.setWidth(18);
            widgets.favorite.setHeight(18);
            int controlY = cardTop + cardHeight - padding - controlHeight;
            int statusWidth = Math.max(96, Math.min(132, cardWidth * 9 / 20));
            int optionsWidth = Math.max(96, cardWidth - padding * 2 - statusWidth - controlGap);
            widgets.gear.setPosition(left + cardWidth - padding - optionsWidth, controlY);
            widgets.gear.setWidth(optionsWidth);
            widgets.gear.setHeight(controlHeight);
            widgets.status.setPosition(left + padding, controlY);
            widgets.status.setWidth(statusWidth);
            widgets.status.setHeight(controlHeight);
            widgets.status.visible = true;
            widgets.gear.visible = true;
            widgets.favorite.visible = module.isFavorite() || cardHoverStrength[index] > 0.05F;
            widgets.status.active = !module.isLocked();
            widgets.gear.active = !module.isLocked();
            widgets.favorite.active = true;
            visibleCardWidgets.add(widgets);
        }
    }

    private void animateCardScroll() {
        long now = System.nanoTime();
        if (lastScrollFrameNanos == 0) {
            lastScrollFrameNanos = now;
        }
        double elapsedSeconds = Math.min(0.05, (now - lastScrollFrameNanos) / 1_000_000_000.0);
        lastScrollFrameNanos = now;
        double blend = UiTheme.REDUCE_MOTION ? 1.0 : 1.0 - Math.exp(-14.0 * elapsedSeconds);
        displayedScrollOffset += (scrollOffset - displayedScrollOffset) * blend;
        if (Math.abs(scrollOffset - displayedScrollOffset) < 0.1) {
            displayedScrollOffset = scrollOffset;
        }
    }

    private boolean matchesFilter(Module module) {
        return ClientMenuPhase3.matchesFilter(
                selectedFilter,
                module.category().name(),
                module.id(),
                module.isFavorite(),
                module.isNew());
    }

    private static String moduleCategoryLabel(Module module) {
        if (module.category() == ModuleCategory.COMBAT
                || COMBAT_FILTER_IDS.contains(module.id())) {
            return "COMBAT / PVP";
        }
        if (module.category() == ModuleCategory.SERVER) {
            return "HUD / SERVER";
        }
        if (module.category() == ModuleCategory.MECHANIC) {
            return "UTILITY";
        }
        if (module.id().equals("particle-changer")) {
            return "VISUAL / PERFORMANCE";
        }
        return module.category().name();
    }

    private static String statusText(Module module) {
        if (module.isLocked()) {
            return "LOCKED";
        }
        return module.isEnabled() ? "ENABLED" : "DISABLED";
    }

    private static String hudEditModeLabel() {
        return "HUD edit: " + (TansClient.preferences().hudEditMode().value() ? "On" : "Off");
    }

    private static String serverCompatibleModeLabel() {
        return "Server-compatible: "
                + (TansClient.preferences().serverCompatibleMode().value() ? "On" : "Off");
    }

    private static String themeColorText() {
        String preset = TansClient.currentTheme().presetId();
        return ThemeRegistry.CUSTOM_ID.equals(preset)
                ? String.format(Locale.ROOT, "Theme: Custom (#%06X)",
                        TansClient.currentTheme().accentColor() & 0x00FFFFFF)
                : "Theme: " + ThemeRegistry.preset(preset).label();
    }

    private String trimToWidth(String text, int width) {
        return UiText.clamp(this.font, text, width);
    }

    private static String trim(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength - 1) + "...";
    }



    static String tabDisplayTitle(Tab tab, int width) {
        String title = tab.title();
        if (width >= 116 && UiButtonRenderer.measureLabel(title) + 20 <= width) {
            return title;
        }
        if (width < 70) {
            return switch (tab) {
                case MODS -> "MOD";
                case SETTINGS -> "SET";
                case THEME -> "THEME";
                case PROFILES -> "PRO";
                case CHANGELOG -> "LOG";
                case CREDITS -> "MODS";
            };
        }
        return switch (tab) {
            case MODS -> "MODS";
            case SETTINGS -> "SET";
            case THEME -> "THEMES";
            case PROFILES -> "PROF";
            case CHANGELOG -> "CHANGES";
            case CREDITS -> "BUNDLED MODS";
        };
    }

    enum Tab {
        MODS("MODS", IconTexture.Icon.MODULES),
        SETTINGS("SETTINGS", IconTexture.Icon.GEAR),
        THEME("THEMES", IconTexture.Icon.THEME),
        PROFILES("PROFILES", IconTexture.Icon.ACCOUNT),
        CHANGELOG("CHANGELOG", IconTexture.Icon.EDIT),
        CREDITS("BUNDLED MODS", IconTexture.Icon.MODULES);

        private final String title;
        private final IconTexture.Icon icon;

        Tab(String title, IconTexture.Icon icon) {
            this.title = title;
            this.icon = icon;
        }

        String title() {
            return title;
        }

        IconTexture.Icon icon() {
            return icon;
        }
    }

    private static final class AccentActionButton extends Button implements ThemedButtonContent {
        private AccentActionButton(int x, int y, int width, int height, Component label, OnPress onPress) {
            super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            UiButtonRenderer.drawIconLabelGroup(
                    graphics, this, getMessage(), IconTexture.Icon.MOVE,
                    getX() + width / 2, getY() + height / 2,
                    Math.max(1, width - 12), 12, 6);
        }
    }

    static final class MenuChipButton extends Button implements ThemedButtonContent {
        private final BooleanSupplier selected;
        private final IconTexture.Icon icon;

        MenuChipButton(
                int x,
                int y,
                int width,
                int height,
                Component label,
                OnPress onPress,
                BooleanSupplier selected,
                IconTexture.Icon icon
        ) {
            super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
            this.selected = selected;
            this.icon = icon;
        }

        private MenuChipButton tooltipFor(Component tooltip) {
            setTooltip(Tooltip.create(tooltip));
            return this;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (icon == null) {
                UiButtonRenderer.drawButtonLabel(graphics, this);
                return;
            }
            UiButtonRenderer.drawIconLabelGroup(
                    graphics,
                    this,
                    getMessage(),
                    icon,
                    getX() + width / 2,
                    getY() + height / 2,
                    Math.max(1, width - 12),
                    10,
                    4
            );
        }

        @Override
        public boolean isSelected() {
            return selected.getAsBoolean();
        }

        @Override
        public int buttonFillColor() {
            return isSelected() ? UiTheme.CARD_HOVER : 0;
        }

    }

    private static final class ModuleStatusButton extends Button implements ThemedButtonContent {
        private final Module module;

        private ModuleStatusButton(Module module, OnPress onPress) {
            super(0, 0, 78, 18, UiTheme.text(statusText(module)), onPress, DEFAULT_NARRATION);
            this.module = module;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            UiButtonRenderer.drawButtonLabel(graphics, this);
        }

        @Override
        public boolean isSelected() {
            return module.isEnabled();
        }
    }

    private static final class ModuleOptionsButton extends Button implements ThemedButtonContent {
        private final Module module;

        private ModuleOptionsButton(Module module, OnPress onPress) {
            super(0, 0, 96, UiTheme.SMALL_CONTROL_HEIGHT,
                    UiTheme.text("Options for " + module.name()), onPress, DEFAULT_NARRATION);
            this.module = module;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            UiButtonRenderer.drawSpacedLabel(graphics, this, "OPTIONS",
                    getX() + width / 2 - 5, getY() + height / 2,
                    Math.max(1, width - 20), true);
            IconTexture.drawGear(graphics, getX() + width - 11, getY() + height / 2, 8);
        }
    }

    private static final class ModuleIconButton extends Button implements ThemedButtonContent {
        private final Module module;
        private final boolean favorite;

        private ModuleIconButton(Module module, boolean favorite, OnPress onPress) {
            super(0, 0, 24, UiButtonRenderer.BUTTON_HEIGHT, UiTheme.text(
                    (favorite ? "Favorite " : "Open settings for ") + module.name()),
                    onPress, DEFAULT_NARRATION);
            this.module = module;
            this.favorite = favorite;
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            renderThemedContent(graphics, mouseX, mouseY, delta);
        }

        @Override
        public void renderThemedContent(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            if (favorite) {
                IconTexture.drawStar(graphics, getX() + width / 2, getY() + height / 2,
                        module.isFavorite());
            } else {
                IconTexture.drawGear(graphics, getX() + width / 2, getY() + height / 2, 12);
            }
        }

        @Override
        public boolean isSelected() {
            return favorite && module.isFavorite();
        }

    }

    private record CardWidgets(Module module, Button status, Button gear, Button favorite) {}


    private record WidgetPosition(AbstractWidget widget, int baseY) {}
}
