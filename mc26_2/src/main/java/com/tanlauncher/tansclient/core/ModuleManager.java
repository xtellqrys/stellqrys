package com.tanlauncher.tansclient.core;

import java.util.Collection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ModuleManager {
    private final Map<String, Module> modules = new LinkedHashMap<>();
    private final List<Module> mutableHudModules = new ArrayList<>();
    private final List<Module> hudModulesView = Collections.unmodifiableList(mutableHudModules);
    private final List<Module> mutableAllModules = new ArrayList<>();
    private final List<Module> allModulesView = Collections.unmodifiableList(mutableAllModules);
    private final EnumMap<ModuleCategory, List<Module>> mutableByCategory = new EnumMap<>(ModuleCategory.class);
    private final EnumMap<ModuleCategory, List<Module>> categoryViews = new EnumMap<>(ModuleCategory.class);

    public ModuleManager() {
        for (ModuleCategory category : ModuleCategory.values()) {
            List<Module> values = new ArrayList<>();
            mutableByCategory.put(category, values);
            categoryViews.put(category, Collections.unmodifiableList(values));
        }
    }

    public void register(Module module) {
        Objects.requireNonNull(module, "module");
        if (modules.putIfAbsent(module.id(), module) != null) {
            throw new IllegalArgumentException("Duplicate module id: " + module.id());
        }
        mutableAllModules.add(module);
        mutableByCategory.get(module.category()).add(module);
        if (module instanceof com.tanlauncher.tansclient.hud.HudModule) {
            mutableHudModules.add(module);
        }
    }

    public Optional<Module> find(String id) {
        return Optional.ofNullable(modules.get(id));
    }

    public List<Module> all() {
        return allModulesView;
    }

    public List<Module> inCategory(ModuleCategory category) {
        return categoryViews.get(Objects.requireNonNull(category, "category"));
    }

    public List<Module> hudModules() {
        return hudModulesView;
    }

    public Collection<String> ids() {
        return List.copyOf(modules.keySet());
    }
}
