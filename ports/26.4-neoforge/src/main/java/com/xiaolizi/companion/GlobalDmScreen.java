package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 微信式私信：左边联系人，点进去是聊天记录，底部输入。
 *
 * <p>和「多人游戏私信」不同，这里不依赖当前世界，也不依赖服务器；
 * 消息进游戏标题屏、暂停菜单、任何单人世界都能收发。</p>
 */
public final class GlobalDmScreen extends GlassScreen {

    private static final int CONTACT_ROW = 38;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm")
            .withZone(ZoneId.systemDefault());

    private String selected;
    private EditBox input;
    private Button action;
    private Button back;
    private String status = "";
    private boolean stickBottom = true;

    public GlobalDmScreen(Screen parent) {
        super(Component.literal("私信"), parent);
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().setScreenAndShow(new GlobalDmScreen(parent));
    }

    @Override
    protected int rowH(int count) {
        return CONTACT_ROW;
    }

    @Override
    protected int footerH() {
        return 76;
    }

    @Override
    protected void init() {
        super.init();
        GlobalDm.init();
        int inputY = panelY() + panelH() - 56;
        int sendW = 58;
        input = new EditBox(font, contentX(), inputY, Math.max(40, contentW() - sendW - 8), 20,
                Component.literal("私信"));
        input.setMaxLength(500);
        input.setResponder(s -> updateAction());
        addRenderableWidget(input);

        action = Button.builder(Component.literal("打开"), b -> primary())
                .bounds(contentX() + contentW() - sendW, inputY, sendW, 20)
                .build();
        addRenderableWidget(action);

        back = Button.builder(Component.literal("← 联系人"), b -> showContacts())
                .bounds(contentX(), listTop() + 2, 70, 16)
                .build();
        addRenderableWidget(back);
        back.setVisible(selected != null);

        applyMode();
        setInitialFocus(input);
    }

    private void applyMode() {
        if (input == null || action == null || back == null) return;
        back.setVisible(selected != null);
        if (selected == null) {
            input.setHint(Component.literal("输入玩家名或私信号，回车打开会话"));
            action.setMessage(Component.literal("打开"));
        } else {
            input.setHint(Component.literal("输入消息，回车发送"));
            action.setMessage(Component.literal("发送"));
        }
        updateAction();
    }

    private void updateAction() {
        if (action == null || input == null) return;
        action.active = selected != null || !input.getValue().trim().isEmpty();
    }

    private void showContacts() {
        selected = null;
        listScroll = 0;
        stickBottom = true;
        if (input != null) input.setValue("");
        applyMode();
        if (input != null) setInitialFocus(input);
    }

    private void openPeer(String raw) {
        String peer = GlobalDm.normalize(raw);
        if (peer.isEmpty()) {
            status = "私信号只能用小写字母、数字、_ 和 -";
            return;
        }
        if (peer.equals(GlobalDm.mine())) {
            status = "这是你自己的私信号";
            return;
        }
        GlobalDm.addContact(peer);
        selected = peer;
        GlobalDm.markRead(peer);
        listScroll = 0;
        stickBottom = true;
        status = "";
        if (input != null) input.setValue("");
        applyMode();
        if (input != null) setInitialFocus(input);
    }

    private void primary() {
        if (input == null) return;
        String value = input.getValue().trim();
        if (selected == null) {
            if (!value.isEmpty()) openPeer(value);
            return;
        }
        if (value.isEmpty()) {
            status = "先输入要发送的消息";
            return;
        }
        if (GlobalDm.send(selected, value)) {
            status = "已发送给 " + selected;
            input.setValue("");
            stickBottom = true;
        } else {
            status = "发送失败，检查私信号或稍后重试";
        }
        updateAction();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY();
        float partialTick = g.partialTicks();
        drawFrame(g);
        drawHeader(g, "私信", "跨世界 · 我的私信号 " + GlobalDm.mine(), null);
        int f = fade();
        if (selected == null) {
            drawContacts(g, mouseX, mouseY, f);
        } else {
            drawChat(g, f);
        }
        drawFooter(g, selected == null ? "输入玩家名打开会话 · Esc 关闭" : "回车发送 · Esc 返回联系人",
                status.isEmpty() ? GlobalDm.status() : status);
        super.extractRenderState(g);
    }

    private void drawContacts(GuiGraphicsExtractor g, int mouseX, int mouseY, int f) {
        List<String> contacts = GlobalDm.contacts();
        clampScroll(contacts.size());
        beginListClip(g);
        if (contacts.isEmpty()) {
            String empty = "还没有联系人，输入玩家名开始第一条私信";
            g.text(font, empty, contentX() + 8, listTop() + 24,
                    Paint.withAlpha(Theme.inkMuted(), f), false);
        }
        for (int i = 0; i < contacts.size(); i++) {
            int y = rowTop(i, contacts.size());
            if (!rowVisible(y, contacts.size())) continue;
            String name = contacts.get(i);
            boolean hover = mouseX >= contentX() && mouseX <= contentX() + contentW()
                    && mouseY >= y && mouseY < y + CONTACT_ROW - 4;
            Glass.row(g, contentX(), y, contentW(), CONTACT_ROW - 4, accent(), hover, anim());
            g.text(font, name, contentX() + 10, y + 6, Paint.withAlpha(Theme.inkSoft(), f), true);
            long ts = GlobalDm.lastTime(name);
            if (ts > 0) {
                String time = TIME.format(Instant.ofEpochMilli(ts));
                g.text(font, time, contentX() + contentW() - 10 - font.width(time), y + 6,
                        Paint.withAlpha(Theme.inkMuted(), f), false);
            }
            String line = GlobalDm.lastLine(name);
            line = Glass.fit(font, line, contentW() - 50);
            g.text(font, line, contentX() + 10, y + 19, Paint.withAlpha(Theme.inkMuted(), f), false);
            int unread = GlobalDm.unread(name);
            if (unread > 0) {
                String badge = unread > 99 ? "99+" : String.valueOf(unread);
                int bw = font.width(badge) + 8;
                Paint.roundRect(g, contentX() + contentW() - 10 - bw, y + 18, bw, 12, 6,
                        Paint.withAlpha(accent(), f));
                g.text(font, badge, contentX() + contentW() - 10 - bw + 4, y + 19,
                        0xFF08100C, false);
            }
        }
        endListClip(g);
        drawScrollbar(g, contacts.size());
    }

    private void drawChat(GuiGraphicsExtractor g, int f) {
        List<GlobalDm.Msg> messages = GlobalDm.history(selected);
        int areaTop = listTop() + 24;
        int areaBottom = listBottom() - 2;
        int maxBubble = Math.max(60, (int) (contentW() * 0.74));
        List<Row> rows = new ArrayList<>();
        int total = 0;
        for (GlobalDm.Msg msg : messages) {
            List<String> lines = wrap(msg.text == null ? "" : msg.text, maxBubble - 14);
            int h = Math.max(16, lines.size() * 10 + 8);
            rows.add(new Row(msg, lines, total, h));
            total += h + 6;
        }
        int view = Math.max(1, areaBottom - areaTop);
        double maxScroll = Math.max(0, total - view);
        if (stickBottom) listScroll = maxScroll;
        if (listScroll < 0) listScroll = 0;
        if (listScroll > maxScroll) stickBottom = true;
        listScroll = Math.max(0, Math.min(maxScroll, listScroll));

        g.enableScissor(contentX() - 2, areaTop, contentX() + contentW() + 2, areaBottom);
        if (messages.isEmpty()) {
            String empty = "给 " + selected + " 发第一条私信吧";
            g.text(font, empty, contentX() + 8, areaTop + 12,
                    Paint.withAlpha(Theme.inkMuted(), f), false);
        }
        for (Row row : rows) {
            int y = areaTop + row.offset() - (int) listScroll;
            if (y + row.h() < areaTop || y > areaBottom) continue;
            int textW = 0;
            for (String line : row.lines()) textW = Math.max(textW, font.width(line));
            int bw = Math.min(maxBubble, textW + 14);
            int x = row.msg().out ? contentX() + contentW() - bw : contentX();
            int color = row.msg().out ? Paint.withAlpha(accent(), (int) (95 * anim()))
                    : Paint.withAlpha(Theme.pick(0xFFFFFF, 0x17211D), (int) (46 * anim()));
            Paint.roundRect(g, x, y, bw, row.h(), 7, color);
            int ty = y + 4;
            for (String line : row.lines()) {
                g.text(font, line, x + 7, ty, Paint.withAlpha(Theme.ink(), f), false);
                ty += 10;
            }
        }
        g.disableScissor();
    }

    private List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                lines.add(line.toString());
                line.setLength(0);
                continue;
            }
            if (font.width(line.toString() + c) > width && line.length() > 0) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(c);
        }
        if (line.length() > 0) lines.add(line.toString());
        if (lines.isEmpty()) lines.add("");
        return lines;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (selected == null && Clicks.isLeft(event)
                && event.x() >= contentX() && event.x() <= contentX() + contentW()
                && event.y() >= listTop() && event.y() <= listBottom()) {
            List<String> contacts = GlobalDm.contacts();
            int idx = (int) ((event.y() - listTop() - 3 + listScroll) / CONTACT_ROW);
            if (idx >= 0 && idx < contacts.size()) {
                openPeer(contacts.get(idx));
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        stickBottom = false;
        listScroll -= scrollY * 18;
        if (listScroll < 0) listScroll = 0;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 257 && (selected != null || (input != null && input.isFocused()))) {
            primary();
            return true;
        }
        if (event.key() == 256 && selected != null) {
            showContacts();
            return true;
        }
        return super.keyPressed(event);
    }

    private record Row(GlobalDm.Msg msg, List<String> lines, int offset, int h) {
    }
}
