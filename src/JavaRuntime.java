import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Java 运行环境探测与一键安装。
 *
 * <p>启动器不再随游戏版本下载 Mojang 的 java-runtime 组件；改为启动前检查本机是否已有
 * 满足版本要求的 Java（17 / 21），缺失时用国内镜像（华为云 openjdk 镜像，实测 8 MB/s）
 * 下载官方 OpenJDK 压缩包并解压到 {@code %USERPROFILE%\.xiaolizi\java}。</p>
 */
public final class JavaRuntime {

    /** 华为云镜像：官方 OpenJDK 17 / 21（Windows x64）。 */
    public static final String URL_17 = "https://repo.huaweicloud.com/openjdk/17.0.2/openjdk-17.0.2_windows-x64_bin.zip";
    public static final String URL_21 = "https://repo.huaweicloud.com/openjdk/21.0.2/openjdk-21.0.2_windows-x64_bin.zip";

    private static final long SIZE_17 = 186216309L;

    private JavaRuntime() {}

    public interface Sink {
        void progress(long done, long total, String detail);
        boolean cancelled();
    }

    public static File managedRoot() {
        return new File(System.getProperty("user.home"), ".xiaolizi" + File.separator + "java");
    }

    /** 读取 java -version 输出中的主版本号；识别失败返回 0。 */
    public static int majorVersion(String javaExe) {
        if (javaExe == null || javaExe.trim().isEmpty()) return 0;
        File exe = new File(javaExe.trim());
        if (!exe.isFile()) return 0;
        try {
            String version = readVersion(exe);
            if (version == null || version.isEmpty()) return 0;
            if (version.startsWith("1.")) {
                int dot = version.indexOf('.', 2);
                return Integer.parseInt(dot > 0 ? version.substring(2, dot) : version.substring(2, 3));
            }
            int end = 0;
            while (end < version.length() && Character.isDigit(version.charAt(end))) end++;
            return end == 0 ? 0 : Integer.parseInt(version.substring(0, end));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private static String readVersion(File exe) throws Exception {
        List<String> command = new ArrayList<>();
        command.add(exe.getAbsolutePath());
        command.add("-version");
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String text;
        try (InputStream in = process.getInputStream()) {
            text = readAll(in);
        }
        process.waitFor();
        // 输出形如：openjdk version "17.0.2" 2022-01-18
        int quote = text.indexOf('"');
        if (quote < 0) return "";
        int close = text.indexOf('"', quote + 1);
        return close > quote ? text.substring(quote + 1, close).trim() : "";
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    /** 收集候选 java 可执行文件（配置指定、JAVA_HOME、PATH、常见安装目录、启动器自管目录）。 */
    public static List<String> candidates(String configured) {
        List<String> list = new ArrayList<>();
        String sep = File.separator;
        String exeName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java";
        if (configured != null && !configured.trim().isEmpty()) list.add(configured.trim());

        String javaHome = System.getenv("JAVA_HOME");
        if (javaHome != null && !javaHome.isEmpty()) list.add(javaHome + sep + "bin" + sep + exeName);

        File managed = managedRoot();
        File[] installed = managed.listFiles();
        if (installed != null) {
            for (File dir : installed) {
                File exe = new File(dir, "bin" + sep + exeName);
                if (exe.isFile()) list.add(exe.getAbsolutePath());
            }
        }

        File[] roots = {
            new File(System.getenv("ProgramFiles") == null ? "C:\\Program Files" : System.getenv("ProgramFiles"), "Java"),
            new File(System.getenv("ProgramFiles") == null ? "C:\\Program Files" : System.getenv("ProgramFiles"), "Eclipse Adoptium"),
            new File(System.getenv("ProgramFiles") == null ? "C:\\Program Files" : System.getenv("ProgramFiles"), "Zulu"),
            new File(System.getenv("ProgramFiles") == null ? "C:\\Program Files" : System.getenv("ProgramFiles"), "Microsoft"),
            new File("C:\\Program Files\\Java"),
            new File(System.getProperty("user.home"), ".jdks")
        };
        for (File root : roots) {
            File[] dirs = root.listFiles();
            if (dirs == null) continue;
            for (File dir : dirs) {
                File exe = new File(dir, "bin" + sep + exeName);
                if (exe.isFile()) list.add(exe.getAbsolutePath());
            }
        }

        // PATH 中的 java 放最后：很多机器上是旧版 8
        String path = System.getenv("PATH");
        if (path != null) {
            for (String part : path.split(File.pathSeparator)) {
                if (part == null || part.trim().isEmpty()) continue;
                File exe = new File(part.trim(), exeName);
                if (exe.isFile()) list.add(exe.getAbsolutePath());
            }
        }
        return list;
    }

    /** 返回第一个满足 major >= required 的 java 路径，找不到返回 null。 */
    public static String findCompatible(int required, String configured) {
        for (String candidate : candidates(configured)) {
            if (majorVersion(candidate) >= required) return candidate;
        }
        return null;
    }

    /** 从版本 json 的 javaVersion.majorVersion 推导所需 Java；缺省 17。 */
    public static int requiredFor(JsonObject versionJson) {
        try {
            if (versionJson != null && versionJson.has("javaVersion")) {
                JsonObject java = versionJson.getAsJsonObject("javaVersion");
                if (java.has("majorVersion")) return Math.max(8, java.get("majorVersion").getAsInt());
            }
        } catch (Exception ignored) {}
        return 17;
    }

    public static int requiredForFile(File versionJson) {
        if (versionJson == null || !versionJson.isFile()) return 17;
        try (InputStream in = Files.newInputStream(versionJson.toPath())) {
            JsonObject json = JsonParser.parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return requiredFor(json);
        } catch (Exception ignored) {
            return 17;
        }
    }

    /**
     * 下载并解压指定主版本的 OpenJDK，返回解压后的 java 可执行文件。
     *
     * @param major 17 或 21（其它值按 17 处理）
     */
    public static String install(int major, Sink sink) throws IOException {
        int target = major >= 21 ? 21 : 17;
        String url = target == 21 ? URL_21 : URL_17;
        File root = managedRoot();
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("无法创建目录: " + root.getAbsolutePath());
        File zip = new File(root, "openjdk-" + target + ".zip");
        File folder = new File(root, "jdk-" + target);

        if (sink != null) sink.progress(0, Math.max(1, SIZE_17), "连接镜像…");
        long known = target == 17 ? SIZE_17 : -1;
        HttpDownloader.download(url, zip, new HttpDownloader.Control() {
            public boolean isCancelled() { return sink != null && sink.cancelled(); }
            public void onBytes(long done, long total) {
                if (sink != null) sink.progress(done, total <= 0 ? Math.max(1, known) : total,
                    String.format(Locale.ROOT, "下载 OpenJDK %d · %s / %s", target,
                        LauncherAPI.formatSize(done), LauncherAPI.formatSize(total <= 0 ? known : total)));
            }
        }, 8, known);

        if (sink != null) sink.progress(zip.length(), Math.max(1, zip.length()), "解压中…");
        deleteRecursively(folder);
        if (!folder.mkdirs()) throw new IOException("无法创建目录: " + folder.getAbsolutePath());
        extract(zip, folder);
        Files.deleteIfExists(zip.toPath());

        File exe = locateExecutable(folder);
        if (exe == null) throw new IOException("解压完成但没找到 java 可执行文件");
        configTarget(target, exe);
        if (sink != null) sink.progress(1, 1, "完成");
        return exe.getAbsolutePath();
    }

    private static void configTarget(int major, File exe) {
        // 仅作为提示文件，真正写回配置由调用方完成
        try {
            File note = new File(managedRoot(), "installed-" + major + ".txt");
            Files.write(note.toPath(), exe.getAbsolutePath().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    private static File locateExecutable(File root) {
        String exeName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "java.exe" : "java";
        // 压缩包通常只含一层 jdk-17.0.2 目录
        File direct = new File(root, "bin" + File.separator + exeName);
        if (direct.isFile()) return direct;
        File[] children = root.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (!child.isDirectory()) continue;
            File exe = new File(child, "bin" + File.separator + exeName);
            if (exe.isFile()) return exe;
        }
        return null;
    }

    private static void extract(File zip, File folder) throws IOException {
        try (ZipFile archive = new ZipFile(zip)) {
            Enumeration<? extends ZipEntry> entries = archive.entries();
            Path base = folder.toPath().toRealPath();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                Path target = base.resolve(entry.getName()).normalize();
                if (!target.startsWith(base)) continue;
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    if (target.getParent() != null) Files.createDirectories(target.getParent());
                    try (InputStream in = archive.getInputStream(entry)) {
                        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }

    private static void deleteRecursively(File file) throws IOException {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteRecursively(child);
        }
        Files.deleteIfExists(file.toPath());
    }

    /** 已由启动器安装的 Java 版本列表（用于设置页展示）。 */
    public static List<String> installedByLauncher() {
        List<String> list = new ArrayList<>();
        File[] dirs = managedRoot().listFiles();
        if (dirs == null) return list;
        for (File dir : dirs) {
            if (!dir.isDirectory()) continue;
            File exe = locateExecutable(dir);
            if (exe != null) list.add(exe.getAbsolutePath() + "|" + majorVersion(exe.getAbsolutePath()));
        }
        return list;
    }
}
