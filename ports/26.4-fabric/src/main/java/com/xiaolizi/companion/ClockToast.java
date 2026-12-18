package com.xiaolizi.companion;

import net.minecraft.core.Holder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;

/**
 * 闹钟 / 计时器到点的右下角提示卡。
 *
 * <p>到点以前走的是原版 title + 聊天栏，界面开着或切到别的屏就看不见了，
 * 这里补一张常驻右下角的毛玻璃小卡：先淡入、停 7 秒、再淡出，期间不抢焦点、
 * 不吞点击，鼠标该点哪还点哪。位置贴着右下角，但会给音乐歌名卡让出空间——
 * 音乐卡在上面时卡片自动抬到它头顶，没放歌时落在经验条上方，两块永远不重叠。</p>
 *
 * <p>到点铃声也是一段短旋律：五声由低到高的钟琴音，隔 180ms 一个，
 * 在客户端 tick 里排队播，卡顿或切界面都不会漏播、也不会一声闷响就结束。</p>
 */
public final class ClockToast {


    private static final long HOLD_MS = 7000L;
    private static final long FADE_IN_MS = 220L;
    private static final long FADE_OUT_MS = 500L;
    private static final long NOTE_GAP_MS = 180L;

    /** 闹钟：钟琴 + 铜钟，提醒感更硬；计时器：清亮的钟琴上行。 */
    private static final float[] ALARM_PITCH = {1.0f, 1.2f, 1.45f, 1.7f, 1.95f};
    private static final float[] TIMER_PITCH = {1.1f, 1.35f, 1.6f, 1.85f, 2.0f};

    private static final ArrayDeque<Long> SCHEDULE = new ArrayDeque<>();
    private static float[] melody = TIMER_PITCH;
    private static int melodyIndex;
    private static long lastPlayAt;

    private static String kind = "";
    private static String stamp = "";
    private static long shownAt;
    private static boolean showing;
    private static long lastDrawNano;

    private ClockToast() {
    }

    /** 弹出卡片；kind 只在内部用来选配色，真正显示的文字都过语言文件。 */
    public static void show(String kindKey, String timeText) {
        kind = kindKey == null ? "" : kindKey;
        stamp = timeText == null ? "" : timeText;
        shownAt = System.currentTimeMillis();
        showing = true;
    }

    public static boolean showing() {
        return showing;
    }

    /** 到点铃声：五连音排队播，tick 里按时间点逐个放。 */
    public static void chime(boolean alarm) {
        melody = alarm ? ALARM_PITCH : TIMER_PITCH;
        melodyIndex = 0;
        SCHEDULE.clear();
        long now = System.currentTimeMillis();
        for (int i = 0; i < melody.length; i++) {
            SCHEDULE.add(now + i * NOTE_GAP_MS);
        }
    }

    /** 每个客户端 tick 调一次：该响的补上，卡片过期的收掉。 */
    public static void tick(Minecraft mc) {
        if (mc == null) return;
        long now = System.currentTimeMillis();
        while (!SCHEDULE.isEmpty() && SCHEDULE.peekFirst() <= now) {
            SCHEDULE.pollFirst();
            float pitch = melody[Math.min(melodyIndex, melody.length - 1)];
            melodyIndex++;
            try {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME, pitch, 1f));
                if (melodyIndex == 1) {
                    // 第一声再垫一记铜钟，安静环境下也能听清
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(net.minecraft.core.Holder.direct(SoundEvents.BELL_BLOCK), pitch * 0.9f, 1f));
                }
            } catch (Throwable ignored) {
            }
            lastPlayAt = now;
        }
        if (showing && now - shownAt > HOLD_MS) {
            showing = false;
        }
    }

    public static void render(GuiGraphicsExtractor g, Minecraft mc) {
        if (!showing || mc == null) return;
        long now = System.currentTimeMillis();
        // 同一帧可能被 HUD 与界面两条渲染路径各调一次，别重复叠画
        long nano = System.nanoTime();
        if (nano - lastDrawNano < 2_000_000L) return;
        lastDrawNano = nano;

        long age = now - shownAt;
        float a = 1f;
        if (age < FADE_IN_MS) {
            a = ease(age / (float) FADE_IN_MS);
        } else if (age > HOLD_MS - FADE_OUT_MS) {
            a = ease(Math.max(0f, (HOLD_MS - age) / (float) FADE_OUT_MS));
        }
        if (a <= 0.02f) return;

        Font font = mc.font;
        int accent = LauncherInfo.accentColor();
        String head = (kind.equals("alarm") ? I18n.tr("闹钟") : I18n.tr("计时器"));
        if (!stamp.isEmpty()) head = head + " " + stamp;
        String bigText = I18n.tr("时间到");

        int headW = font.width(head);
        int bigW = Math.round(font.width(bigText) * 1.6f);
        int w = Math.min(236, Math.max(132, Math.max(headW, bigW) + 30));
        int h = 46;

        int right = g.guiWidth() - 6;
        int musicTop = MusicHud.cornerTop();
        int bottom = musicTop > 0 ? musicTop - 8 : g.guiHeight() - 46;
        int y = bottom - h;
        if (y < 6) y = 6;
        int x = right - w;
        if (x < 6) {
            x = 6;
            w = Math.min(w, right - x);
        }

        int ink = Theme.ink();
        int soft = Theme.inkSoft();
        int fill = Paint.withAlpha(Theme.pick(0x0F1512, 0xEEF4F0), (int) (Theme.mixAlpha(196, 214) * a));
        int line = Paint.withAlpha(accent, (int) (210 * a));

        Paint.shadow(g, x, y, w, h, 9, (int) (70 * a));
        Paint.roundRect(g, x, y, w, h, 9, fill);
        Paint.roundRect(g, x, y, w, h, 9, (int) (28 * a) << 24 | 0x00FFFFFF);
        Paint.stroke(g, x, y, w, h, 9, line);
        // 左侧一道竖条：和 HUD、卡片同一套视觉语言
        Paint.roundRect(g, x + 7, y + 8, 3, h - 16, 2, Paint.withAlpha(accent, (int) (240 * a)));

        int tx = x + 16;
        g.text(font, Glass.fit(font, head, w - 22), tx, y + 8, Paint.withAlpha(soft, (int) (242 * a)), true);

        var pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) tx, (float) (y + 20));
        pose.scale(1.6f, 1.6f);
        g.text(font, Glass.fit(font, bigText, (int) ((w - 22) / 1.6f)), 0, 0,
                Paint.withAlpha(kind.equals("alarm") ? accent : ink, (int) (252 * a)), true);
        pose.popMatrix();
    }

    private static float ease(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        return t * t * (3f - 2f * t);
    }
}

