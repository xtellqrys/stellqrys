package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.TansClient;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.core.ModuleKeybind;
import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import com.tanlauncher.tansclient.ui.UiShape;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class KeybindsOverlayModule extends HudModule {
    private static final int ROW_HEIGHT = 16;
    private static final int COLUMN_GAP = 6;
    private static KeybindsOverlayModule instance;

    private final EnumSetting<DisplayMode> displayMode = addSetting(new EnumSetting<>(
            "display-mode", "Display mode", "", DisplayMode.class, DisplayMode.HOLD_KEY), OptionSection.BEHAVIOR);
    private final BooleanSetting showGlobal = addSetting(
            new BooleanSetting("show-global", "Show Global", "", true), OptionSection.DISPLAY);
    private final BooleanSetting showModules = addSetting(
            new BooleanSetting("show-modules", "Show Modules", "", true), OptionSection.DISPLAY);
    private final BooleanSetting showMinecraft = addSetting(
            new BooleanSetting("show-minecraft", "Show Minecraft", "", false), OptionSection.DISPLAY);
    private final BooleanSetting showUnbound = addSetting(
            new BooleanSetting("show-unbound", "Show unbound", "", false), OptionSection.DISPLAY);
    private final NumberSetting maxRows = addSetting(
            new NumberSetting("max-rows", "Max rows", "", 12, 1, 40, 1), OptionSection.DISPLAY);
    private final NumberSetting columns = addSetting(
            new NumberSetting("columns", "Columns", "", 1, 1, 3, 1), OptionSection.DISPLAY);
    private final EnumSetting<SortMode> sortMode = addSetting(
            new EnumSetting<>("sort", "Sort", "", SortMode.class, SortMode.BY_GROUP), OptionSection.DISPLAY);
    private final EnumSetting<KeyCapStyle> keyCapStyle = addSetting(
            new EnumSetting<>("key-cap-style", "Key-cap style", "", KeyCapStyle.class, KeyCapStyle.FILLED),
            OptionSection.DISPLAY);

    private List<Entry> entries = List.of();
    private List<DisplayEntry> layoutRows = List.of();
    private boolean entriesDirty = true;
    private List<Entry> layoutEntries;
    private int layoutWidth = -1;
    private int layoutColumns = -1;
    private int layoutMaxRows = -1;
    private boolean holdPressed;
    private boolean toggleVisible;
    private int visibleEntries;

    public KeybindsOverlayModule() {
        super("keybinds-overlay", "Keybinds Overlay",
                "Shows HTR and optional Minecraft keybinds in a compact HUD panel.",
                ModuleCategory.UTILITY, true);
        instance = this;
    }

    public static void invalidateLayout() {
        if (instance != null) {
            instance.entriesDirty = true;
        }
    }

    public void handleDisplayKey(boolean down, boolean pressed, boolean noScreen) {
        holdPressed = noScreen && down;
        if (noScreen && pressed && displayMode.value() == DisplayMode.TOGGLE_KEY) {
            toggleVisible = !toggleVisible;
        }
    }

    @Override
    protected void onDisable() {
        holdPressed = false;
        toggleVisible = false;
    }

    private boolean isShowing() {
        return switch (displayMode.value()) {
            case ALWAYS_ON -> true;
            case HOLD_KEY -> holdPressed;
            case TOGGLE_KEY -> toggleVisible;
        };
    }

    @Override
    protected boolean shouldRender(Minecraft client) {
        return isShowing();
    }

    @Override
    protected int contentWidth(Minecraft client) {
        rebuildEntries(client);
        int count = Math.max(1, Math.min(3, columns.value().intValue()));
        int screenWidth = Math.max(96, client.getWindow().getGuiScaledWidth() - 16);
        return Math.min(screenWidth, Math.max(96, Math.min(420, count * 136 + (count - 1) * COLUMN_GAP)));
    }

    @Override
    protected int contentHeight(Minecraft client) {
        ensureLayout(client);
        int rows = (visibleEntries + layoutColumns - 1) / layoutColumns;
        return Math.max(ROW_HEIGHT + 8, rows * ROW_HEIGHT + 8);
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        int width = layoutWidth;
        int innerWidth = width - 8;
        int columnWidth = Math.max(1, (innerWidth - COLUMN_GAP * (layoutColumns - 1)) / layoutColumns);
        for (DisplayEntry row : layoutRows) {
            Entry entry = row.entry();
            int left = 4 + row.column() * (columnWidth + COLUMN_GAP);
            int top = 4 + row.row() * ROW_HEIGHT;
            int keyLeft = left + columnWidth - row.keyWidth();
            HudDrawing.drawText(this, client, graphics, row.label(), left, top + 3,
                    entry.conflict() ? UiTheme.DANGER : UiTheme.TEXT, false);
            drawKeyCap(client, graphics, row.key(), keyLeft, top + 1, row.keyWidth(), 14,
                    entry.conflict() ? UiTheme.DANGER : UiTheme.ACCENT);
        }
    }

    private void drawKeyCap(
            Minecraft client,
            GuiGraphicsExtractor graphics,
            String text,
            int left,
            int top,
            int width,
            int height,
            int tint
    ) {
        int fill = keyCapStyle.value() == KeyCapStyle.FILLED ? 0xCC20242D : 0x00000000;
        if (fill != 0) {
            UiShape.rounded(graphics, left, top, left + width, top + height, fill, 3);
        }
        if (keyCapStyle.value() != KeyCapStyle.MINIMAL) {
            graphics.fill(left, top, left + width, top + 1, tint);
            graphics.fill(left, top + height - 1, left + width, top + height, tint);
            graphics.fill(left, top, left + 1, top + height, tint);
            graphics.fill(left + width - 1, top, left + width, top + height, tint);
        }
        HudDrawing.drawCenteredText(this, client, graphics, text,
                left + width / 2, top + 3, UiTheme.TEXT);
    }

    private void ensureLayout(Minecraft client) {
        rebuildEntries(client);
        int count = Math.max(1, Math.min(3, columns.value().intValue()));
        int maximumRows = maxRows.value().intValue();
        int width = contentWidth(client);
        if (layoutEntries == entries && layoutWidth == width
                && layoutColumns == count && layoutMaxRows == maximumRows) {
            return;
        }
        layoutEntries = entries;
        layoutWidth = width;
        layoutColumns = count;
        layoutMaxRows = maximumRows;
        visibleEntries = Math.min(entries.size(), maximumRows);
        int columnWidth = Math.max(1, (width - 8 - COLUMN_GAP * (count - 1)) / count);
        int rowsPerColumn = Math.max(1, (visibleEntries + count - 1) / count);
        List<DisplayEntry> rows = new ArrayList<>(visibleEntries);
        for (int index = 0; index < visibleEntries; index++) {
            Entry entry = entries.get(index);
            int column = index / rowsPerColumn;
            int row = index % rowsPerColumn;
            if (column >= count) {
                continue;
            }
            int keyWidth = Math.min(58, Math.max(28, client.font.width(entry.key()) + 10));
            int labelWidth = Math.max(1, columnWidth - keyWidth - 4);
            rows.add(new DisplayEntry(entry, column, row,
                    clamp(client, entry.displayLabel(), labelWidth),
                    clamp(client, entry.key(), keyWidth - 4), keyWidth));
        }
        layoutRows = rows;
    }

    private void rebuildEntries(Minecraft client) {
        if (!entriesDirty) {
            return;
        }
        List<Entry> rebuilt = new ArrayList<>();
        IdentityHashMap<KeyMapping, Boolean> htrMappings = new IdentityHashMap<>();
        addGlobal(rebuilt, htrMappings, "Open HTR Client", TansClient.menuKey());
        addGlobal(rebuilt, htrMappings, "Edit HUD", TansClient.hudEditorKey());
        for (Module module : TansClient.modules().all()) {
            for (ModuleKeybind binding : module.keybinds()) {
                htrMappings.put(binding.mapping(), Boolean.TRUE);
                if (!isServerRestricted(module)) {
                    addEntry(rebuilt, "Modules", module.name() + " - " + binding.label(), binding.mapping());
                }
            }
        }
        if (showMinecraft.value()) {
            for (KeyMapping mapping : client.options.keyMappings) {
                if (!htrMappings.containsKey(mapping)) {
                    addEntry(rebuilt, "Minecraft", Component.translatable(mapping.getName()).getString(), mapping);
                }
            }
        }
        Map<String, Integer> counts = new HashMap<>();
        for (Entry entry : rebuilt) {
            if (entry.mapping() != null && !entry.mapping().isUnbound()) {
                counts.merge(entry.mapping().saveString(), 1, Integer::sum);
            }
        }
        List<Entry> marked = new ArrayList<>(rebuilt.size());
        for (Entry entry : rebuilt) {
            boolean conflict = entry.mapping() != null && !entry.mapping().isUnbound()
                    && counts.getOrDefault(entry.mapping().saveString(), 0) > 1;
            marked.add(new Entry(entry.group(), entry.label(), entry.mapping(), entry.key(), conflict));
        }
        Comparator<Entry> alphabetic = Comparator.comparing(Entry::label, String.CASE_INSENSITIVE_ORDER);
        if (sortMode.value() == SortMode.ALPHABETICAL) {
            marked.sort(alphabetic);
        } else {
            marked.sort(Comparator.<Entry>comparingInt(entry -> groupOrder(entry.group())).thenComparing(alphabetic));
        }
        entries = marked;
        entriesDirty = false;
    }

    private void addGlobal(List<Entry> target, IdentityHashMap<KeyMapping, Boolean> htr, String label, KeyMapping key) {
        htr.put(key, Boolean.TRUE);
        addEntry(target, "Global", label, key);
    }

    private void addEntry(List<Entry> target, String group, String label, KeyMapping mapping) {
        if (!showGroup(group)) {
            return;
        }
        if (!mapping.isUnbound() || showUnbound.value()) {
            String key = mapping.isUnbound() ? "—" : mapping.getTranslatedKeyMessage().getString();
            target.add(new Entry(group, label, mapping, key, false));
        }
    }

    private boolean showGroup(String group) {
        return switch (group) {
            case "Global" -> showGlobal.value();
            case "Modules" -> showModules.value();
            case "Minecraft" -> showMinecraft.value();
            default -> false;
        };
    }

    private static boolean isServerRestricted(Module module) {
        return TansClient.preferences().serverCompatibleMode().value()
                && (module.id().equals("fullbright") || module.id().equals("freelook"));
    }

    private static int groupOrder(String group) {
        return switch (group) {
            case "Global" -> 0;
            case "Modules" -> 1;
            case "Minecraft" -> 2;
            default -> 3;
        };
    }

    private static String clamp(Minecraft client, String value, int width) {
        if (client.font.width(value) <= width) {
            return value;
        }
        String suffix = "...";
        int end = value.length();
        while (end > 0 && client.font.width(value.substring(0, end) + suffix) > width) {
            end--;
        }
        return value.substring(0, end) + suffix;
    }

    private record Entry(
            String group,
            String label,
            KeyMapping mapping,
            String key,
            boolean conflict,
            String displayLabel
    ) {
        private Entry(String group, String label, KeyMapping mapping, String key, boolean conflict) {
            this(group, label, mapping, key, conflict, group.toUpperCase(Locale.ROOT) + "  " + label);
        }
    }

    private record DisplayEntry(Entry entry, int column, int row, String label, String key, int keyWidth) {}

    public enum DisplayMode {
        ALWAYS_ON,
        HOLD_KEY,
        TOGGLE_KEY
    }

    public enum SortMode {
        ALPHABETICAL,
        BY_GROUP
    }

    public enum KeyCapStyle {
        FILLED,
        OUTLINE,
        MINIMAL
    }
}
