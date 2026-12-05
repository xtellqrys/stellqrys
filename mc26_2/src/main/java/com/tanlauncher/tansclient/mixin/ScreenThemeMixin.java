package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.hud.HudEditorScreen;
import com.tanlauncher.tansclient.modules.hud.MediaPlayerModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule;
import com.tanlauncher.tansclient.modules.visual.CursorScrollModule.CursorStyle;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.ui.UiScreenTheme;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import com.tanlauncher.tansclient.ui.UiLayoutValidator;
import com.tanlauncher.tansclient.ui.UiActionButtons;
import com.tanlauncher.tansclient.ui.BackgroundManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Screen.class)
public abstract class ScreenThemeMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void htr$validateScreenLayout(CallbackInfo callbackInfo) {
        Screen screen = (Screen) (Object) this;
        UiActionButtons.addActionTooltips(screen);
        UiLayoutValidator.validate(screen);
    }

    @Inject(method = "afterMouseMove", at = @At("HEAD"))
    private void htr$recordMouseMovement(CallbackInfo callbackInfo) {
        UiButtonRenderer.markMouseInput((Screen) (Object) this);
    }

    @Inject(method = "afterMouseAction", at = @At("HEAD"))
    private void htr$recordMouseClick(CallbackInfo callbackInfo) {
        UiButtonRenderer.markMouseInput((Screen) (Object) this);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"))
    private void htr$recordKeyboardNavigation(
            KeyEvent event,
            CallbackInfoReturnable<Boolean> callbackInfo
    ) {
        if (UiLayoutValidator.isEnabled() && event.key() == GLFW.GLFW_KEY_F10) {
            Minecraft client = Minecraft.getInstance();
            int currentScale = client.options.guiScale().get();
            int nextScale = currentScale >= 5 ? 0 : currentScale + 1;
            client.options.guiScale().set(nextScale);
            client.getWindow().setGuiScale(nextScale);
            Screen screen = (Screen) (Object) this;
            screen.resize(client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight());
            callbackInfo.setReturnValue(true);
            return;
        }
        UiButtonRenderer.markKeyboardInput((Screen) (Object) this, event.key());
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void htr$themeScreenBackground(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        UiScreenTheme.applyBackgroundAfterVanillaBackground(graphics);
        BackgroundManager.renderForScreen(graphics, (Screen) (Object) this,
                graphics.guiWidth(), graphics.guiHeight());
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void htr$renderCustomCursor(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo callbackInfo
    ) {
        Minecraft client = Minecraft.getInstance();
        MediaPlayerModule media = TansClient.mediaPlayer();
        if (media != null && media.isEnabled() && !(MinecraftScreenAdapter.getScreen(client) instanceof HudEditorScreen)) {
            media.render(client, graphics, partialTick,
                    TansClient.preferences().globalHudScale().value().floatValue());
        }
        CursorScrollModule module = CursorScrollModule.instance();
        if (module == null || !module.isEnabled()) {
            return;
        }
        int accent = UiTheme.ACCENT;
        int outline = 0xE6000000;
        CursorStyle style = module.cursorStyle();
        if (style == CursorStyle.CROSSHAIR) {
            graphics.fill(mouseX - 7, mouseY - 1, mouseX + 8, mouseY + 2, outline);
            graphics.fill(mouseX - 6, mouseY, mouseX + 7, mouseY + 1, accent);
            graphics.fill(mouseX - 1, mouseY - 7, mouseX + 2, mouseY + 8, outline);
            graphics.fill(mouseX, mouseY - 6, mouseX + 1, mouseY + 7, accent);
        } else if (style == CursorStyle.DOT) {
            graphics.fill(mouseX - 3, mouseY - 3, mouseX + 4, mouseY + 4, outline);
            graphics.fill(mouseX - 1, mouseY - 1, mouseX + 2, mouseY + 2, accent);
        } else {
            graphics.fill(mouseX, mouseY, mouseX + 3, mouseY + 17, outline);
            graphics.fill(mouseX, mouseY, mouseX + 11, mouseY + 11, outline);
            graphics.fill(mouseX + 2, mouseY + 3, mouseX + 5, mouseY + 13, accent);
            graphics.fill(mouseX + 2, mouseY + 3, mouseX + 8, mouseY + 9, accent);
        }
    }

}
