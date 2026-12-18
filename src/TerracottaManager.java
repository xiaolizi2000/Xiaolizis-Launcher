import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

public final class TerracottaManager {
    private static final String GITEE_RELEASE_API = "https://gitee.com/api/v5/repos/burningtnt/Terracotta/releases/latest";
    private static final String RELEASE_API = "https://api.github.com/repos/burningtnt/Terracotta/releases/latest";
    private static final String USER_AGENT = "XiaoliziLauncher";
    private static final long MAX_TAR_ENTRY_SIZE = 128L * 1024 * 1024;

    private TerracottaManager() {}

    public static File getInstallDirectory() {
        String appData = System.getenv("LOCALAPPDATA");
        File base = appData == null || appData.trim().isEmpty()
            ? new File(System.getProperty("user.home"), ".local/share")
            : new File(appData);
        return new File(base, "XiaoliziLauncher/Terracotta");
    }

    /** 不抛异常地判断是否已安装，供 UI 判断是否需要下载。 */
    public static boolean isInstalledSafe() {
        try { return findInstalledExecutable() != null; } catch (Exception ignored) { return false; }
    }

    public static File findInstalledExecutable() throws IOException {
        File root = getInstallDirectory();
        if (!root.exists()) return null;
        if (!root.isDirectory()) throw new IOException("Terracotta install path is not a directory: " + root);
        File[] versions = root.listFiles(File::isDirectory);
        if (versions == null) throw new IOException("Unable to read Terracotta install directory: " + root);
        java.util.Arrays.sort(versions, (left, right) -> Long.compare(right.lastModified(), left.lastModified()));
        for (File version : versions) {
            File executable = findExecutable(version);
            if (executable != null) return executable;
        }
        return null;
    }

    public static String getLatestVersion() throws Exception {
        return getLatestAsset().version;
    }

    public static File downloadAndInstall(LauncherAPI.ProgressListener listener) throws Exception {
        ReleaseAsset asset = getLatestAsset();
        File installRoot = getInstallDirectory();
        Files.createDirectories(installRoot.toPath());
        File versionDir = new File(installRoot, asset.version);
        // 目录还没建出来时 findExecutable 会抛 NoSuchFileException，这里必须先判断存在
        File installed = versionDir.isDirectory() ? findExecutable(versionDir) : null;
        if (installed != null) return installed;

        File archive = new File(installRoot, "terracotta-" + asset.version + ".tar.gz");
        File temporaryArchive = new File(installRoot, "terracotta-" + asset.version + ".download");
        try {
            try {
                download(asset.url, temporaryArchive, listener);
            } catch (IOException mirrorError) {
                if (!asset.giteeMirror) throw mirrorError;
                if (listener != null) listener.onProgress(0, "Gitee 镜像不可用，改用 GitHub");
                // 先按固定命名拼 GitHub 直链，省掉一次 API 请求（GitHub API 容易限流）
                String githubUrl = "https://github.com/burningtnt/Terracotta/releases/download/v" + asset.version
                    + "/terracotta-" + asset.version + "-" + asset.platform + "-pkg.tar.gz";
                try {
                    download(githubUrl, temporaryArchive, listener);
                } catch (IOException githubError) {
                    githubError.addSuppressed(mirrorError);
                    ReleaseAsset githubAsset = findReleaseAsset(
                        httpGet("https://api.github.com/repos/burningtnt/Terracotta/releases/tags/v" + asset.version),
                        asset.platform, false);
                    download(githubAsset.url, temporaryArchive, listener);
                }
            }
            Files.move(temporaryArchive.toPath(), archive.toPath(), StandardCopyOption.REPLACE_EXISTING);
            Files.createDirectories(versionDir.toPath());
            extractWindowsPackage(archive, versionDir);
            File executable = findExecutable(versionDir);
            if (executable == null) throw new IOException("Terracotta package did not contain its Windows executable.");
            Files.deleteIfExists(archive.toPath());
            return executable;
        } catch (Exception ex) {
            Files.deleteIfExists(temporaryArchive.toPath());
            throw ex;
        }
    }

    public static Process launch(File executable) throws IOException {
        if (executable == null || !executable.isFile()) throw new IOException("Terracotta is not installed.");
        File log = new File(executable.getParentFile(), "terracotta.log");
        return new ProcessBuilder(executable.getAbsolutePath())
            .directory(executable.getParentFile())
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(log))
            .start();
    }

    private static ReleaseAsset getLatestAsset() throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) throw new IOException("Automatic Terracotta installation currently supports Windows only.");
        String platform = arch.contains("aarch64") || arch.contains("arm64") ? "windows-arm64" : "windows-x86_64";
        Exception mirrorError;
        try {
            return findReleaseAsset(httpGet(GITEE_RELEASE_API), platform, true);
        } catch (Exception ex) {
            mirrorError = ex;
        }
        try {
            return findReleaseAsset(httpGet(RELEASE_API), platform, false);
        } catch (Exception officialError) {
            officialError.addSuppressed(mirrorError);
            throw officialError;
        }
    }

    private static ReleaseAsset findReleaseAsset(String releaseJson, String platform, boolean mirror) throws IOException {
        JsonObject release;
        try {
            release = JsonParser.parseString(releaseJson).getAsJsonObject();
        } catch (RuntimeException ex) {
            throw new IOException("Invalid Terracotta release metadata.", ex);
        }
        if (!release.has("tag_name") || !release.has("assets")) {
            throw new IOException("Terracotta release metadata is missing its tag or assets.");
        }
        String tag = release.get("tag_name").getAsString();
        String version = tag.replaceFirst("^v", "");
        if (!version.matches("[A-Za-z0-9._-]+")) throw new IOException("Invalid Terracotta release version.");
        JsonArray assets = release.getAsJsonArray("assets");
        if (assets == null) throw new IOException("Terracotta release has no assets.");
        for (JsonElement element : assets) {
            JsonObject asset = element.getAsJsonObject();
            String name = asset.get("name").getAsString();
            if (name.equals("terracotta-" + version + "-" + platform + "-pkg.tar.gz")) {
                String downloadUrl = asset.get("browser_download_url").getAsString();
                return new ReleaseAsset(version, downloadUrl, platform, mirror);
            }
        }
        throw new IOException("No Terracotta release package found for " + platform + " in " + (mirror ? "Gitee mirror" : "GitHub") + ".");
    }

    private static String httpGet(String url) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestProperty("User-Agent", USER_AGENT);
        connection.setRequestProperty("Accept", "application/vnd.github+json");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(20000);
        try {
            int responseCode = connection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException("Terracotta release lookup failed with HTTP " + responseCode
                    + " from " + connection.getURL() + ": " + readErrorBody(connection));
            }
            try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toString(StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static void download(String url, File output, LauncherAPI.ProgressListener listener) throws IOException {
        final LauncherAPI.ProgressListener progress = listener;
        try {
            HttpDownloader.download(url, output, new HttpDownloader.Control() {
                @Override public boolean isCancelled() { return false; }
                @Override public void onBytes(long done, long total) {
                    if (progress == null || total <= 0) return;
                    progress.onProgress((int) Math.min(100, done * 100 / total),
                        LauncherAPI.formatSize(done) + " / " + LauncherAPI.formatSize(total));
                }
            }, 4);
        } catch (IOException ex) {
            throw new IOException("陶瓦安装包下载失败（" + url + "）：" + ex.getMessage(), ex);
        }
        try (InputStream archive = Files.newInputStream(output.toPath())) {
            if (archive.read() != 0x1f || archive.read() != 0x8b) {
                throw new IOException("陶瓦安装包不是有效的 gzip 压缩包，可能是镜像返回了错误页面。");
            }
        }
        if (output.length() == 0) throw new IOException("陶瓦安装包为空。");
    }

    private static String readErrorBody(HttpURLConnection connection) {
        InputStream error = connection.getErrorStream();
        if (error == null) return "no response body";
        try (InputStream input = error; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int remaining = 4096;
            int read;
            while (remaining > 0 && (read = input.read(buffer, 0, Math.min(buffer.length, remaining))) != -1) {
                output.write(buffer, 0, read);
                remaining -= read;
            }
            return output.toString(StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
        } catch (IOException ex) {
            return "unable to read response body: " + ex.getMessage();
        }
    }

    private static void extractWindowsPackage(File archive, File destination) throws IOException {
        Path root = destination.toPath().toAbsolutePath().normalize();
        try (GZIPInputStream gzip = new GZIPInputStream(new BufferedInputStream(Files.newInputStream(archive.toPath())))) {
            byte[] header = new byte[512];
            while (readBlock(gzip, header)) {
                if (isZeroBlock(header)) break;
                String name = readString(header, 0, 100);
                String prefix = readString(header, 345, 155);
                if (!prefix.isEmpty()) name = prefix + "/" + name;
                long size = parseOctal(header, 124, 12);
                int type = header[156] & 0xff;
                Path output = root.resolve(name).normalize();
                if (!output.startsWith(root) || name.startsWith("/") || name.contains("\\")
                        || name.matches("^[A-Za-z]:.*")) {
                    throw new IOException("Unsafe path in Terracotta archive: " + name);
                }
                if (size > MAX_TAR_ENTRY_SIZE) throw new IOException("Terracotta archive entry is too large: " + name);
                if (type == 0 || type == '0') {
                    Files.createDirectories(output.getParent());
                    try (BufferedOutputStream file = new BufferedOutputStream(Files.newOutputStream(output))) {
                        copyExactly(gzip, file, size);
                    }
                } else {
                    skipExactly(gzip, size);
                }
                long padding = (512 - (size % 512)) % 512;
                skipExactly(gzip, padding);
            }
        }
    }

    private static boolean readBlock(InputStream input, byte[] block) throws IOException {
        int offset = 0;
        while (offset < block.length) {
            int read = input.read(block, offset, block.length - offset);
            if (read < 0) {
                if (offset == 0) return false;
                throw new IOException("Truncated Terracotta tar archive.");
            }
            offset += read;
        }
        return true;
    }

    private static boolean isZeroBlock(byte[] block) {
        for (byte value : block) if (value != 0) return false;
        return true;
    }

    private static String readString(byte[] data, int offset, int length) {
        int end = offset;
        while (end < offset + length && data[end] != 0) end++;
        return new String(data, offset, end - offset, StandardCharsets.UTF_8);
    }

    private static long parseOctal(byte[] data, int offset, int length) throws IOException {
        String value = readString(data, offset, length).trim();
        if (value.isEmpty()) return 0;
        try { return Long.parseLong(value, 8); }
        catch (NumberFormatException ex) { throw new IOException("Invalid tar entry size.", ex); }
    }

    private static void copyExactly(InputStream input, BufferedOutputStream output, long size) throws IOException {
        byte[] buffer = new byte[32768];
        long remaining = size;
        while (remaining > 0) {
            int read = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
            if (read < 0) throw new IOException("Truncated Terracotta tar entry.");
            output.write(buffer, 0, read);
            remaining -= read;
        }
    }

    private static void skipExactly(InputStream input, long size) throws IOException {
        long remaining = size;
        while (remaining > 0) {
            long skipped = input.skip(remaining);
            if (skipped <= 0) {
                if (input.read() < 0) throw new IOException("Truncated Terracotta tar archive.");
                skipped = 1;
            }
            remaining -= skipped;
        }
    }

    private static File findExecutable(File versionDirectory) throws IOException {
        try (java.util.stream.Stream<Path> paths = Files.walk(versionDirectory.toPath())) {
            return paths.filter(path -> Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                .filter(path -> {
                    String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                    return name.equals("terracotta.exe") || (name.startsWith("terracotta-") && name.endsWith(".exe"));
                })
                .map(Path::toFile)
                .findFirst().orElse(null);
        }
    }

    private static final class ReleaseAsset {
        private final String version;
        private final String url;
        private final String platform;
        private final boolean giteeMirror;
        private ReleaseAsset(String version, String url, String platform, boolean giteeMirror) {
            this.version = version;
            this.url = url;
            this.platform = platform;
            this.giteeMirror = giteeMirror;
        }
    }
}
