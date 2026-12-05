package com.tanlauncher.tansclient.mixin;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.tanlauncher.tansclient.ui.HtrActionErrorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Button.class)
public abstract class ButtonActionGuardMixin {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");

    @WrapMethod(method = "onPress")
    private void htr$guardButtonAction(InputWithModifiers input, Operation<Void> original) {
        Minecraft client = Minecraft.getInstance();
        Screen currentScreen = MinecraftScreenAdapter.getScreen(client);
        if (currentScreen == null || !isHtrScreen(currentScreen)) {
            original.call(input);
            return;
        }

        try {
            original.call(input);
        } catch (RuntimeException error) {
            LOGGER.error("HTR button action failed on {}.", currentScreen.getClass().getName(), error);
            MinecraftScreenAdapter.setScreen(client, new HtrActionErrorScreen(currentScreen, error));
        }
    }

    private static boolean isHtrScreen(Screen screen) {
        String className = screen.getClass().getName();
        return className.startsWith("com.tanlauncher.tansclient.");
    }
}
