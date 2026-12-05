package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class CooldownsModule extends HudModule {
    private ItemStack enderPearl;
    private ItemStack chorusFruit;
    private ItemStack shield;
    private ItemStack totem;

    private final BooleanSetting showPearl = addSetting(new BooleanSetting("show-pearl", "Ender pearl", "", true));
    private final BooleanSetting showChorus = addSetting(new BooleanSetting("show-chorus", "Chorus fruit", "", true));
    private final BooleanSetting showShield = addSetting(new BooleanSetting("show-shield", "Shield", "", true));
    private final BooleanSetting showTotem = addSetting(new BooleanSetting("show-totem", "Totem", "", true));
    private final ColorSetting color = addSetting(new ColorSetting("color", "Bar color", "", UiTheme.ACCENT));

    public CooldownsModule() {
        super("cooldowns", "Cooldowns", "Shows client-side item cooldown progress.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        return 112;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return Math.max(1, visibleRows()) * 20 + 4;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), true);
        if (client.player == null || visibleRows() == 0) {
            return;
        }
        initializeItemStacks();
        int row = 0;
        if (showPearl.value()) {
            drawCooldown(client, graphics, enderPearl, "Pearl", row++);
        }
        if (showChorus.value()) {
            drawCooldown(client, graphics, chorusFruit, "Chorus", row++);
        }
        if (showShield.value()) {
            drawCooldown(client, graphics, shield, "Shield", row++);
        }
        if (showTotem.value()) {
            drawCooldown(client, graphics, totem, "Totem", row);
        }
    }

    private void initializeItemStacks() {
        if (enderPearl == null) {
            enderPearl = new ItemStack(Items.ENDER_PEARL);
            chorusFruit = new ItemStack(Items.CHORUS_FRUIT);
            shield = new ItemStack(Items.SHIELD);
            totem = new ItemStack(Items.TOTEM_OF_UNDYING);
        }
    }

    private void drawCooldown(Minecraft client, GuiGraphicsExtractor graphics, ItemStack item, String label, int row) {
        int y = 2 + row * 20;
        float progress = client.player.getCooldowns().getCooldownPercent(item, 0.0f);
        HudDrawing.drawText(this, client, graphics, label, 4, y, 0xFFF0F0F2, false);
        graphics.fill(48, y + 2, 108, y + 10, styledColor(0xFF303541));
        int filled = Math.round(60 * progress);
        if (filled > 0) {
            graphics.fill(48, y + 2, 48 + filled, y + 10, styledColor(themeAwareColor(color)));
        }
    }

    private int visibleRows() {
        return (showPearl.value() ? 1 : 0) + (showChorus.value() ? 1 : 0)
                + (showShield.value() ? 1 : 0) + (showTotem.value() ? 1 : 0);
    }
}
