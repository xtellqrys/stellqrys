package com.tanlauncher.tansclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.tanlauncher.tansclient.modules.utility.TabEditorModule;
import com.tanlauncher.tansclient.modules.utility.NickHiderModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
    private void tansclient$hidePingBars(
            GuiGraphicsExtractor graphics,
            int width,
            int x,
            int y,
            PlayerInfo playerInfo,
            CallbackInfo callback
    ) {
        TabEditorModule module = TabEditorModule.instance();
        if (module != null && module.hidePingBars()) {
            callback.cancel();
        }
    }

    @Inject(method = "getPlayerInfos", at = @At("RETURN"), cancellable = true)
    private void tansclient$sortPlayerList(CallbackInfoReturnable<List<PlayerInfo>> callback) {
        TabEditorModule module = TabEditorModule.instance();
        if (module == null || !module.isEnabled() || module.sortMode() == TabEditorModule.SortMode.VANILLA) {
            return;
        }

        List<PlayerInfo> sorted = new ArrayList<>(callback.getReturnValue());
        Comparator<PlayerInfo> comparator = module.sortMode() == TabEditorModule.SortMode.NAME
                ? Comparator.comparing(info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER)
                : Comparator.comparingInt(PlayerInfo::getLatency);
        sorted.sort(comparator);
        callback.setReturnValue(sorted);
    }

    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void tansclient$colorPlayerNames(
            PlayerInfo playerInfo,
            CallbackInfoReturnable<Component> callback
    ) {
        TabEditorModule module = TabEditorModule.instance();
        Component original = callback.getReturnValue();
        NickHiderModule nickHider = NickHiderModule.instance();
        if (nickHider != null && original != null) {
            original = nickHider.replaceOwnName(original);
        }
        if (module != null && module.colorNames() && original != null) {
            callback.setReturnValue(original.copy().withStyle(style -> style.withColor(module.nameColor())));
        }
    }

    @ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 20))
    private int tansclient$setMaximumColumns(int vanillaLimit) {
        int playerCount = Minecraft.getInstance().getConnection() == null
                ? 0
                : Minecraft.getInstance().getConnection().getOnlinePlayers().size();
        return TabEditorModule.maximumRowsPerColumn(vanillaLimit, playerCount);
    }

    @ModifyExpressionValue(
            method = "extractRenderState",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;header:Lnet/minecraft/network/chat/Component;", opcode = org.objectweb.asm.Opcodes.GETFIELD)
    )
    private Component tansclient$toggleHeader(Component header) {
        TabEditorModule module = TabEditorModule.instance();
        return module != null && !module.showHeader() ? null : header;
    }

    @ModifyExpressionValue(
            method = "extractRenderState",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;footer:Lnet/minecraft/network/chat/Component;", opcode = org.objectweb.asm.Opcodes.GETFIELD)
    )
    private Component tansclient$toggleFooter(Component footer) {
        TabEditorModule module = TabEditorModule.instance();
        return module != null && !module.showFooter() ? null : footer;
    }
}
