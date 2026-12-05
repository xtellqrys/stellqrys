package com.tanlauncher.tansclient.util;

import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class ClientInputState {
    public enum Input {
        W,
        A,
        S,
        D,
        SPACE,
        LEFT_MOUSE,
        RIGHT_MOUSE,
        SHIFT,
        CTRL
    }

    private final CpsCounter leftClicks = new CpsCounter();
    private final CpsCounter rightClicks = new CpsCounter();
    private final boolean[] down = new boolean[Input.values().length];
    private final long[] lastPressedAt = new long[Input.values().length];

    public void tick(Minecraft client) {
        long window = client.getWindow().handle();
        long now = System.currentTimeMillis();
        update(Input.W, client.options.keyUp.isDown(), now);
        update(Input.A, client.options.keyLeft.isDown(), now);
        update(Input.S, client.options.keyDown.isDown(), now);
        update(Input.D, client.options.keyRight.isDown(), now);
        update(Input.SPACE, client.options.keyJump.isDown(), now);
        update(Input.LEFT_MOUSE, GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_1) == GLFW.GLFW_PRESS, now);
        update(Input.RIGHT_MOUSE, GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_2) == GLFW.GLFW_PRESS, now);
        update(Input.SHIFT, client.options.keyShift.isDown(), now);
        update(Input.CTRL, client.options.keySprint.isDown(), now);
    }

    public boolean isDown(Input input) {
        return down[input.ordinal()];
    }

    public long lastPressedAt(Input input) {
        return lastPressedAt[input.ordinal()];
    }

    public int leftCps() {
        return leftClicks.count(System.currentTimeMillis());
    }

    public int rightCps() {
        return rightClicks.count(System.currentTimeMillis());
    }

    private void update(Input input, boolean current, long now) {
        int index = input.ordinal();
        if (current && !down[index]) {
            lastPressedAt[index] = now;
            if (input == Input.LEFT_MOUSE) {
                leftClicks.recordClick(now);
            } else if (input == Input.RIGHT_MOUSE) {
                rightClicks.recordClick(now);
            }
        }
        down[index] = current;
    }
}
