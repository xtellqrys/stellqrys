package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.ui.UiShape;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(SystemToast.class)
public abstract class SystemToastThemeMixin {
    @Shadow
    @Final
    private SystemToast.SystemToastId id;

    @Shadow
    private List<FormattedCharSequence> titleLines;

    @Shadow
    private List<FormattedCharSequence> messageLines;

    @Shadow
    private int width;

    @Shadow
    public abstract int height();

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;J)V",
            at = @At("HEAD"), cancellable = true)
    private void htr$themeUnsecureServerToast(
            GuiGraphicsExtractor graphics,
            Font font,
            long time,
            CallbackInfo callbackInfo
    ) {
        if (id != SystemToast.SystemToastId.UNSECURE_SERVER_WARNING) {
            return;
        }

        int toastHeight = height();
        UiShape.glassPanel(graphics, 0, 0, width, toastHeight, UiTheme.RADIUS_SMALL);
        graphics.fill(1, 1, width - 1, 3, UiTheme.ACCENT);
        int titleY = messageLines.isEmpty() ? 12 : 7;
        for (FormattedCharSequence line : titleLines) {
            graphics.text(font, line, 8, titleY, UiTheme.TEXT);
            titleY += 12;
        }
        int lineY = 7 + titleLines.size() * 12;
        for (FormattedCharSequence line : messageLines) {
            graphics.text(font, line, 8, lineY, UiTheme.TEXT_SECONDARY);
            lineY += font.lineHeight;
        }
        callbackInfo.cancel();
    }
}
