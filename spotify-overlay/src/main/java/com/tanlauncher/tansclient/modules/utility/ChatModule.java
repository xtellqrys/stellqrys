package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

public final class ChatModule extends Module {
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static ChatModule instance;

    private final NumberSetting backgroundOpacity =
            addSetting(new NumberSetting("background-opacity", "Background opacity", "", 0.5, 0.0, 1.0, 0.05),
                    OptionSection.DISPLAY);
    private final BooleanSetting backgroundEnabled =
            addSetting(new BooleanSetting("background-enabled", "Background", "", true), OptionSection.DISPLAY);
    private final NumberSetting fontScale =
            addSetting(new NumberSetting("font-scale", "Font scale", "", 1.0, 0.5, 2.0, 0.05));
    private final NumberSetting width =
            addSetting(new NumberSetting("width", "Width", "", 0.8, 0.3, 1.0, 0.05));
    private final NumberSetting height =
            addSetting(new NumberSetting("height", "Height", "", 0.443, 0.1, 1.0, 0.05));
    private final NumberSetting historyLength =
            addSetting(new NumberSetting("history-length", "Retained messages", "", 100, 100, 2000, 50));
    private final BooleanSetting timestamps =
            addSetting(new BooleanSetting("timestamps", "Timestamps", "", false));
    private final BooleanSetting compactDuplicates =
            addSetting(new BooleanSetting("compact-duplicates", "Compact duplicate messages", "", false));
    private final BooleanSetting textShadow =
            addSetting(new BooleanSetting("text-shadow", "Text shadow", "", true));
    private final BooleanSetting unlimitedScroll =
            addSetting(new BooleanSetting(
                    "unlimited-scroll",
                    "Unlimited chat history",
                    "Retains messages without a fixed limit and may use more memory during long sessions.",
                    false
            ));

    public ChatModule() {
        super("chat", "Chat", "Adjusts chat size, background opacity, retained messages, and timestamps.", ModuleCategory.UTILITY, false, false, false);
        instance = this;
    }

    public static ChatModule instance() {
        return instance;
    }

    public double backgroundOpacity() {
        return backgroundEnabled.value() ? backgroundOpacity.value() : 0.0;
    }

    public double fontScale() {
        return fontScale.value();
    }

    public double width() {
        return width.value();
    }

    public double height() {
        return height.value();
    }

    public int historyLength() {
        return unlimitedScroll.value() ? Integer.MAX_VALUE : historyLength.value().intValue();
    }

    public boolean compactDuplicates() {
        return compactDuplicates.value();
    }

    public boolean textShadow() {
        return textShadow.value();
    }

    public static String timestamp(String original) {
        ChatModule module = instance;
        if (module == null || !module.isEnabled() || !module.timestamps.value()) {
            return original;
        }
        return "[" + LocalTime.now().format(TIMESTAMP_FORMAT) + "] " + original;
    }
}
