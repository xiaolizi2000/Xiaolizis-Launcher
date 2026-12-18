package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * 1.21.11 版：Java 21 下 java.lang.foreign 仍是预览 API，无法在普通游戏进程里安全使用，
 * 因此这一版关闭自绘候选词面板，输入法仍由原版处理。
 */
final class ImeCandidates {

    private ImeCandidates() {
    }

    static void render(GuiGraphics g, ChatScreen screen, Minecraft mc) {
    }

    static boolean click(double mx, double my) {
        return false;
    }

    static boolean hasCandidates() {
        return false;
    }

    static void clear() {
    }

    static void cancelComposition(Minecraft mc) {
    }

    static long detachIme(long hwnd) {
        return 0L;
    }

    static long ensureIme(long hwnd) {
        return 0L;
    }

    static void attachIme(long hwnd, long ctx) {
    }

    /** 地址栏等自绘输入框上方的候选栏：这一版关闭自绘，空实现保持调用方不变。 */
    static void renderAt(com.xiaolizi.companion.compat.GuiGraphicsExtractor g, int screenW,
                         int fieldX, int fieldY, int fieldW, int fieldH, Minecraft mc) {
    }

    /** 是否正在拼写（未上屏）：没有自绘面板时一律当作未拼写。 */
    static boolean isComposing(long hwnd) {
        return false;
    }
    static void close() {
    }
}
