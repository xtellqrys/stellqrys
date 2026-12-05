package com.tanlauncher.tansclient.modules.performance;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.EnumSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ParticleStatus;

public final class PerformancePresetModule extends Module {
    private static PerformancePresetModule instance;
    private final EnumSetting<ParticleStatus> particles = addSetting(new EnumSetting<>(
            "particles",
            "Particle quality",
            "Temporarily changes Minecraft's particle quality while this preset is enabled.",
            ParticleStatus.class,
            ParticleStatus.DECREASED
    ));
    private ParticleStatus previousParticles;
    private ParticleStatus appliedParticles;

    public PerformancePresetModule() {
        super("performance-preset", "FPS Preset",
                "Temporarily reduces particle quality and restores the previous game option when disabled.",
                ModuleCategory.PERFORMANCE, false, false, false);
        instance = this;
    }

    public static PerformancePresetModule instance() {
        return instance;
    }

    public void tick() {
        if (!isEnabled()) {
            return;
        }
        ParticleStatus current = Minecraft.getInstance().options.particles().get();
        if (appliedParticles != null && current != appliedParticles) {
            previousParticles = current;
        }
        applySelectedParticles();
    }

    @Override
    protected void onEnable() {
        previousParticles = Minecraft.getInstance().options.particles().get();
        applySelectedParticles();
    }

    @Override
    protected void onDisable() {
        Minecraft client = Minecraft.getInstance();
        if (previousParticles != null && appliedParticles != null
                && client.options.particles().get() == appliedParticles) {
            client.options.particles().set(previousParticles);
            client.options.save();
        }
        previousParticles = null;
        appliedParticles = null;
    }

    private void applySelectedParticles() {
        Minecraft client = Minecraft.getInstance();
        ParticleStatus target = particles.value();
        if (client.options.particles().get() != target) {
            client.options.particles().set(target);
            client.options.save();
        }
        appliedParticles = target;
    }
}
