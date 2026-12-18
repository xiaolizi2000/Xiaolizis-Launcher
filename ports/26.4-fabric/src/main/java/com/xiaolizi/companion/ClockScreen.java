package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 闹钟和计时器：一页两卡，左边大字看时间，右边小按钮调，不弹输入框。
 *
 * <p>闹钟走现实时间，按本机时区每天一次；计时器是倒计时，开始后按真实毫秒走，
 * 退出界面、切维度、暂停游戏都不会拖慢。两个都在 HUD 左上角留一行状态，
 * 到点会全屏提醒并响一声。</p>
 */
public final class ClockScreen extends GlassScreen {

    private final Map<String, int[]> hits = new LinkedHashMap<>();

    public ClockScreen(Screen parent) {
        super(Component.literal("闹钟与计时器"), parent);
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().setScreenAndShow(new ClockScreen(parent));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        hits.clear();
        if (width < 320 || height < 240) {
            g.fill(0, 0, width, height, Theme.pick(0xF0081114, 0xFFF4F8F5));
            String title = I18n.tr("闹钟与计时器");
            String hint = I18n.tr("Esc 返回");
            g.text(font, title, (width - font.width(title)) / 2, height / 2 - 12,
                    Theme.ink(), false);
            g.text(font, hint, (width - font.width(hint)) / 2, height / 2 + 6,
                    Theme.inkMuted(), false);
            return;
        }
        drawFrame(g);
        int x = contentX();
        int w = contentW();

        drawHeader(g, "闹钟与计时器", "现实时间 · 每天 · 全屏提醒", null);

        int y = listTop() + 6;
        y = drawAlarmCard(g, x, y, w, mouseX, mouseY);
        y += 10;
        drawTimerCard(g, x, y, w, mouseX, mouseY);

        drawFooter(g, "Esc 返回", "Y");
    }

    private int drawAlarmCard(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        int h = 94;
        boolean on = ClockTools.alarmEnabled();
        Glass.row(g, x, y, w, h, accent(), false, anim());

        g.text(font, I18n.tr("闹钟"), x + 14, y + 10,
            Paint.withAlpha(Theme.ink(), fade()), false);
        g.text(font, I18n.tr("每天"), x + 14 + font.width(I18n.tr("闹钟")) + 10, y + 11,
                Paint.withAlpha(Theme.inkSoft(), fade()), false);

        drawBigTime(g, ClockTools.alarmText(), x + 14, y + 30, on ? accent() : Theme.inkMuted());
        int bw = 40;
        int gap = 5;
        int bx = x + w - (bw * 4 + gap * 3) - 12;
        drawButton(g, "alarmH-", "-1h", bx, y + 32, bw, 16, false, true, mouseX, mouseY);
        drawButton(g, "alarmH+", "+1h", bx + bw + gap, y + 32, bw, 16, false, true, mouseX, mouseY);
        drawButton(g, "alarmM-", "-1m", bx + (bw + gap) * 2, y + 32, bw, 16, false, true, mouseX, mouseY);
        drawButton(g, "alarmM+", "+1m", bx + (bw + gap) * 3, y + 32, bw, 16, false, true, mouseX, mouseY);

        drawButton(g, "alarmToggle", on ? "关闭" : "开启", x + w - 74, y + 7, 62, 18,
                on, true, mouseX, mouseY);
        g.text(font, I18n.tr("每天 · 全屏提醒"), x + 14, y + 70,
                Paint.withAlpha(Theme.inkMuted(), fade()), false);
        return y + h;
    }

    private int drawTimerCard(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        int h = 116;
        boolean running = ClockTools.timerRunning();
        boolean started = ClockTools.timerStarted();
        Glass.row(g, x, y, w, h, accent(), false, anim());

        g.text(font, I18n.tr("计时器"), x + 14, y + 10,
                Paint.withAlpha(Theme.ink(), fade()), false);
        String status = running ? I18n.fmt("剩余 %s", "剩余 %s", ClockTools.timerText())
                : ClockTools.timerRemainingSeconds() <= 0 ? I18n.tr("时间到")
                : started ? I18n.tr("暂停")
                : (ClockTools.timerTotalSeconds() / 60) + " " + I18n.tr("分钟");
        g.text(font, status, x + w - 12 - font.width(status), y + 10,
                Paint.withAlpha(running ? accent() : Theme.inkSoft(), fade()), false);

        drawBigTime(g, ClockTools.timerText(), x + 14, y + 28, running ? accent() : Theme.ink());

        int bw = 40;
        int gap = 5;
        int bx = x + w - (bw * 4 + gap * 3) - 12;
        drawButton(g, "timerM-", "-1m", bx, y + 30, bw, 16, false, !running, mouseX, mouseY);
        drawButton(g, "timerM+", "+1m", bx + bw + gap, y + 30, bw, 16, false, !running, mouseX, mouseY);
        drawButton(g, "timerS-", "-10s", bx + (bw + gap) * 2, y + 30, bw, 16, false, !running, mouseX, mouseY);
        drawButton(g, "timerS+", "+10s", bx + (bw + gap) * 3, y + 30, bw, 16, false, !running, mouseX, mouseY);

        int actionW = 104;
        int resetW = 76;
        int ay = y + 78;
        drawButton(g, "timerToggle", running ? "暂停" : (started ? "继续" : "开始"),
                x + 14, ay, actionW, 22, true, true, mouseX, mouseY);
        drawButton(g, "timerReset", "重置", x + 14 + actionW + 8, ay, resetW, 22,
                false, true, mouseX, mouseY);
        String hint = running ? "倒计时进行中 · 可暂停" : "倒计时 · 到点全屏提醒";
        hint = Glass.fit(font, I18n.tr(hint), Math.max(20, w - 28));
        g.text(font, hint, x + 14, y + h - 13,
                Paint.withAlpha(Theme.inkMuted(), fade()), false);
        return y + h;
    }

    private void drawBigTime(GuiGraphicsExtractor g, String text, int x, int y, int color) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate((float) x, (float) y);
        pose.scale(2.0f, 2.0f);
        g.text(font, text, 0, 0, Paint.withAlpha(color, fade()), false);
        pose.popMatrix();
    }

    private void drawButton(GuiGraphicsExtractor g, String id, String label, int x, int y, int w, int h,
                            boolean primary, boolean enabled, int mouseX, int mouseY) {
        String text = I18n.tr(label);
        boolean hover = enabled && mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        int fill;
        int edge;
        int ink;
        if (primary) {
            fill = Paint.withAlpha(accent(), (int) ((hover ? 220 : 170) * anim()));
            edge = Paint.withAlpha(accent(), (int) (245 * anim()));
            ink = 0xFFFFFFFF;
        } else {
            fill = Paint.withAlpha(Theme.pick(0xFFFFFF, 0x17211D),
                    (int) ((hover ? 26 : 14) * anim()));
            edge = Paint.withAlpha(hover ? accent() : Theme.line(), (int) ((hover ? 130 : 55) * anim()));
            ink = Paint.withAlpha(enabled ? Theme.ink() : Theme.inkMuted(), fade());
        }
        if (!enabled) {
            fill = Paint.withAlpha(Theme.pick(0xFFFFFF, 0x17211D), (int) (6 * anim()));
            edge = Paint.withAlpha(Theme.line(), (int) (30 * anim()));
        }
        Paint.roundRect(g, x, y, w, h, 7, fill);
        Paint.stroke(g, x, y, w, h, 7, edge);
        g.text(font, text, x + (w - font.width(text)) / 2, y + (h - 8) / 2,
                primary ? Paint.withAlpha(ink, fade()) : ink, false);
        if (enabled) hits.put(id, new int[]{x, y, w, h});
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        InputFeedback.screenClick(event);
        if (Clicks.isLeft(event)) {
            int mx = (int) event.x();
            int my = (int) event.y();
            for (Map.Entry<String, int[]> e : hits.entrySet()) {
                int[] r = e.getValue();
                if (mx >= r[0] && mx <= r[0] + r[2] && my >= r[1] && my <= r[1] + r[3]) {
                    click(e.getKey());
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void click(String id) {
        switch (id) {
            case "alarmH-" -> ClockTools.addAlarmHours(-1);
            case "alarmH+" -> ClockTools.addAlarmHours(1);
            case "alarmM-" -> ClockTools.addAlarmMinutes(-1);
            case "alarmM+" -> ClockTools.addAlarmMinutes(1);
            case "alarmToggle" -> ClockTools.toggleAlarm();
            case "timerM-" -> ClockTools.addTimerSeconds(-60);
            case "timerM+" -> ClockTools.addTimerSeconds(60);
            case "timerS-" -> ClockTools.addTimerSeconds(-10);
            case "timerS+" -> ClockTools.addTimerSeconds(10);
            case "timerToggle" -> ClockTools.toggleTimer();
            case "timerReset" -> ClockTools.resetTimer();
            default -> {
            }
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) {
            onClose();
            return true;
        }
        if (event.key() == 257) {
            ClockTools.toggleTimer();
            return true;
        }
        return super.keyPressed(event);
    }
}
