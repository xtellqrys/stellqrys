package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSelectionList.class)
public abstract class SelectionListThemeMixin {
    @Inject(method = "extractListBackground", at = @At("HEAD"), cancellable = true)
    private void htr$renderListPanel(GuiGraphicsExtractor graphics, CallbackInfo callback) {
        if (!TansClient.preferences().vanillaUiEnabled().value()
                || !UiButtonRenderer.supportsThemedScreenChrome(MinecraftScreenAdapter.getScreen(Minecraft.getInstance()))) {
            return;
        }
        AbstractSelectionList<?> list = (AbstractSelectionList<?>) (Object) this;
        int left = list.getX();
        int top = list.getY();
        int right = left + list.getWidth();
        int bottom = top + list.getHeight();
        graphics.fill(left, top, right, bottom, UiTheme.SIDEBAR);
        graphics.fill(left, top, right, top + 1, UiTheme.BORDER);
        graphics.fill(left, bottom - 1, right, bottom, UiTheme.BORDER);
        callback.cancel();
    }

    @Inject(method = "extractSelection", at = @At("HEAD"), cancellable = true)
    private void htr$renderThemedSelection(
            GuiGraphicsExtractor graphics,
            @Coerce LayoutElement entry,
            int color,
            CallbackInfo callback
    ) {
        Minecraft client = Minecraft.getInstance();
        if (!TansClient.preferences().vanillaUiEnabled().value()
                || !UiButtonRenderer.supportsThemedScreenChrome(MinecraftScreenAdapter.getScreen(client))
                || UiButtonRenderer.isHtrClientUi(MinecraftScreenAdapter.getScreen(client))) {
            return;
        }
        int left = entry.getX();
        int top = entry.getY();
        int right = left + entry.getWidth();
        int bottom = top + entry.getHeight();
        int highlight = UiTheme.withAlpha(UiTheme.ACCENT, color == -1 ? 48 : 30);
        graphics.fill(left, top, right, bottom, highlight);
        graphics.fill(left, top, right, top + 1,
                UiTheme.withAlpha(UiTheme.ACCENT, 128));
        graphics.fill(left, bottom - 1, right, bottom,
                UiTheme.withAlpha(UiTheme.ACCENT, 128));
        callback.cancel();
    }

}
