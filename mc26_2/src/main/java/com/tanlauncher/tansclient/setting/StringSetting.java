package com.tanlauncher.tansclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class StringSetting extends Setting<String> {
    private final int maximumLength;

    public StringSetting(
            String id,
            String label,
            String description,
            String defaultValue,
            int maximumLength
    ) {
        super(id, label, description, defaultValue);
        if (maximumLength < 1) {
            throw new IllegalArgumentException("Maximum string length must be positive.");
        }
        this.maximumLength = maximumLength;
        validate(defaultValue);
    }

    public int maximumLength() {
        return maximumLength;
    }

    @Override
    protected String validate(String value) {
        if (value.length() > maximumLength) {
            throw new IllegalArgumentException("String setting exceeds its maximum length.");
        }
        return value;
    }

    @Override
    protected JsonElement encode(String value) {
        return new JsonPrimitive(value);
    }

    @Override
    protected String decode(JsonElement json) {
        if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected a string setting value.");
        }
        return json.getAsString();
    }
}
