package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.utility.FreelookModule;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraFreelookMixin {
    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void htr$applyFreelook(
            DeltaTracker deltaTracker,
            CallbackInfo callbackInfo
    ) {
        FreelookModule module = FreelookModule.instance();
        if (module != null && module.isFreelooking()) {
            setRotation(module.cameraYaw(), module.cameraPitch());
        }
    }
}
