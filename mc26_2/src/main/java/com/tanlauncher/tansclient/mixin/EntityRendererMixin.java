package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.utility.NickHiderModule;
import com.tanlauncher.tansclient.modules.visual.NametagsModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin<T extends Entity> {
    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void tansclient$hideOwnEntityName(T entity, CallbackInfoReturnable<Component> callback) {
        boolean ownPlayer = entity instanceof Player && entity == Minecraft.getInstance().player;
        if (ownPlayer) {
            NickHiderModule nickHider = NickHiderModule.instance();
            if (nickHider != null) {
                callback.setReturnValue(nickHider.replaceOwnName(callback.getReturnValue()));
            }
        }

        NametagsModule module = NametagsModule.instance();
        Component name = callback.getReturnValue();
        if (module == null || !module.isEnabled() || name == null) {
            return;
        }
        if (ownPlayer && !module.showOwnName()) {
            callback.setReturnValue(Component.empty());
        } else {
            callback.setReturnValue(module.style(name));
        }
    }
}
