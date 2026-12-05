package com.tanlauncher.tansclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public final class EnumSetting<E extends Enum<E>> extends Setting<E> {
    private final Class<E> enumType;
    private final List<E> options;

    public EnumSetting(
            String id,
            String label,
            String description,
            Class<E> enumType,
            E defaultValue
    ) {
        super(id, label, description, defaultValue);
        this.enumType = Objects.requireNonNull(enumType, "enumType");
        this.options = List.copyOf(Arrays.asList(enumType.getEnumConstants()));
        if (options.isEmpty()) {
            throw new IllegalArgumentException("Enum setting requires at least one option.");
        }
        validate(defaultValue);
    }

    public Class<E> enumType() {
        return enumType;
    }

    public List<E> options() {
        return options;
    }

    @Override
    protected E validate(E value) {
        if (value.getDeclaringClass() != enumType) {
            throw new IllegalArgumentException("Enum setting value has the wrong type.");
        }
        return value;
    }

    @Override
    protected JsonElement encode(E value) {
        return new JsonPrimitive(value.name());
    }

    @Override
    protected E decode(JsonElement json) {
        if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected an enum name setting value.");
        }
        try {
            return Enum.valueOf(enumType, json.getAsString());
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Unknown enum setting value: " + json.getAsString(), error);
        }
    }
}
