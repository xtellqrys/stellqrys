package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.utility.ToggleSneakSprintModule;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Shadow
    private boolean isDown;

    @Inject(method = "setDown", at = @At("HEAD"))
    private void tansclient$trackPhysicalKeyPress(boolean down, CallbackInfo callback) {
        ToggleSneakSprintModule.onKeyMappingChanged((KeyMapping) (Object) this, down);
    }

    @Inject(method = "isDown", at = @At("RETURN"), cancellable = true)
    private void tansclient$applyToggleState(CallbackInfoReturnable<Boolean> callback) {
        KeyMapping mapping = (KeyMapping) (Object) this;
        callback.setReturnValue(ToggleSneakSprintModule.overrideKeyState(mapping, isDown));
    }
}
