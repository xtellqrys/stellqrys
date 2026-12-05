package com.tanlauncher.tansclient.core;

import com.tanlauncher.tansclient.setting.Setting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.OptionSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public abstract class Module {
    private final String id;
    private final String name;
    private final String description;
    private final ModuleCategory category;
    private final boolean draggable;
    private final boolean isNew;
    private final boolean locked;
    private final Map<String, Setting<?>> settings = new LinkedHashMap<>();
    private final Map<String, ModuleKeybind> keybinds = new LinkedHashMap<>();
    private final List<Setting<?>> mutableSettings = new ArrayList<>();
    private final List<ModuleKeybind> mutableKeybinds = new ArrayList<>();
    private final List<Setting<?>> settingView = Collections.unmodifiableList(mutableSettings);
    private final List<ModuleKeybind> keybindView = Collections.unmodifiableList(mutableKeybinds);
    private boolean enabled;
    private boolean favorite;

    protected Module(
            String id,
            String name,
            String description,
            ModuleCategory category,
            boolean draggable,
            boolean isNew,
            boolean locked
    ) {
        this.id = requireId(id);
        this.name = requireName(name);
        this.description = Objects.requireNonNull(description, "description");
        this.category = Objects.requireNonNull(category, "category");
        this.draggable = draggable;
        this.isNew = isNew;
        this.locked = locked;
    }

    private static String requireId(String value) {
        Objects.requireNonNull(value, "id");
        if (!value.matches("[a-z0-9][a-z0-9._-]*")) {
            throw new IllegalArgumentException("Module id must be a lowercase identifier.");
        }
        return value;
    }

    private static String requireName(String value) {
        Objects.requireNonNull(value, "name");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Module name must not be blank.");
        }
        return value;
    }

    protected final <S extends Setting<?>> S addSetting(S setting) {
        Objects.requireNonNull(setting, "setting");
        if (settings.putIfAbsent(setting.id(), setting) != null) {
            throw new IllegalArgumentException("Duplicate setting id: " + setting.id());
        }
        mutableSettings.add(setting);
        setting.setSection(setting.id().startsWith("hud-")
                ? OptionSection.HUD
                : setting instanceof ColorSetting ? OptionSection.COLORS : OptionSection.DISPLAY);
        return setting;
    }

    protected final <S extends Setting<?>> S addSetting(S setting, OptionSection section) {
        S added = addSetting(setting);
        added.setSection(section);
        return added;
    }

    public final void registerKeybind(ModuleKeybind keybind) {
        Objects.requireNonNull(keybind, "keybind");
        if (keybinds.putIfAbsent(keybind.id(), keybind) != null) {
            throw new IllegalArgumentException("Duplicate module keybind id: " + keybind.id());
        }
        mutableKeybinds.add(keybind);
    }

    public final String id() {
        return id;
    }

    public final String name() {
        return name;
    }

    public final String description() {
        return description;
    }

    public final ModuleCategory category() {
        return category;
    }

    public final boolean isDraggable() {
        return draggable;
    }

    public final boolean isNew() {
        return isNew;
    }

    public final boolean isLocked() {
        return locked;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    public final boolean isFavorite() {
        return favorite;
    }

    public final void setFavorite(boolean favorite) {
        this.favorite = favorite;
    }

    public final List<Setting<?>> settings() {
        return settingView;
    }

    public final Setting<?> setting(String settingId) {
        return settings.get(settingId);
    }

    public final List<ModuleKeybind> keybinds() {
        return keybindView;
    }

    public final void setEnabled(boolean enabled) {
        if (locked && this.enabled != enabled) {
            throw new IllegalStateException("Locked module cannot be toggled: " + id);
        }
        if (this.enabled == enabled) {
            return;
        }
        if (enabled) {
            onEnable();
            this.enabled = true;
        } else {
            onDisable();
            this.enabled = false;
        }
    }

    public final void resetSettings() {
        settings.values().forEach(Setting::reset);
    }

    public final void resetOptions() {
        resetSettings();
        keybinds.values().forEach(ModuleKeybind::reset);
    }

    protected void onEnable() {}

    protected void onDisable() {}

}
