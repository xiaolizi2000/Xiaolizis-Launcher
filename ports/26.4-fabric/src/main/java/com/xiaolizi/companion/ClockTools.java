package com.xiaolizi.companion;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Holder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * 现实时间闹钟 + 倒计时计时器。
 *
 * <p>闹钟按本机时区每天响一次，到点在标题层弹出全屏提示并响铃，不想听可以在
 * 闹钟界面里关掉。计时器按真实毫秒走，暂停/继续/重置都不依赖游戏刻，
 * 切维度、开菜单不会把倒计时拖慢。两个状态都存到 config/xiaolizi-clock.json，
 * 关游戏再进还在；计时器到点会在下次 tick 立即结算，不会停在那里不动。</p>
 */
public final class ClockTools {


    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");
    private static final int MIN_TIMER_SECONDS = 10;
    private static final int MAX_TIMER_SECONDS = 6 * 60 * 60;
    private static final int DEFAULT_TIMER_SECONDS = 25 * 60;

    private static boolean loaded;
    private static boolean alarmEnabled;
    private static int alarmHour = 7;
    private static int alarmMinute = 30;
    /** 下一次响铃的毫秒时间；只在内存里，开关/改时间时重算。 */
    private static long alarmNextAt;

    private static int timerTotalSeconds = DEFAULT_TIMER_SECONDS;
    private static long timerRemainingMs = DEFAULT_TIMER_SECONDS * 1000L;
    private static long timerEndAt;
    private static boolean timerRunning;
    private static boolean timerStarted;

    private ClockTools() {
    }

    // ---------------------------------------------------------------- 状态读取

    public static boolean alarmEnabled() {
        ensureLoaded();
        return alarmEnabled;
    }

    public static int alarmHour() {
        ensureLoaded();
        return alarmHour;
    }

    public static int alarmMinute() {
        ensureLoaded();
        return alarmMinute;
    }

    public static String alarmText() {
        ensureLoaded();
        return String.format(Locale.ROOT, "%02d:%02d", alarmHour, alarmMinute);
    }

    public static int timerTotalSeconds() {
        ensureLoaded();
        return timerTotalSeconds;
    }

    public static boolean timerRunning() {
        ensureLoaded();
        return timerRunning;
    }

    public static boolean timerStarted() {
        ensureLoaded();
        return timerStarted;
    }

    public static long timerRemainingMs() {
        ensureLoaded();
        if (timerRunning) {
            long left = timerEndAt - System.currentTimeMillis();
            return Math.max(0L, left);
        }
        return Math.max(0L, timerRemainingMs);
    }

    public static int timerRemainingSeconds() {
        long ms = timerRemainingMs();
        return (int) Math.max(0L, (ms + 999L) / 1000L);
    }

    /** 25:00 / 1:05:00；计时器到点后是 00:00。 */
    public static String timerText() {
        int sec = timerRemainingSeconds();
        int h = sec / 3600;
        int m = (sec % 3600) / 60;
        int s = sec % 60;
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.ROOT, "%02d:%02d", m, s);
    }

    /** HUD 上的一行：关掉的闹钟不占地方。 */
    public static String hudAlarmLine() {
        ensureLoaded();
        if (!alarmEnabled) return "";
        return I18n.fmt("闹钟 %s", "闹钟 %s", alarmText());
    }

    /** HUD 上的一行：没开始过、已经结束的计时器都不占地方。 */
    public static String hudTimerLine() {
        ensureLoaded();
        if (!timerStarted) return "";
        return I18n.fmt("计时 %s", "计时 %s", timerText());
    }

    // ---------------------------------------------------------------- 操作

    public static void toggleAlarm() {
        ensureLoaded();
        alarmEnabled = !alarmEnabled;
        if (alarmEnabled) alarmNextAt = nextAlarmMillis();
        save();
    }

    public static void setAlarm(int hour, int minute) {
        ensureLoaded();
        alarmHour = Math.floorMod(hour, 24);
        alarmMinute = Math.floorMod(minute, 60);
        if (alarmEnabled) alarmNextAt = nextAlarmMillis();
        save();
    }

    public static void addAlarmHours(int delta) {
        setAlarm(alarmHour + delta, alarmMinute);
    }

    public static void addAlarmMinutes(int delta) {
        int total = alarmHour * 60 + alarmMinute + delta;
        total = Math.floorMod(total, 24 * 60);
        setAlarm(total / 60, total % 60);
    }

    public static void toggleTimer() {
        ensureLoaded();
        if (timerRunning) {
            pauseTimer();
        } else {
            startTimer();
        }
    }

    public static void startTimer() {
        ensureLoaded();
        long left = timerRemainingMs();
        if (left <= 0L) left = timerTotalSeconds * 1000L;
        timerRemainingMs = left;
        timerEndAt = System.currentTimeMillis() + left;
        timerRunning = true;
        timerStarted = true;
        save();
    }

    public static void pauseTimer() {
        ensureLoaded();
        if (!timerRunning) return;
        timerRemainingMs = Math.max(0L, timerEndAt - System.currentTimeMillis());
        timerRunning = false;
        save();
    }

    public static void resetTimer() {
        ensureLoaded();
        timerRunning = false;
        timerStarted = false;
        timerRemainingMs = timerTotalSeconds * 1000L;
        timerEndAt = 0L;
        save();
    }

    /** 加/减倒计时长度；正在跑的时候直接把这 10 秒/1 分钟加进剩余时间。 */
    public static void addTimerSeconds(int delta) {
        ensureLoaded();
        int next = Math.max(MIN_TIMER_SECONDS, Math.min(MAX_TIMER_SECONDS, timerTotalSeconds + delta));
        int applied = next - timerTotalSeconds;
        if (applied == 0) return;
        timerTotalSeconds = next;
        if (timerRunning) {
            timerEndAt += applied * 1000L;
            timerRemainingMs = Math.max(0L, timerRemainingMs + applied * 1000L);
            if (timerRemainingMs <= 0L) {
                timerRunning = false;
                timerRemainingMs = 0L;
                timerStarted = false;
            }
        } else {
            timerRemainingMs = Math.max(0L, timerRemainingMs + applied * 1000L);
            if (timerRemainingMs > timerTotalSeconds * 1000L) {
                timerRemainingMs = timerTotalSeconds * 1000L;
            }
            if (timerRemainingMs <= 0L) timerStarted = false;
        }
        save();
    }

    // ---------------------------------------------------------------- tick / 提醒

    public static void tick(Minecraft mc) {
        if (mc == null) return;
        ensureLoaded();
        long now = System.currentTimeMillis();

        if (alarmEnabled) {
            if (alarmNextAt <= 0L) alarmNextAt = nextAlarmMillis();
            if (now >= alarmNextAt) {
                String time = alarmText();
                // 先排下一次，避免响铃函数里再进 tick 又触发一遍
                alarmNextAt = nextAlarmMillis();
                notifyAlarm(mc, time);
            }
        }

        if (timerRunning && now >= timerEndAt) {
            timerRunning = false;
            timerStarted = false;
            timerRemainingMs = 0L;
            timerEndAt = 0L;
            notifyTimer(mc);
            save();
        } else if (timerRunning) {
            // 让暂停时读到的剩余时间也有东西可读
            timerRemainingMs = Math.max(0L, timerEndAt - now);
        }
    }

    private static void notifyAlarm(Minecraft mc, String time) {
        try {
            mc.gui.hud.setTitle(I18n.component(Component.literal("闹钟")));
            mc.gui.hud.setSubtitle(Component.literal(time + "  " + I18n.tr("时间到")));
            mc.gui.hud.setTimes(10, 90, 20);
        } catch (Throwable ignored) {
        }
        ClockToast.show("alarm", time);
        ClockToast.chime(true);
        chat(mc, "§a[" + I18n.tr("闹钟") + "] §f" + time + " §7" + I18n.tr("时间到"));
    }

    private static void notifyTimer(Minecraft mc) {
        try {
            mc.gui.hud.setTitle(I18n.component(Component.literal("计时器")));
            mc.gui.hud.setSubtitle(I18n.component(Component.literal("时间到")));
            mc.gui.hud.setTimes(10, 90, 20);
        } catch (Throwable ignored) {
        }
        ClockToast.show("timer", "");
        ClockToast.chime(false);
        chat(mc, "§b[" + I18n.tr("计时") + "] §f" + I18n.tr("时间到"));
    }

    private static void playChime(Minecraft mc, float pitch) {
        try {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, pitch, 1f));
        } catch (Throwable ignored) {
        }
    }

    private static void chat(Minecraft mc, String text) {
        try {
            Component msg = Component.literal(text);
            if (mc.player != null) {
                mc.player.sendSystemMessage(msg);
            } else if (mc.gui != null) {
                mc.gui.chatListener().handleSystemMessage(msg, false);
            }
        } catch (Throwable ignored) {
        }
    }

    private static long nextAlarmMillis() {
        ZonedDateTime now = ZonedDateTime.now();
        ZoneId zone = now.getZone();
        LocalDateTime target = LocalDateTime.of(LocalDate.now(zone), LocalTime.of(alarmHour, alarmMinute));
        ZonedDateTime at = target.atZone(zone);
        if (!at.isAfter(now)) at = at.plusDays(1);
        return at.toInstant().toEpochMilli();
    }

    // ---------------------------------------------------------------- 存档

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("xiaolizi-clock.json");
    }

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        try {
            Path path = file();
            if (!Files.exists(path)) {
                timerRemainingMs = timerTotalSeconds * 1000L;
                return;
            }
            JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            alarmEnabled = root.has("alarmEnabled") && root.get("alarmEnabled").getAsBoolean();
            alarmHour = root.has("alarmHour") ? root.get("alarmHour").getAsInt() : alarmHour;
            alarmMinute = root.has("alarmMinute") ? root.get("alarmMinute").getAsInt() : alarmMinute;
            alarmHour = Math.floorMod(alarmHour, 24);
            alarmMinute = Math.floorMod(alarmMinute, 60);
            timerTotalSeconds = root.has("timerTotalSeconds")
                    ? Math.max(MIN_TIMER_SECONDS, Math.min(MAX_TIMER_SECONDS, root.get("timerTotalSeconds").getAsInt()))
                    : DEFAULT_TIMER_SECONDS;
            timerRemainingMs = root.has("timerRemainingMs")
                    ? Math.max(0L, root.get("timerRemainingMs").getAsLong())
                    : timerTotalSeconds * 1000L;
            timerEndAt = root.has("timerEndAt") ? root.get("timerEndAt").getAsLong() : 0L;
            timerRunning = root.has("timerRunning") && root.get("timerRunning").getAsBoolean();
            timerStarted = root.has("timerStarted") && root.get("timerStarted").getAsBoolean();
            if (timerRunning) {
                timerRemainingMs = Math.max(0L, timerEndAt - System.currentTimeMillis());
                if (timerRemainingMs <= 0L) {
                    timerRunning = false;
                    timerStarted = false;
                    timerEndAt = 0L;
                }
            }
            if (alarmEnabled) alarmNextAt = nextAlarmMillis();
        } catch (Throwable ignored) {
            timerTotalSeconds = DEFAULT_TIMER_SECONDS;
            timerRemainingMs = timerTotalSeconds * 1000L;
        }
    }

    public static void save() {
        try {
            JsonObject root = new JsonObject();
            root.addProperty("alarmEnabled", alarmEnabled);
            root.addProperty("alarmHour", alarmHour);
            root.addProperty("alarmMinute", alarmMinute);
            root.addProperty("timerTotalSeconds", timerTotalSeconds);
            root.addProperty("timerRemainingMs", timerRemainingMs());
            root.addProperty("timerEndAt", timerEndAt);
            root.addProperty("timerRunning", timerRunning);
            root.addProperty("timerStarted", timerStarted);
            Path path = file();
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(root),
                    StandardCharsets.UTF_8);
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
        } catch (Throwable ignored) {
        }
    }
}



