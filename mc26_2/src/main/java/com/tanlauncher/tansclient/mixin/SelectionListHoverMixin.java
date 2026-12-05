package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.ui.UiButtonRenderer;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerSelectionList.OnlineServerEntry.class, WorldSelectionList.WorldListEntry.class})
public abstract class SelectionListHoverMixin {
    @Inject(method = "extractContent", at = @At("HEAD"))
    private void htr$highlightHoveredEntry(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            boolean hovered,
            float partialTick,
            CallbackInfo callback
    ) {
        Minecraft client = Minecraft.getInstance();
        if (!hovered
                || !TansClient.preferences().vanillaUiEnabled().value()
                || !UiButtonRenderer.supportsThemedScreenChrome(MinecraftScreenAdapter.getScreen(client))
                || UiButtonRenderer.isHtrClientUi(MinecraftScreenAdapter.getScreen(client))) {
            return;
        }
        LayoutElement entry = (LayoutElement) (Object) this;
        graphics.fill(entry.getX(), entry.getY(), entry.getX() + entry.getWidth(),
                entry.getY() + entry.getHeight(), UiTheme.withAlpha(UiTheme.ACCENT, 24));
    }
}
