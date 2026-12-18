import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Properties;

/**
 * 本地游玩档案：总时长、启动次数、连续启动天数、今日启动次数。
 *
 * <p>数据只保存在本机 {@code ~/.xiaolizi/play-stats.properties}，不上传。
 * 连续天数（streak）按自然日计算：今天启动过就不再增长，昨天启动过 +1，断档则重置为 1。</p>
 */
public final class PlayStats {

    private static final Object LOCK = new Object();
    private static Properties data;

    private PlayStats() {}

    private static File file() {
        return new File(System.getProperty("user.home"), ".xiaolizi" + File.separator + "play-stats.properties");
    }

    private static Properties data() {
        synchronized (LOCK) {
            if (data == null) {
                data = new Properties();
                File f = file();
                if (f.isFile()) {
                    try (Reader reader = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
                        data.load(reader);
                    } catch (IOException ignored) {}
                }
            }
            return data;
        }
    }

    private static void flush() {
        synchronized (LOCK) {
            File f = file();
            File parent = f.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            try (Writer writer = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
                data().store(writer, "Xiaolizi launcher play stats");
            } catch (IOException ignored) {}
        }
    }

    /** 记录一次启动：更新总次数、今日次数、连续天数。 */
    public static void recordLaunch() {
        synchronized (LOCK) {
            Properties p = data();
            LocalDate today = LocalDate.now();
            String lastDay = p.getProperty("lastDay", "");
            int streak = intOf(p.getProperty("streak", "0"));
            String todayKey = "day." + today;
            int todayCount = intOf(p.getProperty(todayKey, "0")) + 1;

            if (today.toString().equals(lastDay)) {
                // 今天已经启动过，streak 保持
                if (streak <= 0) streak = 1;
            } else {
                LocalDate last = null;
                try { last = LocalDate.parse(lastDay); } catch (Exception ignored) {}
                if (last != null && ChronoUnit.DAYS.between(last, today) == 1) streak = Math.max(1, streak) + 1;
                else streak = 1;
            }
            p.setProperty("lastDay", today.toString());
            p.setProperty("streak", String.valueOf(streak));
            p.setProperty("bestStreak", String.valueOf(Math.max(streak, intOf(p.getProperty("bestStreak", "0")))));
            p.setProperty("launches", String.valueOf(intOf(p.getProperty("launches", "0")) + 1));
            p.setProperty(todayKey, String.valueOf(todayCount));
            p.setProperty("firstDay", p.getProperty("firstDay", today.toString()));
            pruneOldDays(p, today);
            flush();
        }
    }

    /** 记录一段游戏时长（毫秒），同时累计到对应版本。 */
    public static void recordSession(String versionId, long millis) {
        if (millis <= 0) return;
        synchronized (LOCK) {
            Properties p = data();
            p.setProperty("totalMillis", String.valueOf(longOf(p.getProperty("totalMillis", "0")) + millis));
            if (versionId != null && !versionId.isEmpty()) {
                String key = "version." + versionId + ".millis";
                p.setProperty(key, String.valueOf(longOf(p.getProperty(key, "0")) + millis));
                String countKey = "version." + versionId + ".sessions";
                p.setProperty(countKey, String.valueOf(intOf(p.getProperty(countKey, "0")) + 1));
            }
            flush();
        }
    }

    private static void pruneOldDays(Properties p, LocalDate today) {
        // 只保留最近 60 天的每日记录，避免文件无限膨胀
        LocalDate limit = today.minusDays(60);
        for (String key : new java.util.ArrayList<>(p.stringPropertyNames())) {
            if (!key.startsWith("day.")) continue;
            try {
                if (LocalDate.parse(key.substring(4)).isBefore(limit)) p.remove(key);
            } catch (Exception ignored) {}
        }
    }

    public static long totalMillis() { return longOf(data().getProperty("totalMillis", "0")); }
    public static int launches() { return intOf(data().getProperty("launches", "0")); }
    public static int streak() { return intOf(data().getProperty("streak", "0")); }
    public static int bestStreak() { return intOf(data().getProperty("bestStreak", "0")); }
    public static int todayLaunches() { return intOf(data().getProperty("day." + LocalDate.now(), "0")); }
    public static long versionMillis(String versionId) {
        return versionId == null ? 0 : longOf(data().getProperty("version." + versionId + ".millis", "0"));
    }
    public static int versionSessions(String versionId) {
        return versionId == null ? 0 : intOf(data().getProperty("version." + versionId + ".sessions", "0"));
    }

    /** 人类可读时长：3 小时 24 分 / 12 分钟。 */
    public static String human(long millis) {
        long minutes = millis / 60000L;
        if (minutes < 1) return "不到 1 分钟";
        if (minutes < 60) return minutes + " 分钟";
        long hours = minutes / 60;
        long rest = minutes % 60;
        return rest == 0 ? hours + " 小时" : hours + " 小时 " + rest + " 分";
    }

    private static int intOf(String value) {
        try { return Integer.parseInt(value.trim()); } catch (Exception ex) { return 0; }
    }

    private static long longOf(String value) {
        try { return Long.parseLong(value.trim()); } catch (Exception ex) { return 0; }
    }
}
