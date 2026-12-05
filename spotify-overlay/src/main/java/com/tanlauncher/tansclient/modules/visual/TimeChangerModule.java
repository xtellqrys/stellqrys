package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.NumberSetting;

public final class TimeChangerModule extends Module {
    private static final double RADIANS_PER_TICK = Math.PI * 2.0 / 24_000.0;
    private static TimeChangerModule instance;

    private final NumberSetting timeOfDay =
            addSetting(new NumberSetting("time-of-day", "Time of day", "Client-side visual time, in Minecraft ticks.", 6_000, 0, 23_900, 100));

    public TimeChangerModule() {
        super("time-changer", "Time Changer", "Changes only the rendered overworld sky time on this client.", ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static TimeChangerModule instance() {
        return instance;
    }

    public float getAngularOffset(long worldTime, float partialTick) {
        double currentTime = Math.floorMod(worldTime, 24_000L) + partialTick;
        return (float) ((timeOfDay.value() - currentTime) * RADIANS_PER_TICK);
    }
}
