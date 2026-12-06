package com.tanlauncher.tansclient.modules.visual;


import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.setting.EnumSetting;
import com.tanlauncher.tansclient.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class CursorScrollModule extends Module {
    private static CursorScrollModule instance;
    private final EnumSetting<CursorStyle> cursorStyle = addSetting(new EnumSetting<>(
            "cursor-style",
            "Cursor style",
            "Choose the HTR cursor drawn while a menu is open.",
            CursorStyle.class,
            CursorStyle.ARROW
    ));
    private final NumberSetting scrollMultiplier = addSetting(new NumberSetting(
            "scroll-multiplier",
            "Scroll speed",
            "Multiplies wheel movement in HTR menus and game lists.",
            1.0,
            1.0,
            4.0,
            1.0
    ));

    public CursorScrollModule() {
        super("cursor-scroll", "Custom Cursor & Scroll",
                "Draws an HTR cursor over menus and adjusts wheel scrolling in HTR lists.",
                ModuleCategory.VISUAL, false, false, false);
        instance = this;
    }

    public static CursorScrollModule instance() {
        return instance;
    }

    public CursorStyle cursorStyle() {
        return cursorStyle.value();
    }

    public int scrollSteps(double amount) {
        return Math.max(1, (int) Math.ceil(Math.abs(amount) * scrollMultiplier.value()));
    }

    public double scrollMultiplier() {
        return scrollMultiplier.value();
    }

    public void tick(Minecraft client) {
        long window = client.getWindow().handle();
        if (MinecraftScreenAdapter.getScreen(client) == null
                && GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE
                && !client.mouseHandler.isMouseGrabbed()) {
            client.mouseHandler.grabMouse();
        }
        int desiredMode = isEnabled() && MinecraftScreenAdapter.getScreen(client) != null
                ? GLFW.GLFW_CURSOR_HIDDEN
                : client.mouseHandler.isMouseGrabbed()
                        ? GLFW.GLFW_CURSOR_DISABLED
                        : GLFW.GLFW_CURSOR_NORMAL;
        if (GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR) != desiredMode) {
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, desiredMode);
        }
    }

    public static void enforceGameMouse(Minecraft client) {
        if (MinecraftScreenAdapter.getScreen(client) != null) {
            return;
        }
        long window = client.getWindow().handle();
        if (GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE
                && !client.mouseHandler.isMouseGrabbed()) {
            client.mouseHandler.grabMouse();
        }
    }

    @Override
    protected void onDisable() {
        Minecraft client = Minecraft.getInstance();
        enforceGameMouse(client);
        int desiredMode = client.mouseHandler.isMouseGrabbed()
                ? GLFW.GLFW_CURSOR_DISABLED
                : GLFW.GLFW_CURSOR_NORMAL;
        GLFW.glfwSetInputMode(client.getWindow().handle(), GLFW.GLFW_CURSOR, desiredMode);
    }

    public enum CursorStyle {
        ARROW,
        CROSSHAIR,
        DOT
    }
}
