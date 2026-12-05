package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.ui.BackgroundManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({GenericMessageScreen.class, LevelLoadingScreen.class})
public abstract class LoadingTransientScreenMixin {
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void htr$renderLoadingBackground(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        BackgroundManager.renderLoadingBackground(graphics, graphics.guiWidth(), graphics.guiHeight());
        callbackInfo.cancel();
    }
}
