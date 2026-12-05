package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractWidget.class)
public abstract class ButtonHitTestMixin {
    @Inject(method = "areCoordinatesInRectangle", at = @At("HEAD"), cancellable = true)
    private void htr$useRoundedButtonHitArea(double x, double y, CallbackInfoReturnable<Boolean> callbackInfo) {
        AbstractWidget widget = (AbstractWidget) (Object) this;
        if ((widget instanceof AbstractButton || widget instanceof AbstractSliderButton)
                && UiButtonRenderer.isButtonStyleTarget(MinecraftScreenAdapter.getScreen(Minecraft.getInstance()))) {
            callbackInfo.setReturnValue(UiButtonRenderer.containsRounded(widget, x, y));
        }
    }
}
