package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.utility.FreelookModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerFreelookMixin {
    @Unique
    private float htr$oldYaw;
    @Unique
    private float htr$oldPitch;
    @Unique
    private boolean htr$capturingFreelook;

    @Inject(method = "turnPlayer", at = @At("HEAD"))
    private void htr$capturePlayerRotationStart(double tickDelta, CallbackInfo callbackInfo) {
        FreelookModule module = FreelookModule.instance();
        LocalPlayer player = Minecraft.getInstance().player;
        htr$capturingFreelook = module != null && module.isFreelooking() && player != null;
        if (htr$capturingFreelook) {
            htr$oldYaw = player.getYRot();
            htr$oldPitch = player.getXRot();
        }
    }

    @Inject(method = "turnPlayer", at = @At("RETURN"))
    private void htr$restorePlayerRotation(CallbackInfo callbackInfo) {
        if (!htr$capturingFreelook) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        FreelookModule module = FreelookModule.instance();
        if (player != null && module != null && module.isFreelooking()) {
            float yaw = player.getYRot();
            float pitch = player.getXRot();
            module.applyMouseDelta(Mth.wrapDegrees(yaw - htr$oldYaw), pitch - htr$oldPitch);
            player.setYRot(htr$oldYaw);
            player.setXRot(htr$oldPitch);
        }
        htr$capturingFreelook = false;
    }
}
