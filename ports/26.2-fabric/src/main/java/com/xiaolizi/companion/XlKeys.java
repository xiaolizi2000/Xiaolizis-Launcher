package com.xiaolizi.companion;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/**
 * 旧版（26.1 / 26.2）的按键查询适配。
 *
 * <p>26.3 的 {@code InputConstants.isKeyDown(int)} 只要键码；26.1 / 26.2 必须多传一个窗口对象。
 * 这里统一收口，GUI 里判断 Ctrl / Shift / Alt 之类的写法不用到处改。</p>
 */
final class XlKeys {

    private XlKeys() {
    }

    static boolean down(int key) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) return false;
        return InputConstants.isKeyDown(mc.getWindow(), key);
    }
}
