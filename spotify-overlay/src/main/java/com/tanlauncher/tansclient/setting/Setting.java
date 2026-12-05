package com.tanlauncher.tansclient.setting;

import com.google.gson.JsonElement;

import java.util.Objects;
import java.util.function.BooleanSupplier;

public abstract class Setting<T> {
    private final String id;
    private final String label;
    private final String description;
    private final T defaultValue;
    private T value;
    private OptionSection section = OptionSection.DISPLAY;
    private BooleanSupplier visibleIf = () -> true;

    protected Setting(String id, String label, String description, T defaultValue) {
        this.id = requireText(id, "id");
        this.label = Objects.requireNonNull(label, "label");
        this.description = Objects.requireNonNull(description, "description");
        this.defaultValue = Objects.requireNonNull(defaultValue, "defaultValue");
        this.value = this.defaultValue;
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        if (!value.matches("[a-z0-9][a-z0-9._-]*")) {
            throw new IllegalArgumentException(field + " must be a lowercase setting identifier.");
        }
        return value;
    }

    public final String id() {
        return id;
    }

    public final String label() {
        return label;
    }

    public final String description() {
        return description;
    }

    public T value() {
        return value;
    }

    public final T defaultValue() {
        return defaultValue;
    }

    public final boolean isDefault() {
        return Objects.equals(value, defaultValue);
    }

    public final OptionSection section() {
        return section;
    }

    public final void setSection(OptionSection section) {
        this.section = Objects.requireNonNull(section, "section");
    }

    public final void visibleIf(BooleanSupplier condition) {
        visibleIf = Objects.requireNonNull(condition, "condition");
    }

    public final boolean isVisible() {
        return visibleIf.getAsBoolean();
    }

    public void setValue(T value) {
        this.value = validate(Objects.requireNonNull(value, "value"));
    }

    public final void reset() {
        value = defaultValue;
    }

    public final JsonElement toJson() {
        return encode(value);
    }

    public final JsonElement defaultJson() {
        return encode(defaultValue);
    }

    public final void loadJson(JsonElement json) {
        setValue(decode(Objects.requireNonNull(json, "json")));
    }

    protected abstract T validate(T value);

    protected abstract JsonElement encode(T value);

    protected abstract T decode(JsonElement json);
}
