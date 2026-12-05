package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.NumberSetting;

public final class LowFireModule extends Module {
    private static LowFireModule instance;
    private final NumberSetting lowering = addSetting(new NumberSetting(
            "lowering",
            "Fire height reduction",
            "Moves the first-person fire overlay down so it covers less of the view.",
            0.25,
            0.10,
            0.50,
            0.05
    ));

    public LowFireModule() {
        super("low-fire", "Low Fire",
                "Moves the first-person fire overlay lower without changing fire behavior in the world.",
                ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static LowFireModule instance() {
        return instance;
    }

    public float lowering() {
        return lowering.value().floatValue();
    }
}
