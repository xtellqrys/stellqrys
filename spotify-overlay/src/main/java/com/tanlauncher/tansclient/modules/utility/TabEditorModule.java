package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
public final class TabEditorModule extends Module {
    public enum SortMode {
        VANILLA,
        NAME,
        PING
    }

    private static TabEditorModule instance;

    private final BooleanSetting hidePingBars =
            addSetting(new BooleanSetting("hide-ping-bars", "Hide ping bars", "", false));
    private final EnumSetting<SortMode> sortMode =
            addSetting(new EnumSetting<>("sort-mode", "Sort mode", "", SortMode.class, SortMode.VANILLA));
    private final BooleanSetting colorNames =
            addSetting(new BooleanSetting("color-names", "Color names", "", false));
    private final ColorSetting nameColor =
            addSetting(new ColorSetting("name-color", "Name color", "", 0xFFE7E9ED));
    private final NumberSetting maximumColumns =
            addSetting(new NumberSetting("maximum-columns", "Maximum columns", "", 3, 1, 6, 1));
    private final BooleanSetting showHeader =
            addSetting(new BooleanSetting("show-header", "Show header", "", true));
    private final BooleanSetting showFooter =
            addSetting(new BooleanSetting("show-footer", "Show footer", "", true));

    public TabEditorModule() {
        super("tab-editor", "Tab Editor", "Customizes the player list layout and display.", ModuleCategory.UTILITY, false, false, false);
        instance = this;
    }

    public static TabEditorModule instance() {
        return instance;
    }

    public boolean hidePingBars() {
        return isEnabled() && hidePingBars.value();
    }

    public boolean showHeader() {
        return !isEnabled() || showHeader.value();
    }

    public boolean showFooter() {
        return !isEnabled() || showFooter.value();
    }

    public int maximumColumns() {
        return maximumColumns.value().intValue();
    }

    public SortMode sortMode() {
        return isEnabled() ? sortMode.value() : SortMode.VANILLA;
    }

    public boolean colorNames() {
        return isEnabled() && colorNames.value();
    }

    public int nameColor() {
        return nameColor.value();
    }

    public static int maximumRowsPerColumn(int vanillaLimit, int playerCount) {
        TabEditorModule module = instance;
        if (module == null || !module.isEnabled()) {
            return vanillaLimit;
        }
        return Math.max(1, (playerCount + module.maximumColumns() - 1) / module.maximumColumns());
    }

}
