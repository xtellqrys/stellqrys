package com.tanlauncher.tansclient.ui;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public final class UiLayoutValidator {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");
    private static final String ENABLED_PROPERTY = "tansclient.layoutValidator";

    private UiLayoutValidator() {}

    public static boolean isEnabled() {
        return Boolean.getBoolean(ENABLED_PROPERTY);
    }

    public static void validate(Screen screen) {
        if (!isEnabled() || !screen.getClass().getPackageName().startsWith("com.tanlauncher.tansclient.")) {
            return;
        }

        List<AbstractWidget> widgets = new ArrayList<>();
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget widget && widget.visible && widget.getWidth() > 0
                    && widget.getHeight() > 0) {
                widgets.add(widget);
                if (widget.getX() < 0 || widget.getY() < 0
                        || widget.getX() + widget.getWidth() > screen.width
                        || widget.getY() + widget.getHeight() > screen.height) {
                    LOGGER.warn("Layout validator: clipped widget {} at [{}, {}, {}x{}] on {} ({}x{})",
                            label(widget), widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight(),
                            screen.getClass().getSimpleName(), screen.width, screen.height);
                }
            }
        }

        for (int first = 0; first < widgets.size(); first++) {
            AbstractWidget left = widgets.get(first);
            for (int second = first + 1; second < widgets.size(); second++) {
                AbstractWidget right = widgets.get(second);
                if (overlaps(left, right)) {
                    LOGGER.warn("Layout validator: overlapping widgets {} and {} on {}",
                            label(left), label(right), screen.getClass().getSimpleName());
                }
            }
        }
    }

    private static boolean overlaps(AbstractWidget left, AbstractWidget right) {
        return left.getX() < right.getX() + right.getWidth()
                && left.getX() + left.getWidth() > right.getX()
                && left.getY() < right.getY() + right.getHeight()
                && left.getY() + left.getHeight() > right.getY();
    }

    private static String label(AbstractWidget widget) {
        return widget.getMessage().getString();
    }
}
