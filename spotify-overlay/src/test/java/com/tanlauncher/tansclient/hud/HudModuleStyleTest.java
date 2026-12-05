package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudModuleStyleTest {
    @Test
    void appliesTintAndOpacityToHudColors() {
        TestHudModule module = new TestHudModule();
        ((ColorSetting) module.setting("hud-tint")).setValue(0x80FF8000);
        ((NumberSetting) module.setting("hud-opacity")).setValue(0.5);

        assertEquals(0x30404000, module.styledColor(0xC04080FF));
    }

    @Test
    void zeroOpacityMakesHudContentTransparent() {
        TestHudModule module = new TestHudModule();
        ((NumberSetting) module.setting("hud-opacity")).setValue(0.0);

        assertEquals(0x00010203, module.styledColor(0xFF010203));
    }

    @Test
    void hudModulesExposeSharedStyleControlsAndApplyTextColor() {
        TestHudModule module = new TestHudModule();
        ((ColorSetting) module.setting("hud-text-color")).setValue(0xFFFF0000);
        ((BooleanSetting) module.setting("hud-text-shadow")).setValue(true);

        assertEquals(0xFFFF0000, module.styledTextColor(0xFFFFFFFF));
        assertEquals(true, module.textShadow());
        assertEquals(HudModule.BackgroundStyle.SOLID, module.backgroundStyle());
        assertEquals(1, module.borderThickness());
    }

    @Test
    void backgroundOpacityAndColorApplyToSharedHudPanel() {
        TestHudModule module = new TestHudModule();
        ((NumberSetting) module.setting("hud-opacity")).setValue(1.0);
        ((NumberSetting) module.setting("hud-background-opacity")).setValue(1.0);

        assertEquals(0x990B0D12, module.styledBackgroundColor());
    }

    private static final class TestHudModule extends HudModule {
        private TestHudModule() {
            super("fps", "FPS", "Test HUD module.", false);
        }

        @Override
        protected int contentWidth(net.minecraft.client.Minecraft client) {
            return 20;
        }

        @Override
        protected int contentHeight(net.minecraft.client.Minecraft client) {
            return 10;
        }

        @Override
        protected void renderContent(
                net.minecraft.client.Minecraft client,
                net.minecraft.client.gui.GuiGraphics graphics,
                float tickDelta
        ) {
        }
    }
}
