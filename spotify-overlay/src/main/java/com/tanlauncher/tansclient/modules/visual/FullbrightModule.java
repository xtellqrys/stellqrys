package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;

public final class FullbrightModule extends Module {
    private static FullbrightModule instance;
    private final NumberSetting brightness = addSetting(
            new NumberSetting("brightness", "Gamma", "Brightness value while this module is enabled.",
                    1.0, 0.5, 1.0, 0.05)
    );
    private Double previousGamma;
    private Double appliedGamma;

    public FullbrightModule() {
        super("fullbright", "Fullbright", "Raises client gamma. May violate individual server rules; disabled in Server-compatible mode.",
                ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static FullbrightModule instance() {
        return instance;
    }

    public static void enforceServerSafety() {
        FullbrightModule module = instance;
        if (module != null && module.isEnabled()
                && TansClient.preferences().serverCompatibleMode().value()) {
            module.setEnabled(false);
        }
    }

    public void tick() {
        if (!isEnabled()) {
            return;
        }
        if (TansClient.preferences().serverCompatibleMode().value()) {
            setEnabled(false);
            return;
        }
        applyBrightness();
    }

    @Override
    protected void onEnable() {
        if (TansClient.preferences().serverCompatibleMode().value()) {
            throw new IllegalStateException(
                    "Fullbright is blocked while Server-compatible mode is enabled. Check the server's rules before disabling it.");
        }
        previousGamma = Minecraft.getInstance().options.gamma().get();
        applyBrightness();
    }

    @Override
    protected void onDisable() {
        Minecraft client = Minecraft.getInstance();
        if (previousGamma != null && appliedGamma != null
                && Double.compare(client.options.gamma().get(), appliedGamma) == 0) {
            client.options.gamma().set(previousGamma);
            client.options.save();
        }
        previousGamma = null;
        appliedGamma = null;
    }

    private void applyBrightness() {
        Minecraft client = Minecraft.getInstance();
        double target = brightness.value();
        if (Double.compare(client.options.gamma().get(), target) != 0) {
            client.options.gamma().set(target);
            client.options.save();
        }
        appliedGamma = target;
    }
}
