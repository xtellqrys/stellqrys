package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.visual.LowFireModule;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.renderer.ScreenEffectRenderer")
public abstract class ScreenEffectRendererMixin {
    @WrapOperation(
            method = "submit",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ScreenEffectRenderer;submitFire("
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;"
                            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;"
                            + "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;)V"
            )
    )
    private void tansclient$lowerFirstPersonFire(
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            TextureAtlasSprite sprite,
            Operation<Void> original
    ) {
        LowFireModule module = LowFireModule.instance();
        if (module == null || !module.isEnabled()) {
            original.call(poseStack, submitNodeCollector, sprite);
            return;
        }

        poseStack.pushPose();
        try {
            poseStack.translate(0.0f, -module.lowering(), 0.0f);
            original.call(poseStack, submitNodeCollector, sprite);
        } finally {
            poseStack.popPose();
        }
    }
}
