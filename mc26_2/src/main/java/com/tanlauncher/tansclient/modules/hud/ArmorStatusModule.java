package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.setting.OptionSection;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

public final class ArmorStatusModule extends HudModule {
    public enum DurabilityFormat {
        PERCENT,
        NUMBER,
        BAR
    }

    public enum Orientation {
        HORIZONTAL,
        VERTICAL
    }

    private static final int SLOT_WIDTH = 20;
    private static final Identifier SLOT_SPRITE =
            Identifier.fromNamespaceAndPath("minecraft", "container/slot");
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private final BooleanSetting showDurability = addSetting(
            new BooleanSetting("show-durability", "Show durability", "", true), OptionSection.DISPLAY);
    private final BooleanSetting showHeldItem = addSetting(
            new BooleanSetting("show-held-item", "Show held item", "", false), OptionSection.DISPLAY);
    private final BooleanSetting hideWhenNoArmor = addSetting(
            new BooleanSetting("hide-when-empty", "Hide when no armor", "", false), OptionSection.DISPLAY);
    private final EnumSetting<DurabilityFormat> durabilityFormat = addSetting(
            new EnumSetting<>("durability-format", "Durability format", "", DurabilityFormat.class,
                    DurabilityFormat.PERCENT), OptionSection.DISPLAY);
    private final EnumSetting<Orientation> orientation = addSetting(
            new EnumSetting<>("orientation", "Orientation", "", Orientation.class, Orientation.HORIZONTAL),
            OptionSection.DISPLAY);
    private final NumberSetting warningThreshold = addSetting(
            new NumberSetting("warning-threshold", "Low durability threshold", "", 20, 1, 100, 1, "%"),
            OptionSection.BEHAVIOR);
    private final ColorSetting warningColor = addSetting(
            new ColorSetting("warning-color", "Warning color", "", 0xFFFF6B6B), OptionSection.COLORS);

    public ArmorStatusModule() {
        super("armor-status", "Armor Status", "Shows equipped armor and remaining durability.", false);
    }

    @Override
    protected int contentWidth(Minecraft client) {
        if (orientation.value() == Orientation.VERTICAL) {
            return SLOT_WIDTH + 12;
        }
        return SLOT_WIDTH * (4 + (showHeldItem.value() ? 1 : 0)) + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        if (orientation.value() == Orientation.VERTICAL) {
            return (ARMOR_SLOTS.length + (showHeldItem.value() ? 1 : 0)) * SLOT_WIDTH + 8;
        }
        return showDurability.value() && durabilityFormat.value() != DurabilityFormat.BAR ? 32 : 24;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        if (client.player == null || hideWhenNoArmor.value() && !hasArmor(client)) {
            return;
        }
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), true);
        for (int slot = 0; slot < ARMOR_SLOTS.length + (showHeldItem.value() ? 1 : 0); slot++) {
            ItemStack stack = slot < ARMOR_SLOTS.length
                    ? client.player.getItemBySlot(ARMOR_SLOTS[slot])
                    : client.player.getMainHandItem();
            int x = orientation.value() == Orientation.HORIZONTAL ? 4 + slot * SLOT_WIDTH : 4;
            int y = orientation.value() == Orientation.VERTICAL ? 2 + slot * SLOT_WIDTH : 2;
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT_SPRITE, x - 1, y - 1, 18, 18);
            if (!stack.isEmpty()) {
                graphics.item(stack, x, y);
                graphics.itemDecorations(client.font, stack, x, y);
                if (showDurability.value() && stack.isDamageableItem()) {
                    int remainingDurability = Math.max(0, stack.getMaxDamage() - stack.getDamageValue());
                    int percent = Math.max(0, remainingDurability * 100 / stack.getMaxDamage());
                    int color = percent < warningThreshold.value() ? warningColor.value() : 0xFF72C99B;
                    int offsetX = orientation.value() == Orientation.HORIZONTAL ? x + 8 : x + 20;
                    int offsetY = orientation.value() == Orientation.HORIZONTAL ? y + 19 : y + 5;
                    if (durabilityFormat.value() == DurabilityFormat.NUMBER) {
                        HudDrawing.drawCenteredText(this, client, graphics,
                                Integer.toString(remainingDurability), offsetX, offsetY, color);
                    } else if (durabilityFormat.value() == DurabilityFormat.PERCENT) {
                        HudDrawing.drawCenteredText(this, client, graphics, percent + "%",
                                offsetX, offsetY, color);
                    } else {
                        int barWidth = 14;
                        int barLeft = orientation.value() == Orientation.HORIZONTAL ? x + 1 : x + 21;
                        int barTop = orientation.value() == Orientation.HORIZONTAL ? y + 18 : y + 5;
                        graphics.fill(barLeft, barTop, barLeft + barWidth, barTop + 3, 0xFF30343C);
                        graphics.fill(barLeft, barTop, barLeft + barWidth * percent / 100, barTop + 3, color);
                    }
                }
            }
        }
    }

    private boolean hasArmor(Minecraft client) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            if (!client.player.getItemBySlot(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
