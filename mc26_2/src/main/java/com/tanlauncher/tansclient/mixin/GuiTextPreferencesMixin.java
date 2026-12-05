package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.InstalledModsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiTextPreferencesMixin {
    @Inject(
            method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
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
        if (MinecraftScreenAdapter.getScreen(Minecraft.getInstance()) == null
                || MinecraftScreenAdapter.getScreen(Minecraft.getInstance()) instanceof InstalledModsScreen) {
            return;
        }
        GuiGraphicsExtractor graphics = (GuiGraphicsExtractor) (Object) this;
        float scale = TansClient.preferences().vanillaUiTextScale().value().floatValue();
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-x, -y);
    }

    @Inject(
            method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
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
        if (MinecraftScreenAdapter.getScreen(Minecraft.getInstance()) != null
                && !(MinecraftScreenAdapter.getScreen(Minecraft.getInstance()) instanceof InstalledModsScreen)) {
            ((GuiGraphicsExtractor) (Object) this).pose().popMatrix();
        }
    }

    @ModifyVariable(
            method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private boolean htr$applyScreenTextShadow(boolean shadow) {
        if (MinecraftScreenAdapter.getScreen(Minecraft.getInstance()) == null
                || MinecraftScreenAdapter.getScreen(Minecraft.getInstance()) instanceof InstalledModsScreen) {
            return shadow;
        }
        return TansClient.preferences().vanillaUiTextShadow().value();
    }
}
