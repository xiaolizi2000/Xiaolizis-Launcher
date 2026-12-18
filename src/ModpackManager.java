import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.Iterator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.awt.Image;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.swing.ImageIcon;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ModpackManager {
    private static final String REGISTRY_FILE = ".xiaolizi-modrinth.json";
    private static final String INSTANCE_MARKER = ".xiaolizi-instance.json";

    private ModpackManager() {}

    public static void recordModrinthDownload(File modsDirectory, File modFile, String projectId, String title) throws IOException {
        JsonObject registry = readJsonObject(new File(modsDirectory, REGISTRY_FILE));
        JsonArray files = registry.has("files") && registry.get("files").isJsonArray()
            ? registry.getAsJsonArray("files") : new JsonArray();
        JsonArray updated = new JsonArray();
        for (JsonElement element : files) {
            JsonObject entry = element.getAsJsonObject();
            if (!modFile.getName().equalsIgnoreCase(entry.get("file").getAsString())) updated.add(entry);
        }
        JsonObject entry = new JsonObject();
        entry.addProperty("file", modFile.getName());
        entry.addProperty("projectId", projectId);
        entry.addProperty("title", title);
        updated.add(entry);
        registry.add("files", updated);
        writeJson(new File(modsDirectory, REGISTRY_FILE), registry);
    }

    public static JsonObject exportModpack(File modsDirectory, String gameVersion, String loader) throws IOException {
        JsonObject registry = readJsonObject(new File(modsDirectory, REGISTRY_FILE));
        Map<String, JsonObject> registered = new HashMap<>();
        if (registry.has("files") && registry.get("files").isJsonArray()) {
            for (JsonElement element : registry.getAsJsonArray("files")) {
                JsonObject item = element.getAsJsonObject();
                if (item.has("file") && item.has("projectId")) registered.put(item.get("file").getAsString(), item);
            }
        }

        JsonObject manifest = new JsonObject();
        manifest.addProperty("format", "xiaolizi-modpack");
        manifest.addProperty("formatVersion", 1);
        manifest.addProperty("gameVersion", gameVersion);
        manifest.addProperty("loader", loader);
        manifest.addProperty("createdAt", java.time.Instant.now().toString());
        JsonArray mods = new JsonArray();
        File[] jars = modsDirectory.listFiles((directory, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (jars != null) {
            java.util.Arrays.sort(jars, (left, right) -> left.getName().compareToIgnoreCase(right.getName()));
            for (File jar : jars) {
                JsonObject tracked = registered.get(jar.getName());
                if (tracked != null) {
                    JsonObject mod = new JsonObject();
                    mod.addProperty("identifierType", "modrinth-project");
                    mod.addProperty("id", tracked.get("projectId").getAsString());
                    mod.addProperty("file", jar.getName());
                    if (tracked.has("title")) mod.addProperty("name", tracked.get("title").getAsString());
                    mods.add(mod);
                    continue;
                }
                Set<String> modIds = readModIds(jar);
                if (modIds.isEmpty()) {
                    JsonObject mod = new JsonObject();
                    mod.addProperty("identifierType", "sha256");
                    mod.addProperty("id", sha256(jar));
                    mod.addProperty("file", jar.getName());
                    mod.addProperty("name", jar.getName());
                    mods.add(mod);
                } else {
                    for (String id : modIds) {
                        JsonObject mod = new JsonObject();
                        mod.addProperty("identifierType", "mod-id");
                        mod.addProperty("id", id);
                        mod.addProperty("file", jar.getName());
                        mod.addProperty("name", id);
                        mods.add(mod);
                    }
                }
            }
        }
        manifest.add("mods", mods);
        return manifest;
    }

    public static List<ModInfo> scanMods(File modsDirectory) throws IOException {
        if (!modsDirectory.isDirectory()) {
            if (modsDirectory.exists()) throw new IOException("MOD 路径不是文件夹: " + modsDirectory);
            return Collections.emptyList();
        }
        File[] jars = modsDirectory.listFiles((directory, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (jars == null) throw new IOException("无法读取 MOD 文件夹: " + modsDirectory);
        java.util.Arrays.sort(jars, (left, right) -> left.getName().compareToIgnoreCase(right.getName()));
        List<ModInfo> mods = new ArrayList<>();
        for (File jar : jars) mods.add(readModInfo(jar));
        return Collections.unmodifiableList(mods);
    }

    private static ModInfo readModInfo(File jar) {
        String modId = "";
        String name = jar.getName();
        String iconPath = "";
        String error = "";
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                try (InputStream input = zip.getInputStream(fabric)) {
                    JsonObject metadata = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                    modId = jsonString(metadata, "id", modId);
                    name = jsonString(metadata, "name", name);
                    iconPath = jsonIconPath(metadata.get("icon"));
                }
            }
            if (modId.isEmpty() || iconPath.isEmpty()) {
                for (String metadataPath : new String[]{"META-INF/neoforge.mods.toml", "META-INF/mods.toml"}) {
                    ZipEntry toml = zip.getEntry(metadataPath);
                    if (toml == null) continue;
                    try (InputStream input = zip.getInputStream(toml)) {
                        String content = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                        Matcher matcher = Pattern.compile("(?m)^\\s*(modId|displayName|logoFile)\\s*=\\s*[\"']([^\"']+)[\"']")
                            .matcher(content);
                        while (matcher.find()) {
                            switch (matcher.group(1)) {
                                case "modId": if (modId.isEmpty()) modId = matcher.group(2); break;
                                case "displayName": if (name.equals(jar.getName())) name = matcher.group(2); break;
                                case "logoFile": if (iconPath.isEmpty()) iconPath = matcher.group(2); break;
                                default: break;
                            }
                        }
                        if (!modId.isEmpty()) break;
                    }
                }
            }
            ZipEntry legacy = zip.getEntry("mcmod.info");
            if (legacy != null) {
                try (InputStream input = zip.getInputStream(legacy)) {
                    JsonElement json = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8));
                    JsonArray entries = json.isJsonArray() ? json.getAsJsonArray()
                        : json.getAsJsonObject().has("modList") ? json.getAsJsonObject().getAsJsonArray("modList") : new JsonArray();
                    if (!entries.isEmpty()) {
                        JsonObject metadata = entries.get(0).getAsJsonObject();
                        modId = jsonString(metadata, "modid", modId);
                        name = jsonString(metadata, "name", name);
                        iconPath = jsonString(metadata, "logoFile", iconPath);
                    }
                }
            }
            if (iconPath.isEmpty()) {
                for (String candidate : new String[]{"icon.png", "logo.png",
                        modId.isEmpty() ? "" : "assets/" + modId + "/icon.png"}) {
                    if (!candidate.isEmpty() && zip.getEntry(candidate) != null) {
                        iconPath = candidate;
                        break;
                    }
                }
            }
            ImageIcon icon = readIcon(zip, iconPath);
            return new ModInfo(name, modId, jar.getName(), icon, "");
        } catch (IOException | RuntimeException ex) {
            error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return new ModInfo(name, modId, jar.getName(), null, error);
        }
    }

    private static String jsonString(JsonObject json, String key, String fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback;
    }

    private static String jsonIconPath(JsonElement icon) {
        if (icon == null || icon.isJsonNull()) return "";
        if (icon.isJsonPrimitive()) return icon.getAsString();
        if (icon.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : icon.getAsJsonObject().entrySet()) {
                if (entry.getValue().isJsonPrimitive()) return entry.getValue().getAsString();
            }
        }
        return "";
    }

    private static ImageIcon readIcon(ZipFile zip, String iconPath) throws IOException {
        if (iconPath == null || iconPath.isEmpty()) return null;
        String safePath = iconPath.replace('\\', '/');
        while (safePath.startsWith("/")) safePath = safePath.substring(1);
        if (safePath.contains("../")) return null;
        ZipEntry entry = zip.getEntry(safePath);
        if (entry == null || entry.getSize() > 1024 * 1024) return null;
        byte[] bytes;
        try (InputStream input = zip.getInputStream(entry)) {
            bytes = input.readNBytes(1024 * 1024 + 1);
        }
        if (bytes.length > 1024 * 1024) return null;
        try (ImageInputStream imageInput = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (imageInput == null) return null;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > 4096 || height > 4096
                        || (long) width * height > 16_000_000L) return null;
                BufferedImage image = reader.read(0);
                if (image == null) return null;
                return new ImageIcon(image.getScaledInstance(44, 44, Image.SCALE_SMOOTH));
            } finally {
                reader.dispose();
            }
        }
    }

    public static final class ModInfo {
        public final String name;
        public final String modId;
        public final String fileName;
        public final ImageIcon icon;
        public final String error;

        private ModInfo(String name, String modId, String fileName, ImageIcon icon, String error) {
            this.name = name;
            this.modId = modId;
            this.fileName = fileName;
            this.icon = icon;
            this.error = error;
        }
    }

    public static ImportReport importModpack(File manifestFile, File targetGameDirectory,
            String targetGameVersion, String targetLoader, String cacheDirectory) throws Exception {
        return importModpack(manifestFile, targetGameDirectory, targetGameVersion, targetLoader, cacheDirectory, null);
    }

    public static ImportReport importModpack(File manifestFile, File targetGameDirectory,
            String targetGameVersion, String targetLoader, String cacheDirectory,
            LauncherAPI.ProgressListener progress) throws Exception {
        JsonObject manifest;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(manifestFile), StandardCharsets.UTF_8))) {
            manifest = JsonParser.parseReader(reader).getAsJsonObject();
        }
        return importModpack(manifest, targetGameDirectory, targetGameVersion, targetLoader, cacheDirectory, progress);
    }

    public static ImportReport migrateModpack(File sourceModsDirectory, String sourceGameVersion,
            String sourceLoader, File targetGameDirectory, String targetGameVersion, String targetLoader,
            String cacheDirectory) throws Exception {
        JsonObject manifest = exportModpack(sourceModsDirectory, sourceGameVersion, sourceLoader);
        return importModpack(manifest, targetGameDirectory, targetGameVersion, targetLoader, cacheDirectory, null);
    }

    public static ImportReport importModpack(JsonObject manifest, File targetGameDirectory,
            String targetGameVersion, String targetLoader, String cacheDirectory) throws Exception {
        return importModpack(manifest, targetGameDirectory, targetGameVersion, targetLoader, cacheDirectory, null);
    }

    public static ImportReport migrateModpack(File sourceModsDirectory, String sourceGameVersion,
            String sourceLoader, File targetGameDirectory, String targetGameVersion, String targetLoader,
            String cacheDirectory, LauncherAPI.ProgressListener progress) throws Exception {
        JsonObject manifest = exportModpack(sourceModsDirectory, sourceGameVersion, sourceLoader);
        return importModpack(manifest, targetGameDirectory, targetGameVersion, targetLoader, cacheDirectory, progress);
    }

    private static ImportReport importModpack(JsonObject manifest, File targetGameDirectory,
            String targetGameVersion, String targetLoader, String cacheDirectory,
            LauncherAPI.ProgressListener progress) throws Exception {
        if (!"xiaolizi-modpack".equals(manifest.has("format") ? manifest.get("format").getAsString() : "")
                || !manifest.has("formatVersion") || manifest.get("formatVersion").getAsInt() != 1
                || !manifest.has("mods") || !manifest.get("mods").isJsonArray()) {
            throw new IOException("不支持的 MOD 包格式。");
        }

        File modsDirectory = new File(targetGameDirectory, "mods");
        if (!modsDirectory.isDirectory() && !modsDirectory.mkdirs()) throw new IOException("无法创建 MOD 目录: " + modsDirectory);
        List<String> imported = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        JsonArray mods = manifest.getAsJsonArray("mods");
        JsonObject registry = readJsonObject(new File(modsDirectory, REGISTRY_FILE));
        JsonArray trackedFiles = registry.has("files") && registry.get("files").isJsonArray()
            ? registry.getAsJsonArray("files") : new JsonArray();
        Set<String> processedIdentifiers = new LinkedHashSet<>();

        for (JsonElement element : mods) {
            JsonObject mod = element.getAsJsonObject();
            String id = mod.has("id") ? mod.get("id").getAsString() : "";
            String identifierType = mod.has("identifierType") ? mod.get("identifierType").getAsString() : "";
            String name = mod.has("name") ? mod.get("name").getAsString() : id;
            if (id.isEmpty()) {
                skipped.add(name + "：缺少唯一标识符");
                continue;
            }
            String identifier = identifierType + ":" + id.toLowerCase(Locale.ROOT);
            if (!processedIdentifiers.add(identifier)) {
                skipped.add(name + "：整合包中重复的唯一标识符");
                continue;
            }
            if ("sha256".equals(identifierType)) {
                skipped.add(name + "：仅含本地文件哈希，无法查询兼容版本");
                continue;
            }
            if (!"modrinth-project".equals(identifierType) && !"mod-id".equals(identifierType)) {
                skipped.add(name + "：标识符类型不受支持");
                continue;
            }
            try {
                String projectId = resolveProjectId(id, identifierType);
                JsonArray versions = ModrinthApi.projectVersions(projectId);
                JsonObject compatibleFile = findCompatibleFile(versions, targetGameVersion, targetLoader);
                if (compatibleFile == null) {
                    skipped.add(name + "：没有适配 " + targetGameVersion + " / " + targetLoader + " 的版本");
                    continue;
                }

                String fileName = safeJarFileName(compatibleFile.get("filename").getAsString());
                File output = uniqueOutputFile(modsDirectory, fileName);
                boolean downloaded = LauncherAPI.downloadFileWithProgress(
                    compatibleFile.get("url").getAsString(), output, progress, cacheDirectory);
                if (!downloaded) {
                    Files.deleteIfExists(output.toPath());
                    skipped.add(name + "：下载失败");
                    continue;
                }
                JsonObject registryEntry = new JsonObject();
                registryEntry.addProperty("file", output.getName());
                registryEntry.addProperty("projectId", projectId);
                registryEntry.addProperty("title", name);
                JsonArray updatedFiles = new JsonArray();
                for (JsonElement tracked : trackedFiles) {
                    if (!tracked.getAsJsonObject().get("file").getAsString().equalsIgnoreCase(output.getName())) updatedFiles.add(tracked);
                }
                updatedFiles.add(registryEntry);
                trackedFiles = updatedFiles;
                imported.add(name);
            } catch (Exception ex) {
                skipped.add(name + "：" + ex.getMessage());
            }
        }

        registry.add("files", trackedFiles);
        writeJson(new File(modsDirectory, REGISTRY_FILE), registry);
        return new ImportReport(imported, skipped);
    }

    private static File uniqueOutputFile(File directory, String fileName) {
        File candidate = new File(directory, fileName);
        if (!candidate.exists()) return candidate;
        int extension = fileName.toLowerCase(Locale.ROOT).lastIndexOf(".jar");
        String base = fileName.substring(0, extension);
        for (int suffix = 2; ; suffix++) {
            candidate = new File(directory, base + " (" + suffix + ").jar");
            if (!candidate.exists()) return candidate;
        }
    }

    public static void writeInstanceMarker(File gameDirectory, String gameVersion, String loader) throws IOException {
        JsonObject marker = new JsonObject();
        marker.addProperty("gameVersion", gameVersion);
        marker.addProperty("loader", loader);
        writeJson(new File(gameDirectory, INSTANCE_MARKER), marker);
    }

    public static boolean hasInstanceMarker(File gameDirectory) {
        return new File(gameDirectory, INSTANCE_MARKER).isFile();
    }

    private static JsonObject findCompatibleFile(JsonArray versions, String gameVersion, String loader) {
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            if (!contains(version.getAsJsonArray("game_versions"), gameVersion)
                    || !containsIgnoreCase(version.getAsJsonArray("loaders"), loader)) continue;
            JsonArray files = version.getAsJsonArray("files");
            if (files == null || files.isEmpty()) continue;
            for (JsonElement fileElement : files) {
                JsonObject file = fileElement.getAsJsonObject();
                if (file.has("primary") && file.get("primary").getAsBoolean()) return file;
            }
            return files.get(0).getAsJsonObject();
        }
        return null;
    }

    private static boolean contains(JsonArray array, String value) {
        if (array == null) return false;
        for (JsonElement element : array) if (value.equals(element.getAsString())) return true;
        return false;
    }

    private static boolean containsIgnoreCase(JsonArray array, String value) {
        if (array == null) return false;
        for (JsonElement element : array) if (value.equalsIgnoreCase(element.getAsString())) return true;
        return false;
    }

    private static String resolveProjectId(String id, String type) throws Exception {
        if ("modrinth-project".equals(type)) return id;
        JsonObject project = ModrinthApi.project(id);
        String slug = project.has("slug") ? project.get("slug").getAsString() : "";
        if (!id.equalsIgnoreCase(slug)) throw new IOException("找不到 ID 对应的 Modrinth 项目");
        return project.get("id").getAsString();
    }

    private static String safeJarFileName(String fileName) throws IOException {
        String safe = new File(fileName).getName();
        if (!safe.toLowerCase(Locale.ROOT).endsWith(".jar") || safe.contains("..") || safe.isEmpty()) {
            throw new IOException("Modrinth 返回了无效的 MOD 文件名");
        }
        return safe;
    }

    private static Set<String> readModIds(File jar) {
        Set<String> ids = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try (ZipFile zip = new ZipFile(jar)) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                try (InputStream input = zip.getInputStream(fabric)) {
                    JsonObject metadata = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                    if (metadata.has("id")) ids.add(metadata.get("id").getAsString());
                }
            }
            for (String metadataPath : new String[]{"META-INF/mods.toml", "META-INF/neoforge.mods.toml"}) {
                ZipEntry metadata = zip.getEntry(metadataPath);
                if (metadata == null) continue;
                try (InputStream input = zip.getInputStream(metadata)) {
                    Matcher matcher = Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']").matcher(
                        new String(input.readAllBytes(), StandardCharsets.UTF_8));
                    while (matcher.find()) ids.add(matcher.group(1));
                }
            }
            ZipEntry legacy = zip.getEntry("mcmod.info");
            if (legacy != null) {
                try (InputStream input = zip.getInputStream(legacy)) {
                    JsonElement json = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8));
                    JsonArray entries = json.isJsonArray() ? json.getAsJsonArray()
                        : json.getAsJsonObject().has("modList") ? json.getAsJsonObject().getAsJsonArray("modList") : new JsonArray();
                    for (JsonElement entry : entries) {
                        JsonObject object = entry.getAsJsonObject();
                        if (object.has("modid")) ids.add(object.get("modid").getAsString());
                    }
                }
            }
        } catch (Exception ignored) {
            return ids;
        }
        return ids;
    }

    private static String sha256(File file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(file.toPath())) {
                byte[] buffer = new byte[32768];
                int read;
                while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
            }
            StringBuilder result = new StringBuilder(64);
            for (byte value : digest.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            return result.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private static JsonObject readJsonObject(File file) throws IOException {
        if (!file.isFile()) return new JsonObject();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static void writeJson(File file, JsonObject json) throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        Files.writeString(file.toPath(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
    }

    public static final class ImportReport {
        public final List<String> imported;
        public final List<String> skipped;
        private ImportReport(List<String> imported, List<String> skipped) {
            this.imported = Collections.unmodifiableList(new ArrayList<>(imported));
            this.skipped = Collections.unmodifiableList(new ArrayList<>(skipped));
        }
    }
}

