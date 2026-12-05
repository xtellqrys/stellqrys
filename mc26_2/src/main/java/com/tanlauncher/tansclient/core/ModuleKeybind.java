package com.tanlauncher.tansclient.core;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

import java.util.Objects;

public final class ModuleKeybind {
    private final String id;
    private final String label;
    private final String description;
    private final KeyMapping mapping;
    private final boolean moduleToggle;

    public ModuleKeybind(
            String id,
            String label,
            String description,
            KeyMapping mapping,
            boolean moduleToggle
    ) {
        if (id == null || !id.matches("[a-z0-9][a-z0-9._-]*")) {
            throw new IllegalArgumentException("Keybind id must be a lowercase identifier.");
        }
        this.id = id;
        this.label = Objects.requireNonNull(label, "label");
        this.description = Objects.requireNonNull(description, "description");
        this.mapping = Objects.requireNonNull(mapping, "mapping");
        this.moduleToggle = moduleToggle;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }

    public KeyMapping mapping() {
        return mapping;
    }

    public boolean isModuleToggle() {
        return moduleToggle;
    }

    public String serializedKey() {
        return mapping.saveString();
    }

    public void loadKey(String keyName) {
        mapping.setKey(InputConstants.getKey(Objects.requireNonNull(keyName, "keyName")));
    }

    public void reset() {
        mapping.setKey(mapping.getDefaultKey());
    }
}
