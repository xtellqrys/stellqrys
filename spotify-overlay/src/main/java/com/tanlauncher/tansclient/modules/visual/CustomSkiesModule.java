package com.tanlauncher.tansclient.modules.visual;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.util.Optional;

public final class CustomSkiesModule extends Module {
    private static final Gson GSON = new Gson();
    private static final Logger LOGGER = LoggerFactory.getLogger(CustomSkiesModule.class);
    private static CustomSkiesModule instance;

    private final ColorSetting skyColor =
            addSetting(new ColorSetting("sky-color", "Sky color", "", 0xFF76A5DC));
    private final ColorSetting cloudColor =
            addSetting(new ColorSetting("cloud-color", "Cloud color", "", 0xFFFFFFFF));
    private final BooleanSetting showSun =
            addSetting(new BooleanSetting("show-sun", "Show sun", "", true));
    private final BooleanSetting showMoon =
            addSetting(new BooleanSetting("show-moon", "Show moon", "", true));
    private final BooleanSetting showStars =
            addSetting(new BooleanSetting("show-stars", "Show stars", "", true));
    private final NumberSetting celestialSize =
            addSetting(new NumberSetting("celestial-size", "Sun and moon size", "", 1.0, 0.5, 2.0, 0.05));
    private final StringSetting definitionResource =
            addSetting(new StringSetting(
                    "definition-resource",
                    "Resource-pack definition",
                    "Optional resource ID for JSON, for example example:skies/custom.json.",
                    "",
                    256
            ));

    private ResourceManager cachedManager;
    private String cachedPath;
    private Appearance cachedAppearance;
    private Appearance cachedFallback;
    private SkyDefinition cachedDefinition;
    private boolean lookupComplete;

    public CustomSkiesModule() {
        super("custom-skies", "Custom Skies", "Adjusts client-rendered sky, clouds, and celestial objects.", ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static CustomSkiesModule instance() {
        return instance;
    }

    public Appearance appearance(Minecraft client) {
        String path = definitionResource.value().trim();
        Appearance fallback = manualAppearance();
        if (path.isEmpty()) {
            return fallback;
        }

        ResourceManager manager = client.getResourceManager();
        boolean sameResource = manager == cachedManager && path.equals(cachedPath);
        if (sameResource && lookupComplete && fallback.equals(cachedFallback)) {
            return cachedAppearance;
        }

        if (!sameResource || !lookupComplete) {
            cachedManager = manager;
            cachedPath = path;
            cachedDefinition = null;
            cachedAppearance = null;
            cachedFallback = null;
            lookupComplete = true;
            loadDefinition(manager, path, fallback);
        }

        cachedFallback = fallback;
        cachedAppearance = cachedDefinition == null
                ? fallback
                : applyDefinition(cachedDefinition, fallback);
        return cachedAppearance;
    }

    private void loadDefinition(ResourceManager manager, String path, Appearance fallback) {
        Identifier identifier = Identifier.tryParse(path);
        if (identifier == null) {
            LOGGER.warn("Ignoring invalid custom sky resource ID '{}'.", path);
            return;
        }

        Optional<Resource> resource = manager.getResource(identifier);
        if (resource.isEmpty()) {
            LOGGER.warn("Custom sky definition '{}' was not found in loaded resource packs.", identifier);
            return;
        }

        try (Reader reader = resource.get().openAsReader()) {
            SkyDefinition definition = readDefinition(reader);
            applyDefinition(definition, fallback);
            cachedDefinition = definition;
        } catch (IOException | JsonParseException | IllegalArgumentException error) {
            LOGGER.warn("Could not load custom sky definition '{}'.", identifier, error);
        }
    }

    public int skyColor(Minecraft client) {
        return appearance(client).skyColor();
    }

    public int cloudColor(Minecraft client) {
        return appearance(client).cloudColor();
    }

    public boolean showSun(Minecraft client) {
        return appearance(client).showSun();
    }

    public boolean showMoon(Minecraft client) {
        return appearance(client).showMoon();
    }

    public boolean showStars(Minecraft client) {
        return appearance(client).showStars();
    }

    public float celestialSize(Minecraft client) {
        return (float) appearance(client).celestialSize();
    }

    private Appearance manualAppearance() {
        return new Appearance(
                skyColor.value(),
                cloudColor.value(),
                showSun.value(),
                showMoon.value(),
                showStars.value(),
                celestialSize.value()
        );
    }

    private static Appearance applyDefinition(SkyDefinition definition, Appearance fallback) {
        if (definition == null) {
            throw new IllegalArgumentException("The custom sky definition is empty.");
        }
        double size = definition.celestialSize() == null
                ? fallback.celestialSize()
                : definition.celestialSize();
        if (!Double.isFinite(size) || size < 0.5 || size > 2.0) {
            throw new IllegalArgumentException("Celestial size must be from 0.5 to 2.0.");
        }
        return new Appearance(
                parseColor(definition.skyColor(), fallback.skyColor()),
                parseColor(definition.cloudColor(), fallback.cloudColor()),
                valueOr(definition.showSun(), fallback.showSun()),
                valueOr(definition.showMoon(), fallback.showMoon()),
                valueOr(definition.showStars(), fallback.showStars()),
                size
        );
    }

    static Appearance parseDefinition(Reader reader, Appearance fallback) throws IOException {
        return applyDefinition(readDefinition(reader), fallback);
    }

    private static SkyDefinition readDefinition(Reader reader) throws IOException {
        return GSON.fromJson(reader, SkyDefinition.class);
    }

    private static boolean valueOr(Boolean value, boolean fallback) {
        return value == null ? fallback : value;
    }

    private static int parseColor(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        if (!value.matches("#[0-9A-Fa-f]{8}")) {
            throw new IllegalArgumentException("Custom sky colors must use #AARRGGBB format.");
        }
        return (int) Long.parseLong(value.substring(1), 16);
    }

    public record Appearance(
            int skyColor,
            int cloudColor,
            boolean showSun,
            boolean showMoon,
            boolean showStars,
            double celestialSize
    ) {}

    private record SkyDefinition(
            String skyColor,
            String cloudColor,
            Boolean showSun,
            Boolean showMoon,
            Boolean showStars,
            Double celestialSize
    ) {}
}
