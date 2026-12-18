package com.xiaolizi.companion;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import net.minecraft.client.Minecraft;

/**
 * 无人工点击的界面自检：设环境变量 {@code XL_SELFTEST=1} 后，标题屏第一帧把全部界面
 * 反射构造一遍。任何一个界面构造函数抛异常都会在日志里留下 FAIL，用来代替手动点进每个页面。
 */
public final class SelfTest120 {

    private static final String[] SCREENS = {
            "AiSettingsScreen", "ClockScreen", "CompanionScreen", "CompanionSettingsScreen",
            "DiagnosticsScreen", "DownloaderScreen", "ExpeditionScreen", "PracticalToolsScreen",
            "PrivateMessageScreen", "ReplayPathScreen", "StrongholdScreen", "ToolboxScreen",
            "UltimateCustomScreen", "BlinkEditorScreen", "ChatLogScreen", "ChromeBrowserScreen",
            "CommandBookScreen", "FileBrowserScreen", "GlobalDmScreen", "InventorySearchScreen",
            "LanScreen", "LiteBrowserScreen", "LyricsScreen", "MaterialLedgerScreen",
            "OnlineMusicScreen", "ReplayScreen", "SalvageScreen", "StudioScreen",
            "WaypointScreen", "XiaoliziMapScreen", "XlWinScreen"
    };

    private static boolean done;

    private SelfTest120() {
    }

    public static void tick(Minecraft mc) {
        if (done) return;
        if (!"1".equals(System.getenv("XL_SELFTEST"))) return;
        if (mc == null || mc.level != null) return;
        if (!(mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen)) return;
        done = true;

        int ok = 0;
        int fail = 0;
        for (String name : SCREENS) {
            try {
                Class<?> c = Class.forName("com.xiaolizi.companion." + name);
                if (c.isInterface() || Modifier.isAbstract(c.getModifiers())) continue;
                Object inst;
                try {
                    Constructor<?> k = c.getDeclaredConstructor(net.minecraft.client.gui.screens.Screen.class);
                    k.setAccessible(true);
                    inst = k.newInstance(mc.screen);
                } catch (NoSuchMethodException e) {
                    inst = constructAny(c);
                }
                ok++;
                System.out.println("[xl-selftest] OK   " + name + " -> " + inst.getClass().getSimpleName());
            } catch (Throwable t) {
                Throwable cause = t.getCause() != null ? t.getCause() : t;
                fail++;
                System.out.println("[xl-selftest] FAIL " + name + ": " + cause);
            }
        }
        System.out.println("[xl-selftest] 结果 " + ok + " 通过 / " + fail + " 失败");
        checkModuleDock(mc);
    }

    /** 模块坞第一个真入口的端到端验证：按 ModuleDock 自己的格子算法点「在线音乐」。 */
    private static void checkModuleDock(Minecraft mc) {
        try {
            net.minecraft.client.gui.screens.TitleScreen title =
                    (net.minecraft.client.gui.screens.TitleScreen) mc.screen;
            int w = Math.max(320, mc.getWindow().getGuiScaledWidth());
            int h = Math.max(240, mc.getWindow().getGuiScaledHeight());
            title.width = w;
            title.height = h;
            int cols = Math.max(1, Math.min(16, (w - 16 - 7) / 17));
            int rows = (16 + cols - 1) / cols;
            int shelfW = cols * 17 + 7;
            int shelfH = rows * 17 + 6;
            int left = Math.max(8, w - shelfW - 8);
            int top = Math.max(8, h - shelfH - 8);
            // 5=设置，8=在线音乐
            for (int idx : new int[]{5, 8}) {
                int cx = left + 6 + (idx % cols) * 17 + 8;
                int cy = top + 4 + (idx / cols) * 17 + 8;
                boolean hit = ModuleDock.click(title, cx, cy);
                Class<?> want = idx == 5 ? CompanionSettingsScreen.class : OnlineMusicScreen.class;
                boolean opened = want.isInstance(mc.screen);
                mc.setScreen(title);
                System.out.println("[xl-selftest] 模块坞 " + (idx == 5 ? "设置" : "在线音乐")
                        + " hit=" + hit + " 界面=" + (opened ? want.getSimpleName() : String.valueOf(mc.screen)));
            }
        } catch (Throwable t) {
            System.out.println("[xl-selftest] 模块坞 入口测试异常: " + t);
        }
    }

    /** 没有 (Screen) 构造的界面，拿任意一个构造试，参数用空值填。 */
    private static Object constructAny(Class<?> c) throws Exception {
        for (Constructor<?> k : c.getDeclaredConstructors()) {
            try {
                k.setAccessible(true);
                Class<?>[] pt = k.getParameterTypes();
                Object[] args = new Object[pt.length];
                for (int i = 0; i < pt.length; i++) {
                    if (pt[i] == int.class) args[i] = 0;
                    else if (pt[i] == boolean.class) args[i] = false;
                    else if (pt[i] == double.class) args[i] = 0.0;
                    else if (pt[i] == float.class) args[i] = 0f;
                    else if (pt[i] == long.class) args[i] = 0L;
                    else if (pt[i] == String.class) args[i] = "";
                    else args[i] = null;
                }
                return k.newInstance(args);
            } catch (Throwable ignore) {
                // 换下一个构造
            }
        }
        throw new NoSuchMethodException(c.getSimpleName() + " 的所有构造都无法调用");
    }
}
