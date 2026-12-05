package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.StringListSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ItemCounterModule extends HudModule {
    private final StringListSetting items = addSetting(new StringListSetting(
            "items",
            "Item IDs",
            "Comma-separated Minecraft item IDs.",
            List.of("minecraft:arrow", "minecraft:golden_apple", "minecraft:ender_pearl", "minecraft:totem_of_undying"),
            16,
            96
    ));
    private final ColorSetting color = addSetting(new ColorSetting("color", "Text color", "", 0xFFF0F0F2));
    private final List<String> lines = new ArrayList<>();
    private int cachedWidth = 80;
    private long nextUpdateAt;

    public ItemCounterModule() {
        super("item-counter", "Item Counter", "Counts selected items in your inventory.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateLines(client);
        return cachedWidth + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        updateLines(client);
        return Math.max(1, lines.size()) * (client.font.lineHeight + 3) + 4;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateLines(client);
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), true);
        if (lines.isEmpty()) {
            HudDrawing.drawText(this, client, graphics, "No valid item IDs", 4, 2, 0xFFA8AFBA, false);
            return;
        }
        int y = 2;
        for (String line : lines) {
            HudDrawing.drawText(this, client, graphics, line, 4, y, color.value(), false);
            y += client.font.lineHeight + 3;
        }
    }

    private void updateLines(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextUpdateAt) {
            return;
        }
        nextUpdateAt = now + 400;
        lines.clear();
        cachedWidth = 80;
        if (client.player == null) {
            return;
        }

        for (String itemId : items.value()) {
            Identifier identifier = Identifier.tryParse(itemId);
            if (identifier == null || !BuiltInRegistries.ITEM.containsKey(identifier)) {
                continue;
            }
            var item = BuiltInRegistries.ITEM.getValue(identifier);
            int count = 0;
            for (int slot = 0; slot < client.player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = client.player.getInventory().getItem(slot);
                if (stack.is(item)) {
                    count += stack.getCount();
                }
            }
            String name = BuiltInRegistries.ITEM.getKey(item).getPath().replace('_', ' ');
            String line = name + ": " + count;
            lines.add(line);
            cachedWidth = Math.max(cachedWidth, client.font.width(line));
        }
    }
}
