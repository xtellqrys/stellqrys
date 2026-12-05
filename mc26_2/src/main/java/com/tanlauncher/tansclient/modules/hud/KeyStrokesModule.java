package com.tanlauncher.tansclient.modules.hud;

import com.tanlauncher.tansclient.hud.HudDrawing;
import com.tanlauncher.tansclient.hud.HudModule;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.util.ClientInputState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class KeyStrokesModule extends HudModule {
    private static final int GAP = 3;
    private final NumberSetting keySize = addSetting(
            new NumberSetting("key-size", "Box size", "", 20, 12, 32, 2)
    );
    private final ColorSetting pressedColor = addSetting(
            new ColorSetting("pressed-color", "Pressed color", "", UiTheme.ACCENT)
    );
    private final ColorSetting unpressedColor = addSetting(
            new ColorSetting("unpressed-color", "Unpressed color", "", 0xBB1A1D24)
    );
    private final NumberSetting fadeTime = addSetting(
            new NumberSetting("fade-time", "Fade delay (ms)", "", 150, 0, 1_000, 50)
    );
    private final BooleanSetting showClicks = addSetting(
            new BooleanSetting("show-clicks", "Show clicks", "", true)
    );
    private final BooleanSetting showCps = addSetting(
            new BooleanSetting("show-cps", "Show LMB/RMB CPS", "", false)
    );
    private final BooleanSetting showLmbCps = addSetting(
            new BooleanSetting("show-lmb-cps", "Show LMB CPS", "", false)
    );
    private final BooleanSetting showRmbCps = addSetting(
            new BooleanSetting("show-rmb-cps", "Show RMB CPS", "", false)
    );
    private final BooleanSetting showMovementKeys = addSetting(
            new BooleanSetting("show-movement-keys", "Show movement keys", "", true)
    );
    private final BooleanSetting showSpaceBar = addSetting(
            new BooleanSetting("show-space-bar", "Show space bar", "", true)
    );
    private final BooleanSetting replaceNamesWithArrows = addSetting(
            new BooleanSetting("replace-key-names-with-arrows", "Replace names with arrows", "", false)
    );
    private final BooleanSetting innerBorder = addSetting(
            new BooleanSetting("inner-border", "Inner border", "", true)
    );
    private final NumberSetting innerBorderThickness = addSetting(
            new NumberSetting("inner-border-thickness", "Inner border thickness", "", 1, 0, 4, 1)
    );
    private final ColorSetting innerBorderColor = addSetting(
            new ColorSetting("inner-border-color", "Inner border color", "", 0x665F6470)
    );
    private final BooleanSetting showShift = addSetting(
            new BooleanSetting("show-shift", "Show Shift", "", false)
    );
    private final BooleanSetting showCtrl = addSetting(
            new BooleanSetting("show-ctrl", "Show Ctrl", "", false)
    );
    private final ClientInputState input;
    private String leftMouseLabel = "LMB";
    private String rightMouseLabel = "RMB";
    private long nextMouseLabelUpdate;

    public KeyStrokesModule(ClientInputState input) {
        super("key-strokes", "Key Strokes", "Shows movement keys and mouse buttons.", false);
        this.input = input;
    }

    @Override
    protected int contentWidth(Minecraft client) {
        int size = keySize();
        return size * 3 + GAP * 2;
    }

    @Override
    protected int contentHeight(Minecraft client) {
        int rows = (showMovementKeys.value() ? 2 : 0)
                + (showSpaceBar.value() ? 1 : 0)
                + (showClicks.value() ? 1 : 0)
                + (showShift.value() || showCtrl.value() ? 1 : 0);
        return Math.max(1, rows * keySize() + Math.max(0, rows - 1) * GAP);
    }

    @Override
    protected void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        int size = keySize();
        int width = contentWidth(client);
        long now = System.currentTimeMillis();
        updateMouseLabels(now);
        int y = 0;
        if (showMovementKeys.value()) {
            drawKey(client, graphics, movementLabel("W", "↑"), ClientInputState.Input.W,
                    size + GAP, y, size, size, now);
            y += size + GAP;
            drawKey(client, graphics, movementLabel("A", "←"), ClientInputState.Input.A,
                    0, y, size, size, now);
            drawKey(client, graphics, movementLabel("S", "↓"), ClientInputState.Input.S,
                    size + GAP, y, size, size, now);
            drawKey(client, graphics, movementLabel("D", "→"), ClientInputState.Input.D,
                    (size + GAP) * 2, y, size, size, now);
            y += size + GAP;
        }
        if (showSpaceBar.value()) {
            drawKey(client, graphics, "SPACE", ClientInputState.Input.SPACE, 0, y, width, size, now);
            y += size + GAP;
        }
        int mouseWidth = (width - GAP) / 2;
        if (showClicks.value()) {
            drawKey(client, graphics, leftMouseLabel, ClientInputState.Input.LEFT_MOUSE, 0,
                    y, mouseWidth, size, now);
            drawKey(client, graphics, rightMouseLabel, ClientInputState.Input.RIGHT_MOUSE, mouseWidth + GAP,
                    y, mouseWidth, size, now);
            y += size + GAP;
        }
        if (showShift.value() || showCtrl.value()) {
            if (showShift.value()) {
                drawKey(client, graphics, "SHIFT", ClientInputState.Input.SHIFT, 0,
                        y, mouseWidth, size, now);
            }
            if (showCtrl.value()) {
                drawKey(client, graphics, "CTRL", ClientInputState.Input.CTRL, mouseWidth + GAP,
                        y, mouseWidth, size, now);
            }
        }
    }

    private void drawKey(
            Minecraft client,
            GuiGraphicsExtractor graphics,
            String label,
            ClientInputState.Input key,
            int x,
            int y,
            int width,
            int height,
            long now
    ) {
        boolean pressed = input.isDown(key);
        long elapsed = now - input.lastPressedAt(key);
        float fade = pressed ? 1.0f : fadeTime.value() <= 0
                ? 0.0f
                : Math.max(0.0f, 1.0f - elapsed / fadeTime.value().floatValue());
        int fill = styledColor(HudDrawing.blend(unpressedColor.value(), pressedColor.value(), fade));
        graphics.fill(x, y, x + width, y + height, fill);
        if (innerBorder.value()) {
            int border = Math.min(innerBorderThickness.value().intValue(), Math.min(width, height) / 2);
            int color = styledColor(innerBorderColor.value());
            if (border > 0) {
                graphics.fill(x, y, x + width, y + border, color);
                graphics.fill(x, y + height - border, x + width, y + height, color);
                graphics.fill(x, y + border, x + border, y + height - border, color);
                graphics.fill(x + width - border, y + border, x + width, y + height - border, color);
            }
        }
        HudDrawing.drawCenteredText(
                this,
                client,
                graphics,
                label,
                x + width / 2,
                y + (height - client.font.lineHeight) / 2,
                0xFFF0F0F2
        );
    }

    private void updateMouseLabels(long now) {
        if (now < nextMouseLabelUpdate) {
            return;
        }
        leftMouseLabel = showCps.value() || showLmbCps.value() ? "L " + input.leftCps() : "LMB";
        rightMouseLabel = showCps.value() || showRmbCps.value() ? "R " + input.rightCps() : "RMB";
        nextMouseLabelUpdate = now + 100;
    }

    private String movementLabel(String key, String arrow) {
        return replaceNamesWithArrows.value() ? arrow : key;
    }

    private int keySize() {
        return keySize.value().intValue();
    }
}
