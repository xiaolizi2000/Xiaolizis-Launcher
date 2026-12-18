package com.xiaolizi.companion;

import net.minecraft.client.input.MouseButtonEvent;

/**
 * 鼠标键位：26.3 的 GuiEventListener 事件把键位改成 1 起算（左 1、中 2、右 3），
 * 老版本那套 {@code button == 0} 判断在新事件上永远不成立 —— 界面就整体点不动了。
 */
public final class Clicks {

    public static final int LEFT = 1;
    public static final int MIDDLE = 2;
    public static final int RIGHT = 3;

    private Clicks() {
    }

    /** 左 Ctrl 是否按住：旧端口直接问 GLFW。 */
    /** 左右 Shift 是否按住。 */
    public static boolean shiftHeld() {
        long win = net.minecraft.client.Minecraft.getInstance().getWindow().handle();
        return org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    public static boolean ctrlHeld() {
        long win = net.minecraft.client.Minecraft.getInstance().getWindow().handle();
        return org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    public static boolean isLeft(MouseButtonEvent event) {
        return event != null && event.button() == LEFT;
    }

    public static boolean isRight(MouseButtonEvent event) {
        // 26.3 把 GLFW 的键位整体加了 1，但中键/右键谁在前面各家说法不一：
        // 两个都当右键收下，中键顶多提前弹一次菜单，不会误操作。
        return event != null && (event.button() == 2 || event.button() == 3);
    }
}
