package com.tanlauncher.tansclient.ui;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.Arrays;
import java.util.stream.Collectors;

public final class KeybindConflicts {
    private KeybindConflicts() {}

    public static String describe(KeyMapping mapping) {
        return describe(mapping, Minecraft.getInstance().options.keyMappings);
    }

    static String describe(KeyMapping mapping, KeyMapping[] candidates) {
        if (mapping.isUnbound()) {
            return "";
        }
        return Arrays.stream(candidates)
                .filter(other -> other != mapping && !other.isUnbound() && mapping.same(other))
                .map(KeyMapping::getName)
                .distinct()
                .sorted()
                .limit(5)
                .collect(Collectors.joining(", "));
    }
}
