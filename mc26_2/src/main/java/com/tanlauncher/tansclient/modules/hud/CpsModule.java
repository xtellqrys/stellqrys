package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.util.ClientInputState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class CpsModule extends HudModule {
    private final BooleanSetting showRightClick = addSetting(
            new BooleanSetting("show-right-click", "Show right click", "", true)
    );
    private final EnumSetting<Separator> separator = addSetting(
            new EnumSetting<>("separator", "Separator", "", Separator.class, Separator.SLASH)
    );
    private final ColorSetting color = addSetting(new ColorSetting("color", "Text color", "", 0xFFF0F0F2));
    private final BooleanSetting background = addSetting(new BooleanSetting("background", "Background", "", true));
    private final ClientInputState input;

    private String cachedText = "CPS: 0 / 0";
    private int cachedWidth = 70;
    private long nextTextAt;

    public CpsModule(ClientInputState input) {
        super("cps", "CPS", "Displays left and right clicks per second.", false);
        this.input = input;
    }

    @Override
    protected int contentWidth(Minecraft client) {
        updateText(client);
        return cachedWidth + 8;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        return client.font.lineHeight + 6;
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        updateText(client);
        HudDrawing.background(this, graphics, contentWidth(client), contentHeight(client), background.value());
        HudDrawing.drawText(this, client, graphics, cachedText, 4, 3, color.value(), false);
    }

    private void updateText(Minecraft client) {
        long now = System.currentTimeMillis();
        if (now < nextTextAt) {
            return;
        }
        String divider = switch (separator.value()) {
            case SLASH -> " / ";
            case PIPE -> " | ";
            case SPACE -> "   ";
        };
        cachedText = "CPS: " + input.leftCps()
                + (showRightClick.value() ? divider + input.rightCps() : "");
        cachedWidth = client.font.width(cachedText);
        nextTextAt = now + 100;
    }

    private enum Separator {
        SLASH,
        PIPE,
        SPACE
    }

}
