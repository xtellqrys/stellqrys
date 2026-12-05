package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.events.GuiEventListener;

import java.util.Map;
import java.util.WeakHashMap;

public final class UiActionButtons {
    private static final Map<AbstractButton, IconTexture.Icon> ICONS = new WeakHashMap<>();

    private UiActionButtons() {}

    public static <T extends AbstractButton> T withIcon(T button, IconTexture.Icon icon) {
        if (icon != null) {
            ICONS.put(button, icon);
        }
        return button;
    }

    public static IconTexture.Icon iconFor(AbstractButton button) {
        return ICONS.get(button);
    }

    public static void addActionTooltips(Screen screen) {
        if (!UiButtonRenderer.isButtonStyleTarget(screen) || screen instanceof MenuScaledScreen) {
            return;
        }
        for (GuiEventListener child : screen.children()) {
            if (!(child instanceof AbstractButton button) || button instanceof ThemedButtonContent) {
                continue;
            }
            if (iconFor(button) != null) {
                button.setTooltip(Tooltip.create(UiTheme.text(button.getMessage())));
            }
        }
    }
}
