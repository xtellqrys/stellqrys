package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.StringListSetting;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ParticleChangerModule extends Module {
    private static final Logger LOGGER = LoggerFactory.getLogger(ParticleChangerModule.class);
    private static ParticleChangerModule instance;

    private final NumberSetting globalMultiplier =
            addSetting(new NumberSetting("global-multiplier", "Global density", "", 1.0, 0.0, 1.0, 0.05));
    private final StringListSetting hiddenTypes = addSetting(new StringListSetting(
            "hidden-types",
            "Hidden particle types",
            "Comma-separated registry IDs, for example minecraft:smoke.",
            List.of(),
            64,
            128
    ));
    private final StringListSetting typeMultipliers = addSetting(new StringListSetting(
            "type-multipliers",
            "Per-type density",
            "Entries use registry-id=multiplier, for example minecraft:smoke=0.5.",
            List.of(),
            64,
            140
    ));

    private final Map<String, Double> densityRemainders = new HashMap<>();
    private String cachedHiddenValue;
    private Set<String> cachedHiddenTypes = Set.of();
    private String cachedMultipliersValue;
    private Map<String, Double> cachedMultipliers = Map.of();

    public ParticleChangerModule() {
        super("particle-changer", "Particle Changer", "Hides or reduces client-rendered particle density.", ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static ParticleChangerModule instance() {
        return instance;
    }

    public static boolean allowParticle(ParticleOptions particle) {
        ParticleChangerModule module = instance;
        return module == null || !module.isEnabled() || module.allowParticleInternal(particle);
    }

    public static void tick(Minecraft client) {
        ParticleChangerModule module = instance;
        if (module != null && module.isEnabled()) {
            module.refreshOverrides();
        }
    }

    @Override
    protected void onDisable() {
        densityRemainders.clear();
    }

    private boolean allowParticleInternal(ParticleOptions particle) {
        String id = BuiltInRegistries.PARTICLE_TYPE.getKey(particle.getType()).toString();
        if (cachedHiddenTypes.contains(id)) {
            return false;
        }

        double multiplier = cachedMultipliers.getOrDefault(id, globalMultiplier.value());
        if (multiplier >= 1.0) {
            return true;
        }
        if (multiplier <= 0.0) {
            return false;
        }

        double remainder = densityRemainders.getOrDefault(id, 0.0) + multiplier;
        if (remainder >= 1.0) {
            densityRemainders.put(id, remainder - 1.0);
            return true;
        }
        densityRemainders.put(id, remainder);
        return false;
    }

    private void refreshOverrides() {
        List<String> hiddenValues = hiddenTypes.value();
        String hiddenSnapshot = String.join("\u0000", hiddenValues);
        if (!hiddenSnapshot.equals(cachedHiddenValue)) {
            cachedHiddenValue = hiddenSnapshot;
            cachedHiddenTypes = Set.copyOf(hiddenValues);
        }

        List<String> multiplierValues = typeMultipliers.value();
        String multiplierSnapshot = String.join("\u0000", multiplierValues);
        if (!multiplierSnapshot.equals(cachedMultipliersValue)) {
            cachedMultipliersValue = multiplierSnapshot;
            Map<String, Double> parsed = new HashMap<>();
            for (String entry : multiplierValues) {
                int separator = entry.lastIndexOf('=');
                if (separator <= 0 || separator == entry.length() - 1) {
                LOGGER.warn("Ignoring invalid particle density entry '{}'; expected registry-id=multiplier.", entry);
                continue;
                }
                String id = entry.substring(0, separator).trim();
                double value;
                try {
                    value = Double.parseDouble(entry.substring(separator + 1).trim());
                } catch (NumberFormatException error) {
                LOGGER.warn("Ignoring invalid particle density entry '{}'; multiplier is not a number.", entry);
                continue;
                }
                if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || !Double.isFinite(value) || value < 0.0 || value > 1.0) {
                LOGGER.warn("Ignoring invalid particle density entry '{}'; IDs and multipliers must be valid.", entry);
                continue;
                }
                parsed.put(id, value);
            }
            cachedMultipliers = Map.copyOf(parsed);
        }
    }
}
