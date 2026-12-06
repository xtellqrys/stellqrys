package com.tanlauncher.tansclient.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BundledPerformanceMods {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final Map<String, Entry> FALLBACK = fallback();
    private static volatile List<Entry> resolved;

    private BundledPerformanceMods() {}

    public static List<Entry> list() {
        List<Entry> cached = resolved;
        if (cached != null) return cached;
        Map<String, Entry> entries = new LinkedHashMap<>(FALLBACK);
        ModContainer client = FabricLoader.getInstance()
                .getModContainer("tansclient")
                .orElse(null);
        if (client != null) {
            try (InputStream input = client.findPath("assets/tansclient/bundled-mods.json")
                    .orElseThrow()
                    .toUri()
                    .toURL()
                    .openStream()) {
                JsonElement root = JsonParser.parseReader(
                        new InputStreamReader(input, StandardCharsets.UTF_8));
                for (JsonElement element : root.getAsJsonObject().getAsJsonArray("mods")) {
                    var mod = element.getAsJsonObject();
                    String id = mod.has("key") ? mod.get("key").getAsString() : "";
                    if (id.isBlank()) continue;
                    String name = mod.has("name") ? mod.get("name").getAsString() : id;
                    String license = mod.has("license") ? mod.get("license").getAsString() : "License not listed";
                    String version = "Bundled";
                    for (ModContainer nested : FabricLoader.getInstance().getAllMods()) {
                        if (nested.getMetadata().getId().equalsIgnoreCase(id)
                                || nested.getMetadata().getId().equalsIgnoreCase(id.replace("-", ""))) {
                            version = nested.getMetadata().getVersion().getFriendlyString();
                            break;
                        }
                    }
                    String[] aliases = aliases(id);
                    ModContainer loadedContainer = null;
                    if (client != null) {
                        for (ModContainer contained : client.getContainedMods()) {
                            String containedId = contained.getMetadata().getId();
                            for (String alias : aliases) {
                                if (containedId.equalsIgnoreCase(alias)
                                        || containedId.equalsIgnoreCase(alias.replace("-", ""))) {
                                    loadedContainer = contained;
                                    break;
                                }
                            }
                            if (loadedContainer != null) break;
                        }
                    }
                                if (loadedContainer == null) {
                                    for (ModContainer nested : FabricLoader.getInstance().getAllMods()) {
                                        String nestedId = nested.getMetadata().getId();
                                        for (String alias : aliases) {
                                            if (nestedId.equalsIgnoreCase(alias)
                                                    || nestedId.equalsIgnoreCase(alias.replace("-", ""))) {
                                                loadedContainer = nested;
                                                break;
                                            }
                                        }
                                        if (loadedContainer != null) break;
                                    }
                                }
                    boolean loaded = loadedContainer != null;
                    String reason = loaded
                            ? "Loaded"
                            : "Not loaded: Fabric Loader could not find the nested mod metadata";
                    if (loaded && loadedContainer != null) {
                        version = loadedContainer.getMetadata().getVersion().getFriendlyString();
                    }
                    entries.put(id, new Entry(id, name, version, "Performance",
                            "Bundled with HTR Client", license, "", loaded, reason));
                }
            } catch (Exception error) {
                LOGGER.warn("Could not read bundled performance mod metadata; using bundled fallback.", error);
            }
        }
        cached = new ArrayList<>(entries.values());
        resolved = cached;
        return cached;
    }

    private static Map<String, Entry> fallback() {
        Map<String, Entry> map = new LinkedHashMap<>();
        map.put("ferrite-core", new Entry("ferrite-core", "FerriteCore", "Bundled", "Memory", "Reduces memory use", "MIT", "", false, "Checking nested mod metadata"));
        map.put("lithium", new Entry("lithium", "Lithium", "Bundled", "World", "Optimizes game systems", "LGPL-3.0-only", "", false, "Checking nested mod metadata"));
        map.put("immediately-fast", new Entry("immediately-fast", "ImmediatelyFast", "Bundled", "Rendering", "Optimizes immediate-mode rendering", "LGPL-3.0-or-later", "", false, "Checking nested mod metadata"));
        map.put("cloth-config", new Entry("cloth-config", "Cloth Config API", "Bundled", "Other", "Configuration support", "LGPL-3.0-only", "", false, "Checking nested mod metadata"));
        map.put("badoptimizations", new Entry("badoptimizations", "BadOptimizations", "Bundled", "Performance", "Optimizes non-rendering behavior", "ISC", "", false, "Checking nested mod metadata"));
        map.put("language-reload", new Entry("language-reload", "Language Reload", "Bundled", "Memory", "Reduces load and language switching time", "MIT", "", false, "Checking nested mod metadata"));
        map.put("fastquit", new Entry("fastquit", "FastQuit", "Bundled", "Memory", "Faster world quit flow", "MIT", "", false, "Checking nested mod metadata"));
        map.put("fast-ip-ping", new Entry("fast-ip-ping", "Fast IP Ping", "Bundled", "Network", "Skips reverse DNS lookups", "LGPL-3.0-only", "", false, "Checking nested mod metadata"));
        map.put("krypton", new Entry("krypton", "Krypton", "Bundled", "Network", "Optimizes the networking stack", "LGPL-3.0-only", "", false, "Checking nested mod metadata"));
        return map;
    }

    private static String[] aliases(String id) {
        return switch (id) {
            case "immediately-fast" -> new String[]{"immediatelyfast", "immediately-fast"};
            case "ferrite-core" -> new String[]{"ferrite-core", "ferritecore"};
            case "cloth-config" -> new String[]{"cloth-config", "clothconfig"};
            case "fast-ip-ping" -> new String[]{"fast-ip-ping", "fastipping"};
            case "language-reload" -> new String[]{"language-reload", "languagereload"};
            case "badoptimizations" -> new String[]{"badoptimizations"};
            default -> new String[]{id, id.replace("-", "")};
        };
    }

    public record Entry(
            String id,
            String name,
            String version,
            String category,
            String description,
            String license,
            String author,
            boolean loaded,
            String reason
    ) {}
}
