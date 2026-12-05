package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TooltipRenderUtil.class)
public abstract class TooltipThemeMixin {
    @Inject(method = "extractTooltipBackground", at = @At("HEAD"), cancellable = true)
    private static void htr$renderTooltipBackground(
            GuiGraphicsExtractor graphics,
            int x,
            int y,
            int width,
            int height,
            Identifier backgroundSprite,
            CallbackInfo callbackInfo
    ) {
        if (!UiButtonRenderer.isButtonStyleTarget(MinecraftScreenAdapter.getScreen(Minecraft.getInstance()))) {
            return;
        }
        UiButtonRenderer.drawRoundedRect(graphics, x, y, width, height,
                UiTheme.RADIUS_SMALL, UiTheme.BORDER);
        if (width > 2 && height > 2) {
            UiButtonRenderer.drawRoundedRect(graphics, x + 1, y + 1, width - 2, height - 2,
                    Math.max(0, UiTheme.RADIUS_SMALL - 1), UiTheme.PANEL);
        }
        callbackInfo.cancel();
    }
}
