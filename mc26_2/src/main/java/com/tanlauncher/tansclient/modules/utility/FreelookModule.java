package com.tanlauncher.tansclient.modules.utility;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

public final class FreelookModule extends Module {
    private static FreelookModule instance;
    private float cameraYaw;
    private float cameraPitch;
    private boolean freelooking;

    public FreelookModule() {
        super("freelook", "Freelook",
                "Temporarily rotates the camera independently from the player. Blocked by Server-compatible mode; check server rules.",
                ModuleCategory.UTILITY, false, false, false);
        instance = this;
    }

    public static FreelookModule instance() {
        return instance;
    }

    public void tick(boolean keyDown) {
        Minecraft client = Minecraft.getInstance();
        if (isEnabled() && TansClient.preferences().serverCompatibleMode().value()) {
            setEnabled(false);
            if (client.player != null) {
                client.gui.hud.setOverlayMessage(
                        net.minecraft.network.chat.Component.literal(
                                "Freelook is blocked while Server-compatible mode is enabled."),
                        true
                );
            }
            return;
        }
        if (!isEnabled() || client.player == null || client.level == null || MinecraftScreenAdapter.getScreen(client) != null) {
            freelooking = false;
            return;
        }
        if (keyDown) {
            if (!freelooking) {
                cameraYaw = client.player.getYRot();
                cameraPitch = client.player.getXRot();
                freelooking = true;
            }
        } else {
            freelooking = false;
        }
    }

    public boolean isFreelooking() {
        return isEnabled() && freelooking;
    }

    public float cameraYaw() {
        return cameraYaw;
    }

    public float cameraPitch() {
        return cameraPitch;
    }

    public void applyMouseDelta(float yawDelta, float pitchDelta) {
        if (!isFreelooking()) {
            return;
        }
        cameraYaw += yawDelta;
        cameraPitch = Mth.clamp(cameraPitch + pitchDelta, -90.0F, 90.0F);
    }

    @Override
    protected void onDisable() {
        freelooking = false;
    }
}
