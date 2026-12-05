package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.modules.hud.MediaPlayerModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ContainerEventHandler.class)
public interface MediaControlsMixin {
    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void htr$handleMediaControls(
            MouseButtonEvent event,
            boolean doubleClick,
            CallbackInfoReturnable<Boolean> callbackInfo
    ) {
        Minecraft client = Minecraft.getInstance();
        MediaPlayerModule media = TansClient.mediaPlayer();
        if (media != null && media.isEnabled()
                && media.handleScreenClick(
                        client,
                        event.x(),
                        event.y(),
                        TansClient.preferences().globalHudScale().value().floatValue(),
                        event.button())) {
            callbackInfo.setReturnValue(true);
        }
    }
}
