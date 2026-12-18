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

    static void close() {
    }

    /** 旧版不画候选面板（原版自己画），保持一致就不叠加。 */
    static void renderAt(net.minecraft.client.gui.GuiGraphics g, int screenWidth, int x, int y, int w, int h, Minecraft mc) {
    }

    /** 26.x 用 SDL 句柄判断正在组字；旧版用是否有候选近似。 */
    static boolean isComposing(long hwnd) {
        return hasCandidates();
    }
}