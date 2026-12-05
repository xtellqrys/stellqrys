package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ToggleSneakSprintModule extends Module {
    private static ToggleSneakSprintModule instance;

    private final BooleanSetting toggleSneak =
            addSetting(new BooleanSetting("toggle-sneak", "Toggle sneak", "", true));
    private final BooleanSetting toggleSprint =
            addSetting(new BooleanSetting("toggle-sprint", "Toggle sprint", "", true));
    private final BooleanSetting showStatus =
            addSetting(new BooleanSetting("show-status", "Show status", "", true));

    private boolean sneakToggled;
    private boolean sprintToggled;
    private boolean sneakKeyDown;
    private boolean sprintKeyDown;

    public ToggleSneakSprintModule() {
        super("toggle-sneak-sprint", "Toggle Sneak/Sprint", "Toggle the vanilla sneak or sprint key instead of holding it.", ModuleCategory.MECHANIC, false, false, false);
        instance = this;
    }

    public static ToggleSneakSprintModule instance() {
        return instance;
    }

    public static void onKeyMappingChanged(KeyMapping mapping, boolean down) {
        ToggleSneakSprintModule module = instance;
        if (module == null || !module.isEnabled()) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        if (mapping == client.options.keyShift) {
            if (module.toggleSneak.value() && down && !module.sneakKeyDown) {
                module.sneakToggled = !module.sneakToggled;
            }
            module.sneakKeyDown = down;
        } else if (mapping == client.options.keySprint) {
            if (module.toggleSprint.value() && down && !module.sprintKeyDown) {
                module.sprintToggled = !module.sprintToggled;
            }
            module.sprintKeyDown = down;
        }
    }

    public static boolean overrideKeyState(KeyMapping mapping, boolean vanillaState) {
        ToggleSneakSprintModule module = instance;
        if (module == null || !module.isEnabled()) {
            return vanillaState;
        }

        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) {
            module.sneakToggled = false;
            module.sprintToggled = false;
            module.sneakKeyDown = false;
            module.sprintKeyDown = false;
            return vanillaState;
        }
        if (mapping == client.options.keyShift && module.toggleSneak.value()) {
            return module.sneakToggled;
        }
        if (mapping == client.options.keySprint && module.toggleSprint.value()) {
            return module.sprintToggled;
        }
        if (mapping == client.options.keyShift) {
            module.sneakToggled = false;
        } else if (mapping == client.options.keySprint) {
            module.sprintToggled = false;
        }
        return vanillaState;
    }

    @Override
    protected void onDisable() {
        sneakToggled = false;
        sprintToggled = false;
        sneakKeyDown = false;
        sprintKeyDown = false;
    }

    public void renderStatus(Minecraft client, GuiGraphicsExtractor graphics) {
        if (!isEnabled() || !showStatus.value() || client.player == null || client.level == null) {
            return;
        }
        int y = graphics.guiHeight() - client.font.lineHeight - 8;
        if (toggleSneak.value()) {
            drawStatus(client, graphics, "SNEAK", sneakToggled, y);
            y -= client.font.lineHeight + 3;
        }
        if (toggleSprint.value()) {
            drawStatus(client, graphics, "SPRINT", sprintToggled, y);
        }
    }

    private static void drawStatus(Minecraft client, GuiGraphicsExtractor graphics, String label, boolean enabled, int y) {
        int color = enabled ? 0xFF72C99B : 0xFF9BA2AE;
        String text = label + (enabled ? " ON" : " OFF");
        graphics.text(client.font, text, 8, y, color, true);
    }
}
