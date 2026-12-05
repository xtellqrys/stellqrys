package com.tanlauncher.tansclient.modules.visual;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class CrosshairModule extends Module {
    public enum Shape {
        CROSS,
        SQUARE,
        DOT
    }

    private static CrosshairModule instance;

    private final EnumSetting<Shape> shape =
            addSetting(new EnumSetting<>("shape", "Shape", "", Shape.class, Shape.CROSS));
    private final NumberSetting size =
            addSetting(new NumberSetting("size", "Size", "", 5, 2, 12, 1));
    private final NumberSetting thickness =
            addSetting(new NumberSetting("thickness", "Thickness", "", 2, 1, 5, 1));
    private final NumberSetting gap =
            addSetting(new NumberSetting("gap", "Gap", "", 3, 0, 10, 1));
    private final BooleanSetting outline =
            addSetting(new BooleanSetting("outline", "Outline", "", true));
    private final ColorSetting color =
            addSetting(new ColorSetting("color", "Color", "", 0xFFF0F0F2));
    private final BooleanSetting dynamicSpread =
            addSetting(new BooleanSetting("dynamic-spread", "Dynamic spread", "", false));
    private final BooleanSetting hideInThirdPerson =
            addSetting(new BooleanSetting("hide-third-person", "Hide in third person", "", true));

    public CrosshairModule() {
        super("crosshair", "Crosshair", "Customizes the in-game crosshair.", ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static CrosshairModule instance() {
        return instance;
    }

    public boolean hideVanillaCrosshairInThirdPerson() {
        return hideInThirdPerson.value();
    }

    public void render(Minecraft client, GuiGraphicsExtractor graphics) {
        if (!isEnabled() || client.player == null || client.level == null) {
            return;
        }
        if (hideInThirdPerson.value() && !client.options.getCameraType().isFirstPerson()) {
            return;
        }

        int centerX = graphics.guiWidth() / 2;
        int centerY = graphics.guiHeight() / 2;
        int arm = size.value().intValue();
        int stroke = thickness.value().intValue();
        int effectiveGap = gap.value().intValue();
        if (dynamicSpread.value()) {
            effectiveGap += Math.round((1.0f - client.player.getAttackStrengthScale(0.0f)) * 3.0f);
        }
        int argb = color.value();

        switch (shape.value()) {
            case DOT -> drawRect(
                    graphics,
                    centerX - stroke / 2,
                    centerY - stroke / 2,
                    centerX - stroke / 2 + stroke,
                    centerY - stroke / 2 + stroke,
                    argb
            );
            case CROSS -> {
                drawRect(graphics, centerX - effectiveGap - arm, centerY - stroke / 2,
                        centerX - effectiveGap, centerY - stroke / 2 + stroke, argb);
                drawRect(graphics, centerX + effectiveGap, centerY - stroke / 2,
                        centerX + effectiveGap + arm, centerY - stroke / 2 + stroke, argb);
                drawRect(graphics, centerX - stroke / 2, centerY - effectiveGap - arm,
                        centerX - stroke / 2 + stroke, centerY - effectiveGap, argb);
                drawRect(graphics, centerX - stroke / 2, centerY + effectiveGap,
                        centerX - stroke / 2 + stroke, centerY + effectiveGap + arm, argb);
            }
            case SQUARE -> {
                int radius = effectiveGap + arm;
                drawRect(graphics, centerX - radius, centerY - radius,
                        centerX + radius + stroke, centerY - radius + stroke, argb);
                drawRect(graphics, centerX - radius, centerY + radius,
                        centerX + radius + stroke, centerY + radius + stroke, argb);
                drawRect(graphics, centerX - radius, centerY - radius,
                        centerX - radius + stroke, centerY + radius + stroke, argb);
                drawRect(graphics, centerX + radius, centerY - radius,
                        centerX + radius + stroke, centerY + radius + stroke, argb);
            }
        }
    }

    private void drawRect(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom, int argb) {
        if (outline.value()) {
            graphics.fill(left - 1, top - 1, right + 1, bottom + 1, 0xD0000000);
        }
        graphics.fill(left, top, right, bottom, argb);
    }
}
