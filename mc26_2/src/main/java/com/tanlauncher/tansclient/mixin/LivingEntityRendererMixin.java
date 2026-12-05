package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.visual.HitColorModule;
import com.tanlauncher.tansclient.modules.visual.HitAnimationModule;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void tansclient$tintHurtModel(
            LivingEntityRenderState state,
            CallbackInfoReturnable<Integer> callback
    ) {
        HitColorModule module = HitColorModule.instance();
        if (module != null && module.isActiveFor(state)) {
            callback.setReturnValue(module.tintColor(callback.getReturnValue()));
        }
    }

    @Inject(method = "getOverlayCoords", at = @At("RETURN"), cancellable = true)
    private static void tansclient$replaceRedHurtOverlay(
            LivingEntityRenderState state,
            float partialTick,
            CallbackInfoReturnable<Integer> callback
    ) {
        HitColorModule module = HitColorModule.instance();
        HitAnimationModule animation = HitAnimationModule.instance();
        boolean colorEnabled = module != null && module.isActiveFor(state);
        boolean animationEnabled = animation != null && animation.isEnabled();
        if (colorEnabled || animationEnabled) {
            float intensity = animationEnabled ? animation.flashIntensity() : 1.0F;
            boolean redOverlay = state.hasRedOverlay
                    && !(animationEnabled && animation.disableRedFlash())
                    && !colorEnabled;
            callback.setReturnValue(OverlayTexture.pack(
                    OverlayTexture.u(partialTick * intensity),
                    OverlayTexture.v(redOverlay)
            ));
        }
    }
}
