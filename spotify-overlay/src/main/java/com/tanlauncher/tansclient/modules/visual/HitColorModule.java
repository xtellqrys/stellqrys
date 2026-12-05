package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.ARGB;

public final class HitColorModule extends Module {
    private static HitColorModule instance;

    private final ColorSetting color =
            addSetting(new ColorSetting("color", "Color", "", 0xFFFF5757));
    private final NumberSetting opacity =
            addSetting(new NumberSetting("opacity", "Opacity", "", 0.65, 0.05, 1.0, 0.05));

    public HitColorModule() {
        super("hit-color", "Hit Color", "Recolors the client-side hurt flash on living entities.", ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static HitColorModule instance() {
        return instance;
    }

    public boolean isActiveFor(LivingEntityRenderState state) {
        return isEnabled() && state.hasRedOverlay;
    }

    public int tintColor(int original) {
        int selected = color.value();
        double amount = opacity.value();
        int red = blend(ARGB.red(original), ARGB.red(selected), amount);
        int green = blend(ARGB.green(original), ARGB.green(selected), amount);
        int blue = blend(ARGB.blue(original), ARGB.blue(selected), amount);
        return ARGB.color(ARGB.alpha(original), red, green, blue);
    }

    private static int blend(int base, int tint, double amount) {
        return (int) Math.round(base + (tint - base) * amount);
    }
}
