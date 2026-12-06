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
            new ColorSetting("pressed-color", "Background color (pressed)", "", UiTheme.ACCENT)
    );
    private final ColorSetting unpressedColor = addSetting(
            new ColorSetting("unpressed-color", "Background color", "", 0xBB1A1D24)
    );
    private final ColorSetting pressedTextColor = addSetting(
            new ColorSetting("pressed-text-color", "Text color (pressed)", "", 0xFFFFFFFF)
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
    private final BooleanSetting showBorder = addSetting(
            new BooleanSetting("show-border", "Border", "", true)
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
        int minDimension = Math.min(width, height);
        int maxBorder = Math.max(0, (minDimension - 1) / 2);
        int outerBorder = 0;
        if (showBorder.value()) {
            int border = Math.min(borderThickness(), maxBorder);
            int color = styledColor(borderColor());
            if (border > 0) {
                graphics.fill(x, y, x + width, y + border, color);
                graphics.fill(x, y + height - border, x + width, y + height, color);
                graphics.fill(x, y + border, x + border, y + height - border, color);
                graphics.fill(x + width - border, y + border, x + width, y + height - border, color);
                outerBorder = border;
            }
        }
        if (innerBorder.value()) {
            int inset = Math.min(maxBorder, outerBorder + GAP);
            int innerWidth = width - inset * 2;
            int innerHeight = height - inset * 2;
            int border = Math.min(
                    innerBorderThickness.value().intValue(),
                    Math.max(0, (Math.min(innerWidth, innerHeight) - 1) / 2)
            );
            int color = styledColor(innerBorderColor.value());
            if (border > 0 && innerWidth > 0 && innerHeight > 0) {
                int innerX = x + inset;
                int innerY = y + inset;
                graphics.fill(innerX, innerY, innerX + innerWidth, innerY + border, color);
                graphics.fill(innerX, innerY + innerHeight - border,
                        innerX + innerWidth, innerY + innerHeight, color);
                graphics.fill(innerX, innerY + border,
                        innerX + border, innerY + innerHeight - border, color);
                graphics.fill(innerX + innerWidth - border, innerY + border,
                        innerX + innerWidth, innerY + innerHeight - border, color);
            }
        }
        HudDrawing.drawCenteredText(
                this,
                client,
                graphics,
                label,
                x + width / 2,
                y + (height - client.font.lineHeight) / 2,
                styledColor(HudDrawing.blend(textColor(), pressedTextColor.value(), fade))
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
