package com.xiaolizi.companion;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 26.2 仍使用 GLFW 窗口，26.3 的 SDL 文本输入区域接口不可用。
 * 这里只保留聊天输入框定位和 Win32 句柄转换，候选窗位置交给原版处理。
 */
final class ImeFix {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("xiaolizi-companion");
    private static Field chatInputField;

    private ImeFix() {
    }

    static void apply(ChatScreen screen) {
        try {
            Minecraft mc = Minecraft.getInstance();
            Window window = mc.getWindow();
            if (window == null || window.getWindow() == 0L) return;
            EditBox box = inputOf(screen);
            if (box == null || !box.isFocused()) return;
            LOG.debug("[xl-ime] chat input at {},{}", box.getX(), box.getY());
        } catch (Throwable ignored) {
        }
    }

    /** GLFW 的窗口句柄是 GLFWwindow*，转成 IMM32 需要的 Win32 HWND。 */
    static long hwnd(Window window) {
        try {
            long glfwWindow = window.getWindow();
            if (glfwWindow == 0L) return 0L;
            Class<?> nativeWin32 = Class.forName("org.lwjgl.glfw.GLFWNativeWin32");
            Method getWin32Window = nativeWin32.getMethod("glfwGetWin32Window", long.class);
            return (long) getWin32Window.invoke(null, glfwWindow);
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    static EditBox inputOf(ChatScreen screen) {
        try {
            if (chatInputField == null) {
                chatInputField = ChatScreen.class.getDeclaredField("input");
                chatInputField.setAccessible(true);
            }
            Object value = chatInputField.get(screen);
            return value instanceof EditBox box ? box : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
