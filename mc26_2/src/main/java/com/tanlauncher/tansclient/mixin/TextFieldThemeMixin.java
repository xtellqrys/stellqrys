package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import com.tanlauncher.tansclient.ui.InstalledModsScreen;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EditBox.class)
public abstract class TextFieldThemeMixin {
    @Redirect(
            method = "extractWidgetRenderState",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite("
                            + "Lcom/mojang/blaze3d/pipeline/RenderPipeline;"
                            + "Lnet/minecraft/resources/Identifier;IIII)V"
            )
    )
    private void htr$renderFlatTextField(
            GuiGraphicsExtractor graphics,
            RenderPipeline pipeline,
            Identifier sprite,
            int left,
            int top,
            int width,
            int height
    ) {
        Minecraft client = Minecraft.getInstance();
        var screen = MinecraftScreenAdapter.getScreen(client);
        boolean themedScreen = UiButtonRenderer.isButtonStyleTarget(screen);
        if (screen instanceof InstalledModsScreen || !themedScreen) {
            graphics.blitSprite(pipeline, sprite, left, top, width, height);
            return;
        }
        EditBox textField = (EditBox) (Object) this;
        boolean pressed = textField.isHovered() && Minecraft.getInstance().mouseHandler.isLeftPressed();
        int fill = UiButtonRenderer.stateColor(
                UiTheme.CARD,
                textField.active,
                textField.isHovered(),
                pressed
        );
        UiButtonRenderer.draw(graphics, left, top, width, height, fill, UiTheme.RADIUS_SMALL);
        if (UiButtonRenderer.shouldShowFocusRing(textField)) {
            UiButtonRenderer.drawFocusRing(graphics, left, top, left + width, top + height);
        }
    }
}
