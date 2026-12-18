package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * 标题屏左侧的模块坞：两列 8×8 自绘图标，点一下就进对应界面。
 *
 * <p>默认折叠，只在屏幕左边缘留一个三横的小把手；点一下往右展开，
 * 再点一下收起。图标全部按像素画，不用 emoji，鼠标悬停时在图标右边浮出名字。</p>
 */
public final class ModuleDock {

    private static final int ICON = 16;
    private static final int STEP = 17;
    private static final int COLS = 2;
    private static final int PAD = 6;

    private static final int HANDLE_W = 16;
    private static final int HANDLE_H = 26;
    private static final int HANDLE_X = 2;

    /** 折叠状态：收起来只留左边缘的小把手。 */
    private static boolean folded = true;

    private ModuleDock() {
    }

    private record Mod(String id, String label, String[] icon) {
    }

    private static final Mod[] MODS = {
            new Mod("studio", "剪辑室", new String[]{
                    "11111111", "10011001", "10011001", "11111111",
                    "10011001", "10011001", "11111111", "00000000"}),
            new Mod("browser", "浏览器", new String[]{
                    "11111111", "10101000", "11111111", "10000001",
                    "10000001", "10000001", "10000001", "11111111"}),
            new Mod("map", "地图", new String[]{
                    "01111100", "11000110", "01111011", "00111100",
                    "11000011", "10000001", "01111110", "00000000"}),
            new Mod("replay", "回放", new String[]{
                    "00000000", "01100000", "01111000", "01111110",
                    "01111110", "01111000", "01100000", "00000000"}),
            new Mod("toolbox", "工具箱", new String[]{
                    "00000000", "00111100", "01111110", "11111111",
                    "10100101", "10100101", "11111111", "00000000"}),
            new Mod("settings", "设置", new String[]{
                    "00100100", "01111110", "11100111", "11011011",
                    "11011011", "11100111", "01111110", "00100100"}),
            new Mod("panel", "控制台", new String[]{
                    "01111110", "01000010", "01111110", "01000010",
                    "01011010", "01000010", "01111110", "00000000"}),
            new Mod("lyrics", "歌词", new String[]{
                    "00000000", "01111110", "01000010", "01111110",
                    "00000000", "01111110", "01000010", "01111110"}),
            new Mod("online", "在线音乐", new String[]{
                    "00000000", "00011000", "00111100", "01111110",
                    "11111111", "11111111", "01111110", "00000000"}),
            new Mod("lan", "联机", new String[]{
                    "00011000", "00111100", "00011000", "00000000",
                    "00000000", "00100100", "01111110", "00100100"}),
            new Mod("files", "文件", new String[]{
                    "00000000", "01110000", "01111110", "01111110",
                    "01111110", "01111110", "01111110", "00000000"}),
            new Mod("chat", "聊天记录", new String[]{
                    "00111100", "01111110", "11111111", "11111111",
                    "11111111", "01111110", "00111000", "00010000"}),
            new Mod("command", "指令", new String[]{
                    "00011000", "00011000", "00110000", "00110000",
                    "01100000", "01100000", "11000000", "11000000"}),
            new Mod("waypoint", "路径点", new String[]{
                    "00111100", "01100110", "01100110", "00111100",
                    "00011000", "00011000", "00011000", "00000000"}),
            new Mod("expedition", "探险", new String[]{
                    "00111100", "01100110", "11011011", "11000011",
                    "11000011", "11011011", "01100110", "00111100"}),
            new Mod("clock", "闹钟", new String[]{
                    "00111100", "01100110", "01000010", "01011010",
                    "01001010", "01000010", "01100110", "00111100"}),
    };

    private static int rows() {
        return (MODS.length + COLS - 1) / COLS;
    }

    private static int panelW() {
        return COLS * STEP + PAD;
    }

    private static int panelH() {
        return rows() * STEP + PAD;
    }

    private static int panelLeft() {
        return HANDLE_X + HANDLE_W + 4;
    }

    /** 底部扁平音乐条离屏幕底的留白：34 高 + 12 边距，把手和它同一高度 */
    private static final int BAR_BOTTOM = 46;

    private static int handleY(int height) {
        return Math.max(8, height - BAR_BOTTOM + (34 - HANDLE_H) / 2);
    }

    /** 面板以把手为底向上展开 */
    private static int panelTop(int height) {
        return Math.max(8, handleY(height) + HANDLE_H - panelH());
    }

    private static int cellX(int i) {
        return panelLeft() + PAD / 2 + (i % COLS) * STEP;
    }

    private static int cellY(int height, int i) {
        return panelTop(height) + PAD / 2 + (i / COLS) * STEP;
    }

    /** 标题屏每帧最后画，压在音乐卡和扁平条上面。 */
    public static void render(GuiGraphicsExtractor g, Screen screen, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int height = screen.height;

        // 左边缘的小把手：三条横线，收起是绿点、展开是绿线
        int hx = HANDLE_X;
        int hy = handleY(height);
        boolean hovHandle = mouseX >= hx && mouseX <= hx + HANDLE_W
                && mouseY >= hy && mouseY <= hy + HANDLE_H;
        Paint.roundRect(g, hx, hy, HANDLE_W, HANDLE_H, 6,
                Paint.withAlpha(Theme.pick(0x07100D, 0xFFFFFF), hovHandle ? 226 : 168));
        Paint.stroke(g, hx, hy, HANDLE_W, HANDLE_H, 6,
                Paint.withAlpha(Theme.APPLE_GREEN, hovHandle ? 210 : 96));
        int hc = (hovHandle ? Theme.APPLE_GREEN : Theme.pick(0xC8DCD4, 0x273A33)) | 0xFF000000;
        int barX = hx + 4;
        for (int i = 0; i < 3; i++) {
            int bw = folded ? 8 : 5;
            int by = hy + 8 + i * 4;
            g.fill(barX, by, barX + bw, by + 1, hc);
        }
        // 三角箭头：收起时指向右（往里开），展开时指向左（收回去）
        int ax = hx + 10;
        int ay = hy + 6;
        for (int i = 0; i < 3; i++) {
            int dx = folded ? i : 2 - i;
            g.fill(ax + dx, ay + i, ax + dx + 1, ay + 6 - i, hc);
        }

        if (folded) return;

        int x0 = panelLeft();
        int y0 = panelTop(height);
        int wP = panelW();
        int hP = panelH();
        Paint.roundRect(g, x0, y0, wP, hP, 7,
                Paint.withAlpha(Theme.pick(0x0B1512, 0xF7FAF8), Theme.light() ? 238 : 232));
        Paint.stroke(g, x0, y0, wP, hP, 7, Paint.withAlpha(Theme.APPLE_GREEN, 120));

        int hovered = -1;
        for (int i = 0; i < MODS.length; i++) {
            int x = cellX(i);
            int y = cellY(height, i);
            boolean hover = mouseX >= x && mouseX <= x + ICON && mouseY >= y && mouseY <= y + ICON;
            if (hover) hovered = i;
            int fill = Theme.pick(0x08110E, 0xFFFFFF);
            if (hover) {
                Paint.roundRect(g, x, y, ICON, ICON, 4, Paint.withAlpha(fill, 165));
                Paint.stroke(g, x, y, ICON, ICON, 4, Paint.withAlpha(Theme.APPLE_GREEN, 190));
            } else {
                Paint.roundRect(g, x, y, ICON, ICON, 4, Paint.withAlpha(fill, 96));
            }
            drawPattern(g, MODS[i].icon(), x, y,
                    hover ? Theme.APPLE_GREEN : Theme.pick(0xD8E8E1, 0x273A33));
        }
        if (hovered < 0) return;
        Mod mod = MODS[hovered];
        int w = mc.font.width(mod.label()) + 12;
        int x = cellX(hovered) + ICON + 6;
        int y = cellY(height, hovered);
        if (x + w > screen.width - 4) {
            x = cellX(hovered) - w - 6;
        }
        x = Math.max(4, Math.min(screen.width - w - 4, x));
        Paint.roundRect(g, x, y, w, 16, 8, Paint.withAlpha(Theme.pick(0x0A1311, 0xFFFFFF), 220));
        Paint.stroke(g, x, y, w, 16, 8, Paint.withAlpha(Theme.APPLE_GREEN, 150));
        g.text(mc.font, mod.label(), x + 6, y + 4, Theme.pick(0xEAF5F0, 0x17211D), false);
    }

    /** 标题屏点击优先走这里，命中就打开模块或收起面板。 */
    public static boolean click(Screen parent, double mx, double my) {
        int hx = HANDLE_X;
        int hy = handleY(parent.height);
        if (mx >= hx && mx <= hx + HANDLE_W && my >= hy && my <= hy + HANDLE_H) {
            folded = !folded;
            return true;
        }
        if (folded) return false;
        for (int i = 0; i < MODS.length; i++) {
            int x = cellX(i);
            int y = cellY(parent.height, i);
            if (mx >= x && mx <= x + ICON && my >= y && my <= y + ICON) {
                open(parent, MODS[i].id());
                return true;
            }
        }
        return false;
    }

    private static void open(Screen parent, String id) {
        Minecraft mc = Minecraft.getInstance();
        Screen target = switch (id) {
            case "studio" -> {
                StudioScreen.open(parent);
                yield null;
            }
            case "browser" -> {
                ChromeBrowserScreen.open(parent);
                yield null;
            }
            case "map" -> {
                XiaoliziMapScreen.open(parent);
                yield null;
            }
            case "replay" -> new ReplayScreen(parent);
            case "toolbox" -> new ToolboxScreen(parent);
            case "settings" -> new CompanionSettingsScreen(parent);
            case "panel" -> new CompanionScreen(parent);
            case "lyrics" -> new LyricsScreen(parent);
            case "online" -> new OnlineMusicScreen(parent);
            case "lan" -> new LanScreen(parent);
            case "files" -> new FileBrowserScreen(parent, mc.gameDirectory);
            case "chat" -> new ChatLogScreen(parent);
            case "command" -> new CommandBookScreen(parent);
            case "waypoint" -> new WaypointScreen(parent);
            case "expedition" -> new ExpeditionScreen(parent);
            case "clock" -> new ClockScreen(parent);
            default -> null;
        };
        if (target != null) mc.setScreenAndShow(target);
    }

    /** 把 8×8 的点阵放大成整格图标；点阵里只有 1 的地方落笔。 */
    private static void drawPattern(GuiGraphicsExtractor g, String[] rows, int x, int y, int color) {
        // 主题色是不带 alpha 的 RGB，直接丢给 fill 会整块透明，这里补成不透明
        int solid = color | 0xFF000000;
        int s = Math.max(1, ICON / 8);
        int ox = x + (ICON - 8 * s) / 2;
        int oy = y + (ICON - 8 * s) / 2;
        for (int r = 0; r < rows.length && r < 8; r++) {
            String row = rows[r];
            for (int c = 0; c < 8 && c < row.length(); c++) {
                if (row.charAt(c) == '1') {
                    g.fill(ox + c * s, oy + r * s, ox + c * s + s, oy + r * s + s, solid);
                }
            }
        }
    }
}






