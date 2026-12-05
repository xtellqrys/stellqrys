package com.tanlauncher.tansclient.core;

import com.tanlauncher.tansclient.setting.BooleanSetting;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModuleViewCacheTest {
    @Test
    void moduleCollectionsRemainStableAndReadOnly() {
        ModuleManager manager = new ModuleManager();
        TestModule module = new TestModule();
        manager.register(module);

        assertSame(manager.all(), manager.all());
        assertSame(module.settings(), module.settings());
        assertSame(module.keybinds(), module.keybinds());
        assertThrows(UnsupportedOperationException.class,
                () -> manager.all().add(new TestModule("other-test")));
        assertThrows(UnsupportedOperationException.class,
                () -> module.settings().clear());
    }

    private static final class TestModule extends Module {
        private final BooleanSetting option =
                addSetting(new BooleanSetting("option", "Option", "", true));

        private TestModule() {
            this("cache-test");
        }

        private TestModule(String id) {
            super(id, "Cache Test", "Tests stable module views.", ModuleCategory.UTILITY,
                    false, false, false);
        }
    }
}
