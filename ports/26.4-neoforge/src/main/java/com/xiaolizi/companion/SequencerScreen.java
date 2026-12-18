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
 * 音序器界面：左边通道机架，右边步进格子，顶上一排走带按钮。
 *
 * <p>照 FL Studio 的通道机架做的：每行一个音色，横向是 16 / 32 个步，
 * 点格子点亮，按住拖动可以连刷一片；每行能静音、能 ±半音移调。
 * 播放指针跟着实际播放走，所以看到的高亮就是耳朵听到的那一步。</p>
 */
public final class SequencerScreen extends GlassScreen {

    private final Map<String, int[]> hits = new LinkedHashMap<>();

    /** 网格几何：每帧重算，点击时复用。 */
    private int gridX;
    private int gridY;
    private int cellW;
    private int cellH;
    private int rows;
    private int steps;

    /** 拖动刷格子时记住第一次点出来的状态。 */
    private boolean painting;
    private boolean paintValue;

    public SequencerScreen(Screen parent) {
        super(Component.literal("音序器"), parent);
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().setScreenAndShow(new SequencerScreen(parent));
    }

    /** 音序器比别的页面宽：16 步铺开需要横向空间。 */
    @Override
    protected int panelW() {
        int want = Math.min(this.width - MARGIN * 2, 760);
        return Math.max(1, Math.min(want, this.width - MARGIN * 2));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
        hits.clear();
        if (width < 420 || height < 260) {
            g.fill(0, 0, width, height, Theme.pick(0xF0081114, 0xFFF4F8F5));
            String title = I18n.tr("音序器");
            String hint = I18n.tr("窗口太小，放大后再打开");
            g.text(font, title, (width - font.width(title)) / 2, height / 2 - 12, Theme.ink(), false);
            g.text(font, hint, (width - font.width(hint)) / 2, height / 2 + 6, Theme.inkMuted(), false);
            return;
        }

        drawFrame(g);
        int x = contentX();
        int w = contentW();

        String subtitle = Sequencer.channelCount() + " " + I18n.tr("通道")
                + " · " + Sequencer.length() + " " + I18n.tr("步")
                + " · " + Sequencer.bpm() + " BPM"
                + (Sequencer.playing() ? " · " + I18n.tr("播放中") : "");
        drawHeader(g, "音序器", subtitle, null);

        int y = listTop() + 6;
        y = drawTransport(g, x, y, w, mouseX, mouseY);
        drawRack(g, x, y, w, mouseX, mouseY);

        drawFooter(g, "空格播放 / 停止 · 拖动刷格子 · Esc 返回",
                Sequencer.playing() ? "播放中" : "已停止");
    }

    // ------------------------------------------------------------ 走带

    private int drawTransport(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        boolean playing = Sequencer.playing();
        int bw = 68;
        drawButton(g, "play", playing ? "停止" : "播放", x, y, bw, 24, true, true, mouseX, mouseY);

        int bx = x + bw + 10;
        g.text(font, "BPM", bx, y + 8, Paint.withAlpha(Theme.inkSoft(), fade()), false);
        drawButton(g, "bpm-", "-", bx + 30, y, 22, 24, false, true, mouseX, mouseY);
        String bpmText = String.valueOf(Sequencer.bpm());
        g.text(font, bpmText, bx + 58 + (18 - font.width(bpmText)) / 2, y + 8,
                Paint.withAlpha(accent(), fade()), false);
        drawButton(g, "bpm+", "+", bx + 78, y, 22, 24, false, true, mouseX, mouseY);

        bx = bx + 110;
        g.text(font, "步数", bx, y + 8, Paint.withAlpha(Theme.inkSoft(), fade()), false);
        drawButton(g, "len-", "-", bx + 34, y, 22, 24, false, Sequencer.length() > 4, mouseX, mouseY);
        String lenText = String.valueOf(Sequencer.length());
        g.text(font, lenText, bx + 62 + (18 - font.width(lenText)) / 2, y + 8,
                Paint.withAlpha(Theme.ink(), fade()), false);
        drawButton(g, "len+", "+", bx + 82, y, 22, 24, false, Sequencer.length() < Sequencer.MAX_STEPS, mouseX, mouseY);

        int right = x + w;
        int sw = 56;
        drawButton(g, "clear", "清空", right - sw * 3 - 12, y, sw, 24, false, true, mouseX, mouseY);
        drawButton(g, "load", "读取", right - sw * 2 - 6, y, sw, 24, false, true, mouseX, mouseY);
        drawButton(g, "save", "保存", right - sw, y, sw, 24, false, true, mouseX, mouseY);

        return y + 34;
    }

    // ------------------------------------------------------------ 机架

    private void drawRack(GuiGraphicsExtractor g, int x, int y, int w, int mouseX, int mouseY) {
        steps = Sequencer.length();
        rows = Sequencer.channelCount();

        int labelW = Math.min(104, Math.max(64, w / 5));
        int ctrlW = 62;
        int gw = Math.max(60, w - labelW - ctrlW);
        cellW = Math.max(6, gw / steps);
        gw = cellW * steps;

        int topPad = 14;
        int avail = listBottom() - (y + topPad) - 4;
        cellH = Math.max(14, Math.min(26, avail / rows));

        gridX = x + labelW + ctrlW;
        gridY = y + topPad;

        // 步号
        for (int i = 0; i < steps; i++) {
            String n = String.valueOf(i + 1);
            int cx = gridX + i * cellW;
            int color = i % 4 == 0 ? Theme.ink() : Theme.inkMuted();
            if (Sequencer.currentStep() == i) color = accent();
            g.text(font, n, cx + (cellW - font.width(n)) / 2, y + 4,
                    Paint.withAlpha(color, fade()), false);
        }

        for (int ch = 0; ch < rows; ch++) {
            int ry = gridY + ch * cellH;
            boolean muted = Sequencer.muted(ch);
            int ink = Paint.withAlpha(muted ? Theme.inkMuted() : Theme.ink(), fade());

            // 通道名
            g.text(font, I18n.tr(Sequencer.channelName(ch)), x + 2, ry + (cellH - 9) / 2, ink, false);

            // 静音 + 移调
            int mx = x + labelW;
            boolean hoverMute = inBox(mouseX, mouseY, mx, ry + 2, 26, cellH - 4);
            Paint.roundRect(g, mx, ry + 2, 26, cellH - 4, 6,
                    Paint.withAlpha(muted ? Theme.line() : accent(), (int) ((hoverMute ? 120 : 60) * anim())));
            String mText = "M";
            g.text(font, mText, mx + (26 - font.width(mText)) / 2, ry + (cellH - 9) / 2,
                    Paint.withAlpha(muted ? Theme.inkMuted() : accent(), fade()), false);

            int px = mx + 30;
            int semi = Sequencer.semitone(ch);
            String sText = (semi > 0 ? "+" + semi : String.valueOf(semi));
            boolean hoverMinus = inBox(mouseX, mouseY, px, ry + 2, 14, cellH - 4);
            boolean hoverPlus = inBox(mouseX, mouseY, px + 16, ry + 2, 14, cellH - 4);
            g.text(font, "-", px + 4, ry + (cellH - 9) / 2,
                    Paint.withAlpha(hoverMinus ? accent() : Theme.inkMuted(), fade()), false);
            g.text(font, sText, px + 16 + (14 - font.width(sText)) / 2, ry + (cellH - 9) / 2,
                    Paint.withAlpha(semi == 0 ? Theme.inkSoft() : accent(), fade()), false);
            g.text(font, "+", px + 32, ry + (cellH - 9) / 2,
                    Paint.withAlpha(hoverPlus ? accent() : Theme.inkMuted(), fade()), false);

            // 步进格子
            for (int i = 0; i < steps; i++) {
                int cx = gridX + i * cellW;
                boolean on = Sequencer.step(ch, i);
                boolean hover = inBox(mouseX, mouseY, cx + 1, ry + 1, cellW - 2, cellH - 2);
                boolean now = Sequencer.currentStep() == i;
                int fill;
                if (on) {
                    fill = Paint.withAlpha(accent(), (int) ((hover ? 235 : 200) * anim()));
                } else if (now) {
                    fill = Paint.withAlpha(accent(), (int) (60 * anim()));
                } else {
                    int base = i % 4 == 0 ? 26 : 14;
                    fill = Paint.withAlpha(Theme.pick(0xFFFFFF, 0x17211D),
                            (int) ((hover ? base + 14 : base) * anim()));
                }
                Paint.roundRect(g, cx + 1, ry + 1, cellW - 2, cellH - 2, 4, fill);
                if (now) {
                    Paint.stroke(g, cx + 1, ry + 1, cellW - 2, cellH - 2, 4,
                            Paint.withAlpha(accent(), 220));
                }
            }
        }
    }

    private boolean inBox(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private void drawButton(GuiGraphicsExtractor g, String id, String label, int x, int y, int w, int h,
                            boolean primary, boolean enabled, int mouseX, int mouseY) {
        String text = I18n.tr(label);
        boolean hover = enabled && inBox(mouseX, mouseY, x, y, w, h);
        int fill;
        int edge;
        int ink;
        if (primary) {
            fill = Paint.withAlpha(accent(), (int) ((hover ? 220 : 170) * anim()));
            edge = Paint.withAlpha(accent(), (int) (245 * anim()));
            ink = 0xFFFFFFFF;
        } else {
            fill = Paint.withAlpha(Theme.pick(0xFFFFFF, 0x17211D), (int) ((hover ? 26 : 14) * anim()));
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

    // ------------------------------------------------------------ 交互

    /** 格子坐标反查：返回 {通道, 步}，不在格子里返回 null。 */
    private int[] cellAt(double mx, double my) {
        if (cellW <= 0 || cellH <= 0 || steps <= 0) return null;
        if (mx < gridX || my < gridY) return null;
        int ch = (int) ((my - gridY) / cellH);
        int st = (int) ((mx - gridX) / cellW);
        if (ch < 0 || ch >= rows || st < 0 || st >= steps) return null;
        return new int[]{ch, st};
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        InputFeedback.screenClick(event);
        int mx = (int) event.x();
        int my = (int) event.y();

        // 通道控制区
        int labelW = Math.min(104, Math.max(64, contentW() / 5));
        int ctrlW = 62;
        if (mx >= contentX() && mx <= contentX() + contentW() && my >= gridY && my < gridY + rows * cellH) {
            int ch = (int) ((my - gridY) / cellH);
            int rx = contentX() + labelW;
            if (Clicks.isLeft(event)) {
                if (inBox(mx, my, rx, gridY + ch * cellH + 2, 26, cellH - 4)) {
                    Sequencer.toggleMute(ch);
                    return true;
                }
                if (inBox(mx, my, rx + 30, gridY + ch * cellH + 2, 14, cellH - 4)) {
                    Sequencer.shift(ch, -1);
                    return true;
                }
                if (inBox(mx, my, rx + 46, gridY + ch * cellH + 2, 14, cellH - 4)) {
                    Sequencer.shift(ch, 1);
                    return true;
                }
            }
        }

        // 格子
        if (Clicks.isLeft(event)) {
            int[] cell = cellAt(mx, my);
            if (cell != null) {
                boolean value = !Sequencer.step(cell[0], cell[1]);
                Sequencer.setStep(cell[0], cell[1], value);
                painting = true;
                paintValue = value;
                return true;
            }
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

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (painting) {
            int[] cell = cellAt(event.x(), event.y());
            if (cell != null) {
                Sequencer.setStep(cell[0], cell[1], paintValue);
            }
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (painting) {
            painting = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private void click(String id) {
        switch (id) {
            case "play" -> Sequencer.toggle();
            case "bpm-" -> Sequencer.setBpm(Sequencer.bpm() - 5);
            case "bpm+" -> Sequencer.setBpm(Sequencer.bpm() + 5);
            case "len-" -> Sequencer.setLength(Sequencer.length() - 4);
            case "len+" -> Sequencer.setLength(Sequencer.length() + 4);
            case "save" -> Sequencer.save();
            case "load" -> Sequencer.load();
            case "clear" -> Sequencer.clear();
            default -> {
            }
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == 256) {
            Sequencer.stop();
            onClose();
            return true;
        }
        if (key == 32) {
            Sequencer.toggle();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Sequencer.stop();
        super.onClose();
    }
}
