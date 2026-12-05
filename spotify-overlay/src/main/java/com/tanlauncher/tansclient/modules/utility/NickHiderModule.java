package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.StringSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.Optional;

public final class NickHiderModule extends Module {
    private static NickHiderModule instance;

    private final StringSetting replacementName =
            addSetting(new StringSetting("replacement-name", "Replacement name", "", "You", 32));

    public NickHiderModule() {
        super("nick-hider", "Nick Hider", "Replaces your own account name in client-rendered text.", ModuleCategory.UTILITY, false, false, false);
        instance = this;
    }

    public static NickHiderModule instance() {
        return instance;
    }

    public Component replaceOwnName(Component component) {
        if (!isEnabled() || component == null || Minecraft.getInstance().getUser() == null) {
            return component;
        }

        String actualName = Minecraft.getInstance().getUser().getName();
        String replacement = replacementName.value().trim();
        if (actualName.isBlank() || replacement.isEmpty() || !component.getString().contains(actualName)) {
            return component;
        }

        MutableComponent result = Component.empty();
        component.visit((Style style, String text) -> {
            result.append(Component.literal(text.replace(actualName, replacement)).withStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return result;
    }
}
