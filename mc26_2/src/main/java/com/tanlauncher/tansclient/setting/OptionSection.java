package com.tanlauncher.tansclient.setting;

public enum OptionSection {
    HUD("HUD"),
    DISPLAY("Display"),
    BEHAVIOR("Behavior"),
    KEYBINDS("Keybinds"),
    COLORS("Colors");

    private final String title;

    OptionSection(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }
}
