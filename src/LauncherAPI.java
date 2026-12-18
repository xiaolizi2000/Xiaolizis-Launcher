import com.google.gson.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;
import java.awt.Image;
import java.awt.image.BufferedImage;

public class LauncherAPI {
    private static final Map<String, ImageIcon> RESOURCE_ICON_CACHE = new ConcurrentHashMap<>();
    private static final String BMCLAPI_BASE = "https://bmclapi2.bangbang93.com";

    public interface Logger { void log(String msg); void logError(String msg); }
    public interface ProgressListener { void onProgress(int percent, String detail); }

    public static Properties loadConfig() {
        Properties config = new Properties();
        File configFile = new File("launcher.properties");
        if (!configFile.exists()) {
            try { Files.write(configFile.toPath(), "# 配置\nversionId=1.21.1\nusername=Xiaolizi6767\nmaxMemory=2G\ngameDir=\njavaPath=\ndownloadThreads=16".getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) {}
        }
        try (Reader r = new InputStreamReader(new FileInputStream(configFile), StandardCharsets.UTF_8)) { config.load(r); } catch (Exception ignored) {}
        return config;
    }

    public static void saveConfig(Properties config) {
        try (Writer w = new OutputStreamWriter(new FileOutputStream("launcher.properties"), StandardCharsets.UTF_8)) { config.store(w, "MinimalLauncher"); } catch (Exception ignored) {}
    }

    public static File getMinecraftDir(Properties config) {
        String d = config.getProperty("gameDir", "").trim();
        if (!d.isEmpty()) return new File(d).getAbsoluteFile();
        String a = System.getenv("APPDATA");
        return new File(a != null ? a : System.getProperty("user.home"), ".minecraft");
    }

    public static File getGameDirectory(Properties config, String versionId) {
        File mcDir = getMinecraftDir(config);
        File instanceDir = new File(mcDir, "launcher-instances/" + versionId);
        return ModpackManager.hasInstanceMarker(instanceDir) ? instanceDir : mcDir;
    }

    /** 启动器版本号，写进共享文件给模组显示。 */
    public static final String LAUNCHER_VERSION = "1.4.1";

    /**
     * 把身份 + 音乐设置写进游戏目录的 launcher.properties。
     * 模组（LauncherInfo / MusicSync）读同一份，所以启动器里改了音乐，游戏里就是同一个值。
     * 文件里已有的其它键原样保留。
     */
    public static void syncLauncherProperties(Properties config, File gameDirectory) {
        if (gameDirectory == null) return;
        try {
            Files.createDirectories(gameDirectory.toPath());
            File f = new File(gameDirectory, "launcher.properties");
            Properties p = new Properties();
            if (f.isFile()) {
                try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) { p.load(r); } catch (Exception ignored) {}
            }
            p.setProperty("launcher.version", LAUNCHER_VERSION);
            p.setProperty("versionId", config.getProperty("versionId", ""));
            p.setProperty("username", config.getProperty("username", ""));
            p.setProperty("maxMemory", config.getProperty("maxMemory", "2G"));
            String accent = config.getProperty("theme.accent", "");
            if (!accent.isEmpty()) p.setProperty("theme.accent", accent);
            p.setProperty("music.enabled", config.getProperty("music.enabled", "true"));
            p.setProperty("music.volume", config.getProperty("music.volume", "70"));
            p.setProperty("music.folder", config.getProperty("music.folder", "music"));
            p.setProperty("music.cardSeconds", config.getProperty("music.cardSeconds", "5"));
            p.setProperty("music.cardAnim", config.getProperty("music.cardAnim", "0.9"));
            p.setProperty("music.flatBar", config.getProperty("music.flatBar", "true"));
            p.setProperty("music.duckVanilla", config.getProperty("music.duckVanilla", "true"));
            p.setProperty("music.loop", config.getProperty("music.loop", "list"));
            p.setProperty("music.deepScan", config.getProperty("music.deepScan", "false"));
            p.setProperty("music.modCaption", config.getProperty("music.modCaption", "true"));
            try (Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8)) {
                p.store(w, "Xiaolizi launcher / companion shared settings");
            }
        } catch (Exception ignored) {}
    }

    /** 读游戏目录里那份共享设置（启动器音乐页显示当前值用）。 */
    public static Properties readLauncherProperties(Properties config) {
        Properties p = new Properties();
        try {
            File f = new File(getGameDirectory(config, config.getProperty("versionId", "1.21.1")), "launcher.properties");
            if (f.isFile()) {
                try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) { p.load(r); }
            }
        } catch (Exception ignored) {}
        return p;
    }

    public static String getLoaderForVersion(String versionId, Properties config) throws Exception {
        JsonObject version = loadAndMergeVersion(versionId, getMinecraftDir(config).getAbsolutePath());
        if (!version.has("libraries")) return "Vanilla";
        for (JsonElement element : version.getAsJsonArray("libraries")) {
            String name = element.getAsJsonObject().get("name").getAsString().toLowerCase(Locale.ROOT);
            if (name.startsWith("net.neoforged:neoforge:")) return "NeoForge";
            if (name.startsWith("net.minecraftforge:forge:")) return "Forge";
            if (name.startsWith("net.fabricmc:fabric-loader:")) return "Fabric";
        }
        return "Vanilla";
    }

    public static String getBaseMinecraftVersionId(String versionId, Properties config) throws Exception {
        JsonObject version = loadAndMergeVersion(versionId, getMinecraftDir(config).getAbsolutePath());
        if (version.has("inheritsFrom")) return version.get("inheritsFrom").getAsString();
        if (version.has("libraries")) {
            for (JsonElement element : version.getAsJsonArray("libraries")) {
                String name = element.getAsJsonObject().has("name")
                    ? element.getAsJsonObject().get("name").getAsString() : "";
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.startsWith("net.minecraftforge:forge:")) {
                    String loaderVersion = name.substring(name.lastIndexOf(':') + 1);
                    int separator = loaderVersion.indexOf('-');
                    if (separator > 0) return loaderVersion.substring(0, separator);
                }
                if (lower.startsWith("net.neoforged:neoforge:")) {
                    String loaderVersion = name.substring(name.lastIndexOf(':') + 1);
                    String[] parts = loaderVersion.split("\\.", 4);
                    if (parts.length >= 3) return parts[0] + "." + parts[1] + "." + parts[2];
                }
            }
        }
        return versionId;
    }

    public static Properties getVersionConfig(String versionId, Properties config) {
        Properties result = new Properties();
        result.putAll(config);
        for (String key : new String[]{"javaPath", "maxMemory"}) {
            String value = config.getProperty("version." + versionId + "." + key);
            if (value != null && !value.trim().isEmpty()) result.setProperty(key, value.trim());
        }
        return result;
    }

    public static File getLauncherImageDirectory() {
        List<File> candidates = new ArrayList<>();
        candidates.add(new File(System.getProperty("user.dir"), "img"));
        try {
            java.security.CodeSource source = LauncherAPI.class.getProtectionDomain().getCodeSource();
            if (source != null) {
                File location = new File(source.getLocation().toURI());
                File base = location.isDirectory() ? location : location.getParentFile();
                if (base != null) {
                    candidates.add(new File(base, "img"));
                    File parent = base.getParentFile();
                    if (parent != null) {
                        candidates.add(new File(parent, "img"));
                        candidates.add(new File(parent, "content/img"));
                        File grandparent = parent.getParentFile();
                        if (grandparent != null) candidates.add(new File(grandparent, "content/img"));
                    }
                }
            }
        } catch (URISyntaxException | SecurityException ex) {
            // Fall back to the working-directory candidate when running from an unusual class loader.
        }
        for (File candidate : candidates) if (candidate.isDirectory()) return candidate;
        return candidates.get(0);
    }

    public static File getLauncherResourceDirectory() {
        List<File> candidates = new ArrayList<>();
        candidates.add(new File(System.getProperty("user.dir"), "res"));
        try {
            java.security.CodeSource source = LauncherAPI.class.getProtectionDomain().getCodeSource();
            if (source != null) {
                File location = new File(source.getLocation().toURI());
                File base = location.isDirectory() ? location : location.getParentFile();
                if (base != null) {
                    candidates.add(new File(base, "res"));
                    File parent = base.getParentFile();
                    if (parent != null) {
                        candidates.add(new File(parent, "res"));
                        candidates.add(new File(parent, "content/res"));
                        File grandparent = parent.getParentFile();
                        if (grandparent != null) candidates.add(new File(grandparent, "content/res"));
                    }
                }
            }
        } catch (URISyntaxException | SecurityException ex) {
            // Fall back to the working-directory candidate when running from an unusual class loader.
        }
        for (File candidate : candidates) if (candidate.isDirectory()) return candidate;
        return candidates.get(0);
    }

    public static ImageIcon getLauncherIcon(String resourceName, int size) {
        String key = resourceName + ":" + size;
        return RESOURCE_ICON_CACHE.computeIfAbsent(key, ignored -> {
            File directory = getLauncherResourceDirectory();
            File imageFile = new File(directory, resourceName + "@2x.png");
            if (!imageFile.isFile()) imageFile = new File(directory, resourceName + ".png");
            if (!imageFile.isFile()) return null;
            try {
                BufferedImage image = ImageIO.read(imageFile);
                if (image == null) return null;
                return new ImageIcon(image.getScaledInstance(size, size, Image.SCALE_SMOOTH));
            } catch (IOException ex) {
                return null;
            }
        });
    }

    public static ImageIcon getVersionIcon(String versionId, int size) {
        String id = versionId == null ? "" : versionId.toLowerCase(Locale.ROOT);
        String resource = id.contains("neoforge") ? "neoforge"
            : id.contains("legacyfabric") ? "legacyfabric"
            : id.contains("fabric") ? "fabric"
            : id.contains("cleanroom") ? "cleanroom"
            : id.contains("optifine") ? "optifine"
            : id.contains("forge") ? "forge"
            : id.contains("april") || id.contains("infinite") ? "april_fools"
            : "grass";
        ImageIcon icon = getLauncherIcon(resource, size);
        return icon != null ? icon : getLauncherIcon("grass", size);
    }

    public static ImageIcon getMinecraftVersionIcon(String versionId, String versionType, int size) {
        String id = versionId == null ? "" : versionId.toLowerCase(Locale.ROOT);
        String type = versionType == null ? "" : versionType.toLowerCase(Locale.ROOT);
        String resource = id.contains("april") || id.contains("infinite") ? "april_fools"
            : "snapshot".equals(type) ? "command"
            : "old_beta".equals(type) ? "chest"
            : "old_alpha".equals(type) ? "chicken"
            : "release".equals(type) ? "grass"
            : null;
        if (resource == null) return getVersionIcon(versionId, size);
        ImageIcon icon = getLauncherIcon(resource, size);
        return icon != null ? icon : getVersionIcon(versionId, size);
    }

    public static File getMetadataCacheFile(String url, Properties config) throws Exception {
        File directory = new File(getMinecraftDir(config), "cache/xiaolizi/metadata");
        String hash = sha256(url.getBytes(StandardCharsets.UTF_8));
        return new File(directory, hash + ".json");
    }

    public static String readCachedText(File cacheFile) throws IOException {
        if (cacheFile == null || !cacheFile.isFile() || cacheFile.length() == 0) return null;
        return Files.readString(cacheFile.toPath(), StandardCharsets.UTF_8);
    }

    public static boolean refreshCachedText(String url, File cacheFile) throws Exception {
        synchronized (cacheFile.getAbsolutePath().intern()) {
            Files.createDirectories(cacheFile.toPath().toAbsolutePath().getParent());
            File validatorFile = new File(cacheFile.getAbsolutePath() + ".http");
            Properties validators = new Properties();
            if (validatorFile.isFile()) {
                try (Reader reader = Files.newBufferedReader(validatorFile.toPath(), StandardCharsets.UTF_8)) {
                    validators.load(reader);
                }
            }

            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestProperty("User-Agent", "Xiaolizi-Launcher/1.0");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setUseCaches(false);
            if (validators.containsKey("etag")) connection.setRequestProperty("If-None-Match", validators.getProperty("etag"));
            if (validators.containsKey("lastModified")) connection.setRequestProperty("If-Modified-Since", validators.getProperty("lastModified"));
            try {
                int response = connection.getResponseCode();
                if (response == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    if (!cacheFile.isFile() || cacheFile.length() == 0) {
                        throw new IOException("Server returned 304 but no metadata cache exists for " + url);
                    }
                    return false;
                }
                if (response != HttpURLConnection.HTTP_OK) {
                    throw new IOException("Metadata request failed with HTTP " + response + ": " + url);
                }
                byte[] content;
                try (InputStream input = connection.getInputStream()) {
                    content = input.readAllBytes();
                }
                if (content.length == 0) throw new IOException("Metadata response was empty: " + url);
                validateMetadata(content, url);
                boolean changed = !cacheFile.isFile() || !Arrays.equals(content, Files.readAllBytes(cacheFile.toPath()));
                if (changed) writeAtomically(cacheFile.toPath(), content);

                Properties updatedValidators = new Properties();
                String etag = connection.getHeaderField("ETag");
                String lastModified = connection.getHeaderField("Last-Modified");
                if (etag == null) etag = validators.getProperty("etag");
                if (lastModified == null) lastModified = validators.getProperty("lastModified");
                if (etag != null) updatedValidators.setProperty("etag", etag);
                if (lastModified != null) updatedValidators.setProperty("lastModified", lastModified);
                ByteArrayOutputStream validatorBytes = new ByteArrayOutputStream();
                updatedValidators.store(validatorBytes, "HTTP metadata validators");
                writeAtomically(validatorFile.toPath(), validatorBytes.toByteArray());
                return changed;
            } finally {
                connection.disconnect();
            }
        }
    }

    private static void validateMetadata(byte[] content, String url) throws IOException {
        String text = new String(content, StandardCharsets.UTF_8).trim();
        if (text.startsWith("<")) {
            if (!text.contains("<metadata") || !text.contains("<versioning")) {
                throw new IOException("Invalid XML metadata response: " + url);
            }
            return;
        }
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject() && !parsed.isJsonArray()) {
                throw new IOException("Metadata JSON must be an object or array: " + url);
            }
        } catch (RuntimeException ex) {
            throw new IOException("Invalid JSON metadata response: " + url, ex);
        }
    }

    private static void writeAtomically(Path destination, byte[] content) throws IOException {
        Path temporary = destination.resolveSibling(destination.getFileName() + ".tmp");
        Files.write(temporary, content);
        try {
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String sha256(byte[] input) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(input);
        StringBuilder result = new StringBuilder(digest.length * 2);
        for (byte value : digest) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    public static String getGameJava(Properties config) {
        String p = config.getProperty("javaPath", "").trim();
        return !p.isEmpty() ? p : System.getProperty("java.home") + File.separator + "bin" + File.separator + (System.getProperty("os.name").toLowerCase().contains("win") ? "java.exe" : "java");
    }

    public static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestProperty("User-Agent", "Xiaolizi-Launcher-API/1.0");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        try {
            int status = conn.getResponseCode();
            InputStream response = status >= 200 && status < 300 ? conn.getInputStream() : conn.getErrorStream();
            String body = "";
            if (response != null) {
                try (InputStream in = response; Scanner scanner = new Scanner(in, StandardCharsets.UTF_8.name())) {
                    scanner.useDelimiter("\\A");
                    if (scanner.hasNext()) body = scanner.next();
                }
            }
            if (status < 200 || status >= 300) {
                throw new IOException("HTTP " + status + " from " + urlStr
                    + (body.isEmpty() ? "" : ": " + body.substring(0, Math.min(body.length(), 300))));
            }
            return body;
        } finally {
            conn.disconnect();
        }
    }

    private static String mirrorUrl(String url) {
        try {
            java.net.URI uri = java.net.URI.create(url);
            String host = uri.getHost();
            if (host == null) return url;
            String path = uri.getRawPath() == null ? "" : uri.getRawPath();
            String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
            String fragment = uri.getRawFragment() == null ? "" : "#" + uri.getRawFragment();
            if ("resources.download.minecraft.net".equalsIgnoreCase(host)) {
                return BMCLAPI_BASE + "/assets" + path + query + fragment;
            }
            if (isMavenMirrorHost(host)) {
                return BMCLAPI_BASE + "/maven" + path + query + fragment;
            }
            if (("launchermeta.mojang.com".equalsIgnoreCase(host)
                    || "piston-meta.mojang.com".equalsIgnoreCase(host))
                    && path.endsWith("/version_manifest_v2.json")) {
                return BMCLAPI_BASE + "/mc/game/version_manifest_v2.json" + query + fragment;
            }
            if ("launchermeta.mojang.com".equalsIgnoreCase(host)
                    || "piston-meta.mojang.com".equalsIgnoreCase(host)
                    || "piston-data.mojang.com".equalsIgnoreCase(host)
                    || "launcher.mojang.com".equalsIgnoreCase(host)) {
                java.util.regex.Matcher versionJson = java.util.regex.Pattern
                    .compile("/v1/packages/[0-9a-fA-F]+/([0-9][^/]*?)\\.json$")
                    .matcher(path);
                if (versionJson.find()) {
                    return BMCLAPI_BASE + "/version/" + versionJson.group(1) + "/json" + query + fragment;
                }
                return BMCLAPI_BASE + path + query + fragment;
            }
        } catch (IllegalArgumentException ex) {
            return url;
        }
        return url;
    }

    private static boolean isMavenMirrorHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        return normalized.equals("libraries.minecraft.net")
            || normalized.equals("repo.maven.apache.org")
            || normalized.equals("repo1.maven.org")
            || normalized.startsWith("maven.");
    }

    private static void refreshMetadataWithMirrorFallback(String originalUrl, File cacheFile, Logger logger) throws Exception {
        String mirror = mirrorUrl(originalUrl);
        try {
            refreshCachedText(mirror, cacheFile);
        } catch (Exception mirrorError) {
            if (mirror.equals(originalUrl)) {
                refreshMetadataWithCacheFallback(originalUrl, cacheFile, logger);
                return;
            }
            if (logger != null) logger.logError("[BMCLAPI] 镜像请求失败，回退官方源: " + mirrorError.getMessage());
            try {
                refreshCachedText(originalUrl, cacheFile);
            } catch (Exception officialError) {
                officialError.addSuppressed(mirrorError);
                String cached = readCachedText(cacheFile);
                if (cached == null) throw officialError;
                if (logger != null) logger.logError("[元数据] 官方源更新失败，使用已有缓存: " + officialError.getMessage());
            }
        }
    }

    private static boolean downloadWithMirrorFallback(String url, File outFile,
            ProgressListener listener, String cacheDir) {
        return downloadWithMirrorFallback(url, outFile, listener, cacheDir, null);
    }

    private static boolean downloadWithMirrorFallback(String url, File outFile,
            ProgressListener listener, String cacheDir, Logger logger) {
        if (copyFromCache(outFile, cacheDir)) {
            if (listener != null) listener.onProgress(100, "已从本地缓存复制");
            if (logger != null) logger.log("[下载器] 已从本地缓存复制: " + outFile.getName());
            return true;
        }
        String mirror = mirrorUrl(url);
        if (logger != null && !mirror.equals(url)) logger.log("[BMCLAPI] 正在下载: " + outFile.getName());
        if (downloadFileWithProgress(mirror, outFile, listener)) return true;
        if (mirror.equals(url)) return false;
        if (logger != null) logger.logError("[BMCLAPI] 下载失败，回退原始源: " + outFile.getName());
        if (listener != null) listener.onProgress(0, "BMCLAPI 不可用，回退官方源");
        return downloadFileWithProgress(url, outFile, listener);
    }

    private static boolean downloadPreferredMirror(String mirrorUrl, String originalUrl, File outFile,
            ProgressListener listener, String cacheDir, Logger logger) {
        if (copyFromCache(outFile, cacheDir)) {
            if (listener != null) listener.onProgress(100, "已从本地缓存复制");
            if (logger != null) logger.log("[下载器] 已从本地缓存复制: " + outFile.getName());
            return true;
        }
        if (logger != null) logger.log("[BMCLAPI] 正在下载: " + outFile.getName());
        if (downloadFileWithProgress(mirrorUrl, outFile, listener)) return true;
        if (logger != null) logger.logError("[BMCLAPI] 下载失败，回退 Mojang 官方源: " + outFile.getName());
        if (listener != null) listener.onProgress(0, "BMCLAPI 不可用，回退官方源");
        return downloadFileWithProgress(originalUrl, outFile, listener);
    }

    public static boolean downloadFile(String urlStr, File outFile) {
        if (outFile.exists() && outFile.length() > 0) return true;
        for (int i = 0; i < 3; i++) {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                if (conn.getResponseCode() != 200) return false;
                outFile.getParentFile().mkdirs();
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(outFile)) { byte[] b = new byte[8192]; int r; while ((r = in.read(b)) != -1) out.write(b, 0, r); }
                return true;
            } catch (Exception ignored) {}
        }
        return false;
    }

    public static boolean copyFromCache(File outFile, String cacheDir) {
        if (cacheDir == null || cacheDir.trim().isEmpty() || outFile == null) return false;
        if (outFile.exists() && outFile.length() > 0) return true;
        File cache = new File(cacheDir.trim());
        if (!cache.isDirectory()) return false;
        try (Stream<Path> paths = Files.walk(cache.toPath(), 8)) {
            Optional<Path> match = paths.filter(Files::isRegularFile)
                .filter(p -> p.getFileName().toString().equalsIgnoreCase(outFile.getName()))
                .filter(p -> p.toFile().length() > 0)
                .sorted(Comparator.comparingLong(p -> -p.toFile().length()))
                .findFirst();
            if (match.isPresent()) {
                outFile.getParentFile().mkdirs();
                Files.copy(match.get(), outFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    public static boolean downloadFile(String urlStr, File outFile, String cacheDir) {
        if (copyFromCache(outFile, cacheDir)) return true;
        return downloadFile(urlStr, outFile);
    }

    /** 已知远端文件大小（例如 Modrinth 的 files[].size）时，跳过探测请求直接分段下载。 */
    public static boolean downloadFileWithProgress(String urlStr, File outFile, ProgressListener listener,
            String cacheDir, long knownSize) {
        if (copyFromCache(outFile, cacheDir)) {
            if (listener != null) listener.onProgress(100, "已从本地缓存复制");
            return true;
        }
        return downloadFileWithProgress(urlStr, outFile, listener, knownSize);
    }

    public static boolean downloadFileWithProgress(String urlStr, File outFile, ProgressListener listener, long knownSize) {
        File parent = outFile.getAbsoluteFile().getParentFile();
        final ProgressListener progress = listener;
        try {
            if (parent != null) Files.createDirectories(parent.toPath());
            HttpDownloader.download(urlStr, outFile, new HttpDownloader.Control() {
                @Override public boolean isCancelled() { return false; }
                @Override public void onBytes(long done, long total) {
                    if (progress == null || total <= 0) return;
                    progress.onProgress((int) Math.min(100, done * 100 / total),
                        formatSize(done) + " / " + formatSize(total));
                }
            }, downloadConnections(), knownSize);
            if (!outFile.isFile() || outFile.length() == 0) throw new IOException("下载文件为空: " + urlStr);
            if (listener != null) listener.onProgress(100, "下载完成: " + outFile.getName());
            return true;
        } catch (Exception e) {
            try { Files.deleteIfExists(new File(outFile.getAbsolutePath() + ".part").toPath()); } catch (IOException ignored) {}
            return false;
        }
    }

    public static boolean downloadFileWithProgress(String urlStr, File outFile, ProgressListener listener) {
        File parent = outFile.getAbsoluteFile().getParentFile();
        final ProgressListener progress = listener;
        try {
            if (parent != null) Files.createDirectories(parent.toPath());
            HttpDownloader.download(urlStr, outFile, new HttpDownloader.Control() {
                @Override public boolean isCancelled() { return false; }
                @Override public void onBytes(long done, long total) {
                    if (progress == null || total <= 0) return;
                    progress.onProgress((int) Math.min(100, done * 100 / total),
                        formatSize(done) + " / " + formatSize(total));
                }
            }, downloadConnections());
            if (!outFile.isFile() || outFile.length() == 0) throw new IOException("下载文件为空: " + urlStr);
            if (listener != null) listener.onProgress(100, "下载完成: " + outFile.getName());
            return true;
        } catch (Exception e) {
            try { Files.deleteIfExists(new File(outFile.getAbsolutePath() + ".part").toPath()); } catch (IOException ignored) {}
            return false;
        }
    }

    /** 用户设置的下载线程数；单文件分段连接数由它推导，不再无限开线程。 */
    private static volatile int DOWNLOAD_CONNECTIONS = 8;

    public static void setDownloadThreads(int threads) {
        DOWNLOAD_CONNECTIONS = Math.max(1, Math.min(16, threads));
        DownloadManager.configure(DOWNLOAD_CONNECTIONS);
    }

    public static int getDownloadThreads() { return DOWNLOAD_CONNECTIONS; }

    private static int downloadConnections() {
        return Math.max(2, Math.min(8, DOWNLOAD_CONNECTIONS));
    }

    static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024));
        return String.format(Locale.ROOT, "%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    public static boolean downloadFileWithProgress(String urlStr, File outFile, ProgressListener listener, String cacheDir) {
        return downloadWithMirrorFallback(urlStr, outFile, listener, cacheDir);
    }

    public static void downloadConcurrently(List<String[]> tasks, String name, Properties config, Logger logger, ProgressListener listener) throws Exception {
        if (tasks.isEmpty()) return;
        int total = tasks.size();
        int configuredThreads;
        try { configuredThreads = Integer.parseInt(config.getProperty("downloadThreads", "16")); }
        catch (NumberFormatException ex) { configuredThreads = 16; }
        int threads = Math.max(1, Math.min(configuredThreads, total));
        if (logger != null) logger.log("[" + name + "] 发现 " + total + " 个任务，开启 " + threads + " 线程下载"
            + (configuredThreads > 1 && total >= HttpDownloader.SEGMENT_THRESHOLD ? "（大文件再按 Range 分段）" : "") + "...");
        ExecutorService ex = Executors.newFixedThreadPool(threads, runnable -> {
            Thread thread = new Thread(runnable, "download-worker");
            thread.setDaemon(true);
            return thread;
        });
        AtomicInteger completed = new AtomicInteger(0);
        AtomicLong bytesDone = new AtomicLong(0);
        List<String> failed = java.util.Collections.synchronizedList(new ArrayList<>());
        long startedAt = System.currentTimeMillis();
        List<Future<?>> futures = new ArrayList<>();
        for (String[] t : tasks) {
            futures.add(ex.submit(() -> {
                File target = new File(t[1]);
                if (target.isFile() && target.length() > 0) {
                    bytesDone.addAndGet(target.length());
                } else if (downloadWithMirrorFallback(t[0], target, null, config.getProperty("downloadCacheDir", ""), logger)
                        && target.isFile() && target.length() > 0) {
                    bytesDone.addAndGet(target.length());
                } else {
                    failed.add(target.getName().isEmpty() ? t[0] : target.getName());
                }
                int c = completed.incrementAndGet();
                int p = (int) ((c / (double) total) * 100);
                if (listener != null) {
                    long elapsed = Math.max(1, System.currentTimeMillis() - startedAt);
                    long speed = bytesDone.get() * 1000 / elapsed;
                    listener.onProgress(p, c + "/" + total + " 个文件 · " + formatSize(speed) + "/s"
                        + (failed.isEmpty() ? "" : " · 失败 " + failed.size()));
                }
                return null;
            }));
        }
        ex.shutdown();
        try {
            for (Future<?> future : futures) future.get();
            if (!ex.awaitTermination(1, TimeUnit.HOURS)) throw new IOException("下载超时: " + name);
        } catch (Exception exn) {
            ex.shutdownNow();
            Throwable cause = exn instanceof ExecutionException && exn.getCause() != null ? exn.getCause() : exn;
            throw new IOException("[" + name + "] " + cause.getMessage(), cause);
        }
        if (!failed.isEmpty()) {
            // 少量文件偶发失败不应该让整个安装报废：给一次补下载机会
            List<String[]> retry = new ArrayList<>();
            for (String[] t : tasks) {
                File target = new File(t[1]);
                if (!target.isFile() || target.length() == 0) retry.add(t);
            }
            if (!retry.isEmpty() && retry.size() < tasks.size()) {
                if (logger != null) logger.logError("[" + name + "] " + retry.size() + " 个文件失败，正在补下载...");
                ExecutorService retryPool = Executors.newFixedThreadPool(Math.min(8, retry.size()));
                List<Future<?>> retryFutures = new ArrayList<>();
                for (String[] t : retry) {
                    retryFutures.add(retryPool.submit(() -> {
                        File target = new File(t[1]);
                        if (downloadWithMirrorFallback(t[0], target, null, config.getProperty("downloadCacheDir", ""), logger)
                                && target.isFile() && target.length() > 0) return null;
                        throw new IOException("补下载失败: " + t[0]);
                    }));
                }
                retryPool.shutdown();
                for (Future<?> future : retryFutures) {
                    try { future.get(); } catch (Exception ignored) {}
                }
                failed.clear();
                for (String[] t : tasks) {
                    File target = new File(t[1]);
                    if (!target.isFile() || target.length() == 0) failed.add(target.getName());
                }
            }
        }
        if (!failed.isEmpty()) throw new IOException("[" + name + "] " + failed.size() + " 个文件下载失败，例如: " + failed.get(0));
        if (logger != null) logger.log("[" + name + "] 下载完成！共 " + total + " 个文件，耗时 "
            + ((System.currentTimeMillis() - startedAt) / 1000) + " 秒。");
    }

    public static void downloadVanillaVersion(String versionId, Properties config, Logger logger, ProgressListener listener) throws Exception {
        File mcDir = getMinecraftDir(config);
        File versionDir = new File(mcDir, "versions/" + versionId);
        File versionJsonFile = new File(versionDir, versionId + ".json");
        if (logger != null) logger.log("[下载器] 原版文件优先使用 BMCLAPI 镜像，失败时回退 Mojang 官方源。");
        if (logger != null) logger.log("[下载器] 获取版本清单...");
        File manifestFile = new File(mcDir, "version_manifest.json");
        refreshMetadataWithMirrorFallback(
            "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json", manifestFile, logger);
        JsonObject manifest = JsonParser.parseString(readCachedText(manifestFile)).getAsJsonObject();
        String versionUrl = null;
        for (JsonElement el : manifest.getAsJsonArray("versions")) {
            if (el.getAsJsonObject().get("id").getAsString().equals(versionId)) { versionUrl = el.getAsJsonObject().get("url").getAsString(); break; }
        }
        if (versionUrl == null) throw new Exception("找不到版本 " + versionId);
        String mirrorVersionJson = BMCLAPI_BASE + "/version/" + versionId + "/json";
        refreshMetadataFromPreferredMirror(mirrorVersionJson, versionUrl, versionJsonFile, logger);
        JsonObject versionJson = JsonParser.parseString(readCachedText(versionJsonFile)).getAsJsonObject();
        if (versionJson.has("downloads") && versionJson.getAsJsonObject("downloads").has("client")) {
            JsonObject client = versionJson.getAsJsonObject("downloads").getAsJsonObject("client");
            File clientJar = new File(versionDir, versionId + ".jar");
            if (!clientJar.isFile() || clientJar.length() == 0) {
                String clientUrl = client.get("url").getAsString();
                if (!downloadPreferredMirror(BMCLAPI_BASE + "/version/" + versionId + "/client",
                        clientUrl, clientJar, listener, config.getProperty("downloadCacheDir", ""), logger)) {
                    throw new IOException("无法下载 Minecraft 客户端文件: " + client.get("url").getAsString());
                }
            }
        }
        // 顺序：本体（client.jar）→ 资源索引 → 依赖库 → 资源对象。
        // 依赖后置，玩家能更快看到“本体已下好”，也能在中途取消而不影响版本可启动性判断。
        ensureAssetsIndex(versionJson, mcDir, config, logger, listener);
        ensureLibraries(versionJson, mcDir, config, logger, listener);
        ensureAssets(versionJson, mcDir, config, logger, listener);
    }

    /** 只下载资源索引（assets/indexes/xxx.json），体积很小，放到依赖之前。 */
    private static void ensureAssetsIndex(JsonObject j, File mcDir, Properties config, Logger logger, ProgressListener listener) throws Exception {
        if (!j.has("assetIndex")) return;
        JsonObject ai = j.getAsJsonObject("assetIndex");
        File f = new File(mcDir, "assets/indexes/" + ai.get("id").getAsString() + ".json");
        if (f.isFile() && f.length() > 0) return;
        downloadPreferredMirror(BMCLAPI_BASE + "/assets/indexes/" + ai.get("id").getAsString() + ".json",
            ai.get("url").getAsString(), f, null, config.getProperty("downloadCacheDir", ""), logger);
    }

    private static void refreshMetadataWithCacheFallback(String url, File cacheFile, Logger logger) throws Exception {
        try {
            refreshCachedText(url, cacheFile);
        } catch (Exception ex) {
            String cached = readCachedText(cacheFile);
            if (cached == null) throw ex;
            if (logger != null) logger.logError("[元数据] 更新失败，使用已有缓存: " + ex.getMessage());
        }
    }

    private static void refreshMetadataFromPreferredMirror(String mirrorUrl, String originalUrl,
            File cacheFile, Logger logger) throws Exception {
        try {
            refreshCachedText(mirrorUrl, cacheFile);
        } catch (Exception mirrorError) {
            if (logger != null) logger.logError("[BMCLAPI] 元数据请求失败，回退 Mojang 官方源: " + mirrorError.getMessage());
            try {
                refreshMetadataWithCacheFallback(originalUrl, cacheFile, logger);
            } catch (Exception officialError) {
                officialError.addSuppressed(mirrorError);
                throw officialError;
            }
        }
    }

    public static void ensureLibraries(JsonObject j, File mcDir, Properties config, Logger logger, ProgressListener listener) throws Exception {
        List<String[]> tasks = new ArrayList<>();
        String os = System.getProperty("os.name").toLowerCase(), arch = System.getProperty("os.arch").toLowerCase();
        String key = os.contains("win") ? (arch.contains("aarch64") ? "natives-windows-arm64" : "natives-windows") : (os.contains("mac") ? (arch.contains("aarch64") ? "natives-macos-arm64" : "natives-macos") : (arch.contains("aarch64") ? "natives-linux-arm64" : "natives-linux"));
        if (j.has("libraries")) for (JsonElement e : j.getAsJsonArray("libraries")) {
            JsonObject l = e.getAsJsonObject(); if (!rulesAllow(l) || !l.has("downloads")) continue;
            if (l.getAsJsonObject("downloads").has("artifact")) {
                JsonObject a = l.getAsJsonObject("downloads").getAsJsonObject("artifact"); File f = new File(mcDir, "libraries/" + a.get("path").getAsString());
                if (!f.exists()) tasks.add(new String[]{a.get("url").getAsString(), f.getAbsolutePath()});
            }
            if (l.getAsJsonObject("downloads").has("classifiers") && l.getAsJsonObject("downloads").getAsJsonObject("classifiers").has(key)) {
                JsonObject c = l.getAsJsonObject("downloads").getAsJsonObject("classifiers").getAsJsonObject(key); File f = new File(mcDir, "libraries/" + c.get("path").getAsString());
                if (!f.exists()) tasks.add(new String[]{c.get("url").getAsString(), f.getAbsolutePath()});
            }
        }
        downloadConcurrently(tasks, "依赖库", config, logger, listener);
    }

    public static void ensureAssets(JsonObject j, File mcDir, Properties config, Logger logger, ProgressListener listener) throws Exception {
        if (!j.has("assetIndex")) return; JsonObject ai = j.getAsJsonObject("assetIndex");
        String indexId = ai.get("id").getAsString();
        File f = new File(mcDir, "assets/indexes/" + indexId + ".json");
        if (!downloadPreferredMirror(BMCLAPI_BASE + "/assets/indexes/" + indexId + ".json",
                ai.get("url").getAsString(), f, null, config.getProperty("downloadCacheDir", ""), logger)) {
            throw new IOException("无法下载 Minecraft 资源索引: " + ai.get("url").getAsString());
        }
        JsonObject objects = JsonParser.parseReader(new FileReader(f, StandardCharsets.UTF_8))
            .getAsJsonObject().getAsJsonObject("objects");
        List<String[]> tasks = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : objects.entrySet()) {
            String hash = e.getValue().getAsJsonObject().get("hash").getAsString();
            File target = new File(mcDir, "assets/objects/" + hash.substring(0, 2) + "/" + hash);
            if (!target.isFile() || target.length() == 0) {
                tasks.add(new String[]{"https://resources.download.minecraft.net/" + hash.substring(0, 2) + "/" + hash, target.getAbsolutePath()});
            }
        }
        downloadConcurrently(tasks, "资源文件", config, logger, listener);
    }

    public static Process launchGame(String versionId, String username, String maxMemory, Properties config, Logger logger) throws Exception {
        return launchGame(versionId, username, maxMemory, config, logger, null);
    }

    public static Process launchGame(String versionId, String username, String maxMemory, Properties config,
                                     Logger logger, AuthlibAccountManager.Session account) throws Exception {
        File mcDir = getMinecraftDir(config);
        File gameDirectory = getGameDirectory(config, versionId);
        Files.createDirectories(gameDirectory.toPath());
        // 启动前把身份 + 音乐设置写进游戏目录，模组读这份（两边同一份值）
        syncLauncherProperties(config, gameDirectory);
        File authlibInjector = account == null || account.serverUrl == null ? null : AuthlibAccountManager.ensureInjectorJar(mcDir);
        JsonObject versionJson = loadAndMergeVersion(versionId, mcDir.getAbsolutePath());
        ensureLibraries(versionJson, mcDir, config, logger, null);
        String nativeRunId = UUID.randomUUID().toString();
        File nativesDir = new File(mcDir, "natives/" + versionId + "/" + nativeRunId);
        Files.createDirectories(nativesDir.toPath());
        List<String> cp = new ArrayList<>();
        File clientJar = new File(mcDir, "versions/" + versionId + "/" + versionId + ".jar");
        if (!clientJar.exists() && versionJson.has("inheritsFrom")) { clientJar = new File(mcDir, "versions/" + versionJson.get("inheritsFrom").getAsString() + "/" + versionJson.get("inheritsFrom").getAsString() + ".jar"); }
        cp.add(clientJar.getAbsolutePath());
        String os = System.getProperty("os.name").toLowerCase(), arch = System.getProperty("os.arch").toLowerCase();
        String key = os.contains("win") ? (arch.contains("aarch64") ? "natives-windows-arm64" : "natives-windows") : (os.contains("mac") ? (arch.contains("aarch64") ? "natives-macos-arm64" : "natives-macos") : (arch.contains("aarch64") ? "natives-linux-arm64" : "natives-linux"));
        if (versionJson.has("libraries")) for (JsonElement e : versionJson.getAsJsonArray("libraries")) {
            JsonObject l = e.getAsJsonObject(); if (!rulesAllow(l)) continue;
            String n = l.get("name").getAsString(); JsonObject dl = l.has("downloads") ? l.getAsJsonObject("downloads") : null;
            String rp = dl != null && dl.has("artifact") ? dl.getAsJsonObject("artifact").get("path").getAsString() : null;
            if (rp == null) { String[] p = n.split(":"); if (p.length >= 3) rp = p[0].replace('.', '/') + "/" + p[1] + "/" + p[2] + "/" + p[1] + "-" + p[2] + (p.length >= 4 ? "-" + p[3] : "") + ".jar"; }
            if (rp != null) { File f = new File(mcDir, "libraries/" + rp); if (f.exists()) cp.add(f.getAbsolutePath()); }
            if (dl != null && dl.has("classifiers") && dl.getAsJsonObject("classifiers").has(key)) { File f = new File(mcDir, "libraries/" + dl.getAsJsonObject("classifiers").getAsJsonObject(key).get("path").getAsString()); if (f.exists()) extractNatives(f, nativesDir); }
        }
        String ai = versionJson.has("assetIndex") ? versionJson.getAsJsonObject("assetIndex").get("id").getAsString() : versionId;
        // NeoForge 26.x 起 natives 要按 java / jna / lwjgl / netty 分目录放，版本目录里若已有一份整理好的，就直接用它
        File stagedNatives = new File(mcDir, "versions/" + versionId + "/natives-windows-x86_64");
        File nativesForArgs = (stagedNatives.isDirectory() && new File(stagedNatives, "lwjgl").isDirectory())
                ? stagedNatives : nativesDir;
        Map<String, String> vars = new HashMap<>();
        vars.put("natives_directory", nativesForArgs.getAbsolutePath()); vars.put("launcher_name", "MinimalLauncher"); vars.put("launcher_version", "1.0");
        vars.put("library_directory", new File(mcDir, "libraries").getAbsolutePath());
        vars.put("classpath", String.join(File.pathSeparator, cp)); vars.put("auth_player_name", username); vars.put("version_name", versionId);
        vars.put("game_directory", gameDirectory.getAbsolutePath()); vars.put("assets_root", new File(mcDir, "assets").getAbsolutePath()); vars.put("assets_index_name", ai);
        vars.put("auth_uuid", account == null
            ? UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8)).toString()
            : account.uuid);
        vars.put("auth_access_token", account == null
            ? UUID.nameUUIDFromBytes(username.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "")
            : account.accessToken);
        vars.put("clientid", ""); vars.put("auth_xuid", "");
        vars.put("user_type", account == null ? "legacy" : (account.isMicrosoft() ? "msa" : "mojang"));
        vars.put("version_type", "release");
        List<String> cmd = new ArrayList<>(); cmd.add(getGameJava(config)); cmd.add("-Xmx" + maxMemory);
        // 原版性能调优：G1 分代参数（可在设置页关掉）
        if (Boolean.parseBoolean(config.getProperty("perf.jvm", "true"))) {
            boolean preTouch = Boolean.parseBoolean(config.getProperty("perf.pretouch", "false"));
            cmd.addAll(PerfTuner.jvmFlags(getGameJava(config), maxMemory, preTouch));
            if (logger != null) logger.log("[性能] 已追加 JVM 调优参数（" + (preTouch ? "含内存预 touch" : "不预 touch") + "）");
        }
        // 把启动器身份传给游戏，模组 Xiaolizi's Practical Mod 靠这几个参数显示徽章与信息面板
        cmd.add("-Dxiaolizi.launcher.version=1.4.1");
        cmd.add("-Dxiaolizi.launcher.versionId=" + versionId);
        cmd.add("-Dxiaolizi.launcher.accent=" + config.getProperty("theme.accent", "1FC97A"));
        cmd.add("-Dxiaolizi.launcher.user=" + username);
        cmd.add("-Dxiaolizi.launcher.config=" + new File("launcher.properties").getAbsolutePath());
        if (account != null && account.serverUrl != null) cmd.add("-javaagent:" + authlibInjector.getAbsolutePath() + "=" + account.serverUrl);
        JsonObject args = versionJson.has("arguments") ? versionJson.getAsJsonObject("arguments") : null;
        if (args != null && args.has("jvm")) addArguments(args.getAsJsonArray("jvm"), vars, cmd); else { cmd.add("-Djava.library.path=" + nativesForArgs.getAbsolutePath()); cmd.add("-cp"); cmd.add(String.join(File.pathSeparator, cp)); }
        cmd.add(versionJson.get("mainClass").getAsString());
        if (args != null && args.has("game")) addArguments(args.getAsJsonArray("game"), vars, cmd);
        // 社区页「一键进入」：把 --server / --port 加到游戏参数末尾，启动后立刻清理，避免影响下次手动启动
        String quickServer = config.getProperty("launch.quickServer", "").trim();
        if (!quickServer.isEmpty()) {
            config.remove("launch.quickServer");
            String host = quickServer, port = "25565";
            int colon = quickServer.lastIndexOf(':');
            if (colon > 0 && quickServer.indexOf(':') == colon) {
                host = quickServer.substring(0, colon);
                port = quickServer.substring(colon + 1);
            }
            cmd.add("--server"); cmd.add(host);
            cmd.add("--port"); cmd.add(port);
            if (logger != null) logger.log("[启动器] 已附加一键进服参数：" + host + ":" + port);
        }
        if (logger != null) {
            String joined = String.join(" ", cmd);
            if (account != null && account.accessToken != null) joined = joined.replace(account.accessToken, "<已隐藏>");
            logger.log("[启动器] 启动命令:");
            logger.log(joined);
            if (account != null && account.serverUrl != null) {
                logger.log("[启动器] 已通过 authlib-injector 接入外置认证服务器。");
            } else if (account != null) {
                logger.log("[启动器] 正版登录：以 " + account.username + " 的微软账号启动。");
            }
        }
        ProcessBuilder pb = new ProcessBuilder(cmd); pb.directory(gameDirectory); pb.redirectErrorStream(true);
        Map<String, String> env = pb.environment();
        for (String k : config.stringPropertyNames()) if (k.startsWith("env.")) env.put(k.substring(4), config.getProperty(k));
        Process process = pb.start();
        process.onExit().thenRun(() -> {
            if (account != null && account.localProfileServer != null) {
                account.localProfileServer.close();
            }
            cleanupNativeDirectory(nativesDir);
        });
        return process;
    }

    private static void cleanupNativeDirectory(File nativesDir) {
        try {
            if (!nativesDir.exists()) return;
            try (Stream<Path> paths = Files.walk(nativesDir.toPath())) {
                paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ex) {
                        throw new UncheckedIOException(ex);
                    }
                });
            }
        } catch (IOException | UncheckedIOException ex) {
            Throwable cause = ex instanceof UncheckedIOException ? ex.getCause() : ex;
            LauncherActivityLog.warning("[启动器] 游戏退出后未能清理本次运行的原生库目录 "
                + nativesDir.getAbsolutePath() + "：" + cause.getMessage());
        }
    }

    public static Process launchServer(String versionId, Properties config, Logger logger) throws Exception {
        return launchServer(versionId, config, logger, null);
    }

    public static Process launchServer(String versionId, Properties config, Logger logger, ProgressListener listener) throws Exception {
        File mcDir = getMinecraftDir(config);
        String baseVersion = getBaseMinecraftVersionId(versionId, config);
        File serverDir = new File(mcDir, "servers/" + baseVersion);
        Files.createDirectories(serverDir.toPath());
        File versionJsonFile = new File(mcDir, "versions/" + baseVersion + "/" + baseVersion + ".json");
        if (!versionJsonFile.exists()) throw new FileNotFoundException("Version data not found: " + versionId);
        JsonObject versionJson = JsonParser.parseReader(new FileReader(versionJsonFile, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject downloads = versionJson.has("downloads") ? versionJson.getAsJsonObject("downloads") : null;
        if (downloads == null || !downloads.has("server")) throw new Exception("This Minecraft version does not provide a server jar");
        JsonObject serverDownload = downloads.getAsJsonObject("server");
        File serverJar = new File(serverDir, "server.jar");
        if (logger != null) logger.log("[Server] 下载服务器文件到 " + serverJar.getAbsolutePath());
        if (!downloadWithMirrorFallback(serverDownload.get("url").getAsString(), serverJar, listener,
                config.getProperty("downloadCacheDir", ""))) {
            throw new IOException("Server jar download failed: " + serverDownload.get("url").getAsString());
        }
        File eula = new File(serverDir, "eula.txt");
        Files.writeString(eula.toPath(),
            "# Automatically accepted by Xiaolizi Launcher at the user's request.\n"
                + "eula=true\n",
            StandardCharsets.UTF_8);
        if (logger != null) {
            logger.log("[Server] 已在服务器目录自动接受 EULA（eula=true）：" + eula.getAbsolutePath());
        }
        List<String> cmd = Arrays.asList(getGameJava(config), "-Xmx" + config.getProperty("maxMemory", "2G"), "-jar", serverJar.getAbsolutePath(), "nogui");
        if (logger != null) logger.log("[Server] " + String.join(" ", cmd));
        ProcessBuilder pb = new ProcessBuilder(cmd); pb.directory(serverDir); pb.redirectErrorStream(true);
        return pb.start();
    }

    public static JsonObject loadAndMergeVersion(String id, String mcDir) throws Exception {
        File f = new File(mcDir, "versions/" + id + "/" + id + ".json");
        if (!f.exists()) throw new FileNotFoundException("找不到版本: " + id);
        JsonObject j = JsonParser.parseReader(new FileReader(f, StandardCharsets.UTF_8)).getAsJsonObject();
        if (j.has("inheritsFrom")) {
            JsonObject pj = loadAndMergeVersion(j.get("inheritsFrom").getAsString(), mcDir);
            if (pj.has("libraries")) { JsonArray ml = new JsonArray(); for (JsonElement e : pj.getAsJsonArray("libraries")) ml.add(e); if (j.has("libraries")) for (JsonElement e : j.getAsJsonArray("libraries")) ml.add(e); j.add("libraries", ml); }
            if (!j.has("mainClass")) j.add("mainClass", pj.get("mainClass"));
            if (!j.has("assetIndex")) j.add("assetIndex", pj.get("assetIndex"));
            if (!j.has("arguments") && pj.has("arguments")) j.add("arguments", pj.get("arguments"));
        }
        return j;
    }

    public static List<String> getLoaderVersions(String loader, String mcVer) throws Exception {
        return getLoaderVersions(loader, mcVer, loadConfig());
    }

    public static List<String> getLoaderVersions(String loader, String mcVer, Properties config) throws Exception {
        String url = getLoaderVersionsUrl(loader, mcVer);
        File cacheFile = getMetadataCacheFile(url, config);
        String cached = readCachedText(cacheFile);
        if (cached != null) {
            try {
                return parseLoaderVersions(loader, mcVer, cached);
            } catch (Exception ex) {
                cached = null;
            }
        }
        if (cached == null) {
            refreshCachedText(url, cacheFile);
            cached = readCachedText(cacheFile);
        }
        return parseLoaderVersions(loader, mcVer, cached);
    }

    public static List<String> refreshLoaderVersions(String loader, String mcVer, Properties config) throws Exception {
        String url = getLoaderVersionsUrl(loader, mcVer);
        File cacheFile = getMetadataCacheFile(url, config);
        refreshCachedText(url, cacheFile);
        return parseLoaderVersions(loader, mcVer, readCachedText(cacheFile));
    }

    private static String getLoaderVersionsUrl(String loader, String mcVer) {
        if ("Fabric".equals(loader)) {
            return "https://meta.fabricmc.net/v2/versions/loader/" + mcVer;
        }
        if ("Forge".equals(loader)) {
            return "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml";
        }
        if ("NeoForge".equals(loader)) {
            return "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge";
        }
        throw new IllegalArgumentException("Unknown loader: " + loader);
    }

    private static List<String> parseLoaderVersions(String loader, String mcVer, String content) throws Exception {
        if (content == null || content.isEmpty()) throw new IOException("No cached loader metadata available for " + loader + ".");
        List<String> matched = new ArrayList<>();
        if ("Fabric".equals(loader)) {
            JsonArray versions = JsonParser.parseString(content).getAsJsonArray();
            for (JsonElement element : versions) matched.add(element.getAsJsonObject().getAsJsonObject("loader").get("version").getAsString());
        } else if ("Forge".equals(loader)) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("<version>" + java.util.regex.Pattern.quote(mcVer) + "-([0-9.]+)</version>").matcher(content);
            while (matcher.find()) matched.add(matcher.group(1));
        } else if ("NeoForge".equals(loader)) {
            JsonArray versions = JsonParser.parseString(content).getAsJsonObject().getAsJsonArray("versions");
            String matchPrefix = mcVer.substring(2) + ".";
            for (JsonElement version : versions) if (version.getAsString().startsWith(matchPrefix)) matched.add(version.getAsString());
        }
        if (!"Fabric".equals(loader)) {
            matched.sort((left, right) -> compareVersionNumbers(right, left));
        }
        return matched;
    }

    private static int compareVersionNumbers(String left, String right) {
        String[] leftParts = left.split("[.-]");
        String[] rightParts = right.split("[.-]");
        for (int i = 0; i < Math.max(leftParts.length, rightParts.length); i++) {
            String leftPart = i < leftParts.length ? leftParts[i] : "0";
            String rightPart = i < rightParts.length ? rightParts[i] : "0";
            try {
                int comparison = Integer.compare(Integer.parseInt(leftPart), Integer.parseInt(rightPart));
                if (comparison != 0) return comparison;
            } catch (NumberFormatException ex) {
                int comparison = leftPart.compareToIgnoreCase(rightPart);
                if (comparison != 0) return comparison;
            }
        }
        return 0;
    }

    public static void installFabric(String mcVer, Properties config, Logger logger) throws Exception {
        List<String> versions = refreshLoaderVersions("Fabric", mcVer, config);
        if (versions.isEmpty()) throw new Exception("该版本暂不支持 Fabric");
        installFabric(mcVer, versions.get(0), config, logger);
    }

    public static void installFabric(String mcVer, String loaderVersion, Properties config, Logger logger) throws Exception {
        installFabric(mcVer, loaderVersion, config, logger, null);
    }

    public static void installFabric(String mcVer, String loaderVersion, Properties config,
            Logger logger, ProgressListener listener) throws Exception {
        downloadVanillaVersion(mcVer, config, logger, listener);
        String profileUrl = "https://meta.fabricmc.net/v2/versions/loader/" + mcVer + "/" + loaderVersion + "/profile/json";
        File profileCache = getMetadataCacheFile(profileUrl, config);
        refreshMetadataWithCacheFallback(profileUrl, profileCache, logger);
        String profileJson = readCachedText(profileCache);
        String fabricId = JsonParser.parseString(profileJson).getAsJsonObject().get("id").getAsString();
        File fabricDir = new File(getMinecraftDir(config), "versions/" + fabricId); fabricDir.mkdirs();
        writeAtomically(new File(fabricDir, fabricId + ".json").toPath(), profileJson.getBytes(StandardCharsets.UTF_8));
        JsonObject mergedProfile = loadAndMergeVersion(fabricId, getMinecraftDir(config).getAbsolutePath());
        ensureLibraries(mergedProfile, getMinecraftDir(config), config, logger, listener);
        ensureAssets(mergedProfile, getMinecraftDir(config), config, logger, listener);
        if (logger != null) logger.log("[Fabric] 安装成功！版本ID: " + fabricId);
    }

    private static int waitForInstaller(Process process, Logger logger) throws Exception {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) if (logger != null) logger.log("[Installer] " + line);
        }
        return process.waitFor();
    }

    public static void installForge(String mcVer, Properties config, Logger logger) throws Exception {
        List<String> matched = refreshLoaderVersions("Forge", mcVer, config);
        if (matched.isEmpty()) throw new Exception("找不到对应版本 Forge");
        installForge(mcVer, matched.get(0), config, logger);
    }

    public static void installForge(String mcVer, String forgeVersion, Properties config, Logger logger) throws Exception {
        installForge(mcVer, forgeVersion, config, logger, null);
    }

    public static void installForge(String mcVer, String forgeVersion, Properties config,
            Logger logger, ProgressListener listener) throws Exception {
        downloadVanillaVersion(mcVer, config, logger, listener);
        String fullVer = mcVer + "-" + forgeVersion;
        File installerJar = new File(getMinecraftDir(config), "forge-installer-" + forgeVersion + ".jar");
        if (logger != null) logger.log("[Forge] 下载 Installer: " + fullVer);
        if (!downloadFileWithProgress("https://maven.minecraftforge.net/net/minecraftforge/forge/" + fullVer + "/forge-" + fullVer + "-installer.jar", installerJar, listener)) {
            throw new IOException("Forge installer download failed: " + fullVer);
        }
        Process p = new ProcessBuilder(getGameJava(config), "-jar", installerJar.getAbsolutePath(), "--installClient", getMinecraftDir(config).getAbsolutePath()).redirectErrorStream(true).start();
        int exitCode = waitForInstaller(p, logger); installerJar.delete();
        if (exitCode != 0) throw new IOException("Forge installer exited with code " + exitCode);
        if (logger != null) logger.log("[Forge] 安装成功！");
    }

    public static void installNeoForge(String mcVer, Properties config, Logger logger) throws Exception {
        List<String> matched = refreshLoaderVersions("NeoForge", mcVer, config);
        if (matched.isEmpty()) throw new Exception("找不到对应版本 NeoForge");
        installNeoForge(mcVer, matched.get(0), config, logger);
    }

    public static void installNeoForge(String mcVer, String targetVersion, Properties config, Logger logger) throws Exception {
        installNeoForge(mcVer, targetVersion, config, logger, null);
    }

    public static void installNeoForge(String mcVer, String targetVersion, Properties config,
            Logger logger, ProgressListener listener) throws Exception {
        downloadVanillaVersion(mcVer, config, logger, listener);
        File installerJar = new File(getMinecraftDir(config), "neoforge-installer-" + targetVersion + ".jar");
        if (logger != null) logger.log("[NeoForge] 下载 Installer: " + targetVersion);
        if (!downloadFileWithProgress("https://maven.neoforged.net/releases/net/neoforged/neoforge/" + targetVersion + "/neoforge-" + targetVersion + "-installer.jar", installerJar, listener)) {
            throw new IOException("NeoForge installer download failed: " + targetVersion);
        }
        Process p = new ProcessBuilder(getGameJava(config), "-jar", installerJar.getAbsolutePath(), "--installClient", getMinecraftDir(config).getAbsolutePath()).redirectErrorStream(true).start();
        int exitCode = waitForInstaller(p, logger); installerJar.delete();
        if (exitCode != 0) throw new IOException("NeoForge installer exited with code " + exitCode);
        if (logger != null) logger.log("[NeoForge] 安装成功！");
    }

    public static boolean rulesAllow(JsonObject o) {
        if (!o.has("rules")) return true; boolean al = false;
        for (JsonElement e : o.getAsJsonArray("rules")) {
            JsonObject r = e.getAsJsonObject(); String ac = r.get("action").getAsString(); boolean m = true;
            if (r.has("os")) {
                JsonObject os = r.getAsJsonObject("os");
                if (os.has("name")) { String n = os.get("name").getAsString(); String s = System.getProperty("os.name").toLowerCase(); m &= (n.equals("windows") && s.contains("win")) || (n.equals("osx") && s.contains("mac")) || (n.equals("linux") && s.contains("linux")); }
                if (os.has("arch")) { String ar = os.get("arch").getAsString(); String sa = System.getProperty("os.arch").toLowerCase(); m &= (ar.equals("x86") && sa.contains("x86")) || (ar.equals("x86_64") && (sa.contains("amd64") || sa.contains("x86_64"))) || (ar.equals("arm64") && (sa.contains("aarch64") || sa.contains("arm64"))) || sa.contains(ar); }
            }
            if (r.has("features")) { JsonObject f = r.getAsJsonObject("features"); for (String k : f.keySet()) if (f.get(k).getAsBoolean()) { m = false; break; } }
            if (m) al = ac.equals("allow");
        }
        return al;
    }
    public static void addArguments(JsonArray a, Map<String, String> v, List<String> c) {
        for (JsonElement e : a) {
            if (e.isJsonPrimitive()) { c.add(rv(e.getAsString(), v)); continue; }
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject(); if (!rulesAllow(o)) continue;
            JsonElement val = o.has("value") ? o.get("value") : o.get("values"); if (val == null) continue;
            if (val.isJsonArray()) for (JsonElement x : val.getAsJsonArray()) c.add(rv(x.getAsString(), v)); else c.add(rv(val.getAsString(), v));
        }
    }
    public static String rv(String in, Map<String, String> v) { String r = in; for (Map.Entry<String, String> e : v.entrySet()) r = r.replace("${" + e.getKey() + "}", e.getValue()); return r; }
    public static void extractNatives(File j, File d) throws IOException {
        try (ZipFile z = new ZipFile(j)) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement(); if (e.isDirectory()) continue; String n = e.getName();
                if (n.endsWith(".dll") || n.endsWith(".so") || n.endsWith(".dylib")) try (InputStream in = z.getInputStream(e)) { Files.copy(in, new File(d, new File(n).getName()).toPath(), StandardCopyOption.REPLACE_EXISTING); }
            }
        }
    }
    public static void cleanDirectory(Path d) throws IOException {
        if (Files.exists(d)) try (Stream<Path> s = Files.walk(d)) { s.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException e) { throw new UncheckedIOException(e); } }); }
        Files.createDirectories(d);
    }
}
