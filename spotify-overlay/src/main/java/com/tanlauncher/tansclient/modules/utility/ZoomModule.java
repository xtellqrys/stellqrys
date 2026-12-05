package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.OptionSection;

public final class ZoomModule extends Module {
    private static ZoomModule instance;
    private final NumberSetting multiplier = addSetting(
            new NumberSetting("multiplier", "Zoom level", "", 4.0, 2.0, 16.0, 0.5, "x"),
            OptionSection.DISPLAY);
    private final NumberSetting transition = addSetting(
            new NumberSetting("transition-ms", "Transition duration", "Time to ease in and out.",
                    160.0, 50.0, 400.0, 10.0, " ms"), OptionSection.BEHAVIOR);
    private final BooleanSetting toggleMode = addSetting(
            new BooleanSetting("toggle-mode", "Toggle mode", "Press the zoom key once to toggle zoom.", false),
            OptionSection.BEHAVIOR);
    private final BooleanSetting smoothZoom = addSetting(
            new BooleanSetting("smooth-zoom", "Smooth zoom", "", true), OptionSection.BEHAVIOR);
    private final NumberSetting minimumFov = addSetting(
            new NumberSetting("minimum-fov", "Minimum FOV", "", 5, 1, 60, 1, "°"), OptionSection.BEHAVIOR);
    private final NumberSetting maximumFov = addSetting(
            new NumberSetting("maximum-fov", "Maximum FOV", "", 110, 30, 179, 1, "°"), OptionSection.BEHAVIOR);
    private final BooleanSetting hideHud = addSetting(
            new BooleanSetting("hide-hud", "Hide HTR HUD while zoomed", "", false), OptionSection.DISPLAY);
    private float currentMultiplier = 1.0f;
    private long lastUpdateAt;
    private boolean toggled;

    public ZoomModule() {
        super("zoom", "Zoom", "Smoothly zooms the camera while the Zoom key is held.",
                ModuleCategory.UTILITY, false, false, false);
        instance = this;
    }

    public static ZoomModule instance() {
        return instance;
    }

    public float multiplier() {
        return currentMultiplier;
    }

    public void tick(boolean keyDown) {
        tick(keyDown, false);
    }

    public void tick(boolean keyDown, boolean keyPressed) {
        if (toggleMode.value() && keyPressed && isEnabled()) {
            toggled = !toggled;
        }
        boolean active = isEnabled() && (toggleMode.value() ? toggled : keyDown);
        updateZoom(active, System.currentTimeMillis());
    }

    public boolean isZooming() {
        return isEnabled() && currentMultiplier > 1.01f;
    }

    public boolean hideHudWhileZoomed() {
        return hideHud.value() && isZooming();
    }

    public float clampFov(float fov) {
        float minimum = minimumFov.value().floatValue();
        float maximum = maximumFov.value().floatValue();
        float zoomedFov = fov / currentMultiplier;
        return Math.max(minimum, Math.min(maximum, zoomedFov));
    }

    public float updateZoom(boolean keyDown, long nowMillis) {
        float target = isEnabled() && keyDown ? multiplier.value().floatValue() : 1.0f;
        long elapsed = lastUpdateAt == 0 ? 0 : Math.max(0, nowMillis - lastUpdateAt);
        lastUpdateAt = nowMillis;
        if (!smoothZoom.value()) {
            currentMultiplier = target;
            return currentMultiplier;
        }
        float progress = Math.min(1.0f, elapsed / transition.value().floatValue());
        currentMultiplier += (target - currentMultiplier) * progress;
        if (Math.abs(target - currentMultiplier) < 0.001f) {
            currentMultiplier = target;
        }
        return currentMultiplier;
    }

    @Override
    protected void onDisable() {
        currentMultiplier = 1.0f;
        lastUpdateAt = 0;
        toggled = false;
    }
}
