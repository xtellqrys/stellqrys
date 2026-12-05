package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.ui.HtrIconButton;
import com.tanlauncher.tansclient.ui.HtrOptionsScreen;
import com.tanlauncher.tansclient.ui.IconTexture;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.ui.UiActionButtons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(OptionsScreen.class)
public abstract class OptionsScreenMixin {
    @Inject(method = "init", at = @At("TAIL"))
    private void htr$addSettingsShortcut(CallbackInfo callbackInfo) {
        HtrIconButton button = new HtrIconButton(
                0,
                0,
                20,
                UiTheme.text("HTR settings"),
                IconTexture.Icon.GEAR,
                clicked -> Minecraft.getInstance().setScreen(new HtrOptionsScreen((Screen) (Object) this))
        );
        button.setTooltip(Tooltip.create(UiTheme.text("HTR settings")));
        ((ScreenWidgetInvoker) (Object) this).htr$addRenderableWidget(button);
        positionFooterControls();
    }

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void htr$keepFooterControlsAboveHotbar(CallbackInfo callbackInfo) {
        positionFooterControls();
    }

    private void positionFooterControls() {
        Screen screen = (Screen) (Object) this;
        int safeX = Math.max(8, screen.width - 28);
        int safeY = Math.max(8, screen.height - 44);
        for (GuiEventListener child : ((Screen) (Object) this).children()) {
            if (child instanceof AbstractWidget widget
                    && widget.getMessage().getString().equals("Done")) {
                widget.setY(safeY);
                if (widget instanceof net.minecraft.client.gui.components.AbstractButton button) {
                    UiActionButtons.withIcon(button, IconTexture.Icon.CHECK);
                }
            } else if (child instanceof HtrIconButton button) {
                button.setPosition(safeX, safeY);
            }
        }
    }
}
