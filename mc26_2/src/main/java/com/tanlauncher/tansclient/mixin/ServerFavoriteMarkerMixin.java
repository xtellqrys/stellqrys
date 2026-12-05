package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.ui.HtrMultiplayerScreen;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerSelectionList.OnlineServerEntry.class)
public abstract class ServerFavoriteMarkerMixin {
    @Inject(method = "extractContent", at = @At("TAIL"))
    private void htr$drawFavoriteMarker(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            boolean hovered,
            float partialTick,
            CallbackInfo callback
    ) {
        Minecraft client = Minecraft.getInstance();
        if (!(MinecraftScreenAdapter.getScreen(client) instanceof HtrMultiplayerScreen screen)) {
            return;
        }
        ServerSelectionList.OnlineServerEntry server =
                (ServerSelectionList.OnlineServerEntry) (Object) this;
        if (!screen.isFavoriteAddress(server.getServerData().ip)) {
            return;
        }
        LayoutElement entry = (LayoutElement) (Object) this;
        int left = entry.getX() + 3;
        int top = entry.getY() + 2;
        graphics.fill(left - 1, top - 1, left + 9, top + 9,
                UiTheme.withAlpha(UiTheme.BG, 208));
        graphics.text(client.font, "★", left, top, UiTheme.ACCENT);
    }
}
