package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.StringListSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public final class PotionCounterModule extends HudModule {
    private final StringListSetting trackedTypes = addSetting(new StringListSetting(
            "tracked-types",
            "Tracked effect IDs (empty means all)",
            "Use IDs such as effect.minecraft.speed.",
            List.of(),
            32,
            96
    ));
    private final BooleanSetting showItemType = addSetting(
            new BooleanSetting("show-item-type", "Show potion item type", "", true)
    );
    private final List<PotionRow> rows = new ArrayList<>();
    private int cachedWidth = 84;
    private long nextUpdateAt;
    private List<String> cachedFilterSource = List.of();
    private List<String> cachedFilters = List.of();

    public PotionCounterModule() {
        super("potion-counter", "Potion Counter", "Counts drinkable and splash potions in your inventory.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateRows(client);
        return cachedWidth;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        updateRows(client);
        return Math.max(1, rows.size()) * (client.font.lineHeight + 4) + 4;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateRows(client);
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), true);
        if (rows.isEmpty()) {
            HudDrawing.drawText(this, client, graphics, "No tracked potions", 4, 3, 0xFFA8AFBA, false);
            return;
        }
        int y = 2;
        for (PotionRow row : rows) {
            graphics.fill(4, y + 2, 11, y + 9, styledColor(0xFF000000 | row.color));
            HudDrawing.drawText(this, client, graphics, row.label, 15, y, 0xFFF0F0F2, false);
            y += client.font.lineHeight + 4;
        }
    }

    private void updateRows(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        nextUpdateAt = now + 400;
        rows.clear();
        cachedWidth = 84;
        if (client.player == null) {
            return;
        }

        Map<String, Integer> counts = new TreeMap<>();
        Map<String, String> labels = new HashMap<>();
        Map<String, Integer> colors = new HashMap<>();
        List<String> filters = filters();

        for (int slot = 0; slot < client.player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = client.player.getInventory().getItem(slot);
            if (stack.isEmpty() || (stack.getItem() != Items.POTION
                    && stack.getItem() != Items.SPLASH_POTION
                    && stack.getItem() != Items.LINGERING_POTION)) {
                continue;
            }
            PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
            if (contents == null) {
                continue;
            }
            for (MobEffectInstance effect : contents.getAllEffects()) {
                String id = effect.getEffect().value().getDescriptionId();
                if (!filters.isEmpty() && !filters.contains(id.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                String itemType = stack.getItem() == Items.SPLASH_POTION ? "splash"
                        : stack.getItem() == Items.LINGERING_POTION ? "lingering" : "drink";
                String key = id + (showItemType.value() ? ":" + itemType : "");
                String typeLabel = effect.getEffect().value().getDisplayName().getString()
                        + (showItemType.value() ? " (" + itemType + ")" : "");
                counts.merge(key, stack.getCount(), Integer::sum);
                labels.put(key, typeLabel);
                colors.put(key, effect.getEffect().value().getColor());
            }
        }

        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            String label = labels.get(entry.getKey()) + ": " + entry.getValue();
            rows.add(new PotionRow(label, colors.get(entry.getKey())));
            cachedWidth = Math.max(cachedWidth, client.font.width(label) + 23);
        }
    }

    private List<String> filters() {
        List<String> source = trackedTypes.value();
        if (!source.equals(cachedFilterSource)) {
            cachedFilterSource = List.copyOf(source);
            cachedFilters = cachedFilterSource.stream()
                    .map(value -> value.toLowerCase(Locale.ROOT))
                    .toList();
        }
        return cachedFilters;
    }

    private record PotionRow(String label, int color) {}
}
