package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.util.WorldLeaveDiagnostics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ClientDisconnectDiagnosticsMixin {
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("HEAD"))
    private void htr$disconnectStarted(Screen screen, boolean keepResourcePacks, boolean saveReplay,
                                       CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.beginDisconnect(screen);
    }

    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;ZZ)V", at = @At("RETURN"))
    private void htr$disconnectFinished(Screen screen, boolean keepResourcePacks, boolean saveReplay,
                                        CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.clientLevelCleared("finished");
    }

    @Inject(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("TAIL"))
    private void htr$screenShown(Screen screen, CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.screenShown(screen);
    }

    @Inject(method = "setScreenAndShow(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("TAIL"))
    private void htr$screenShownWithTransition(Screen screen, CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.screenShown(screen);
    }

    @Inject(method = "clearClientLevel(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("HEAD"))
    private void htr$clientLevelClearStarted(Screen screen, CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.clientLevelCleared("clear started");
    }

    @Inject(method = "clearClientLevel(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("RETURN"))
    private void htr$clientLevelClearFinished(Screen screen, CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.clientLevelCleared("finished");
    }

    @Inject(method = "stop()V", at = @At("RETURN"))
    private void htr$shutdownWorldLeaveWatchdog(CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.shutdown();
    }
}
