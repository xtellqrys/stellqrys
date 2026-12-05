package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.util.WorldLeaveDiagnostics;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiSetScreenDiagnosticsMixin {
    @Inject(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V", at = @At("TAIL"))
    private void htr$screenShown(Screen screen, CallbackInfo callbackInfo) {
        WorldLeaveDiagnostics.screenShown(screen);
    }
}
