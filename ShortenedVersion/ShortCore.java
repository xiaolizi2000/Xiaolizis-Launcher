import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ShortCore {
    public interface Logger {
        void log(String message);
        void error(String message);
    }

    private ShortCore() {}

    public static File getGameDirectory(Properties config) {
        String configured = config.getProperty("gameDir", "").trim();
        if (!configured.isEmpty()) return new File(configured).getAbsoluteFile();
        String appData = System.getenv("APPDATA");
        return new File(appData == null ? System.getProperty("user.home") : appData, ".minecraft");
    }

    public static String getApi(Properties config, String key, String fallback) {
        String value = config.getProperty("api." + key, fallback).trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    public static String testApi(String address) throws Exception {
        HttpURLConnection connection = openConnection(address);
        try {
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 400 ? connection.getInputStream() : connection.getErrorStream();
            int bytes = 0;
            if (stream != null) {
                try (InputStream input = stream) {
                    byte[] buffer = new byte[4096];
                    int count;
                    while (bytes < 65536 && (count = input.read(buffer, 0, Math.min(buffer.length, 65536 - bytes))) >= 0) {
                        bytes += count;
                    }
                }
            }
            if (status < 200 || status >= 400) throw new IOException("HTTP " + status + " (" + bytes + " bytes)");
            return "HTTP " + status + "，已收到 " + bytes + " 字节";
        } finally {
            connection.disconnect();
        }
    }

    public static Process completeAndLaunch(String version, String username, String memory,
            Properties config, Logger logger) throws Exception {
        validateInput(version, username, memory);
        File gameDir = getGameDirectory(config);
        Files.createDirectories(gameDir.toPath());

        String manifestUrl = getApi(config, "minecraftManifest",
            "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json");
        File manifestFile = new File(gameDir, "version_manifest.json");
        JsonObject manifest = refreshJson(manifestUrl, manifestFile, logger);
        String versionUrl = findVersionUrl(manifest, version);
        if (versionUrl == null) throw new IOException("版本清单中找不到 Minecraft " + version);

        File versionDir = new File(gameDir, "versions/" + version);
        File versionFile = new File(versionDir, version + ".json");
        JsonObject versionJson = refreshJson(versionUrl, versionFile, logger);
        versionJson = mergeInheritedVersions(versionJson, manifest, gameDir, logger, 0);
        completeFiles(versionJson, gameDir, config, logger);
        return launch(version, username, memory, versionJson, gameDir, config, logger);
    }

    private static void validateInput(String version, String username, String memory) {
        if (version == null || !version.matches("[A-Za-z0-9._+-]{1,100}")) {
            throw new IllegalArgumentException("Minecraft 版本号格式无效。");
        }
        if (username == null || !username.matches("[A-Za-z0-9_]{1,16}")) {
            throw new IllegalArgumentException("离线用户名需为 1-16 位英文字母、数字或下划线。");
        }
        if (memory == null || !memory.matches("[1-9][0-9]{0,4}[MG]")) {
            throw new IllegalArgumentException("内存格式示例：2G 或 1024M。");
        }
    }

    private static JsonObject refreshJson(String url, File file, Logger logger) throws Exception {
        String cached = readValidJson(file);
        try {
            return updateJsonFromUrl(url, file);
        } catch (Exception ex) {
            if (cached == null) throw ex;
            logger.log("API 更新暂不可用，继续使用已缓存的有效文件：" + file.getName() + " (" + ex.getMessage() + ")");
            return JsonParser.parseString(cached).getAsJsonObject();
        }
    }

    private static String readValidJson(File file) {
        if (!file.isFile() || file.length() == 0) return null;
        try {
            String text = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            if (JsonParser.parseString(text).isJsonObject()) return text;
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private static JsonObject updateJsonFromUrl(String url, File output) throws Exception {
        Files.createDirectories(output.toPath().toAbsolutePath().getParent());
        File etagFile = new File(output.getAbsolutePath() + ".http");
        Properties validators = new Properties();
        if (etagFile.isFile()) {
            try (InputStream input = Files.newInputStream(etagFile.toPath())) {
                validators.load(input);
            }
        }
        if (!url.equals(validators.getProperty("url"))) validators.clear();
        HttpURLConnection connection = openConnection(url);
        if (validators.containsKey("etag")) connection.setRequestProperty("If-None-Match", validators.getProperty("etag"));
        if (validators.containsKey("lastModified")) connection.setRequestProperty("If-Modified-Since", validators.getProperty("lastModified"));
        try {
            int status = connection.getResponseCode();
            if (status == HttpURLConnection.HTTP_NOT_MODIFIED) {
                String cached = readValidJson(output);
                if (cached == null) throw new IOException("API 返回 304，但本地缓存无效：" + url);
                return JsonParser.parseString(cached).getAsJsonObject();
            }
            if (status != HttpURLConnection.HTTP_OK) throw new IOException("API 请求失败：HTTP " + status + " " + url);
            byte[] data;
            try (InputStream input = connection.getInputStream()) {
                data = input.readAllBytes();
            }
            JsonElement parsed;
            try {
                parsed = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            } catch (RuntimeException ex) {
                throw new IOException("API 返回了无效 JSON：" + url, ex);
            }
            if (!parsed.isJsonObject()) throw new IOException("API JSON 格式不是对象：" + url);
            JsonObject json = parsed.getAsJsonObject();
            if (json.has("versions") && !json.get("versions").isJsonArray()) {
                throw new IOException("版本清单格式无效：" + url);
            }
            boolean changed = !output.isFile() || !Arrays.equals(data, Files.readAllBytes(output.toPath()));
            if (changed) atomicWrite(output.toPath(), data);

            Properties updated = new Properties();
            updated.setProperty("url", url);
            String etag = connection.getHeaderField("ETag");
            String lastModified = connection.getHeaderField("Last-Modified");
            if (etag == null) etag = validators.getProperty("etag");
            if (lastModified == null) lastModified = validators.getProperty("lastModified");
            if (etag != null) updated.setProperty("etag", etag);
            if (lastModified != null) updated.setProperty("lastModified", lastModified);
            File temp = new File(etagFile.getAbsolutePath() + ".tmp");
            try (OutputStream stream = Files.newOutputStream(temp.toPath())) {
                updated.store(stream, "HTTP metadata validators");
            }
            moveReplace(temp.toPath(), etagFile.toPath());
            return json;
        } finally {
            connection.disconnect();
        }
    }

    private static String findVersionUrl(JsonObject manifest, String version) throws IOException {
        JsonArray versions = manifest.getAsJsonArray("versions");
        if (versions == null) throw new IOException("Minecraft 版本清单缺少 versions 列表。");
        for (JsonElement element : versions) {
            JsonObject item = element.getAsJsonObject();
            if (item.has("id") && version.equals(item.get("id").getAsString())) {
                return item.get("url").getAsString();
            }
        }
        return null;
    }

    private static JsonObject mergeInheritedVersions(JsonObject child, JsonObject manifest,
            File gameDir, Logger logger, int depth) throws Exception {
        if (!child.has("inheritsFrom")) return child;
        if (depth >= 8) throw new IOException("Minecraft 版本继承层级过深。");
        String parentId = child.get("inheritsFrom").getAsString();
        File parentFile = new File(gameDir, "versions/" + parentId + "/" + parentId + ".json");
        JsonObject parent = readValidJson(parentFile) == null ? null
            : JsonParser.parseString(readValidJson(parentFile)).getAsJsonObject();
        if (parent == null) {
            String parentUrl = findVersionUrl(manifest, parentId);
            if (parentUrl == null) throw new IOException("找不到加载器所需的原版版本：" + parentId);
            parent = refreshJson(parentUrl, parentFile, logger);
        }
        parent = mergeInheritedVersions(parent, manifest, gameDir, logger, depth + 1);
        JsonArray libraries = new JsonArray();
        if (parent.has("libraries")) for (JsonElement library : parent.getAsJsonArray("libraries")) libraries.add(library);
        if (child.has("libraries")) for (JsonElement library : child.getAsJsonArray("libraries")) libraries.add(library);
        if (!libraries.isEmpty()) child.add("libraries", libraries);
        for (String inherited : new String[]{"mainClass", "assetIndex", "downloads", "minecraftArguments"}) {
            if (!child.has(inherited) && parent.has(inherited)) child.add(inherited, parent.get(inherited).deepCopy());
        }
        if (parent.has("arguments")) {
            JsonObject mergedArguments = parent.getAsJsonObject("arguments").deepCopy();
            if (child.has("arguments")) {
                JsonObject childArguments = child.getAsJsonObject("arguments");
                for (String kind : new String[]{"jvm", "game"}) {
                    if (childArguments.has(kind) && childArguments.get(kind).isJsonArray()) {
                        JsonArray merged = mergedArguments.has(kind) && mergedArguments.get(kind).isJsonArray()
                            ? mergedArguments.getAsJsonArray(kind).deepCopy() : new JsonArray();
                        for (JsonElement argument : childArguments.getAsJsonArray(kind)) merged.add(argument.deepCopy());
                        mergedArguments.add(kind, merged);
                    }
                }
            }
            child.add("arguments", mergedArguments);
        }
        return child;
    }

    private static void completeFiles(JsonObject version, File gameDir, Properties config, Logger logger) throws Exception {
        JsonObject downloads = version.has("downloads") ? version.getAsJsonObject("downloads") : null;
        if (downloads != null && downloads.has("client")) {
            JsonObject client = downloads.getAsJsonObject("client");
            String clientVersion = version.has("inheritsFrom")
                ? version.get("inheritsFrom").getAsString() : version.get("id").getAsString();
            File clientJar = new File(gameDir, "versions/" + clientVersion + "/" + clientVersion + ".jar");
            downloadVerified(client.get("url").getAsString(), clientJar,
                client.has("sha1") ? client.get("sha1").getAsString() : null, logger,
                config.getProperty("downloadCacheDir", ""));
        }

        List<DownloadTask> tasks = new ArrayList<>();
        collectLibraries(version, gameDir, tasks);
        collectAssets(version, gameDir, config, tasks);
        downloadTasks(tasks, config, logger);
    }

    private static void collectLibraries(JsonObject version, File gameDir, List<DownloadTask> tasks) throws IOException {
        if (!version.has("libraries")) return;
        String nativeClassifier = getNativeClassifier();
        for (JsonElement element : version.getAsJsonArray("libraries")) {
            JsonObject library = element.getAsJsonObject();
            if (!rulesAllow(library)) continue;
            JsonObject downloads = library.has("downloads") ? library.getAsJsonObject("downloads") : new JsonObject();
            if (downloads.has("artifact")) {
                JsonObject artifact = downloads.getAsJsonObject("artifact");
                File target = safeGameFile(gameDir, "libraries/" + artifact.get("path").getAsString());
                tasks.add(new DownloadTask(artifact.get("url").getAsString(), target,
                    artifact.has("sha1") ? artifact.get("sha1").getAsString() : null));
            }
            if (downloads.has("classifiers")) {
                JsonObject classifiers = downloads.getAsJsonObject("classifiers");
                if (classifiers.has(nativeClassifier)) {
                    JsonObject nativeFile = classifiers.getAsJsonObject(nativeClassifier);
                    File target = safeGameFile(gameDir, "libraries/" + nativeFile.get("path").getAsString());
                    tasks.add(new DownloadTask(nativeFile.get("url").getAsString(), target,
                        nativeFile.has("sha1") ? nativeFile.get("sha1").getAsString() : null));
                }
            }
            if (!downloads.has("artifact") && library.has("name")) {
                String path = mavenPath(library.get("name").getAsString());
                if (path != null) {
                    String base = library.has("url") ? library.get("url").getAsString() : "https://libraries.minecraft.net/";
                    if (!base.endsWith("/")) base += "/";
                    tasks.add(new DownloadTask(base + path, safeGameFile(gameDir, "libraries/" + path), null));
                }
            }
        }
    }

    private static void collectAssets(JsonObject version, File gameDir, Properties config, List<DownloadTask> tasks) throws Exception {
        if (!version.has("assetIndex")) return;
        JsonObject index = version.getAsJsonObject("assetIndex");
        String indexId = index.get("id").getAsString();
        File indexFile = new File(gameDir, "assets/indexes/" + indexId + ".json");
        downloadVerified(index.get("url").getAsString(), indexFile,
            index.has("sha1") ? index.get("sha1").getAsString() : null, null);
        JsonObject objects = JsonParser.parseString(Files.readString(indexFile.toPath(), StandardCharsets.UTF_8))
            .getAsJsonObject().getAsJsonObject("objects");
        String resourceBase = getApi(config, "minecraftResources", "https://resources.download.minecraft.net");
        for (Map.Entry<String, JsonElement> entry : objects.entrySet()) {
            JsonObject object = entry.getValue().getAsJsonObject();
            String hash = object.get("hash").getAsString();
            File target = new File(gameDir, "assets/objects/" + hash.substring(0, 2) + "/" + hash);
            tasks.add(new DownloadTask(resourceBase + "/" + hash.substring(0, 2) + "/" + hash, target, hash));
        }
    }

    private static void downloadTasks(List<DownloadTask> tasks, Properties config, Logger logger) throws Exception {
        List<DownloadTask> pending = new ArrayList<>();
        for (DownloadTask task : tasks) {
            if (isValidFile(task.target, task.sha1)) continue;
            pending.add(task);
        }
        if (pending.isEmpty()) {
            logger.log("游戏依赖和资源均已完整。");
            return;
        }
        logger.log("需要补全 " + pending.size() + " 个依赖/资源文件。");
        int threadCount = Math.max(1, Math.min(16, parseInt(config.getProperty("downloadThreads", "8"), 8)));
        String cacheDirectory = config.getProperty("downloadCacheDir", "").trim();
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (DownloadTask task : pending) {
                futures.add(executor.submit(() -> {
                    try {
                        downloadVerified(task.url, task.target, task.sha1, null, cacheDirectory);
                    } catch (Exception ex) {
                        throw new RuntimeException("下载失败: " + task.url + " (" + ex.getMessage() + ")", ex);
                    }
                }));
            }
            executor.shutdown();
            for (Future<?> future : futures) future.get();
        } finally {
            executor.shutdownNow();
        }
        logger.log("依赖和资源文件补全完成。");
    }

    private static Process launch(String versionId, String username, String memory, JsonObject version,
            File gameDir, Properties config, Logger logger) throws Exception {
        String id = version.get("id").getAsString();
        File mcDir = getGameDirectory(config);
        File nativesDir = new File(mcDir, "natives/" + id);
        Files.createDirectories(nativesDir.toPath());
        List<String> classpath = new ArrayList<>();
        File clientJar = new File(mcDir, "versions/" + id + "/" + id + ".jar");
        if (!clientJar.isFile() && version.has("inheritsFrom")) {
            String parent = version.get("inheritsFrom").getAsString();
            clientJar = new File(mcDir, "versions/" + parent + "/" + parent + ".jar");
        }
        if (!clientJar.isFile()) throw new IOException("找不到客户端 JAR：" + clientJar);
        classpath.add(clientJar.getAbsolutePath());

        JsonArray libraries = version.has("libraries") ? version.getAsJsonArray("libraries") : new JsonArray();
        for (JsonElement element : libraries) {
            JsonObject library = element.getAsJsonObject();
            if (!rulesAllow(library)) continue;
            JsonObject downloads = library.has("downloads") ? library.getAsJsonObject("downloads") : null;
            String relativePath = null;
            if (downloads != null && downloads.has("artifact")) {
                relativePath = downloads.getAsJsonObject("artifact").get("path").getAsString();
            } else if (library.has("name")) {
                relativePath = mavenPath(library.get("name").getAsString());
            }
            if (relativePath != null) {
                File jar = safeGameFile(mcDir, "libraries/" + relativePath);
                if (jar.isFile()) classpath.add(jar.getAbsolutePath());
            }
            if (downloads != null && downloads.has("classifiers")) {
                JsonObject classifiers = downloads.getAsJsonObject("classifiers");
                String classifier = getNativeClassifier();
                if (classifiers.has(classifier)) {
                    File nativeJar = safeGameFile(mcDir, "libraries/" + classifiers.getAsJsonObject(classifier).get("path").getAsString());
                    if (nativeJar.isFile()) extractNatives(nativeJar, nativesDir);
                }
            }
        }

        Map<String, String> values = new HashMap<>();
        values.put("natives_directory", nativesDir.getAbsolutePath());
        values.put("launcher_name", "XiaoliziShortened");
        values.put("launcher_version", "1.0");
        values.put("classpath", String.join(File.pathSeparator, classpath));
        values.put("auth_player_name", username);
        values.put("version_name", versionId);
        values.put("game_directory", gameDir.getAbsolutePath());
        values.put("assets_root", new File(mcDir, "assets").getAbsolutePath());
        values.put("assets_index_name", version.has("assetIndex")
            ? version.getAsJsonObject("assetIndex").get("id").getAsString() : versionId);
        values.put("auth_uuid", UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8)).toString());
        values.put("auth_access_token", "0");
        values.put("clientid", "");
        values.put("auth_xuid", "");
        values.put("user_type", "legacy");
        values.put("version_type", version.has("type") ? version.get("type").getAsString() : "release");

        List<String> command = new ArrayList<>();
        command.add(getJavaPath(config));
        command.add("-Xmx" + memory);
        JsonObject args = version.has("arguments") && version.get("arguments").isJsonObject()
            ? version.getAsJsonObject("arguments") : null;
        if (args != null && args.has("jvm")) {
            addArguments(args.getAsJsonArray("jvm"), values, command);
        } else {
            command.add("-Djava.library.path=" + nativesDir.getAbsolutePath());
            command.add("-cp");
            command.add(String.join(File.pathSeparator, classpath));
        }
        command.add(version.get("mainClass").getAsString());
        if (args != null && args.has("game")) {
            addArguments(args.getAsJsonArray("game"), values, command);
        } else if (version.has("minecraftArguments")) {
            for (String argument : version.get("minecraftArguments").getAsString().split("\\s+")) {
                command.add(substitute(argument, values));
            }
        }
        logger.log("启动 Minecraft " + versionId + "...");
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(gameDir);
        builder.redirectErrorStream(true);
        for (String key : config.stringPropertyNames()) {
            if (key.startsWith("env.")) builder.environment().put(key.substring(4), config.getProperty(key));
        }
        return builder.start();
    }

    private static void addArguments(JsonArray arguments, Map<String, String> values, List<String> command) {
        for (JsonElement element : arguments) {
            if (element.isJsonPrimitive()) {
                command.add(substitute(element.getAsString(), values));
            } else if (element.isJsonObject()) {
                JsonObject object = element.getAsJsonObject();
                boolean allowed = true;
                if (object.has("rules")) {
                    allowed = false;
                    for (JsonElement ruleElement : object.getAsJsonArray("rules")) {
                        JsonObject rule = ruleElement.getAsJsonObject();
                        boolean matches = ruleMatches(rule);
                        if (matches) allowed = "allow".equals(rule.get("action").getAsString());
                    }
                }
                if (allowed && object.has("value")) {
                    JsonElement value = object.get("value");
                    if (value.isJsonArray()) {
                        for (JsonElement item : value.getAsJsonArray()) command.add(substitute(item.getAsString(), values));
                    } else {
                        command.add(substitute(value.getAsString(), values));
                    }
                }
            }
        }
    }

    private static String substitute(String value, Map<String, String> variables) {
        String result = value;
        for (Map.Entry<String, String> variable : variables.entrySet()) {
            result = result.replace("${" + variable.getKey() + "}", variable.getValue());
        }
        return result;
    }

    private static boolean rulesAllow(JsonObject object) {
        if (!object.has("rules")) return true;
        boolean allowed = false;
        for (JsonElement element : object.getAsJsonArray("rules")) {
            JsonObject rule = element.getAsJsonObject();
            if (ruleMatches(rule)) allowed = "allow".equals(rule.get("action").getAsString());
        }
        return allowed;
    }

    private static boolean ruleMatches(JsonObject rule) {
        if (!rule.has("os")) return true;
        JsonObject os = rule.getAsJsonObject("os");
        String osName = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        if (os.has("name")) {
            String name = os.get("name").getAsString();
            if ("windows".equals(name) && !osName.contains("win")) return false;
            if ("osx".equals(name) && !osName.contains("mac")) return false;
            if ("linux".equals(name) && !osName.contains("linux")) return false;
        }
        if (os.has("arch")) {
            String arch = os.get("arch").getAsString();
            String systemArch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
            if ("x86".equals(arch) && !(systemArch.contains("x86") && !systemArch.contains("64"))) return false;
            if ("x86_64".equals(arch) && !(systemArch.contains("amd64") || systemArch.contains("x86_64"))) return false;
            if ("arm64".equals(arch) && !(systemArch.contains("aarch64") || systemArch.contains("arm64"))) return false;
        }
        return true;
    }

    private static String getNativeClassifier() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
        if (os.contains("win")) return arch.contains("aarch64") || arch.contains("arm64") ? "natives-windows-arm64" : "natives-windows";
        if (os.contains("mac")) return arch.contains("aarch64") || arch.contains("arm64") ? "natives-macos-arm64" : "natives-macos";
        return arch.contains("aarch64") || arch.contains("arm64") ? "natives-linux-arm64" : "natives-linux";
    }

    private static String mavenPath(String name) {
        String[] parts = name.split(":");
        if (parts.length < 3) return null;
        return parts[0].replace('.', '/') + "/" + parts[1] + "/" + parts[2] + "/"
            + parts[1] + "-" + parts[2] + (parts.length > 3 ? "-" + parts[3] : "") + ".jar";
    }

    private static File safeGameFile(File root, String relative) throws IOException {
        File result = new File(root, relative).getCanonicalFile();
        if (!result.toPath().startsWith(root.getCanonicalFile().toPath())) {
            throw new IOException("游戏元数据包含不安全路径：" + relative);
        }
        return result;
    }

    private static void downloadVerified(String url, File target, String expectedSha1, Logger logger) throws Exception {
        downloadVerified(url, target, expectedSha1, logger, "");
    }

    private static void downloadVerified(String url, File target, String expectedSha1, Logger logger,
            String cacheDirectory) throws Exception {
        if (isValidFile(target, expectedSha1)) return;
        Files.createDirectories(target.toPath().toAbsolutePath().getParent());
        if (!cacheDirectory.isEmpty() && copyFromCache(target, cacheDirectory, expectedSha1)) {
            if (logger != null) logger.log("从本地缓存复制：" + target.getName());
            return;
        }
        File temporary = new File(target.getAbsolutePath() + ".part");
        IOException lastError = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                HttpURLConnection connection = openConnection(url);
                try {
                    if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                        throw new IOException("HTTP " + connection.getResponseCode() + " " + url);
                    }
                    try (InputStream input = new BufferedInputStream(connection.getInputStream());
                         OutputStream output = new BufferedOutputStream(new FileOutputStream(temporary))) {
                        input.transferTo(output);
                    }
                } finally {
                    connection.disconnect();
                }
                if (expectedSha1 != null && !expectedSha1.isEmpty()
                        && !expectedSha1.equalsIgnoreCase(fileSha1(temporary))) {
                    throw new IOException("SHA-1 校验失败：" + target.getName());
                }
                moveReplace(temporary.toPath(), target.toPath());
                return;
            } catch (IOException ex) {
                lastError = ex;
                Files.deleteIfExists(temporary.toPath());
            }
        }
        throw lastError == null ? new IOException("下载失败：" + url) : lastError;
    }

    private static boolean copyFromCache(File target, String cacheDirectory, String expectedSha1) throws Exception {
        File cache = new File(cacheDirectory);
        if (!cache.isDirectory()) return false;
        Path targetPath = target.getCanonicalFile().toPath();
        try (java.util.stream.Stream<Path> files = Files.walk(cache.toPath(), 8)) {
            java.util.Iterator<Path> candidates = files.filter(Files::isRegularFile)
                .filter(path -> path.getFileName().toString().equalsIgnoreCase(target.getName()))
                .filter(path -> {
                    try { return !path.toFile().getCanonicalFile().toPath().equals(targetPath); }
                    catch (IOException ex) { return false; }
                })
                .iterator();
            while (candidates.hasNext()) {
                Path candidate = candidates.next();
                if (Files.size(candidate) == 0) continue;
                if (expectedSha1 != null && !expectedSha1.isEmpty()
                        && !expectedSha1.equalsIgnoreCase(fileSha1(candidate.toFile()))) continue;
                Path temporary = target.toPath().resolveSibling(target.getName() + ".cache-part");
                Files.copy(candidate, temporary, StandardCopyOption.REPLACE_EXISTING);
                moveReplace(temporary, target.toPath());
                return true;
            }
        }
        return false;
    }

    private static boolean isValidFile(File file, String sha1) throws Exception {
        if (!file.isFile() || file.length() == 0) return false;
        return sha1 == null || sha1.isEmpty() || sha1.equalsIgnoreCase(fileSha1(file));
    }

    private static String fileSha1(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        try (InputStream input = Files.newInputStream(file.toPath())) {
            byte[] buffer = new byte[32768];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        return result.toString();
    }

    private static void extractNatives(File archive, File destination) throws IOException {
        try (ZipFile zip = new ZipFile(archive)) {
            for (java.util.Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements();) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory() || entry.getName().startsWith("META-INF/")) continue;
                Path output = destination.toPath().resolve(entry.getName()).normalize();
                if (!output.startsWith(destination.toPath().normalize())) throw new IOException("原生库路径无效：" + entry.getName());
                Files.createDirectories(output.getParent());
                try (InputStream input = zip.getInputStream(entry)) {
                    Files.copy(input, output, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static String getJavaPath(Properties config) {
        String configured = config.getProperty("javaPath", "").trim();
        if (!configured.isEmpty() && new File(configured).isFile()) return configured;
        String executable = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win") ? "javaw.exe" : "java";
        File java = new File(System.getProperty("java.home"), "bin/" + executable);
        if (!java.isFile()) java = new File(System.getProperty("java.home"), "bin/java");
        return java.getAbsolutePath();
    }

    private static HttpURLConnection openConnection(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestProperty("User-Agent", "XiaoliziShortenedLauncher/1.0");
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        return connection;
    }

    private static int parseInt(String value, int fallback) {
        try { return Integer.parseInt(value); }
        catch (NumberFormatException ex) { return fallback; }
    }

    private static void atomicWrite(Path destination, byte[] data) throws IOException {
        Files.createDirectories(destination.toAbsolutePath().getParent());
        Path temporary = destination.resolveSibling(destination.getFileName() + ".tmp");
        Files.write(temporary, data);
        moveReplace(temporary, destination);
    }

    private static void moveReplace(Path source, Path destination) throws IOException {
        try {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException ex) {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static final class DownloadTask {
        private final String url;
        private final File target;
        private final String sha1;
        private DownloadTask(String url, File target, String sha1) {
            this.url = url;
            this.target = target;
            this.sha1 = sha1;
        }
    }
}
