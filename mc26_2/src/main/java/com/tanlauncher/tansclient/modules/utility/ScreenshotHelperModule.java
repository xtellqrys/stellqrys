package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;

public final class ScreenshotHelperModule extends Module {
    private static ScreenshotHelperModule instance;
    private final BooleanSetting showConfirmation = addSetting(new BooleanSetting(
            "show-confirmation",
            "Show confirmation",
            "Show Minecraft's screenshot message after a capture.",
            true
    ));

    public ScreenshotHelperModule() {
        super("screenshot-helper", "Screenshot Helper",
                "Captures the current game view with Minecraft's screenshot system.",
                ModuleCategory.UTILITY, false, false, false);
        instance = this;
    }

    public static ScreenshotHelperModule instance() {
        return instance;
    }

    public void capture(Minecraft client) {
        if (!isEnabled() || client.level == null) {
            return;
        }
        Screenshot.grab(client.gameDirectory, client.gameRenderer.mainRenderTarget(), message -> {
            if (showConfirmation.value()) {
                client.execute(() -> {
                    if (client.player != null) {
                        client.gui.hud.setOverlayMessage(message, true);
                    }
                });
            }
        });
    }
}
