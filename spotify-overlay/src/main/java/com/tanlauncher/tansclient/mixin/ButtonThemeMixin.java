package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.ui.ThemedButtonContent;
import com.tanlauncher.tansclient.ui.IconTexture;
import com.tanlauncher.tansclient.ui.UiActionButtons;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class ButtonThemeMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void htr$renderThemedButton(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        AbstractButton button = (AbstractButton) (Object) this;
        Minecraft client = Minecraft.getInstance();
        if (!htr$shouldUseThemedRenderer(button, client)) {
            return;
        }
        float hover = UiButtonRenderer.hoverProgress(button, mouseX, mouseY);
        boolean pressed = UiButtonRenderer.isPressed(button);
        UiButtonRenderer.drawInteractiveButton(graphics, button, hover, pressed);
        if (button instanceof ThemedButtonContent content) {
            content.renderThemedContent(graphics, mouseX, mouseY, partialTick);
        } else {
            IconTexture.Icon icon = UiActionButtons.iconFor(button);
            if (icon != null && button.getWidth() >= 40) {
                boolean compactButton = button.getWidth() < 80;
                UiButtonRenderer.drawIconLabelGroup(
                        graphics,
                        button,
                        button.getMessage(),
                        icon,
                        button.getX() + button.getWidth() / 2,
                        button.getY() + button.getHeight() / 2,
                        Math.max(1, button.getWidth() - (compactButton ? 6 : 12)),
                        Math.min(compactButton ? 10 : 12, button.getHeight() - 6),
                        6
                );
            } else if (icon != null) {
                int iconSize = Math.min(16, Math.max(10, Math.min(button.getWidth(), button.getHeight()) - 2));
                IconTexture.drawIcon(graphics, icon,
                        button.getX() + button.getWidth() / 2,
                        button.getY() + button.getHeight() / 2,
                        iconSize);
            } else {
                UiButtonRenderer.drawButtonLabel(graphics, button);
            }
        }
        callbackInfo.cancel();
    }

    private static boolean htr$shouldUseThemedRenderer(AbstractButton button, Minecraft client) {
        return button instanceof ThemedButtonContent
                || UiButtonRenderer.isButtonStyleTarget(client.screen);
    }
}
