package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSliderButton.class)
public abstract class SliderThemeMixin {
    @Shadow
    protected double value;

    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"), cancellable = true)
    private void htr$renderThemedSlider(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        Minecraft client = Minecraft.getInstance();
        if (!UiButtonRenderer.isButtonStyleTarget(MinecraftScreenAdapter.getScreen(client))) {
            return;
        }

        AbstractSliderButton slider = (AbstractSliderButton) (Object) this;
        int left = slider.getX();
        int top = slider.getY();
        int bottom = top + slider.getHeight();
        boolean pressed = UiButtonRenderer.isPressed(slider);
        float hover = UiButtonRenderer.hoverProgress(slider, mouseX, mouseY);
        UiButtonRenderer.drawButtonSurface(graphics, slider, hover, pressed, false, 0);

        int trackLeft = left + 6;
        int trackRight = left + slider.getWidth() - 6;
        int trackY = bottom - 2;
        int thumbX = trackLeft + (int) Math.round((trackRight - trackLeft) * value);
        int fill = UiButtonRenderer.buttonFillColor(slider.active, false, pressed, hover, 0);
        int brightness = ((fill >> 16 & 255) * 299 + (fill >> 8 & 255) * 587
                + (fill & 255) * 114) / 1000;
        int indicator = brightness >= 150 ? 0xFF20232B : 0xFFF2F3F6;
        graphics.fill(trackLeft, trackY, trackRight, bottom - 1, UiTheme.SIDEBAR);
        graphics.fill(trackLeft, trackY, thumbX, bottom - 1,
                slider.active ? indicator : UiTheme.TEXT_MUTED);
        graphics.fill(thumbX - 2, bottom - 6, thumbX + 3, bottom - 1,
                slider.active ? indicator : UiTheme.TEXT_MUTED);

        UiButtonRenderer.drawWidgetLabel(graphics, slider, slider.getMessage());
        callbackInfo.cancel();
    }
}
