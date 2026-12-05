package com.tanlauncher.tansclient.hud;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.BooleanSetting;
import com.tanlauncher.tansclient.setting.ColorSetting;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import com.tanlauncher.tansclient.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.LinkedHashMap;
import java.util.Map;

public abstract class HudModule extends Module {
    private static final float MIN_SCALE = 0.5f;
    private static final float MAX_SCALE = 2.0f;
    private static final int TEXT_CACHE_SIZE = 64;
    private static final Identifier DEFAULT_FONT = Identifier.fromNamespaceAndPath("minecraft", "default");
    private static final Identifier UNIFORM_FONT = Identifier.fromNamespaceAndPath("minecraft", "uniform");
    private static final Identifier HTR_FONT = Identifier.fromNamespaceAndPath("tansclient", "inter");
    private static final FontDescription DEFAULT_FONT_DESCRIPTION = new FontDescription.Resource(DEFAULT_FONT);
    private static final FontDescription UNIFORM_FONT_DESCRIPTION = new FontDescription.Resource(UNIFORM_FONT);
    private static final FontDescription HTR_FONT_DESCRIPTION = new FontDescription.Resource(HTR_FONT);

    private int x = 8;
    private int y = 8;
    private float xPercent = 0.01F;
    private float yPercent = 0.01F;
    private boolean normalizedPosition = true;
    private float scale = 1.0f;
    private final NumberSetting opacity = addSetting(
            new NumberSetting("hud-opacity", "HUD opacity", "", 0.85, 0.0, 1.0, 0.05)
    );
    private final NumberSetting backgroundOpacity = addSetting(
            new NumberSetting("hud-background-opacity", "Background opacity", "", 0.85, 0.0, 1.0, 0.05)
    );
    private final ColorSetting tint = addSetting(
            new ColorSetting("hud-tint", "HUD color tint", "", 0xFFFFFFFF)
    );
    private final ColorSetting textColor = addSetting(
            new ColorSetting("hud-text-color", "Text color", "", 0xFFFFFFFF)
    );
    private final BooleanSetting textShadow = addSetting(
            new BooleanSetting("hud-text-shadow", "Text shadow", "", false)
    );
    private final ColorSetting backgroundColor = addSetting(
            new ColorSetting("hud-background-color", "HUD background color", "", 0x990B0D12)
    );
    private final ColorSetting borderColor = addSetting(
            new ColorSetting("hud-border-color", "Border color", "", 0x66FFFFFF)
    );
    private final NumberSetting borderThickness = addSetting(
            new NumberSetting("hud-border-thickness", "Border thickness", "", 1, 0, 4, 1)
    );
    private final NumberSetting cornerRadius = addSetting(
            new NumberSetting("hud-corner-radius", "HUD corner radius", "", 4, 0, 20, 1)
    );
    private final EnumSetting<BackgroundStyle> backgroundStyle = addSetting(
            new EnumSetting<>(
                    "hud-background",
                    "HUD background",
                    "Choose a shared flat panel or keep the module's background.",
                    BackgroundStyle.class,
                    BackgroundStyle.SOLID
            )
    );
    private final EnumSetting<FontStyle> fontStyle = addSetting(
            new EnumSetting<>("hud-font", "HUD font", "", FontStyle.class, FontStyle.INTER)
    );
    private final EnumSetting<Anchor> anchor = addSetting(
            new EnumSetting<>("hud-anchor", "HUD anchor", "", Anchor.class, Anchor.TOP_LEFT)
    );
    private final Map<String, FormattedCharSequence> defaultTextCache = createTextCache();
    private final Map<String, FormattedCharSequence> uniformTextCache = createTextCache();
    private final Map<String, FormattedCharSequence> interTextCache = createTextCache();

    protected HudModule(String id, String name, String description, boolean isNew) {
        this(id, name, description, ModuleCategory.HUD, isNew);
    }

    protected HudModule(String id, String name, String description, ModuleCategory category, boolean isNew) {
        super(id, name, description, category, true, isNew, false);
    }

    public final int x() {
        return x;
    }

    public final int y() {
        return y;
    }

    public final float xPercent() {
        return xPercent;
    }

    public final float yPercent() {
        return yPercent;
    }

    public final boolean hasNormalizedPosition() {
        return normalizedPosition;
    }

    public final float scale() {
        return scale;
    }

    public final Anchor anchor() {
        return anchor.value();
    }

    public final void setAnchor(Anchor anchor) {
        this.anchor.setValue(anchor);
    }

    public final BackgroundStyle backgroundStyle() {
        return backgroundStyle.value();
    }

    public final double opacity() {
        return opacity.value();
    }

    public final double backgroundOpacity() {
        return backgroundOpacity.value();
    }

    public final int textColor() {
        return textColor.value();
    }

    public final boolean textShadow() {
        return textShadow.value();
    }

    public final int borderColor() {
        return borderColor.value();
    }

    public final int borderThickness() {
        return borderThickness.value().intValue();
    }

    public final int cornerRadius() {
        return cornerRadius.value().intValue();
    }

    public final void moveTo(int x, int y) {
        setLayout(x, y, scale);
    }

    public final void moveToScreen(int screenX, int screenY, Minecraft client, float globalScale) {
        int screenWidth = client.getWindow().getGuiScaledWidth();
        int screenHeight = client.getWindow().getGuiScaledHeight();
        int elementWidth = renderedWidth(client, globalScale);
        int elementHeight = renderedHeight(client, globalScale);
        int boundedX = Math.clamp(screenX, 0, Math.max(0, screenWidth - elementWidth));
        int boundedY = Math.clamp(screenY, 0, Math.max(0, screenHeight - elementHeight));
        xPercent = normalizedOffset(boundedX, screenWidth, elementWidth, horizontalAlignment(anchor.value()));
        yPercent = normalizedOffset(boundedY, screenHeight, elementHeight, verticalAlignment(anchor.value()));
        x = boundedX;
        y = boundedY;
        normalizedPosition = true;
    }

    public final void setScale(float scale) {
        validateScale(scale);
        this.scale = scale;
    }

    public final void setLayout(int x, int y, float scale) {
        if (x < 0 || y < 0) {
            throw new IllegalArgumentException("HUD module positions must be non-negative.");
        }
        validateScale(scale);
        this.x = x;
        this.y = y;
        this.scale = scale;
        normalizedPosition = false;
    }

    public final void setNormalizedLayout(float xPercent, float yPercent, float scale) {
        if (!Float.isFinite(xPercent) || xPercent < -1.0F || xPercent > 1.0F
                || !Float.isFinite(yPercent) || yPercent < -1.0F || yPercent > 1.0F) {
            throw new IllegalArgumentException("HUD position percentages must be between -1.0 and 1.0.");
        }
        validateScale(scale);
        this.xPercent = xPercent;
        this.yPercent = yPercent;
        this.scale = scale;
        normalizedPosition = true;
    }

    private static void validateScale(float scale) {
        if (!Float.isFinite(scale) || scale < MIN_SCALE || scale > MAX_SCALE) {
            throw new IllegalArgumentException("HUD module scale must be between 0.5 and 2.0.");
        }
    }

    public static float apparentScale(Minecraft client, float preferenceScale) {
        double guiScale = client.getWindow().getGuiScale();
        return preferenceScale / (float) Math.max(1.0, guiScale);
    }

    public final int renderedWidth(Minecraft client) {
        return renderedWidth(client, 1.0f);
    }

    public final int renderedWidth(Minecraft client, float globalScale) {
        return Math.max(1, (int) Math.ceil(contentWidth(client) * scale * globalScale));
    }

    public final int renderedHeight(Minecraft client) {
        return renderedHeight(client, 1.0f);
    }

    public final int renderedHeight(Minecraft client, float globalScale) {
        return Math.max(1, (int) Math.ceil(contentHeight(client) * scale * globalScale));
    }

    public final int screenX(Minecraft client, float globalScale) {
        int width = client.getWindow().getGuiScaledWidth();
        int elementWidth = renderedWidth(client, globalScale);
        ensureNormalizedPosition(client, globalScale);
        int position = anchoredPosition(xPercent, width, elementWidth,
                horizontalAlignment(anchor.value()));
        return Math.clamp(position, 0, Math.max(0, width - elementWidth));
    }

    public final int screenY(Minecraft client, float globalScale) {
        int height = client.getWindow().getGuiScaledHeight();
        int elementHeight = renderedHeight(client, globalScale);
        ensureNormalizedPosition(client, globalScale);
        int position = anchoredPosition(yPercent, height, elementHeight,
                verticalAlignment(anchor.value()));
        return Math.clamp(position, 0, Math.max(0, height - elementHeight));
    }

    public final int screenXForSize(Minecraft client, int elementWidth, float globalScale) {
        int width = client.getWindow().getGuiScaledWidth();
        ensureNormalizedPosition(client, globalScale);
        return Math.clamp(anchoredPosition(xPercent, width, elementWidth,
                horizontalAlignment(anchor.value())), 0, Math.max(0, width - elementWidth));
    }

    public final int screenYForSize(Minecraft client, int elementHeight, float globalScale) {
        int height = client.getWindow().getGuiScaledHeight();
        ensureNormalizedPosition(client, globalScale);
        return Math.clamp(anchoredPosition(yPercent, height, elementHeight,
                verticalAlignment(anchor.value())), 0, Math.max(0, height - elementHeight));
    }

    private void ensureNormalizedPosition(Minecraft client, float globalScale) {
        if (normalizedPosition) {
            return;
        }
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();
        xPercent = normalizedOffset(x, width, renderedWidth(client, globalScale),
                horizontalAlignment(anchor.value()));
        yPercent = normalizedOffset(y, height, renderedHeight(client, globalScale),
                verticalAlignment(anchor.value()));
        normalizedPosition = true;
    }

    private static int anchoredPosition(float offset, int screenSize, int elementSize, Alignment alignment) {
        return switch (alignment) {
            case START -> Math.round(offset * screenSize);
            case CENTER -> Math.round((screenSize - elementSize) / 2.0F + offset * screenSize);
            case END -> Math.round(screenSize - elementSize - offset * screenSize);
        };
    }

    private static float normalizedOffset(int position, int screenSize, int elementSize, Alignment alignment) {
        if (screenSize <= 0) {
            return 0.0F;
        }
        float offset = switch (alignment) {
            case START -> position / (float) screenSize;
            case CENTER -> (position - (screenSize - elementSize) / 2.0F) / screenSize;
            case END -> (screenSize - elementSize - position) / (float) screenSize;
        };
        return Math.clamp(offset, -1.0F, 1.0F);
    }

    private static Alignment horizontalAlignment(Anchor anchor) {
        return switch (anchor) {
            case TOP_LEFT, CENTER_LEFT, BOTTOM_LEFT -> Alignment.START;
            case TOP_CENTER, CENTER, BOTTOM_CENTER -> Alignment.CENTER;
            case TOP_RIGHT, CENTER_RIGHT, BOTTOM_RIGHT -> Alignment.END;
        };
    }

    private static Alignment verticalAlignment(Anchor anchor) {
        return switch (anchor) {
            case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> Alignment.START;
            case CENTER_LEFT, CENTER, CENTER_RIGHT -> Alignment.CENTER;
            case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT -> Alignment.END;
        };
    }

    public final boolean contains(Minecraft client, double mouseX, double mouseY) {
        return contains(client, mouseX, mouseY, 1.0f);
    }

    public final boolean contains(Minecraft client, double mouseX, double mouseY, float globalScale) {
        int screenX = screenX(client, globalScale);
        int screenY = screenY(client, globalScale);
        return mouseX >= screenX && mouseX < screenX + renderedWidth(client, globalScale)
                && mouseY >= screenY && mouseY < screenY + renderedHeight(client, globalScale);
    }

    public final void render(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta) {
        render(client, graphics, tickDelta, 1.0f);
    }

    public final void render(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta, float globalScale) {
        if (!shouldRender(client)) {
            return;
        }
        int contentWidth = contentWidth(client);
        int contentHeight = contentHeight(client);
        float effectiveScale = scale * globalScale;
        int elementWidth = Math.max(1, (int) Math.ceil(contentWidth * scale * globalScale));
        int elementHeight = Math.max(1, (int) Math.ceil(contentHeight * scale * globalScale));
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(
                    screenXForSize(client, elementWidth, globalScale),
                    screenYForSize(client, elementHeight, globalScale)
            );
            graphics.pose().scale(effectiveScale, effectiveScale);
            if (backgroundStyle.value() == BackgroundStyle.SOLID) {
                HudDrawing.solidBackground(this, graphics, contentWidth, contentHeight);
            }

            renderContent(client, graphics, tickDelta);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    protected boolean shouldRender(Minecraft client) {
        return true;
    }

    public final int styledColor(int color) {
        int tintColor = tint.value();
        int alpha = Math.round(((color >>> 24) & 0xFF)
                * (opacity.value().floatValue())
                * (((tintColor >>> 24) & 0xFF) / 255.0f));
        int red = (((color >>> 16) & 0xFF) * ((tintColor >>> 16) & 0xFF) + 127) / 255;
        int green = (((color >>> 8) & 0xFF) * ((tintColor >>> 8) & 0xFF) + 127) / 255;
        int blue = ((color & 0xFF) * (tintColor & 0xFF) + 127) / 255;
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    public final int themeAwareColor(ColorSetting setting) {
        return setting.value().equals(setting.defaultValue()) ? UiTheme.ACCENT : setting.value();
    }

    public final int styledBackgroundColor() {
        int color = styledColor(backgroundColor.value());
        int alpha = Math.round(((color >>> 24) & 0xFF) * (float) backgroundOpacity());
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    public final int styledTextColor(int color) {
        int base = textColor.value();
        int alpha = ((color >>> 24) & 0xFF) * ((base >>> 24) & 0xFF) / 255;
        int red = ((color >>> 16) & 0xFF) * ((base >>> 16) & 0xFF) / 255;
        int green = ((color >>> 8) & 0xFF) * ((base >>> 8) & 0xFF) / 255;
        int blue = (color & 0xFF) * (base & 0xFF) / 255;
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    public final FormattedCharSequence formattedText(String text) {
        Map<String, FormattedCharSequence> cache = switch (fontStyle.value()) {
            case UNIFORM -> uniformTextCache;
            case INTER -> interTextCache;
            case DEFAULT -> defaultTextCache;
        };
        return cache.computeIfAbsent(text, value -> Component.literal(value)
                .withStyle(style -> style.withFont(fontDescription()))
                .getVisualOrderText());
    }

    public final Component styledComponent(Component component) {
        return component.copy().withStyle(style -> style.withFont(fontDescription()));
    }

    private FontDescription fontDescription() {
        return switch (fontStyle.value()) {
            case UNIFORM -> UNIFORM_FONT_DESCRIPTION;
            case INTER -> HTR_FONT_DESCRIPTION;
            case DEFAULT -> DEFAULT_FONT_DESCRIPTION;
        };
    }

    private static Map<String, FormattedCharSequence> createTextCache() {
        return new LinkedHashMap<>(TEXT_CACHE_SIZE, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, FormattedCharSequence> eldest) {
                return size() > TEXT_CACHE_SIZE;
            }
        };
    }

    public enum Anchor {
        TOP_LEFT,
        TOP_CENTER,
        TOP_RIGHT,
        CENTER_LEFT,
        CENTER,
        CENTER_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_CENTER,
        BOTTOM_RIGHT
    }

    private enum Alignment {
        START,
        CENTER,
        END
    }

    public enum BackgroundStyle {
        MODULE_DEFAULT,
        NONE,
        SOLID
    }

    public enum FontStyle {
        DEFAULT,
        UNIFORM,
        INTER
    }

    protected abstract int contentWidth(Minecraft client);

    protected abstract int contentHeight(Minecraft client);

    protected abstract void renderContent(Minecraft client, GuiGraphicsExtractor graphics, float tickDelta);
}
