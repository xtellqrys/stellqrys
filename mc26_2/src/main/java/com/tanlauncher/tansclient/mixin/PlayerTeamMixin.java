package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.utility.NickHiderModule;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerTeam.class)
public abstract class PlayerTeamMixin {
    @Inject(method = "formatNameForTeam", at = @At("RETURN"), cancellable = true)
    private static void tansclient$hideOwnScoreboardName(
            Team team,
            Component name,
            CallbackInfoReturnable<MutableComponent> callback
    ) {
        NickHiderModule module = NickHiderModule.instance();
        if (module != null) {
            Component replaced = module.replaceOwnName(callback.getReturnValue());
            if (replaced != callback.getReturnValue()) {
                callback.setReturnValue(replaced.copy());
            }
        }
    }
}
