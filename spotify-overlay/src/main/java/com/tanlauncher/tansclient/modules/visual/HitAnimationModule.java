package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;

public final class HitAnimationModule extends Module {
    private static HitAnimationModule instance;
    private final NumberSetting flashIntensity = addSetting(new NumberSetting(
            "flash-intensity",
            "Hurt flash intensity",
            "Scales the white hurt flash applied to rendered entities.",
            0.65,
            0.0,
            1.0,
            0.05
    ));
    private final BooleanSetting disableRedFlash = addSetting(new BooleanSetting(
            "disable-red-flash",
            "Disable red hurt tint",
            "Removes the red overlay while retaining the configured white flash intensity.",
            false
    ));

    public HitAnimationModule() {
        super("hit-animation", "Hit Animation Tweaks",
                "Adjusts the rendered hurt flash intensity and red tint without changing damage behavior.",
                ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static HitAnimationModule instance() {
        return instance;
    }

    public float flashIntensity() {
        return flashIntensity.value().floatValue();
    }

    public boolean disableRedFlash() {
        return disableRedFlash.value();
    }
}
