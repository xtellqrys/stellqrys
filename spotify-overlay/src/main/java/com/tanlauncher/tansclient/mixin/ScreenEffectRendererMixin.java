package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.visual.LowFireModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = "net.minecraft.client.renderer.ScreenEffectRenderer")
public abstract class ScreenEffectRendererMixin {
    @ModifyArg(
            method = "renderFire",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"
            ),
            index = 1
    )
    private static float tansclient$lowerFirstPersonFire(float originalY) {
        LowFireModule module = LowFireModule.instance();
        return module != null && module.isEnabled()
                ? originalY - module.lowering()
                : originalY;
    }
}
