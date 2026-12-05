package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import net.minecraft.network.chat.Component;

public final class NametagsModule extends Module {
    private static NametagsModule instance;

    private final ColorSetting color =
            addSetting(new ColorSetting("color", "Name color", "Applies a client-side color to rendered name tags.", 0xFFE7E9ED));
    private final BooleanSetting showOwnName =
            addSetting(new BooleanSetting("show-own-name", "Show own name", "Shows your own rendered name tag.", true));

    public NametagsModule() {
        super("nametags", "Nametags", "Customizes rendered name-tag text without changing visibility through walls.", ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static NametagsModule instance() {
        return instance;
    }

    public boolean showOwnName() {
        return showOwnName.value();
    }

    public Component style(Component name) {
        return name.copy().withStyle(style -> style.withColor(color.value()));
    }
}
