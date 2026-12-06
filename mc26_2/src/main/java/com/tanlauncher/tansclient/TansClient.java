package com.tanlauncher.tansclient;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.config.LauncherConfig;
import com.tanlauncher.tansclient.config.ModuleConfig;
import com.tanlauncher.tansclient.config.ClientPreferences;
import com.tanlauncher.tansclient.config.ThemeConfig;
import com.tanlauncher.tansclient.core.ModuleManager;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleKeybind;
import com.tanlauncher.tansclient.hud.HudProfileStore;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import com.tanlauncher.tansclient.hud.HudLayoutResolver;
import com.tanlauncher.tansclient.modules.ClientModules;
import com.tanlauncher.tansclient.modules.hud.MediaPlayerModule;
import com.tanlauncher.tansclient.modules.hud.CpsModule;
import com.tanlauncher.tansclient.modules.hud.KeyStrokesModule;
import com.tanlauncher.tansclient.modules.hud.KeybindsOverlayModule;
import com.tanlauncher.tansclient.modules.utility.ClipRecorderModule;
import com.tanlauncher.tansclient.modules.utility.ResourcePackQuickSwitcherModule;
import com.tanlauncher.tansclient.modules.utility.ToggleSneakSprintModule;
import com.tanlauncher.tansclient.modules.utility.ZoomModule;
import com.tanlauncher.tansclient.modules.utility.ScreenshotHelperModule;
import com.tanlauncher.tansclient.modules.utility.FreelookModule;
import com.tanlauncher.tansclient.modules.performance.PerformancePresetModule;
import com.tanlauncher.tansclient.modules.visual.FullbrightModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.modules.visual.ParticleChangerModule;
import com.tanlauncher.tansclient.modules.utility.WaypointModule;
import com.tanlauncher.tansclient.modules.visual.HitboxModule;
import com.tanlauncher.tansclient.modules.visual.BlockOverlayModule;
import com.tanlauncher.tansclient.ui.ModuleMenuScreen;
import com.tanlauncher.tansclient.ui.BackgroundManager;
import com.tanlauncher.tansclient.ui.PerformanceBenchmarkScreen;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.util.LoadingTracker;
import com.tanlauncher.tansclient.util.ClientInputState;
import com.tanlauncher.tansclient.util.FrameBenchmark;
import com.tanlauncher.tansclient.util.PerformanceHistoryStore;
import com.tanlauncher.tansclient.waypoint.WaypointStore;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TansClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final ModuleManager MODULES = new ModuleManager();
    private static final ClientInputState INPUT = new ClientInputState();
    private static final ClientPreferences PREFERENCES = new ClientPreferences();
    private static LauncherConfig launcherConfig = LauncherConfig.defaults();
    private static Path moduleConfigPath;
    private static Path themeOverridePath;
    private static ThemeConfig launcherTheme = ThemeConfig.defaults();
    private static Path waypointConfigPath;
    private static Path performanceHistoryPath;
    private static WaypointStore waypoints = new WaypointStore();
    private static final FrameBenchmark PERFORMANCE_BENCHMARK = new FrameBenchmark();
    private static List<FrameBenchmark.Snapshot> performanceHistory = new ArrayList<>();
    private static KeyMapping menuKey;
    private static KeyMapping hudEditorKey;
    private static KeyMapping zoomKey;
    private static KeyMapping screenshotKey;
    private static KeyMapping freelookKey;
    private static KeyMapping mediaPlayPauseKey;
    private static KeyMapping mediaPreviousKey;
    private static KeyMapping mediaNextKey;
    private static final Map<String, KeyMapping> GLOBAL_KEYBINDS = new LinkedHashMap<>();
    private static HudProfileStore hudProfiles;
    private static long pendingMenuOpenAt;
    private static CpsModule cpsModule;
    private static KeyStrokesModule keyStrokesModule;
    private static MediaPlayerModule mediaModule;

    @Override
    public void onInitializeClient() {
        LoadingTracker.mark("Loading modules", "Initializing HTR Client");
        Path configDirectory = Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config")
                .resolve("tansclient");
        BackgroundManager.initialize(configDirectory);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> BackgroundManager.close());
        launcherConfig = LauncherConfig.load(
                configDirectory.resolve("launcher.json"),
                LOGGER
        );
        Path launcherThemePath = configDirectory.getParent().resolve("htr-theme.json");
        themeOverridePath = configDirectory.resolve("theme-override.json");
        launcherTheme = ThemeConfig.load(launcherThemePath, LOGGER);
        UiTheme.apply(launcherTheme);
        LoadingTracker.mark("Loading modules", "Registering HTR modules");
        ClientModules.register(MODULES, INPUT);
        cpsModule = module("cps", CpsModule.class);
        keyStrokesModule = module("key-strokes", KeyStrokesModule.class);
        mediaModule = module("media-player", MediaPlayerModule.class);
        moduleConfigPath = configDirectory.resolve("modules.json");
        waypointConfigPath = configDirectory.resolve("waypoints.json");
        performanceHistoryPath = configDirectory.resolve("performance-history.json");
        waypoints = WaypointStore.load(waypointConfigPath, LOGGER);
        performanceHistory = PerformanceHistoryStore.load(performanceHistoryPath, LOGGER);
        LoadingTracker.mark("Loading modules", "Loading HTR configuration");
        try {
            ModuleConfig.load(moduleConfigPath, MODULES, PREFERENCES, LOGGER);
        } catch (IOException error) {
            LOGGER.error("Could not load HTR Client Mod module configuration.", error);
        }
        applyConfiguredTheme();
        Path hudProfilesPath = configDirectory.resolve("hud-profiles.json");
        try {
            hudProfiles = HudProfileStore.load(hudProfilesPath, MODULES, LOGGER);
        } catch (IOException error) {
            LOGGER.error("Could not load HTR HUD profiles; using in-memory defaults.", error);
            hudProfiles = HudProfileStore.inMemory(hudProfilesPath, MODULES, LOGGER);
        }
        LoadingTracker.mark("Loading assets", "Waiting for Minecraft resource reload");

        KeyMapping.Category htrCategory = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("tansclient", "general")
        );
        menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.open_menu",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                htrCategory
        ));
        hudEditorKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.edit_hud",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_ALT,
                htrCategory
        ));
        zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.zoom",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_C,
                htrCategory
        ));
        screenshotKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.screenshot",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F9,
                htrCategory
        ));
        freelookKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.freelook",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                htrCategory
        ));
        mediaPreviousKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.media_previous",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F6,
                htrCategory
        ));
        mediaNextKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.media_next",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F7,
                htrCategory
        ));
        mediaPlayPauseKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.media_play_pause",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F8,
                htrCategory
        ));
        GLOBAL_KEYBINDS.put("open-menu", menuKey);
        GLOBAL_KEYBINDS.put("edit-hud", hudEditorKey);
        registerModuleKeybinds(htrCategory);
        try {
            ModuleConfig.loadKeybinds(moduleConfigPath, MODULES, GLOBAL_KEYBINDS, LOGGER);
        } catch (IOException error) {
            LOGGER.error("Could not load HTR Client Mod keybind configuration.", error);
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CursorScrollModule.enforceGameMouse(client);
            if ((cpsModule != null && cpsModule.isEnabled())
                    || (keyStrokesModule != null && keyStrokesModule.isEnabled())) {
                INPUT.tick(client);
            }
            MediaPlayerModule media = mediaPlayer();
            if (media != null && media.isEnabled()) {
                boolean previousPressed = mediaPreviousKey.consumeClick();
                boolean nextPressed = mediaNextKey.consumeClick();
                boolean playPausePressed = mediaPlayPauseKey.consumeClick();
                if (MinecraftScreenAdapter.getScreen(client) == null) {
                    media.tick();
                    if (previousPressed) {
                        media.previous();
                    }
                    if (nextPressed) {
                        media.next();
                    }
                    if (playPausePressed) {
                        media.playPause();
                    }
                }
            }
            ZoomModule module = ZoomModule.instance();
            if (module != null && module.isEnabled()) {
                boolean noScreen = MinecraftScreenAdapter.getScreen(client) == null;
                module.tick(noScreen && zoomKey.isDown(), noScreen && zoomKey.consumeClick());
            }
            FullbrightModule fullbright = FullbrightModule.instance();
            if (fullbright != null && fullbright.isEnabled()) {
                fullbright.tick();
            }
            PerformancePresetModule preset = PerformancePresetModule.instance();
            if (preset != null && preset.isEnabled()) {
                preset.tick();
            }
            ScreenshotHelperModule screenshot = ScreenshotHelperModule.instance();
            if (screenshot != null && screenshot.isEnabled()) {
                boolean screenshotPressed = screenshotKey.consumeClick();
                if (MinecraftScreenAdapter.getScreen(client) == null && screenshotPressed) {
                    screenshot.capture(client);
                }
            }
            for (Module registeredModule : MODULES.all()) {
                for (ModuleKeybind binding : registeredModule.keybinds()) {
                    if (!registeredModule.isEnabled() && !binding.isModuleToggle()) {
                        continue;
                    }
                    boolean pressed = binding.mapping().consumeClick();
                    if (registeredModule instanceof KeybindsOverlayModule overlay
                            && binding.id().equals("display")) {
                        overlay.handleDisplayKey(
                                binding.mapping().isDown(),
                                pressed,
                                MinecraftScreenAdapter.getScreen(client) == null
                        );
                    }
                    if (registeredModule instanceof ClipRecorderModule
                            && binding.id().equals("save-clip") && pressed
                            && MinecraftScreenAdapter.getScreen(client) == null) {
                        ClipRecorderModule.triggerSave();
                    }
                    if (registeredModule instanceof ResourcePackQuickSwitcherModule
                            && binding.id().equals("open-switcher") && pressed
                            && MinecraftScreenAdapter.getScreen(client) == null) {
                        ResourcePackQuickSwitcherModule.open(null);
                    }
                    if (binding.isModuleToggle() && pressed
                            && MinecraftScreenAdapter.getScreen(client) == null && !registeredModule.isLocked()) {
                        registeredModule.setEnabled(!registeredModule.isEnabled());
                        saveModuleConfig();
                    }
                }
            }
            FreelookModule freelook = FreelookModule.instance();
            if (freelook != null && freelook.isEnabled()) {
                freelook.tick(MinecraftScreenAdapter.getScreen(client) == null && freelookKey.isDown());
            }
            CursorScrollModule cursor = CursorScrollModule.instance();
            if (cursor != null && cursor.isEnabled()) {
                cursor.tick(client);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(ParticleChangerModule::tick);
        ClientTickEvents.END_CLIENT_TICK.register(WaypointModule::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(WaypointModule::render);
        LevelRenderEvents.COLLECT_SUBMITS.register(HitboxModule::render);
        LevelRenderEvents.COLLECT_SUBMITS.register(BlockOverlayModule::render);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean menuKeyPressed = menuKey.consumeClick();
            boolean editHudPressed = hudEditorKey.consumeClick();
            if (MinecraftScreenAdapter.getScreen(client) != null) {
                pendingMenuOpenAt = 0;
                if (menuKeyPressed
                        && (MinecraftScreenAdapter.getScreen(client) instanceof PauseScreen || MinecraftScreenAdapter.getScreen(client) instanceof OptionsScreen)) {
                    MinecraftScreenAdapter.setScreen(client, new ModuleMenuScreen(
                            MinecraftScreenAdapter.getScreen(client), MODULES, TansClient::saveModuleConfig));
                }
                return;
            }
            if (editHudPressed) {
                pendingMenuOpenAt = 0;
                MinecraftScreenAdapter.setScreen(client, new HudEditorScreen(
                        null, MODULES, PREFERENCES, TansClient::saveModuleConfig, hudProfiles));
                return;
            }
            long now = System.currentTimeMillis();
            if (menuKeyPressed) {
                pendingMenuOpenAt = now;
            }
            if (pendingMenuOpenAt > 0 && now - pendingMenuOpenAt >= 180) {
                pendingMenuOpenAt = 0;
                MinecraftScreenAdapter.setScreen(client, new ModuleMenuScreen(null, MODULES, TansClient::saveModuleConfig));
            }
        });
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.SUBTITLES,
                Identifier.fromNamespaceAndPath("tansclient", "htr_hud"),
                (graphics, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.level == null || MinecraftScreenAdapter.getScreen(client) != null) {
                return;
            }
            WaypointStore.currentContext(client).ifPresent(context -> {
                String identity = benchmarkIdentity(context);
                FrameBenchmark.Snapshot result = PERFORMANCE_BENCHMARK.recordFrame(
                        System.nanoTime(), identity);
                if (result != null) {
                    performanceHistory.add(0, result);
                    performanceHistory = new ArrayList<>(performanceHistory.stream().limit(2).toList());
                    try {
                        PerformanceHistoryStore.save(performanceHistoryPath, performanceHistory);
                        client.gui.hud.setOverlayMessage(Component.literal(String.format(
                                java.util.Locale.ROOT,
                                "HTR benchmark complete: %.1f average FPS, %.1f 1%% low.",
                                result.averageFps(), result.onePercentLowFps())), true);
                    } catch (IOException error) {
                        LOGGER.error("Could not save HTR FPS benchmark history.", error);
                        client.gui.hud.setOverlayMessage(Component.literal(
                                "HTR benchmark complete, but its result could not be saved."), true);
                    }
                }
                if (PERFORMANCE_BENCHMARK.consumeCancellation()) {
                    client.gui.hud.setOverlayMessage(Component.literal(
                            "HTR FPS benchmark cancelled because the world or dimension changed."), true);
                }
            });
            float tickDelta = tickCounter.getGameTimeDeltaPartialTick(false);
            ZoomModule zoom = ZoomModule.instance();
            if (zoom != null && zoom.hideHudWhileZoomed()) {
                return;
            }
            float globalScale = HudModule.apparentScale(
                    client, PREFERENCES.globalHudScale().value().floatValue());
            if (HudLayoutResolver.resolveOverlaps(MODULES.hudModules(), client, globalScale)) {
                saveModuleConfig();
            }
            for (var module : MODULES.hudModules()) {
                if (module.isEnabled() && module instanceof HudModule hudModule) {
                    hudModule.render(client, graphics, tickDelta, globalScale);
                }
            }
            ToggleSneakSprintModule toggleModule = ToggleSneakSprintModule.instance();
            if (toggleModule != null) {
                toggleModule.renderStatus(client, graphics);
            }
        });
    }

    public static LauncherConfig launcherConfig() {
        return launcherConfig;
    }

    public static ModuleManager modules() {
        return MODULES;
    }

    public static KeyMapping menuKey() {
        return menuKey;
    }

    public static KeyMapping hudEditorKey() {
        return hudEditorKey;
    }

    public static KeyMapping zoomKey() {
        return zoomKey;
    }

    public static KeyMapping screenshotKey() {
        return screenshotKey;
    }

    public static KeyMapping freelookKey() {
        return freelookKey;
    }

    public static HudProfileStore hudProfiles() {
        return hudProfiles;
    }

    public static ClientPreferences preferences() {
        return PREFERENCES;
    }

    public static MediaPlayerModule mediaPlayer() {
        return mediaModule;
    }

    private static <T extends Module> T module(String id, Class<T> type) {
        return MODULES.find(id).filter(type::isInstance).map(type::cast).orElse(null);
    }

    public static ThemeConfig launcherTheme() {
        return launcherTheme;
    }

    public static ThemeConfig currentTheme() {
        return UiTheme.currentTheme();
    }

    public static void applyConfiguredTheme() {
        ThemeConfig theme;
        if (PREFERENCES.useLauncherTheme().value() && launcherConfig.applyLauncherTheme()) {
            theme = launcherTheme;
        } else if (themeOverridePath != null && Files.isRegularFile(themeOverridePath)) {
            theme = ThemeConfig.load(themeOverridePath, LOGGER);
        } else {
            theme = ThemeConfig.defaults();
        }
        UiTheme.apply(theme);
        PREFERENCES.themeColor().setValue(theme.accentColor());
    }

    public static void saveThemeOverride(ThemeConfig theme) throws IOException {
        if (themeOverridePath == null) {
            throw new IOException("HTR Client Mod theme configuration path is not initialized.");
        }
        theme.save(themeOverridePath);
        previewThemeOverride(theme);
        saveModuleConfig();
    }

    public static void previewThemeOverride(ThemeConfig theme) {
        PREFERENCES.useLauncherTheme().setValue(false);
        UiTheme.apply(theme);
        PREFERENCES.themeColor().setValue(theme.accentColor());
    }

    public static void resetThemeOverride() throws IOException {
        if (themeOverridePath == null) {
            throw new IOException("HTR Client Mod theme configuration path is not initialized.");
        }
        Files.deleteIfExists(themeOverridePath);
        PREFERENCES.useLauncherTheme().setValue(true);
        applyConfiguredTheme();
        saveModuleConfig();
    }

    public static WaypointStore waypoints() {
        return waypoints;
    }

    public static FrameBenchmark performanceBenchmark() {
        return PERFORMANCE_BENCHMARK;
    }

    public static List<FrameBenchmark.Snapshot> performanceHistory() {
        return List.copyOf(performanceHistory);
    }

    public static boolean startPerformanceBenchmark() {
        Minecraft client = Minecraft.getInstance();
        return WaypointStore.currentContext(client).map(context -> {
            PERFORMANCE_BENCHMARK.start(
                    benchmarkIdentity(context),
                    context.worldLabel() + " · " + context.dimensionId()
            );
            return true;
        }).orElse(false);
    }

    public static void clearPerformanceHistory() throws IOException {
        if (performanceHistoryPath == null) {
            throw new IOException("HTR FPS benchmark history path is not initialized.");
        }
        Files.deleteIfExists(performanceHistoryPath);
        performanceHistory.clear();
    }

    private static String benchmarkIdentity(WaypointStore.Context context) {
        return context.worldId() + "|" + context.dimensionId();
    }

    public static void saveWaypoints() {
        if (waypointConfigPath == null) {
            LOGGER.error("HTR Client Mod waypoint configuration path is not initialized.");
            return;
        }
        try {
            waypoints.save(waypointConfigPath);
        } catch (IOException error) {
            LOGGER.error("Could not save HTR Client Mod waypoints.", error);
        }
    }

    public static void saveModuleConfig() {
        KeybindsOverlayModule.invalidateLayout();
        if (moduleConfigPath == null) {
            LOGGER.error("HTR Client Mod module configuration path is not initialized.");
            return;
        }
        if (hudProfiles != null) {
            try {
                hudProfiles.save();
            } catch (IOException error) {
                LOGGER.error("Could not save HTR HUD profiles.", error);
            }
        }
        try {
            ModuleConfig.save(moduleConfigPath, MODULES, PREFERENCES, GLOBAL_KEYBINDS);
        } catch (IOException error) {
            LOGGER.error("Could not save HTR Client Mod module configuration.", error);
        }
    }

    public static Path exportModuleConfig() throws IOException {
        requireModuleConfigPath();
        Path exportPath = moduleConfigPath.resolveSibling("modules-export.json");
        ModuleConfig.save(exportPath, MODULES, PREFERENCES, GLOBAL_KEYBINDS);
        return exportPath;
    }

    public static void importExportedModuleConfig() throws IOException {
        requireModuleConfigPath();
        Path exportPath = moduleConfigPath.resolveSibling("modules-export.json");
        if (!Files.isRegularFile(exportPath)) {
            throw new IOException("No exported module configuration exists yet.");
        }
        if (!ModuleConfig.load(exportPath, MODULES, PREFERENCES, GLOBAL_KEYBINDS, LOGGER)) {
            throw new IOException("The exported module configuration is invalid.");
        }
        Minecraft.getInstance().options.save();
        ModuleConfig.save(moduleConfigPath, MODULES, PREFERENCES, GLOBAL_KEYBINDS);
    }

    private static void registerModuleKeybinds(KeyMapping.Category category) {
        for (Module module : MODULES.all()) {
            KeyMapping toggle = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                    "key.tansclient.module_toggle." + module.id(),
                    InputConstants.Type.KEYSYM,
                    -1,
                    category
            ));
            module.registerKeybind(new ModuleKeybind(
                    "toggle",
                    "Toggle module",
                    "Enables or disables " + module.name() + " when no screen is open.",
                    toggle,
                    true
            ));
        }
        MediaPlayerModule media = mediaPlayer();
        if (media != null) {
            media.registerKeybind(new ModuleKeybind(
                    "play-pause", "Play/Pause", "Toggle playback.", mediaPlayPauseKey, false));
            media.registerKeybind(new ModuleKeybind(
                    "previous", "Previous", "Play the previous track.", mediaPreviousKey, false));
            media.registerKeybind(new ModuleKeybind(
                    "next", "Next", "Play the next track.", mediaNextKey, false));
        }
        MODULES.find("zoom").ifPresent(module -> module.registerKeybind(new ModuleKeybind(
                "hold-to-zoom", "Hold to zoom", "Hold the key to zoom the camera.", zoomKey, false)));
        MODULES.find("freelook").ifPresent(module -> module.registerKeybind(new ModuleKeybind(
                "hold-to-freelook", "Hold to freelook", "Hold the key to move the camera independently.", freelookKey, false)));
        MODULES.find("screenshot-helper").ifPresent(module -> module.registerKeybind(new ModuleKeybind(
                "capture", "Take screenshot", "Capture a screenshot.", screenshotKey, false)));
        KeyMapping overlayDisplay = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.keybinds_overlay.display",
                InputConstants.Type.KEYSYM,
                -1,
                category
        ));
        MODULES.find("keybinds-overlay").ifPresent(module -> module.registerKeybind(new ModuleKeybind(
                "display", "Display overlay", "Hold or toggle the keybinds overlay.", overlayDisplay, false)));
        KeyMapping saveClip = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.clip_recorder.save",
                InputConstants.Type.KEYSYM,
                -1,
                category
        ));
        MODULES.find("clip-recorder").ifPresent(module -> module.registerKeybind(new ModuleKeybind(
                "save-clip", "Save clip", "Save the current OBS Replay Buffer clip.", saveClip, false)));
        KeyMapping openResourcePacks = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.tansclient.resource_pack_quick_switcher.open",
                InputConstants.Type.KEYSYM,
                -1,
                category
        ));
        MODULES.find("resource-pack-quick-switcher").ifPresent(module -> module.registerKeybind(new ModuleKeybind(
                "open-switcher", "Open resource pack switcher",
                "Open the resource pack quick switcher.", openResourcePacks, false)));
    }

    private static void requireModuleConfigPath() throws IOException {
        if (moduleConfigPath == null) {
            throw new IOException("HTR Client Mod module configuration path is not initialized.");
        }
    }
}
