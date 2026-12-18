import java.io.File;
import java.io.IOException;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.BiConsumer;

public final class LauncherActivityLog {
    public enum Level {
        INFO("信息"), ACTION("操作"), DOWNLOAD("下载"), SUCCESS("成功"),
        WARNING("警告"), GAME("游戏"), ERROR("错误");

        private final String label;

        Level(String label) { this.label = label; }
    }

    private static final Object LOCK = new Object();
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final java.util.regex.Pattern SECRET = java.util.regex.Pattern.compile(
        "(?i)(access[_-]?token|refresh[_-]?token|client[_-]?token|password|authorization)(\\s*\\\"?\\s*[:=]\\s*\\\"?)([^\\s,;\\\"'}]+)");
    private static File logFile;
    private static BiConsumer<Level, String> uiSink;

    private LauncherActivityLog() {}

    public static void initialize(File file, BiConsumer<Level, String> sink) throws IOException {
        java.util.ArrayDeque<String> recent = new java.util.ArrayDeque<>();
        synchronized (LOCK) {
            logFile = file.getCanonicalFile();
            uiSink = sink;
            File parent = logFile.getParentFile();
            if (parent != null) Files.createDirectories(parent.toPath());
            if (logFile.isFile()) {
                try (BufferedReader reader = Files.newBufferedReader(logFile.toPath(), StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (recent.size() == 500) recent.removeFirst();
                        recent.addLast(line);
                    }
                }
            }
        }
        for (String line : recent) {
            Level level = levelFromStoredLine(line);
            sink.accept(level, line);
        }
        info("启动器日志已启用，日志文件：" + logFile.getAbsolutePath());
    }

    public static void info(String message) { write(Level.INFO, message); }
    public static void action(String message) { write(Level.ACTION, message); }
    public static void download(String message) { write(Level.DOWNLOAD, message); }
    public static void success(String message) { write(Level.SUCCESS, message); }
    public static void warning(String message) { write(Level.WARNING, message); }
    public static void game(String message) { write(Level.GAME, message); }
    public static void error(String message) { write(Level.ERROR, message); }

    private static void write(Level level, String message) {
        String safeMessage = redact(message == null ? "" : message);
        level = classify(level, safeMessage);
        String line = TIMESTAMP.format(LocalDateTime.now()) + " [" + level.label + "] " + safeMessage;
        synchronized (LOCK) {
            if (logFile != null) {
                try {
                    Files.writeString(logFile.toPath(), line + System.lineSeparator(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                } catch (IOException ex) {
                    System.err.println("无法写入启动器日志 " + logFile + ": " + ex.getMessage());
                }
            }
        }
        BiConsumer<Level, String> sink = uiSink;
        if (sink != null) sink.accept(level, line);
    }

    private static Level classify(Level level, String message) {
        if (level == Level.ERROR || level == Level.GAME) return level;
        String text = message.toLowerCase(java.util.Locale.ROOT);
        if (text.contains("警告") || text.contains("warning") || text.contains("warn:")) return Level.WARNING;
        if (text.contains("失败") || text.contains("安装成功") || text.contains("下载完成")
                || text.contains("启动成功") || text.contains("正常退出") || text.contains("登录成功")
                || text.contains("已保存") || text.contains("已生成并启用")) {
            return text.contains("失败") ? Level.ERROR : Level.SUCCESS;
        }
        if (text.contains("开始下载") || text.contains("开始安装") || text.contains("下载器")
                || text.contains("下载 ") || text.contains("下载:") || text.contains("下载：")
                || text.contains("正在下载") || text.contains("已下载")) return Level.DOWNLOAD;
        if (text.contains("用户操作")) return Level.ACTION;
        return level;
    }

    private static Level levelFromStoredLine(String line) {
        for (Level level : Level.values()) {
            if (line.contains("[" + level.label + "]")) return level;
        }
        return classify(Level.INFO, line);
    }

    private static String redact(String value) {
        return SECRET.matcher(value).replaceAll("$1$2<已隐藏>");
    }

    public static void exportTo(File destination) throws IOException {
        synchronized (LOCK) {
            if (logFile == null) throw new IOException("启动器日志尚未初始化。");
            File target = destination.getCanonicalFile();
            if (target.equals(logFile)) throw new IOException("导出目标不能与当前日志文件相同。");
            File parent = target.getParentFile();
            if (parent != null) Files.createDirectories(parent.toPath());
            Files.copy(logFile.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static File getLogFile() {
        synchronized (LOCK) {
            return logFile;
        }
    }
}
