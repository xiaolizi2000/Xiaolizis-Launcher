package com.xiaolizi.companion;

/**
 * 鼠标键位：1.21.1 仍沿用 GLFW 的 0 起算（左 0、右 1、中 2）。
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
        return button == RIGHT;
    }

    /** 26.x 事件版。 */
    public static boolean isLeft(net.minecraft.client.input.MouseButtonEvent event) {
        return event.button() == 0;
    }

    public static boolean ctrlHeld() {
        return net.minecraft.client.gui.screens.Screen.hasControlDown();
    }

    public static boolean shiftHeld() {
        return net.minecraft.client.gui.screens.Screen.hasShiftDown();
    }

    public static boolean shiftHeldEv(net.minecraft.client.input.MouseButtonEvent event) {
        return (event.modifiers() & 1) != 0;
    }
}