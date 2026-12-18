import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Modrinth 接口的国内可用性很差（实测单次请求 40s+），这里做两层缓存：
 * 1. 进程内缓存，避免同一次操作重复请求；
 * 2. 磁盘缓存（默认 6 小时，搜索 10 分钟），第二次打开资源中心/再次迁移直接命中。
 * 同时允许通过系统属性 {@code -DmodrinthApi=...} 换成镜像源。
 */
public final class ModrinthApi {

    private static final Map<String, String> MEMORY = new ConcurrentHashMap<>();
    private static final Map<String, Long> MEMORY_AT = new ConcurrentHashMap<>();
    private static String base = System.getProperty("modrinthApi", "https://api.modrinth.com");
    private static final long LIST_TTL_MS = 6L * 60 * 60 * 1000;
    private static final long SEARCH_TTL_MS = 10L * 60 * 1000;

    private ModrinthApi() {}

    public static String base() { return base; }

    public static void setBase(String value) {
        if (value == null || value.trim().isEmpty()) return;
        base = value.trim();
        MEMORY.clear();
        MEMORY_AT.clear();
    }

    public static JsonArray projectVersions(String projectId) throws IOException {
        return JsonParser.parseString(get("/v2/project/" + projectId + "/version", LIST_TTL_MS)).getAsJsonArray();
    }

    public static JsonObject project(String projectId) throws IOException {
        return JsonParser.parseString(get("/v2/project/" + projectId, LIST_TTL_MS)).getAsJsonObject();
    }

    public static JsonObject versionOfHash(String sha1) throws IOException {
        return JsonParser.parseString(get("/v2/version_file/" + sha1 + "?algorithm=sha1", LIST_TTL_MS)).getAsJsonObject();
    }

    public static JsonArray search(String query) throws IOException {
        return JsonParser.parseString(get("/v2/search" + query, SEARCH_TTL_MS)).getAsJsonObject().getAsJsonArray("hits");
    }

    /** path 形如 "/v2/project/xxx/version"，可带查询串；命中缓存不联网。 */
    public static String get(String path, long ttlMs) throws IOException {
        String key = base + path;
        Long at = MEMORY_AT.get(key);
        String cached = MEMORY.get(key);
        if (cached != null && at != null && System.currentTimeMillis() - at < ttlMs) return cached;

        Path file = cacheFile(key);
        if (file != null && Files.isRegularFile(file)) {
            try {
                if (System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < ttlMs) {
                    String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                    MEMORY.put(key, text);
                    MEMORY_AT.put(key, Files.getLastModifiedTime(file).toMillis());
                    return text;
                }
            } catch (IOException ignored) { }
        }

        String text = null;
        IOException failure = null;
        for (int attempt = 0; attempt < 3 && text == null; attempt++) {
            try {
                text = LauncherAPI.httpGet(key);
            } catch (Exception ex) {
                failure = ex instanceof IOException ? (IOException) ex : new IOException(ex.getMessage(), ex);
                try { Thread.sleep(600L * (attempt + 1)); } catch (InterruptedException ignored) { }
            }
        }
        if (text == null) throw failure == null ? new IOException("Modrinth 接口不可用") : failure;
        MEMORY.put(key, text);
        MEMORY_AT.put(key, System.currentTimeMillis());
        if (file != null) {
            try {
                Files.createDirectories(file.getParent());
                Files.write(file, text.getBytes(StandardCharsets.UTF_8));
            } catch (IOException ignored) { }
        }
        return text;
    }

    private static Path cacheFile(String key) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hash = digest.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder name = new StringBuilder(hash.length * 2);
            for (byte b : hash) name.append(String.format("%02x", b));
            File dir = new File(System.getProperty("user.home"), ".xiaolizi/cache/modrinth");
            return new File(dir, name + ".json").toPath();
        } catch (Exception ex) {
            return null;
        }
    }
}
