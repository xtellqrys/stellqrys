package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.events.GuiEventListener;

import java.util.Locale;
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
        IconTexture.Icon explicit = ICONS.get(button);
        return explicit != null ? explicit : iconFor(button.getMessage().getString());
    }

    public static IconTexture.Icon iconFor(String label) {
        String normalized = label.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("+") || normalized.contains("add") || normalized.contains("new")) {
            return IconTexture.Icon.PLUS;
        }
        if (normalized.equals("-") || normalized.contains("decrease") || normalized.contains("less")) {
            return IconTexture.Icon.MINUS;
        }
        if (normalized.contains("delete") || normalized.contains("remove")) {
            return IconTexture.Icon.DELETE;
        }
        if (normalized.contains("back") || normalized.contains("return")) {
            return IconTexture.Icon.BACK;
        }
        if (normalized.contains("close") || normalized.contains("cancel")) {
            return IconTexture.Icon.CLOSE;
        }
        if (normalized.contains("search")) {
            return IconTexture.Icon.SEARCH;
        }
        if (normalized.contains("reset")) {
            return IconTexture.Icon.RESET;
        }
        if (normalized.contains("import")) {
            return IconTexture.Icon.UPLOAD;
        }
        if (normalized.contains("export")) {
            return IconTexture.Icon.DOWNLOAD;
        }
        if (normalized.contains("edit") || normalized.contains("rename")) {
            return IconTexture.Icon.EDIT;
        }
        if (normalized.contains("previous") || normalized.contains("left")) {
            return IconTexture.Icon.CHEVRON_LEFT;
        }
        if (normalized.contains("next") || normalized.contains("right")) {
            return IconTexture.Icon.CHEVRON_RIGHT;
        }
        if (normalized.contains("done") || normalized.contains("save")) {
            return IconTexture.Icon.CLOSE;
        }
        return null;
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
