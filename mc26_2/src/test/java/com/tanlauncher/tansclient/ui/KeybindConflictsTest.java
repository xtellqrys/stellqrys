package com.tanlauncher.tansclient.ui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeybindConflictsTest {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("tansclient", "keybind-conflict-tests")
    );

    @Test
    void reportsOnlyOtherMappingsWithTheSameKey() {
        KeyMapping target = new KeyMapping("key.test.target", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, CATEGORY);
        KeyMapping conflict = new KeyMapping("key.test.conflict", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, CATEGORY);
        KeyMapping unrelated = new KeyMapping("key.test.unrelated", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, CATEGORY);

        assertEquals(conflict.getName(), KeybindConflicts.describe(target,
                new KeyMapping[]{target, conflict, unrelated}));
    }

    @Test
    void reportsNoConflictForAUniqueKey() {
        KeyMapping target = new KeyMapping("key.test.unique", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, CATEGORY);
        KeyMapping unrelated = new KeyMapping("key.test.other", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, CATEGORY);

        assertEquals("", KeybindConflicts.describe(target, new KeyMapping[]{target, unrelated}));
    }
}
