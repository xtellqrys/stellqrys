package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.visual.TimeChangerModule;
import com.tanlauncher.tansclient.modules.visual.CustomSkiesModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void tansclient$adjustRenderedTime(
            ClientLevel level,
            float partialTick,
            net.minecraft.client.Camera camera,
            SkyRenderState state,
            CallbackInfo callback
    ) {
        TimeChangerModule module = TimeChangerModule.instance();
        if (module == null || !module.isEnabled() || state.skybox != DimensionType.Skybox.OVERWORLD) {
            return;
        }

        float offset = module.getAngularOffset(level.getOverworldClockTime(), partialTick);
        state.sunAngle += offset;
        state.moonAngle += offset;
        state.starAngle += offset;
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void tansclient$applyCustomSky(
            ClientLevel level,
            float partialTick,
            net.minecraft.client.Camera camera,
            SkyRenderState state,
            CallbackInfo callback
    ) {
        CustomSkiesModule module = CustomSkiesModule.instance();
        if (module != null && module.isEnabled() && state.skybox == DimensionType.Skybox.OVERWORLD) {
            state.skyColor = module.skyColor(Minecraft.getInstance());
            if (!module.showStars(Minecraft.getInstance())) {
                state.starBrightness = 0.0f;
            }
        }
    }

    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true)
    private void tansclient$hideSun(float alpha, com.mojang.blaze3d.vertex.PoseStack matrices, CallbackInfo callback) {
        CustomSkiesModule module = CustomSkiesModule.instance();
        if (module != null && module.isEnabled() && !module.showSun(Minecraft.getInstance())) {
            callback.cancel();
        }
    }

    @Inject(method = "renderMoon", at = @At("HEAD"), cancellable = true)
    private void tansclient$hideMoon(
            net.minecraft.world.level.MoonPhase phase,
            float alpha,
            com.mojang.blaze3d.vertex.PoseStack matrices,
            CallbackInfo callback
    ) {
        CustomSkiesModule module = CustomSkiesModule.instance();
        if (module != null && module.isEnabled() && !module.showMoon(Minecraft.getInstance())) {
            callback.cancel();
        }
    }

    @Inject(method = "renderStars", at = @At("HEAD"), cancellable = true)
    private void tansclient$hideStars(float brightness, com.mojang.blaze3d.vertex.PoseStack matrices, CallbackInfo callback) {
        CustomSkiesModule module = CustomSkiesModule.instance();
        if (module != null && module.isEnabled() && !module.showStars(Minecraft.getInstance())) {
            callback.cancel();
        }
    }

    @ModifyConstant(method = "renderSun", constant = @Constant(floatValue = 30.0f))
    private float tansclient$scaleSun(float vanillaSize) {
        CustomSkiesModule module = CustomSkiesModule.instance();
        return module != null && module.isEnabled()
                ? vanillaSize * module.celestialSize(Minecraft.getInstance())
                : vanillaSize;
    }

    @ModifyConstant(method = "renderMoon", constant = @Constant(floatValue = 20.0f))
    private float tansclient$scaleMoon(float vanillaSize) {
        CustomSkiesModule module = CustomSkiesModule.instance();
        return module != null && module.isEnabled()
                ? vanillaSize * module.celestialSize(Minecraft.getInstance())
                : vanillaSize;
    }
}
