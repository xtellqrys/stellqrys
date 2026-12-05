package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.hud.ReachDisplayModule;
import com.tanlauncher.tansclient.modules.hud.ComboCounterModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleDamageEvent", at = @At("TAIL"))
    private void tansclient$recordConfirmedHit(ClientboundDamageEventPacket packet, CallbackInfo callbackInfo) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null) {
            return;
        }
        Entity target = client.level.getEntity(packet.entityId());
        if (target == null || target == client.player) {
            return;
        }
        if (packet.getSource(client.level).getEntity() != client.player) {
            return;
        }

        Vec3 eyePosition = client.player.getEyePosition();
        AABB bounds = target.getBoundingBox();
        double closestX = Math.clamp(eyePosition.x, bounds.minX, bounds.maxX);
        double closestY = Math.clamp(eyePosition.y, bounds.minY, bounds.maxY);
        double closestZ = Math.clamp(eyePosition.z, bounds.minZ, bounds.maxZ);
        double distance = eyePosition.distanceTo(new Vec3(closestX, closestY, closestZ));
        ReachDisplayModule.recordConfirmedHit(distance);
        ComboCounterModule comboCounter = ComboCounterModule.instance();
        if (comboCounter != null) {
            comboCounter.recordConfirmedHit(target.getId(), System.currentTimeMillis());
        }
    }
}
