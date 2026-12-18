package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * 界面自检：设置环境变量 {@code XL_SELFTEST=1} 启动时，在标题屏把所有模块界面各构造一遍，
 * 只验证构造函数不抛异常（不切换界面、不触发外部进程），结果打到日志。
 *
 * <p>用于在没有人工点击的情况下确认 1.21.x 端口的界面类能在运行时正常实例化。</p>
 */
public final class SelfTest {

    /** 跳过会拉起外部进程或被自检排除的界面。 */
    private static final String[] SCREENS = {
            "ToolboxScreen",
            "ReplayScreen",
            "GlobalDmScreen",
            "PrivateMessageScreen",
            "DownloaderScreen",
            "BlinkEditorScreen",
            "ChatLogScreen",
            "ClockScreen",
            "SequencerScreen",
            "LyricsScreen",
            "OnlineMusicScreen",
            "CompanionSettingsScreen",
            "AiSettingsScreen",
            "XiaoliziMapScreen",
            "XlWinScreen",
    };

    private static boolean done;

    private SelfTest() {
    }

    public static void tick() {
        if (done) return;
        String flag = System.getenv("XL_SELFTEST");
        if (flag == null || !flag.equals("1")) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) return;
        done = true;
        int ok = 0;
        int fail = 0;
        for (String name : SCREENS) {
            String fqcn = "com.xiaolizi.companion." + name;
            try {
                Class<?> type = Class.forName(fqcn);
                if (name.equals("XlWinScreen")) {
                    XlWinScreen win = new XlWinScreen(false, null);
                    System.out.println("[xl-selftest] OK   XlWinScreen title=" + win.getTitle().getString());
                    ok++;
                    continue;
                }
                java.lang.reflect.Constructor<?> target = null;
                for (java.lang.reflect.Constructor<?> c : type.getDeclaredConstructors()) {
                    int n = c.getParameterCount();
                    if (n == 0 || (n == 1 && Screen.class.isAssignableFrom(c.getParameterTypes()[0]))) {
                        target = c;
                        break;
                    }
                }
                if (target == null) throw new IllegalStateException("没有可用的构造函数");
                target.setAccessible(true);
                Screen screen = (Screen) (target.getParameterCount() == 0
                        ? target.newInstance()
                        : target.newInstance((Object) null));
                System.out.println("[xl-selftest] OK   " + name + " title=" + screen.getTitle().getString());
                ok++;
            } catch (Throwable t) {
                Throwable cause = t.getCause() != null ? t.getCause() : t;
                System.out.println("[xl-selftest] FAIL " + name + " -> " + cause);
                fail++;
            }
        }
        System.out.println("[xl-selftest] 完成：通过 " + ok + "，失败 " + fail);
    }
}
