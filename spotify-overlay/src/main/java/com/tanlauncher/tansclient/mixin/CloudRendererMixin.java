package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.visual.CustomSkiesModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(CloudRenderer.class)
public abstract class CloudRendererMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int tansclient$adjustCloudColor(int vanillaColor) {
        CustomSkiesModule module = CustomSkiesModule.instance();
        return module != null && module.isEnabled()
                ? module.cloudColor(Minecraft.getInstance())
                : vanillaColor;
    }
}
