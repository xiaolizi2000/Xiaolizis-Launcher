package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;

/**
 * 运行期界面翻译。
 *
 * <p>模组历史界面是直接用中文字符串画的。现在把这些中文原文当作“注册值”的键：
 * 每条键和它的各国译文都写进 {@code assets/xiaolizicompanion/lang/<语言>.json}，
 * 运行时交给原版 {@link Component#translatable(String)} 解析。这样
 * “选项 → 语言”切换语言后，所有界面会跟着原版语言一起变，不再依赖模组自己的语言配置。</p>
 *
 * <p>中文原文只是键，不会硬编码“key.xxx”这样的名字；语言文件里同时保留了
 * 物品、按键、配置项用的传统键。查不到的文本原样返回，不会出现空字符串。</p>
 */
public final class I18n {

    public static final String AUTO = "auto";
    public static final String ZH_CN = "zh_cn";
    public static final String EN_US = "en_us";

    private static String lastLogged;

    /** 每种语言一张缓存，避免每帧重复构造 TranslatableComponent；语言切换后仍按新语言查表。 */
    private static final java.util.Map<String, java.util.Map<String, String>> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    /** 绘制歌曲名、玩家名、文件名这类“内容”时临时关闭翻译，避免把《晴天》画成 Sunny day。 */
    private static final ThreadLocal<Boolean> RAW = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static final java.util.regex.Pattern P_LINE = java.util.regex.Pattern.compile("^第 (\\d+) 格$");
    private static final java.util.regex.Pattern P_NUM = java.util.regex.Pattern.compile("^([0-9]+(?:\\.[0-9]+)?) (格|块|首|项|个|件|分|条|次|点|种|组|档|秒|倍|区块)$");

    private I18n() {
    }

    /** 当前界面语言，始终跟随原版“选项 → 语言”；不再读取模组配置。 */
    public static String code() {
        String c;
        try {
            Minecraft mc = Minecraft.getInstance();
            String game = mc == null ? "" : mc.getLanguageManager().getSelected();
            c = gameCode(game);
        } catch (Throwable ignored) {
            c = EN_US;
        }
        if (!c.equals(lastLogged)) {
            lastLogged = c;
            CACHE.clear();
            System.out.println("[xl-i18n] active " + c + " (vanilla language)");
        }
        return c;
    }

    /** 兼容旧调用：以前返回模组配置里的语言，现在统一返回原版语言。 */
    public static String rawCode() {
        return code();
    }

    /** 设置页“语言”一项显示的当前值。 */
    public static String langName() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                var info = mc.getLanguageManager().getLanguage(code());
                if (info != null) return info.toComponent().getString();
            }
        } catch (Throwable ignored) {
        }
        return code();
    }

    /** 旧设置页的循环入口；语言已交给原版界面，这里保留空实现避免旧代码报错。 */
    public static void cycle() {
    }

    /** 动态内容（歌名、歌手、输入框里的歌名）绘制期间关掉自动翻译。 */
    public static void raw(boolean on) {
        RAW.set(on);
    }

    public static String tr(String s) {
        if (s == null || s.isEmpty() || s.length() > 500) return s;
        if (RAW.get()) return s;
        String c = code();
        java.util.regex.Matcher m = P_LINE.matcher(s);
        if (m.matches()) return fmt(c, "第 %s 格", m.group(1));
        m = P_NUM.matcher(s);
        if (m.matches()) return fmt(c, "%s " + m.group(2), m.group(1));
        java.util.Map<String, String> table = CACHE.computeIfAbsent(c, k -> new java.util.concurrent.ConcurrentHashMap<>());
        String cached = table.get(s);
        if (cached != null) return cached;
        String out = s;
        try {
            String hit = Component.translatable(s).getString();
            if (hit != null && !hit.isEmpty()) out = hit;
        } catch (Throwable ignored) {
        }
        table.put(s, out);
        return out;
    }


    /** 带变量的短句，交给原版翻译表按当前语言解析。 */
    public static String fmt(String c, String key, String value) {
        try {
            return Component.translatable(key, value).getString();
        } catch (Throwable ignored) {
            return key.replace("%s", value);
        }
    }

    /** 只翻纯文本组件；带 siblings / 翻译键的组件原样返回。 */
    public static Component component(Component c) {
        if (c == null) return null;
        if (RAW.get()) return c;
        try {
            if (c.getContents() instanceof PlainTextContents plain) {
                String src = plain.text();
                if (!src.isEmpty()) {
                    return Component.translatable(src).setStyle(c.getStyle());
                }
            }
        } catch (Throwable ignored) {
        }
        return c;
    }

    /** 游戏语言代码归一化：en_gb/fr_ca/es_mx 这类地区变体落到对应主语言。 */
    private static String gameCode(String game) {
        if (game == null || game.isBlank()) return EN_US;
        String g = game.trim().toLowerCase(java.util.Locale.ROOT);
        if (g.startsWith("en_")) return EN_US;
        if ("fr_ca".equals(g)) return "fr_fr";
        if (g.startsWith("es_")) return "es_es";
        if ("zh_hk".equals(g)) return "zh_hk";
        if ("zh_tw".equals(g) || "zh_hant".equals(g)) return "zh_tw";
        if ("zh_cn".equals(g) || "zh_hans".equals(g)) return ZH_CN;
        if (g.startsWith("ko_")) return "ko_kr";
        if (g.startsWith("ja_")) return "ja_jp";
        if (g.startsWith("ru_")) return "ru_ru";
        if (g.startsWith("it_")) return "it_it";
        return g;
    }
}
