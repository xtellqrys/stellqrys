package com.tanlauncher.tansclient.setting;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;

public final class StringListSetting extends Setting<List<String>> {
    private final int maximumEntries;
    private final int maximumEntryLength;

    public StringListSetting(
            String id,
            String label,
            String description,
            List<String> defaultValue,
            int maximumEntries,
            int maximumEntryLength
    ) {
        super(id, label, description, List.copyOf(defaultValue));
        if (maximumEntries < 0 || maximumEntryLength < 1) {
            throw new IllegalArgumentException("String list limits are invalid.");
        }
        this.maximumEntries = maximumEntries;
        this.maximumEntryLength = maximumEntryLength;
        validate(defaultValue);
    }

    @Override
    public List<String> value() {
        return List.copyOf(super.value());
    }

    public int maximumEntries() {
        return maximumEntries;
    }

    public int maximumEntryLength() {
        return maximumEntryLength;
    }

    @Override
    protected List<String> validate(List<String> value) {
        if (value.size() > maximumEntries) {
            throw new IllegalArgumentException("String list exceeds its maximum number of entries.");
        }
        List<String> copy = new ArrayList<>(value.size());
        for (String item : value) {
            if (item == null || item.length() > maximumEntryLength) {
                throw new IllegalArgumentException("String list contains an invalid entry.");
            }
            copy.add(item);
        }
        return List.copyOf(copy);
    }

    @Override
    protected JsonElement encode(List<String> value) {
        JsonArray array = new JsonArray();
        value.forEach(array::add);
        return array;
    }

    @Override
    protected List<String> decode(JsonElement json) {
        if (!json.isJsonArray()) {
            throw new IllegalArgumentException("Expected a string list setting value.");
        }
        List<String> values = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray()) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("String list contains a non-string value.");
            }
            values.add(element.getAsString());
        }
        return values;
    }
}
