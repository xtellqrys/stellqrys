package com.tanlauncher.tansclient.setting;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SettingTest {
    private enum Orientation {
        HORIZONTAL,
        VERTICAL
    }

    @Test
    void typedSettingsRoundTripTheirValues() {
        BooleanSetting enabled = new BooleanSetting("enabled", "Enabled", "", false);
        enabled.setValue(true);
        enabled.loadJson(enabled.toJson());
        assertEquals(true, enabled.value());

        NumberSetting scale = new NumberSetting("scale", "Scale", "", 1.0, 0.5, 2.0, 0.1);
        scale.setValue(1.5);
        scale.loadJson(scale.toJson());
        assertEquals(1.5, scale.value());

        StringSetting label = new StringSetting("label", "Label", "", "FPS", 32);
        label.setValue("Frame rate");
        label.loadJson(label.toJson());
        assertEquals("Frame rate", label.value());

        ColorSetting color = new ColorSetting("color", "Color", "", 0xFFFFFFFF);
        color.setValue(0xFF123456);
        color.loadJson(color.toJson());
        assertEquals(0xFF123456, color.value());

        EnumSetting<Orientation> orientation = new EnumSetting<>(
                "orientation",
                "Orientation",
                "",
                Orientation.class,
                Orientation.HORIZONTAL
        );
        orientation.setValue(Orientation.VERTICAL);
        orientation.loadJson(orientation.toJson());
        assertEquals(Orientation.VERTICAL, orientation.value());

        StringListSetting items = new StringListSetting("items", "Items", "", List.of("arrow"), 8, 64);
        items.setValue(List.of("arrow", "ender_pearl"));
        items.loadJson(items.toJson());
        assertEquals(List.of("arrow", "ender_pearl"), items.value());
    }

    @Test
    void boundedSettingsRejectInvalidValues() {
        NumberSetting scale = new NumberSetting("scale", "Scale", "", 1.0, 0.5, 2.0, 0.1);
        assertThrows(IllegalArgumentException.class, () -> scale.setValue(3.0));

        StringListSetting items = new StringListSetting("items", "Items", "", List.of(), 1, 16);
        assertThrows(IllegalArgumentException.class, () -> items.setValue(List.of("one", "two")));
    }

    @Test
    void settingsCanBeConditionallyVisible() {
        BooleanSetting enabled = new BooleanSetting("enabled", "Enabled", "", false);
        NumberSetting speed = new NumberSetting("speed", "Speed", "", 1.0, 0.5, 2.0, 0.1, "x");
        speed.visibleIf(enabled::value);

        assertEquals(false, speed.isVisible());
        enabled.setValue(true);
        assertEquals(true, speed.isVisible());
        assertEquals("x", speed.unit());
    }
}
