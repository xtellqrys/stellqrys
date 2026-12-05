package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.ui.ThemedButtonContent;
import com.tanlauncher.tansclient.ui.IconTexture;
import com.tanlauncher.tansclient.ui.UiActionButtons;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Checkbox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractButton.class)
public abstract class ButtonThemeMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void htr$renderThemedButton(
            GuiGraphicsExtractor graphics,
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
            IconTexture.Icon icon = UiActionButtons.iconFor(button.getMessage().getString());
            if (icon != null && button.getWidth() >= 40) {
                UiButtonRenderer.drawIconLabelGroup(
                        graphics,
                        button,
                        button.getMessage(),
                        icon,
                        button.getX() + button.getWidth() / 2,
                        button.getY() + button.getHeight() / 2,
                        Math.max(1, button.getWidth() - 12),
                        Math.min(12, button.getHeight() - 6),
                        6
                );
            } else {
                UiButtonRenderer.drawButtonLabel(graphics, button);
            }
        }
        callbackInfo.cancel();
    }

    private static boolean htr$shouldUseThemedRenderer(AbstractButton button, Minecraft client) {
        if (button instanceof Checkbox) {
            return false;
        }
        return button instanceof ThemedButtonContent
                || UiButtonRenderer.isButtonStyleTarget(MinecraftScreenAdapter.getScreen(client));
    }
}
