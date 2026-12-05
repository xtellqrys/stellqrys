package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.InstalledModsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphics.class)
public abstract class GuiTextPreferencesMixin {
    @Inject(
            method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD")
    )
    private void htr$scaleScreenText(
            Font font,
            FormattedCharSequence text,
            int x,
            int y,
            int color,
            boolean shadow,
            CallbackInfo callbackInfo
    ) {
        if (Minecraft.getInstance().screen == null
                || Minecraft.getInstance().screen instanceof InstalledModsScreen) {
            return;
        }
        GuiGraphics graphics = (GuiGraphics) (Object) this;
        float scale = TansClient.preferences().vanillaUiTextScale().value().floatValue();
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-x, -y);
    }

    @Inject(
            method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("RETURN")
    )
    private void htr$restoreScreenTextScale(
            Font font,
            FormattedCharSequence text,
            int x,
            int y,
            int color,
            boolean shadow,
            CallbackInfo callbackInfo
    ) {
        if (Minecraft.getInstance().screen != null
                && !(Minecraft.getInstance().screen instanceof InstalledModsScreen)) {
            ((GuiGraphics) (Object) this).pose().popMatrix();
        }
    }

    @ModifyVariable(
            method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private boolean htr$applyScreenTextShadow(boolean shadow) {
        if (Minecraft.getInstance().screen == null
                || Minecraft.getInstance().screen instanceof InstalledModsScreen) {
            return shadow;
        }
        return TansClient.preferences().vanillaUiTextShadow().value();
    }
}
