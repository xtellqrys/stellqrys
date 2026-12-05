package com.tanlauncher.tansclient.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.Locale;

public final class ColorSetting extends Setting<Integer> {
    public ColorSetting(String id, String label, String description, int defaultArgb) {
        super(id, label, description, defaultArgb);
    }

    @Override
    protected Integer validate(Integer value) {
        return value;
    }

    @Override
    protected JsonElement encode(Integer value) {
        return new JsonPrimitive(String.format(Locale.ROOT, "#%08X", value));
    }

    @Override
    protected Integer decode(JsonElement json) {
        if (!json.isJsonPrimitive() || !json.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected a hexadecimal color setting value.");
        }
        String value = json.getAsString();
        if (!value.matches("#[0-9A-Fa-f]{8}")) {
            throw new IllegalArgumentException("Color setting must use #AARRGGBB format.");
        }
        return (int) Long.parseLong(value.substring(1), 16);
    }
}
