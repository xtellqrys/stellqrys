package com.tanlauncher.tansclient.ui;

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
            client.setScreen(new InstalledModsScreen(parent));
            return;
        }

        try {
            Class<?> api = Class.forName(MOD_MENU_API);
            Method createModsScreen = api.getMethod("createModsScreen", Screen.class);
            Object result = createModsScreen.invoke(null, parent);
            if (!(result instanceof Screen modMenuScreen)) {
                throw new IllegalStateException("Mod Menu did not return a screen.");
            }
            client.setScreen(modMenuScreen);
        } catch (ReflectiveOperationException | RuntimeException error) {
            LOGGER.warn("Could not open Mod Menu; opening the built-in HTR Mods screen.", error);
            client.setScreen(new InstalledModsScreen(parent));
        }
    }
}
