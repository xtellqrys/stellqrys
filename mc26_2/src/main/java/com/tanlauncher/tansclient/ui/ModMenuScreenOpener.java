package com.tanlauncher.tansclient.ui;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;

public final class ModMenuScreenOpener {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final String MOD_MENU_API = "com.terraformersmc.modmenu.api.ModMenuApi";

    private ModMenuScreenOpener() {
    }

    public static void open(Screen parent) {
        Minecraft client = Minecraft.getInstance();
        if (!FabricLoader.getInstance().isModLoaded("modmenu")) {
            MinecraftScreenAdapter.setScreen(client, new InstalledModsScreen(parent));
            return;
        }

        try {
            Class<?> api = Class.forName(MOD_MENU_API);
            Method createModsScreen = api.getMethod("createModsScreen", Screen.class);
            Object result = createModsScreen.invoke(null, parent);
            if (!(result instanceof Screen modMenuScreen)) {
                throw new IllegalStateException("Mod Menu did not return a screen.");
            }
            MinecraftScreenAdapter.setScreen(client, modMenuScreen);
        } catch (ReflectiveOperationException | RuntimeException error) {
            showError(client, parent,
                    new IllegalStateException("Could not open Mod Menu's Mods screen.", error));
        }
    }

    private static void showError(Minecraft client, Screen parent, RuntimeException error) {
        LOGGER.error("Unable to open Mod Menu's Mods screen: {}", error.getMessage(), error);
        MinecraftScreenAdapter.setScreen(client, new HtrActionErrorScreen(parent, error));
    }
}
