package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class TitlesModule extends HudModule {
    private static TitlesModule instance;

    private final NumberSetting scale = addSetting(new NumberSetting("scale", "Scale", "", 1.0, 0.5, 3.0, 0.1));
    private final NumberSetting xOffset = addSetting(
            new NumberSetting("x-offset", "Horizontal offset", "", 0, -400, 400, 4)
    );
    private final NumberSetting yOffset = addSetting(
            new NumberSetting("y-offset", "Vertical offset", "", 0, -300, 300, 4)
    );
    private final NumberSetting durationMultiplier = addSetting(
            new NumberSetting("duration-multiplier", "Duration multiplier", "", 1.0, 0.25, 3.0, 0.25)
    );
    private final BooleanSetting hide = addSetting(new BooleanSetting("hide", "Hide titles", "", false));
    private final ColorSetting color = addSetting(new ColorSetting("color", "Title color", "", 0xFFF0F0F2));

    public TitlesModule() {
        super("titles", "Titles", "Restyles and repositions title and subtitle overlays.", false);
        instance = this;
    }

    public static TitlesModule instance() {
        return instance;
    }

    public boolean hideTitles() {
        return hide.value();
    }

    public float titleScale() {
        return scale.value().floatValue();
    }

    public float titleXOffset() {
        return xOffset.value().floatValue();
    }

    public float titleYOffset() {
        return yOffset.value().floatValue();
    }

    public double durationMultiplier() {
        return durationMultiplier.value();
    }

    public int titleColor() {
        return styledColor(color.value());
    }

    @Override
    protected int contentWidth(Minecraft client) {
        return 120;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return client.font.lineHeight * 2 + 8;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        HudDrawing.drawCenteredText(this, client, graphics, "Title preview",
                contentWidth(client) / 2, 0, color.value());
        HudDrawing.drawCenteredText(this, client, graphics, "Subtitle preview",
                contentWidth(client) / 2, client.font.lineHeight + 2, color.value());
    }
}
