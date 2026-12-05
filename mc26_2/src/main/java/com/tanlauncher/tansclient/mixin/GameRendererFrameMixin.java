package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.ui.UiScreenTheme;
import com.tanlauncher.tansclient.util.WorldLeaveDiagnostics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererFrameMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void htr$beginScreenThemeFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo callbackInfo) {
        UiScreenTheme.beginFrame();
        WorldLeaveDiagnostics.renderFrame();
    }
}
