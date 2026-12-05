package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.visual.ParticleChangerModule;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "doAddParticle", at = @At("HEAD"), cancellable = true)
    private void tansclient$adjustParticleDensity(
            ParticleOptions options,
            boolean overrideLimiter,
            boolean alwaysShow,
            double x,
            double y,
            double z,
            double velocityX,
            double velocityY,
            double velocityZ,
            CallbackInfo callback
    ) {
        if (!ParticleChangerModule.allowParticle(options)) {
            callback.cancel();
        }
    }
}
