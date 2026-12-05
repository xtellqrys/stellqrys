package com.tanlauncher.tansclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String id, String label, String description, boolean defaultValue) {
        super(id, label, description, defaultValue);
    }

    @Override
    protected Boolean validate(Boolean value) {
        return value;
    }

    @Override
    protected JsonElement encode(Boolean value) {
        return new JsonPrimitive(value);
    }

    @Override
    protected Boolean decode(JsonElement json) {
        if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("Expected a boolean setting value.");
        }
        return json.getAsBoolean();
    }
}
