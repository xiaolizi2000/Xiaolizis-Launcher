import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

/**
 * 跨版本 / 跨加载器迁移：模组走 Modrinth 找对应目标版本的文件，配置与游戏设置直接克隆。
 * 元数据查询和文件下载都是并行的，几百个模组不会一个接一个排队。
 */
public final class MigrationService {

    public interface Observer {
        void update(int percent, String detail);
        default boolean cancelled() { return false; }
    }

    public static final class Options {
        public boolean mods = true;
        public boolean configs = true;
        public boolean gameSettings = true;
        public boolean servers = true;
        public boolean resourcepacks = true;
        public boolean shaderpacks;
    }

    public static final class Result {
        public final List<String> importedMods = new ArrayList<>();
        public final List<String> skippedMods = new ArrayList<>();
        public final List<String> copiedSettings = new ArrayList<>();
        public final List<String> warnings = new ArrayList<>();

        public String summaryLine() {
            return "模组成功 " + importedMods.size() + "，跳过 " + skippedMods.size()
                + "，配置/设置复制 " + copiedSettings.size() + " 项";
        }
    }

    private static final String REGISTRY_FILE = ".xiaolizi-modrinth.json";
    private static final int WORKERS = 8;

    private MigrationService() {}

    public static Result migrate(File sourceGameDir, String sourceVersion, String sourceLoader,
            File targetGameDir, String targetVersion, String targetLoader,
            String cacheDir, Options options, Observer observer) throws Exception {
        if (sourceGameDir == null || !sourceGameDir.isDirectory()) throw new IOException("源游戏目录不存在");
        if (targetGameDir == null) throw new IOException("目标游戏目录无效");
        Files.createDirectories(targetGameDir.toPath());
        Result result = new Result();
        List<ModPlan> plans = new ArrayList<>();

        if (options != null && options.mods) {
            File modsDirectory = new File(sourceGameDir, "mods");
            List<File> jars = listJars(modsDirectory);
            if (!jars.isEmpty()) {
                Map<String, String> registry = readRegistry(modsDirectory);
                plans = planMods(jars, registry, targetVersion, targetLoader, observer, result);
                executePlans(plans, new File(targetGameDir, "mods"), targetVersion, targetLoader, cacheDir, observer, result);
            }
        }

        if (options != null && options.configs) {
            copyTree(new File(sourceGameDir, "config"), new File(targetGameDir, "config"), result, "配置");
        }
        if (options != null && options.gameSettings) {
            copyFileIfMissing(new File(sourceGameDir, "options.txt"), new File(targetGameDir, "options.txt"), result, "游戏设置");
            copyFileIfMissing(new File(sourceGameDir, "optionsof.txt"), new File(targetGameDir, "optionsof.txt"), result, "光影设置");
        }
        if (options != null && options.servers) {
            copyFileIfMissing(new File(sourceGameDir, "servers.dat"), new File(targetGameDir, "servers.dat"), result, "服务器列表");
        }
        if (options != null && options.resourcepacks) {
            copyTree(new File(sourceGameDir, "resourcepacks"), new File(targetGameDir, "resourcepacks"), result, "资源包");
        }
        if (options != null && options.shaderpacks) {
            copyTree(new File(sourceGameDir, "shaderpacks"), new File(targetGameDir, "shaderpacks"), result, "光影包");
        }
        return result;
    }

    private static final class ModPlan {
        final File sourceJar;
        final String name;
        String downloadUrl;
        String fileName;
        String projectId;
        long size = -1;
        String skipReason;

        ModPlan(File sourceJar, String name) {
            this.sourceJar = sourceJar;
            this.name = name;
        }
    }

    private static List<ModPlan> planMods(List<File> jars, Map<String, String> registry, String targetVersion,
            String targetLoader, Observer observer, Result result) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(WORKERS, runnable -> {
            Thread thread = new Thread(runnable, "migrate-meta");
            thread.setDaemon(true);
            return thread;
        });
        List<Callable<ModPlan>> work = new ArrayList<>();
        int total = jars.size();
        for (File jar : jars) {
            work.add(() -> {
                ModPlan plan = new ModPlan(jar, jar.getName());
                try {
                    String projectId = registry.get(jar.getName());
                    if (projectId == null) projectId = lookupProjectByHash(jar);
                    if (projectId == null) {
                        plan.skipReason = "无法在 Modrinth 找到对应项目（可能是本地/私有模组）";
                        return plan;
                    }
                    plan.projectId = projectId;
                    JsonArray versions = ModrinthApi.projectVersions(projectId);

                    JsonObject file = findCompatibleFile(versions, targetVersion, targetLoader);
                    if (file == null) {
                        plan.skipReason = "没有适配 " + targetVersion + " / " + targetLoader + " 的版本";
                        return plan;
                    }
                    plan.downloadUrl = file.get("url").getAsString();
                    plan.fileName = safeName(file.get("filename").getAsString());
                    plan.size = file.has("size") ? file.get("size").getAsLong() : -1;
                } catch (Exception ex) {
                    plan.skipReason = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                }
                return plan;
            });
        }
        List<Future<ModPlan>> futures = pool.invokeAll(work);
        pool.shutdown();
        List<ModPlan> plans = new ArrayList<>();
        int done = 0;
        for (Future<ModPlan> future : futures) {
            try { plans.add(future.get()); }
            catch (Exception ex) { /* 单个失败不阻塞整体 */ }
            done++;
            if (observer != null) observer.update(Math.min(45, done * 45 / Math.max(1, total)),
                "解析模组 " + done + "/" + total);
            if (observer != null && observer.cancelled()) throw new IOException("迁移已取消");
        }
        for (ModPlan plan : plans) {
            if (plan.skipReason != null && plan.projectId == null && !plan.skipReason.contains("适配")) {
                result.skippedMods.add(plan.name + "：" + plan.skipReason);
            }
        }
        return plans;
    }

    private static void executePlans(List<ModPlan> plans, File targetMods, String targetVersion, String targetLoader,
            String cacheDir, Observer observer, Result result) throws Exception {
        if (!targetMods.isDirectory() && !targetMods.mkdirs()) throw new IOException("无法创建目标 mods 目录");
        ExecutorService pool = Executors.newFixedThreadPool(WORKERS, runnable -> {
            Thread thread = new Thread(runnable, "migrate-download");
            thread.setDaemon(true);
            return thread;
        });
        List<Callable<String>> work = new ArrayList<>();
        int total = Math.max(1, plans.size());
        for (ModPlan plan : plans) {
            work.add(() -> {
                if (plan.downloadUrl == null) return null;
                try {
                    File output = uniqueFile(targetMods, plan.fileName);
                    if (!LauncherAPI.downloadFileWithProgress(plan.downloadUrl, output, null, cacheDir, plan.size)) {
                        Files.deleteIfExists(output.toPath());
                        return plan.name + "：文件下载失败";
                    }
                    ModpackManager.recordModrinthDownload(targetMods, output, plan.projectId, plan.name);
                    return output.getName();
                } catch (Exception ex) {
                    return plan.name + "：" + ex.getMessage();
                }
            });
        }
        List<Future<String>> futures = pool.invokeAll(work);
        pool.shutdown();
        int index = 0;
        for (Future<String> future : futures) {
            String outcome;
            try { outcome = future.get(); } catch (Exception ex) { outcome = "任务中断"; }
            ModPlan plan = plans.get(index);
            if (outcome == null) {
                if (plan.skipReason != null && !result.skippedMods.contains(plan.name + "：" + plan.skipReason)) {
                    result.skippedMods.add(plan.name + "：" + plan.skipReason);
                }
            } else if (outcome.endsWith(".jar")) {
                result.importedMods.add(outcome);
            } else {
                result.skippedMods.add(outcome);
            }
            index++;
            if (observer != null) observer.update(45 + Math.min(55, index * 55 / total),
                "下载模组 " + index + "/" + total);
            if (observer != null && observer.cancelled()) throw new IOException("迁移已取消");
        }
    }

    private static JsonObject findCompatibleFile(JsonArray versions, String gameVersion, String loader) {
        String normalized = loader == null ? "vanilla" : loader.toLowerCase(Locale.ROOT);
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            if (!contains(version.getAsJsonArray("game_versions"), gameVersion)) continue;
            if (!"vanilla".equals(normalized) && !containsIgnoreCase(version.getAsJsonArray("loaders"), normalized)) continue;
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

    private static String lookupProjectByHash(File jar) {
        try {
            String sha1 = digest(jar, "SHA-1");
            JsonObject version = ModrinthApi.versionOfHash(sha1);

            return version.has("project_id") ? version.get("project_id").getAsString() : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private static String digest(File file, String algorithm) throws Exception {
        MessageDigest digest = MessageDigest.getInstance(algorithm);
        try (java.io.InputStream input = Files.newInputStream(file.toPath())) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        StringBuilder hex = new StringBuilder();
        for (byte value : digest.digest()) hex.append(String.format("%02x", value));
        return hex.toString();
    }

    private static List<File> listJars(File directory) {
        List<File> jars = new ArrayList<>();
        File[] files = directory == null ? null : directory.listFiles((dir, name) ->
            name.toLowerCase(Locale.ROOT).endsWith(".jar") && !name.startsWith("."));
        if (files != null) Collections.addAll(jars, files);
        return jars;
    }

    private static Map<String, String> readRegistry(File modsDirectory) {
        Map<String, String> registry = new HashMap<>();
        File file = new File(modsDirectory, REGISTRY_FILE);
        if (!file.isFile()) return registry;
        try {
            JsonObject root = JsonParser.parseString(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.has("files") && root.get("files").isJsonArray()) {
                for (JsonElement element : root.getAsJsonArray("files")) {
                    JsonObject item = element.getAsJsonObject();
                    if (item.has("file") && item.has("projectId")) {
                        registry.put(item.get("file").getAsString(), item.get("projectId").getAsString());
                    }
                }
            }
        } catch (Exception ignored) {}
        return registry;
    }

    private static void copyTree(File source, File target, Result result, String label) throws IOException {
        if (source == null || !source.isDirectory()) return;
        Path root = source.toPath();
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : (Iterable<Path>) paths::iterator) {
                if (!Files.isRegularFile(path)) continue;
                Path relative = root.relativize(path);
                Path destination = target.toPath().resolve(relative);
                if (Files.exists(destination)) continue;
                Files.createDirectories(destination.getParent());
                Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING);
                result.copiedSettings.add(label + "/" + relative);
            }
        }
    }

    private static void copyFileIfMissing(File source, File target, Result result, String label) throws IOException {
        if (source == null || !source.isFile() || target.exists()) return;
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null) Files.createDirectories(parent.toPath());
        Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        result.copiedSettings.add(label + "/" + target.getName());
    }

    private static File uniqueFile(File directory, String fileName) {
        File candidate = new File(directory, fileName);
        if (!candidate.exists()) return candidate;
        int dot = fileName.toLowerCase(Locale.ROOT).lastIndexOf(".jar");
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        for (int suffix = 2; ; suffix++) {
            candidate = new File(directory, base + " (" + suffix + ").jar");
            if (!candidate.exists()) return candidate;
        }
    }

    private static String safeName(String name) throws IOException {
        String safe = new File(name).getName();
        if (safe.isEmpty() || safe.contains("..") || !safe.toLowerCase(Locale.ROOT).endsWith(".jar")) {
            throw new IOException("无效的文件名: " + name);
        }
        return safe;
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
}



