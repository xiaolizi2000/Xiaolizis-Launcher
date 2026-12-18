package com.xiaolizi.companion;

import com.xiaolizi.companion.compat.MouseButtonEvent;

/**
 * 鼠标键位：1.21.1 仍沿用 GLFW 的 0 起算（左 0、右 1、中 2）。
 *
 * <p>26.x 的事件对象在 1.21.1 由 {@link CompatScreen} 包装出来，键位保持 GLFW 原值，
 * 所以这里的判断和老的 {@code button == 0} 完全一致。</p>
 */
public final class Clicks {

    public static final int LEFT = 0;
    public static final int MIDDLE = 2;
    public static final int RIGHT = 1;

    private Clicks() {
    }

    public static boolean isLeft(int button) {
        return button == LEFT;
    }

    public static boolean isRight(int button) {
        return button == RIGHT || button == MIDDLE;
    }

    public static boolean isLeft(MouseButtonEvent event) {
        return event != null && isLeft(event.button());
    }

    public static boolean isRight(MouseButtonEvent event) {
        return event != null && isRight(event.button());
    }

    /** 左右 Shift 是否按住。 */
    public static boolean shiftHeld() {
        long win = net.minecraft.client.Minecraft.getInstance().getWindow().getWindow();
        return org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    public static boolean ctrlHeld() {
        long win = net.minecraft.client.Minecraft.getInstance().getWindow().getWindow();
        return org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }
}