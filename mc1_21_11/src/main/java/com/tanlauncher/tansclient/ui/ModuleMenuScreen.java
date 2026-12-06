package com.tanlauncher.tansclient.ui;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.config.ThemeRegistry;
import com.tanlauncher.tansclient.modules.visual.FullbrightModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.waypoint.Waypoint;
import com.tanlauncher.tansclient.waypoint.WaypointStore;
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
    private final Map<String, WaypointWidgets> waypointWidgets = new LinkedHashMap<>();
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
    private EditBox searchBox;
    private EditBox headerSearchBox;
    private HtrIconButton headerBackButton;
    private HtrIconButton headerForwardButton;
    private HtrIconButton headerCloseButton;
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
    private int profilesListY;
    private int themeDescriptionY;
    private int themeOverrideDescriptionY;
    private int waypointDescriptionY;
    private int waypointListY;
    private long lastCardHoverFrameNanos;
    private String htrSubtab = "General";

    public ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save) {
        this(parent, modules, save, Tab.MODS);
    }

    public ModuleMenuScreen(Screen parent, ModuleManager modules, Runnable save, String tab) {
        this(parent, modules, save, switch (tab.toLowerCase(Locale.ROOT)) {
            case "htr", "htr client", "general" -> Tab.HTR_CLIENT;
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

    private void renderHtrClient(GuiGraphics graphics) {
        drawTabHeading(graphics, "HTR CLIENT", 54);
        drawTabParagraph(graphics,
                "HTR Client " + ownModVersion() + " by HTR", 70);
        int y = 96;
        String[] tabs = {"GENERAL", "APPEARANCE", "PERFORMANCE", "ABOUT"};
        int tabWidth = Math.max(70, Math.min(130, (this.width - contentLeft - 20) / tabs.length));
        for (int index = 0; index < tabs.length; index++) {
            int left = contentLeft + index * (tabWidth + 4);
            UiShape.rounded(graphics, left, y, left + tabWidth, y + 20,
                    tabs[index].equalsIgnoreCase(htrSubtab) ? UiTheme.CARD_HOVER : UiTheme.CARD, UiTheme.RADIUS_SMALL);
            graphics.drawCenteredString(this.font, UiTheme.text(tabs[index]),
                    left + tabWidth / 2, y + 6,
                    tabs[index].equalsIgnoreCase(htrSubtab) ? UiTheme.ACCENT : UiTheme.TEXT_MUTED);
        }
        y += 36;
        switch (htrSubtab.toUpperCase(Locale.ROOT)) {
            case "APPEARANCE" -> {
                drawTabParagraph(graphics, "Appearance settings: theme colors, corner radius, menu tint and text scale.", y);
                drawTabParagraph(graphics, "Reset to launcher theme", y + 22);
                drawTabParagraph(graphics, "Blur and text shadow remain configurable in General.", y + 44);
            }
            case "PERFORMANCE" -> {
                List<BundledPerformanceMods.Entry> bundled = BundledPerformanceMods.list();
                graphics.drawString(this.font, UiTheme.text("Included performance mods (" + bundled.size() + ")"),
                        contentLeft, y, UiTheme.TEXT);
                y += 18;
                int rowHeight = 34;
                int availableWidth = this.width - contentLeft - 20;
                for (BundledPerformanceMods.Entry entry : bundled) {
                    UiShape.rounded(graphics, contentLeft, y, contentLeft + availableWidth, y + rowHeight - 4,
                            UiTheme.CARD, UiTheme.RADIUS_SMALL);
                    graphics.drawString(this.font, UiTheme.text(entry.name()),
                            contentLeft + 8, y + 7, UiTheme.TEXT);
                    graphics.drawString(this.font, UiTheme.text(entry.category() + " | " + entry.version()),
                            contentLeft + 8, y + 18, UiTheme.TEXT_MUTED);
                    graphics.drawString(this.font, UiTheme.text(entry.loaded() ? "Loaded" : "Failed"),
                            contentLeft + availableWidth - 58, y + 10,
                            entry.loaded() ? UiTheme.ACCENT : UiTheme.DANGER);
                    y += rowHeight;
                }
                drawTabParagraph(graphics,
                        "Bundled with HTR Client and updated with it. They cannot be removed one by one.",
                        y + 6);
            }
            case "ABOUT" -> {
                drawTabParagraph(graphics, "HTR Client " + ownModVersion(), y);
                drawTabParagraph(graphics, "Discord: .gg/htrdx", y + 22);
                drawTabParagraph(graphics, "Credits and third-party licenses are listed in the Credits page.", y + 44);
            }
            default -> {
                drawTabParagraph(graphics, "HTR menu scale, opacity, loading screen and server-compatible mode.", y);
                drawTabParagraph(graphics, "Open Appearance for colors, radius, tint and text settings.", y + 22);
                drawTabParagraph(graphics, "Bundled performance mods are shown under Performance.", y + 44);
            }
        }
    }

    private void renderTheme(GuiGraphics graphics) {
        drawTabHeading(graphics, "HTR THEME", 54);
        drawTabParagraph(graphics,
                "Choose a coordinated preset or customize the palette; changes apply immediately.",
                themeDescriptionY);
        drawTabParagraph(graphics,
                "The theme is shared by HUD profiles and saved with this Minecraft instance.",
                themeOverrideDescriptionY);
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
        drawTabHeading(graphics, "CREDITS", 54);
        drawTabParagraph(graphics, "HTR Client Mod", 76);
        drawTabParagraph(graphics,
                "Client-side Minecraft features for HTR Launcher.", 102);
        drawTabParagraph(graphics,
                "Package: com.tanlauncher.tansclient  -  Version: " + ownModVersion(), 138);
        drawTabParagraph(graphics, "UI: native HTR client screens and bundled assets.", 174);
        drawTabParagraph(graphics,
                "Bundled optimization mod credits:", 210);
        drawTabParagraph(graphics,
                "FerriteCore (MIT), Lithium (LGPL-3.0), ImmediatelyFast (LGPL-3.0-or-later), Cloth Config (LGPL-3.0)", 240);
        drawTabParagraph(graphics,
                "BadOptimizations (ISC), Language Reload (MIT), FastQuit (MIT), Fast IP Ping (LGPL-3.0), Krypton (LGPL-3.0)", 270);
        drawTabParagraph(graphics,
                "License notices and project links are in THIRD_PARTY_LICENSES.md.", 300);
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
        int searchX = this.width - searchWidth - closeWidth - HtrMenuSpacing.SM - 8;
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
        headerBackButton.setTooltip(Tooltip.create(UiTheme.text("Back")));
        headerForwardButton.setTooltip(Tooltip.create(UiTheme.text("Forward")));
        headerCloseButton.setTooltip(Tooltip.create(UiTheme.text("Close")));
        addRenderableWidget(headerBackButton);
        addRenderableWidget(headerForwardButton);
        addRenderableWidget(headerSearchBox);
        addRenderableWidget(headerCloseButton);

        initSidebarControls();
        if (selectedTab == Tab.MODS) {
            initModuleControls();
        } else if (selectedTab == Tab.SETTINGS) {
            initSettingsControls();
        } else if (selectedTab == Tab.WAYPOINTS) {
            initWaypointControls();
        } else if (selectedTab == Tab.PROFILES) {
            initProfileControls();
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
                "Edit HUD",
                "Mods",
                "Profiles",
                "Keybinds",
                "Waypoints",
                "Settings",
                "HTR Client",
                "Changelog",
                "Credits")) {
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
            case "waypoints" -> showTab(Tab.WAYPOINTS);
            case "settings" -> showTab(Tab.SETTINGS);
            case "htr client" -> showTab(Tab.HTR_CLIENT);
            case "changelog" -> showTab(Tab.CHANGELOG);
            case "credits" -> showTab(Tab.CREDITS);
            default -> throw new IllegalArgumentException("Unknown sidebar destination: " + destination);
        }
    }

    private boolean sidebarDestinationSelected(String destination) {
        return switch (destination) {
            case "mods" -> selectedTab == Tab.MODS;
            case "profiles" -> selectedTab == Tab.PROFILES;
            case "waypoints" -> selectedTab == Tab.WAYPOINTS;
            case "settings" -> selectedTab == Tab.SETTINGS;
            case "htr client" -> selectedTab == Tab.HTR_CLIENT;
            case "changelog" -> selectedTab == Tab.CHANGELOG;
            case "credits" -> selectedTab == Tab.CREDITS;
            default -> false;
        };
    }

    private static IconTexture.Icon sidebarIcon(String destination) {
        return switch (destination) {
            case "edit hud" -> IconTexture.Icon.MOVE;
            case "mods" -> IconTexture.Icon.MODULES;
            case "profiles" -> IconTexture.Icon.ACCOUNT;
            case "keybinds" -> IconTexture.Icon.KEYBOARD;
            case "waypoints" -> IconTexture.Icon.WAYPOINT;
            case "settings" -> IconTexture.Icon.GEAR;
            case "htr client" -> IconTexture.Icon.THEME;
            case "changelog" -> IconTexture.Icon.EDIT;
            case "credits" -> IconTexture.Icon.SKINS;
            default -> null;
        };
    }

    private void initModuleControls() {
        int contentWidth = moduleGridWidth();
        int toolbarY = Minecraft.getInstance().player != null ? 68 : 42;
        int sortWidth = Math.min(92, Math.max(40, contentWidth / 8));
        String[] filters = ClientMenuPhase3.MODULE_FILTER_LABELS.toArray(String[]::new);
        boolean compact = contentWidth < 620;
        int filterGap = HtrMenuSpacing.XS;
        int[] widths = filterWidths(filters, contentWidth < 360 ? HtrMenuSpacing.XS : HtrMenuSpacing.SM);
        int filterWidth = sum(widths) + filterGap * (filters.length - 1);
        int toolbarGap = HtrMenuSpacing.XS;
        int minimumSearchWidth = 88;
        if (filterWidth + sortWidth + toolbarGap * 2 + minimumSearchWidth <= contentWidth) {
            int searchWidth = Math.max(40,
                    contentWidth - filterWidth - sortWidth - toolbarGap * 2);
            int filterX = contentLeft;
            for (int index = 0; index < filters.length; index++) {
                addFilterButton(filters[index], filterX, toolbarY, widths[index]);
                filterX += widths[index] + filterGap;
            }
            int searchX = contentLeft + filterWidth + toolbarGap;
            searchBox = createSearchBox(searchX, toolbarY, searchWidth, searchText);
            addRenderableWidget(searchBox);
            addSortButton(searchX + searchWidth + toolbarGap, toolbarY, sortWidth, compact);
            moduleControlsBottom = toolbarY + UiTheme.SMALL_CONTROL_HEIGHT + HtrMenuSpacing.SM;
        } else {
            int split = (filters.length + 1) / 2;
            int chipRows = 0;
            for (int start = 0; start < filters.length; start += split) {
                int x = contentLeft;
                int row = start / split;
                for (int index = start; index < Math.min(filters.length, start + split); index++) {
                    addFilterButton(filters[index], x, toolbarY + row * 20, widths[index]);
                    x += widths[index] + filterGap;
                }
                chipRows++;
            }
            int searchY = toolbarY + chipRows * 20;
            int searchWidth = Math.max(40, contentWidth - sortWidth - toolbarGap);
            searchBox = createSearchBox(contentLeft, searchY, searchWidth, searchText);
            addRenderableWidget(searchBox);
            addSortButton(contentLeft + searchWidth + toolbarGap, searchY, sortWidth, compact);
            moduleControlsBottom = searchY + UiTheme.SMALL_CONTROL_HEIGHT + HtrMenuSpacing.SM;
        }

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
        decreaseMenuSize.setTooltip(Tooltip.create(UiTheme.text("Decrease menu size")));
        addRenderableWidget(decreaseMenuSize);
        addRenderableWidget(new NumericSettingBox(settingControlLeft + 28, y, 68, buttonHeight,
                TansClient.preferences().menuScale(), false));
        HtrIconButton increaseMenuSize = new HtrIconButton(settingControlLeft + 100, y, buttonHeight,
                UiTheme.text("Increase menu size"), IconTexture.Icon.PLUS,
                button -> adjustMenuSetting(TansClient.preferences().menuScale(), 1));
        positionCompactSettingButton(increaseMenuSize, settingControlLeft + 100, y);
        increaseMenuSize.setTooltip(Tooltip.create(UiTheme.text("Increase menu size")));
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

    private void initWaypointControls() {
        WaypointStore store = TansClient.waypoints();
        waypointDescriptionY = 74 + this.font.lineHeight + HtrMenuSpacing.SM;
        int addButtonY = waypointDescriptionY + paragraphHeight("Saved locations for this world and dimension.")
                + HtrMenuSpacing.XL;
        waypointListY = addButtonY + UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.MD;
        Button addWaypoint = Button.builder(UiTheme.text("Add at current location"), button -> {
                    try {
                        Waypoint waypoint = store.addCurrent(Minecraft.getInstance(), "Waypoint " + (store.all().size() + 1));
                        TansClient.saveWaypoints();
                        statusMessage = "Added " + waypoint.name() + ".";
                        refreshWaypointScreen();
                    } catch (IllegalStateException error) {
                        statusMessage = error.getMessage();
                    }
                })
                .bounds(contentLeft, addButtonY, Math.min(190, Math.max(112, this.width - contentLeft - 20)),
                        UiButtonRenderer.BUTTON_HEIGHT)
                .build();
        addWaypoint.active = WaypointStore.currentContext(Minecraft.getInstance()).isPresent();
        addRenderableWidget(addWaypoint);

        for (Waypoint waypoint : store.all()) {
            Button rename = Button.builder(UiTheme.text("Rename"), button ->
                            Minecraft.getInstance().setScreen(new WaypointRenameScreen(
                                    this, store, waypoint, TansClient::saveWaypoints)))
                    .bounds(0, 0, 64, 20)
                    .build();
            HtrIconButton color = new HtrIconButton(0, 0, 20, UiTheme.text("Color"),
                    IconTexture.Icon.COLOR, button -> {
                        store.update(waypoint.withColor(nextWaypointColor(waypoint.color())));
                        TansClient.saveWaypoints();
                        refreshWaypointScreen();
                    });
            color.setWidth(58);
            color.setTooltip(Tooltip.create(UiTheme.text("Change waypoint color")));
            HtrIconButton icon = new HtrIconButton(0, 0, 20, UiTheme.text("Icon"),
                    IconTexture.Icon.WAYPOINT, button -> {
                        store.update(waypoint.withIcon(nextWaypointIcon(waypoint.icon())));
                        TansClient.saveWaypoints();
                        refreshWaypointScreen();
                    });
            icon.setWidth(62);
            icon.setTooltip(Tooltip.create(UiTheme.text("Change waypoint icon")));
            Button delete = Button.builder(UiTheme.text("Delete"), button -> {
                        store.remove(waypoint.id());
                        TansClient.saveWaypoints();
                        refreshWaypointScreen();
                    })
                    .bounds(0, 0, 58, 20)
                    .build();
            waypointWidgets.put(waypoint.id(), new WaypointWidgets(waypoint, rename, color, icon, delete));
            addRenderableWidget(rename);
            addRenderableWidget(color);
            addRenderableWidget(icon);
            addRenderableWidget(delete);
        }
        updateWaypointWidgets();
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
        int buttonWidth = Math.max(1, Math.min(280, this.width - contentLeft - 20));
        addRenderableWidget(Button.builder(UiTheme.text("Edit in-game theme"), button ->
                        Minecraft.getInstance().setScreen(new ThemeEditorScreen(this)))
                .bounds(contentLeft, y, buttonWidth,
                        UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        y += UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.SM;
        addRenderableWidget(Button.builder(UiTheme.text("Title/loading background"), button ->
                        Minecraft.getInstance().setScreen(new BackgroundEditorScreen(this)))
                .bounds(contentLeft, y, buttonWidth,
                        UiButtonRenderer.BUTTON_HEIGHT)
                .build());
        y += UiButtonRenderer.BUTTON_HEIGHT + HtrMenuSpacing.SM;
        addRenderableWidget(Button.builder(UiTheme.text("Use launcher theme"), button -> {
                    try {
                        TansClient.resetThemeOverride();
                        statusMessage = "Launcher theme restored.";
                    } catch (java.io.IOException error) {
                        statusMessage = "Could not restore launcher theme: " + error.getMessage();
                    }
                })
                .bounds(contentLeft, y, buttonWidth,
                        UiButtonRenderer.BUTTON_HEIGHT)
                .build());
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
            case HTR_CLIENT -> TAB_CONTENT_TOP + 420;
            case SETTINGS -> tabWidgets.stream().mapToInt(position ->
                    position.baseY() + position.widget().getHeight()).max().orElse(TAB_CONTENT_TOP);
            case PROFILES -> profilesListY + TansClient.hudProfiles().profileNames().size() * 38;
            case CHANGELOG, CREDITS -> TAB_CONTENT_TOP + 260;
            case WAYPOINTS -> waypointListY
                    + TansClient.waypoints().all().size() * waypointRowHeight();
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
        IconTexture.drawIcon(graphics, IconTexture.Icon.MODULES, 72, 20, 16);
        UiText.drawTracked(graphics, this.font, tabDisplayTitle(selectedTab, 120).toUpperCase(Locale.ROOT),
                92, 12, UiTheme.TEXT, 1);

        renderSidebar(graphics, opacity);
        if (selectedTab == Tab.MODS) {
            renderModuleCards(graphics, mappedMouseX, mappedMouseY);
        } else {
            graphics.enableScissor(contentLeft, TAB_CONTENT_TOP,
                    Math.max(contentLeft + 1, this.width - 16), this.height - TAB_CONTENT_BOTTOM);
            if (selectedTab == Tab.HTR_CLIENT) {
                renderHtrClient(graphics);
            } else if (selectedTab == Tab.SETTINGS) {
                renderSettings(graphics);
            } else if (selectedTab == Tab.WAYPOINTS) {
                renderWaypoints(graphics);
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
        if (searchBox != null && searchBox.visible) {
            IconTexture.drawIcon(graphics, IconTexture.Icon.SEARCH,
                    searchBox.getX() - 7, searchBox.getY() + searchBox.getHeight() / 2, 10);
        }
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
        if (top >= 54) {
            UiText.drawTrackedCentered(graphics, this.font,
                    "BUNDLED PERFORMANCE: FerriteCore | Lithium | ImmediatelyFast | Cloth Config | BadOptimizations",
                    contentLeft + contentWidth / 2, top - 16,
                    UiTheme.TEXT_SECONDARY, 0);
        }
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
            int nameBarTop = cardTop + cardHeight - 48;
            UiShape.rounded(graphics, left + 6, nameBarTop,
                    left + cardWidth - 6, cardTop + cardHeight - 28,
                    UiTheme.withAlpha(UiTheme.ACCENT, 61), UiTheme.RADIUS_SMALL);
            graphics.drawCenteredString(this.font, UiTheme.text(cardTitles.getOrDefault(
                            module, moduleTitles.getOrDefault(module, module.name()))),
                    left + cardWidth / 2, nameBarTop + 4, UiTheme.TEXT);
            if (module.isNew()) {
                UiShape.rounded(graphics, left + cardWidth - cardPadding - 36, cardTop + cardPadding,
                        left + cardWidth - cardPadding, cardTop + cardPadding + 14,
                        UiTheme.CARD_HOVER, UiTheme.RADIUS_SMALL);
                UiText.drawTrackedCentered(graphics, this.font, "NEW",
                        left + cardWidth - cardPadding - 18, cardTop + cardPadding + 3,
                        UiTheme.ACCENT, 0);
            }
            int descriptionY = titleY + this.font.lineHeight + textGap;
            List<String> descriptionLines = cardDescriptionLines.getOrDefault(module, List.of());
            int descriptionLineHeight = Math.max(11, this.font.lineHeight + 2);
            for (int line = 0; line < descriptionLines.size(); line++) {
                int lineY = descriptionY + line * descriptionLineHeight;
                if (lineY + descriptionLineHeight > nameBarTop - 4) {
                    break;
                }
                graphics.drawCenteredString(this.font, UiTheme.text(descriptionLines.get(line)),
                        left + cardWidth / 2, lineY,
                        UiTheme.TEXT_SECONDARY);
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
        int compact = this.width < 700 ? 12 : 0;
        int height = this.height < 480 ? 88 : UiMetrics.CARD_MIN_HEIGHT;
        int minHeight = Math.max(height - compact, 74);
        return Math.max(minHeight, Math.min(this.width < 700 ? 116 : UiMetrics.CARD_MAX_HEIGHT,
                minHeight));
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
        return Math.max(Minecraft.getInstance().player != null ? 112 : CONTENT_TOP,
                moduleControlsBottom);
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
        graphics.drawString(this.font, UiTheme.text("EDIT HUD"),
                sidebarLeft + 8, 64, UiTheme.TEXT_MUTED, false);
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

    private void renderWaypoints(GuiGraphics graphics) {
        drawTabHeading(graphics, "WAYPOINTS", 74);
        drawTabParagraph(graphics, "Saved locations for this world and dimension.",
                waypointDescriptionY);
        List<Waypoint> waypoints = TansClient.waypoints().all();
        if (waypoints.isEmpty()) {
            IconTexture.drawIcon(graphics, IconTexture.Icon.WAYPOINT,
                    contentLeft + 8, waypointListY + 6, 12);
            graphics.drawString(this.font,
                    UiTheme.text("No waypoints yet. Add one while in a world."),
                    contentLeft + 22, waypointListY + 2, UiTheme.TEXT_SECONDARY);
            return;
        }
        int top = waypointListY - tabContentScroll;
        int rowHeight = waypointRowHeight();
        int contentWidth = Math.max(1, this.width - contentLeft - 20);
        int actionLeft = waypointActionLeft();
        String previousGroup = "";
        WaypointStore.Context currentContext = WaypointStore.currentContext(Minecraft.getInstance()).orElse(null);
        for (int index = 0; index < waypoints.size(); index++) {
            Waypoint waypoint = waypoints.get(index);
            int rowY = top + index * rowHeight;
            String group = waypoint.worldId() + "|" + waypoint.dimensionId();
            graphics.fill(contentLeft, rowY, this.width - 20, rowY + rowHeight - 4,
                    surfaceColor(TansClient.preferences().menuOpacity().value()));
            if (!group.equals(previousGroup)) {
                graphics.drawString(this.font,
                        UiTheme.text(trimToWidth(waypoint.worldId() + "  /  " + waypoint.dimensionId(),
                                contentWidth - 20)),
                        contentLeft + 10, rowY + 3, UiTheme.TEXT_MUTED);
                previousGroup = group;
            }
            graphics.fill(contentLeft + 10, rowY + 21, contentLeft + 17, rowY + 28, waypoint.color());
            graphics.drawString(this.font, UiTheme.text(trimToWidth(waypoint.name(),
                            Math.max(1, rowHeight > 42 ? contentWidth - 48 : actionLeft - contentLeft - 32))),
                    contentLeft + 24, rowY + 18, UiTheme.TEXT);
            String location = waypoint.x() + ", " + waypoint.y() + ", " + waypoint.z();
            String navigation = currentContext != null
                    && currentContext.worldId().equals(waypoint.worldId())
                    && currentContext.dimensionId().equals(waypoint.dimensionId())
                    ? navigationInfo(waypoint, Minecraft.getInstance())
                    : "Other world/dimension";
            if (rowHeight > 42) {
                graphics.drawString(this.font, UiTheme.text(trimToWidth(location + "  -  " + navigation,
                                contentWidth - 48)),
                        contentLeft + 24, rowY + 29, UiTheme.TEXT_SECONDARY);
            } else if (actionLeft > contentLeft + 264) {
                graphics.drawString(this.font,
                        UiTheme.text(trimToWidth(location + "  -  " + navigation,
                                actionLeft - contentLeft - 272)),
                        contentLeft + 264, rowY + 18, UiTheme.TEXT_SECONDARY);
            }
        }
    }

    private int waypointRowHeight() {
        return this.width - contentLeft - 20 < 430 ? 64 : 42;
    }

    private int waypointActionLeft() {
        int availableWidth = Math.max(168, this.width - contentLeft - 36);
        int groupWidth = Math.min(242, availableWidth);
        return Math.max(contentLeft + 4, this.width - 24 - groupWidth);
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
        if (event.button() == 0 && selectedTab == Tab.HTR_CLIENT) {
            int contentLeft = this.contentLeft;
            int tabWidth = Math.max(70, Math.min(130, (this.width - contentLeft - 20) / 4));
            int y = 96;
            for (int index = 0; index < 4; index++) {
                int left = contentLeft + index * (tabWidth + 4);
                if (mapped.x() >= left && mapped.x() <= left + tabWidth
                        && mapped.y() >= y && mapped.y() <= y + 20) {
                    htrSubtab = switch (index) {
                        case 1 -> "Appearance";
                        case 2 -> "Performance";
                        case 3 -> "About";
                        default -> "General";
                    };
                    return true;
                }
            }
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
        MouseButtonEvent mapped = MenuScale.map(event, this.width, this.height);
        return super.mouseReleased(mapped);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        MouseButtonEvent baseMapped = MenuScale.map(event, this.width, this.height);
        MouseButtonEvent mapped = baseMapped;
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

    private void refreshWaypointScreen() {
        Minecraft.getInstance().setScreen(new ModuleMenuScreen(parent, modules, save, Tab.WAYPOINTS));
    }

    private void updateWaypointWidgets() {
        List<Waypoint> waypoints = TansClient.waypoints().all();
        int rowHeight = waypointRowHeight();
        int groupWidth = Math.min(242, Math.max(168, this.width - contentLeft - 36));
        int buttonWidth = (groupWidth - HtrMenuSpacing.XS * 3) / 4;
        int actionLeft = waypointActionLeft();
        for (int index = 0; index < waypoints.size(); index++) {
            Waypoint waypoint = waypoints.get(index);
            WaypointWidgets widgets = waypointWidgets.get(waypoint.id());
            if (widgets == null) {
                continue;
            }
            int y = waypointListY + index * rowHeight
                    + (rowHeight > 42 ? 38 : 17) - tabContentScroll;
            widgets.rename.setPosition(actionLeft, y);
            widgets.color.setPosition(actionLeft + buttonWidth + HtrMenuSpacing.XS, y);
            widgets.icon.setPosition(actionLeft + (buttonWidth + HtrMenuSpacing.XS) * 2, y);
            widgets.delete.setPosition(actionLeft + (buttonWidth + HtrMenuSpacing.XS) * 3, y);
            widgets.rename.setWidth(buttonWidth);
            widgets.color.setWidth(buttonWidth);
            widgets.icon.setWidth(buttonWidth);
            widgets.delete.setWidth(buttonWidth);
            widgets.rename.visible = true;
            widgets.color.visible = true;
            widgets.icon.visible = true;
            widgets.delete.visible = true;
        }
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
            int controlWidth = Math.max(1, (cardWidth - padding * 2 - controlGap) / 2);
            widgets.favorite.setPosition(left + padding, cardTop + padding);
            widgets.favorite.setWidth(18);
            widgets.favorite.setHeight(18);
            int controlY = cardTop + cardHeight - padding - controlHeight;
            widgets.gear.setPosition(left + padding + controlWidth + controlGap, controlY);
            widgets.gear.setWidth(controlWidth);
            widgets.gear.setHeight(controlHeight);
            widgets.status.setPosition(left + padding, controlY);
            widgets.status.setWidth(controlWidth);
            widgets.status.setHeight(controlHeight);
            widgets.status.visible = true;
            widgets.gear.visible = true;
            widgets.favorite.visible = true;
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

    private static int nextWaypointColor(int current) {
        int[] colors = ThemeRegistry.presets().stream()
                .mapToInt(ThemeRegistry.Palette::accent)
                .toArray();
        for (int index = 0; index < colors.length; index++) {
            if (colors[index] == current) {
                return colors[(index + 1) % colors.length];
            }
        }
        return colors[0];
    }

    private static String nextWaypointIcon(String current) {
        List<String> icons = List.of("star", "skull", "flag", "diamond");
        int index = icons.indexOf(current);
        return icons.get((index + 1) % icons.size());
    }

    private static String navigationInfo(Waypoint waypoint, Minecraft client) {
        if (client.player == null) {
            return "Player unavailable";
        }
        double dx = waypoint.x() + 0.5 - client.player.getX();
        double dy = waypoint.y() - client.player.getY();
        double dz = waypoint.z() + 0.5 - client.player.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        String[] directions = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        double bearing = Math.toDegrees(Math.atan2(dx, -dz));
        int directionIndex = Math.floorMod((int) Math.round((bearing + 22.5) / 45.0), directions.length);
        return String.format(Locale.ROOT, "%.1fm %s", distance, directions[directionIndex]);
    }

    static String tabDisplayTitle(Tab tab, int width) {
        String title = tab.title();
        if (width >= 116 && UiButtonRenderer.measureLabel(title) + 20 <= width) {
            return title;
        }
        if (width < 70) {
            return switch (tab) {
                case MODS -> "MOD";
                case HTR_CLIENT -> "HTR";
                case SETTINGS -> "SET";
                case PROFILES -> "PRO";
                case WAYPOINTS -> "WPT";
                case CHANGELOG -> "LOG";
                case CREDITS -> "INFO";
            };
        }
        return switch (tab) {
            case MODS -> "MODS";
            case HTR_CLIENT -> "HTR CLIENT";
            case SETTINGS -> "SET";
            case PROFILES -> "PROF";
            case WAYPOINTS -> "WAYPTS";
            case CHANGELOG -> "CHANGES";
            case CREDITS -> "CREDITS";
        };
    }

    enum Tab {
        MODS("MODS", IconTexture.Icon.MODULES),
        HTR_CLIENT("HTR CLIENT", IconTexture.Icon.THEME),
        SETTINGS("SETTINGS", IconTexture.Icon.GEAR),
        PROFILES("PROFILES", IconTexture.Icon.ACCOUNT),
        WAYPOINTS("WAYPOINTS", IconTexture.Icon.WAYPOINT),
        CHANGELOG("CHANGELOG", IconTexture.Icon.EDIT),
        CREDITS("CREDITS", IconTexture.Icon.SKINS);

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

    private record WaypointWidgets(Waypoint waypoint, Button rename, Button color, Button icon, Button delete) {}

    private record WidgetPosition(AbstractWidget widget, int baseY) {}
}
