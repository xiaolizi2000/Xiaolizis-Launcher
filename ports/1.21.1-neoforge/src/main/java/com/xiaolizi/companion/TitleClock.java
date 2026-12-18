package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Title-screen clock; date format follows the selected vanilla language. */
public final class TitleClock {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT);

    private TitleClock() {
    }

    private static DateTimeFormatter dateFormat() {
        String language = "en_us";
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) language = mc.getLanguageManager().getSelected().toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
        }
        if (language.startsWith("zh") || language.startsWith("ja")) {
            return DateTimeFormatter.ofPattern("yyyy年MM月dd日", Locale.ROOT);
        }
        if (language.startsWith("ko")) {
            return DateTimeFormatter.ofPattern("yyyy년 MM월 dd일", Locale.ROOT);
        }
        if (language.startsWith("ru")) {
            return DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT);
        }
        return DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT);
    }

    public static void render(Screen screen, GuiGraphics graphics) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc == null ? null : mc.font;
        if (font == null) return;

        LocalDateTime now = LocalDateTime.now();
        String date = dateFormat().format(now);
        String time = TIME.format(now);

        int pad = 5;
        int line = font.lineHeight + 1;
        int textWidth = Math.max(font.width(date), font.width(time));
        int width = textWidth + pad * 2;
        int height = line * 2 + pad * 2 - 1;
        int x = Math.max(4, screen.width - width - 10);
        int y = 8;

        Paint.roundRect(graphics, x, y, width, height, 6, Paint.withAlpha(0x0A1412, 0xC8));
        Paint.stroke(graphics, x, y, width, height, 6, Paint.withAlpha(LauncherInfo.accentColor(), 0x55));
        graphics.drawString(font, date, x + pad, y + pad, 0xFFFFFFFF, false);
        graphics.drawString(font, time, x + pad, y + pad + line, 0xFF8BEA9E, false);
    }
}
