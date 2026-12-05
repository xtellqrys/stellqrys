package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.util.WorldLeaveDiagnostics;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerDiagnosticsMixin {
    @Inject(method = "saveEverything(ZZZ)Z", at = @At("HEAD"))
    private void htr$saveEverythingStarted(boolean suppressLog, boolean flush, boolean force,
                                           CallbackInfoReturnable<Boolean> callbackInfo) {
        WorldLeaveDiagnostics.serverStage("integrated server saveEverything started");
    }

    @Inject(method = "saveEverything(ZZZ)Z", at = @At("RETURN"))
    private void htr$saveEverythingFinished(boolean suppressLog, boolean flush, boolean force,
                                            CallbackInfoReturnable<Boolean> callbackInfo) {
        WorldLeaveDiagnostics.serverStage("integrated server saveEverything finished");
    }

    @Inject(method = "saveAllChunks(ZZZ)Z", at = @At("HEAD"))
    private void htr$saveAllChunksStarted(boolean suppressLog, boolean flush, boolean force,
                                          CallbackInfoReturnable<Boolean> callbackInfo) {
        WorldLeaveDiagnostics.serverStage("integrated server saveAllChunks started");
    }

    @Inject(method = "saveAllChunks(ZZZ)Z", at = @At("RETURN"))
    private void htr$saveAllChunksFinished(boolean suppressLog, boolean flush, boolean force,
                                           CallbackInfoReturnable<Boolean> callbackInfo) {
        WorldLeaveDiagnostics.serverStage("integrated server saveAllChunks finished");
    }

    @Inject(method = "stopServer()V", at = @At("HEAD"))
    private void htr$serverStopStarted(CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.serverStage("integrated server stop started");
    }

    @Inject(method = "stopServer()V", at = @At("RETURN"))
    private void htr$serverStopFinished(CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.serverStage("integrated server stop finished");
    }
}
