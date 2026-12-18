import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * 原版游戏性能调优：不装任何 mod，只动"启动参数"和"options.txt"。
 *
 * <p>两块内容：</p>
 * <ul>
 *   <li>JVM：G1 分代参数 + 内存预 touch，针对 Minecraft 这种"每秒塞一堆短命对象"的负载；</li>
 *   <li>options.txt：按三档预设改渲染距离、粒子、实体阴影、云这些真正吃帧的项，改前备份、可一键还原。</li>
 * </ul>
 *
 * <p>所有写入都是"只改白名单里的键"，其余行原样保留，所以玩家的键位、音量、皮肤模型不会被动。</p>
 */
final class PerfTuner {

    private PerfTuner() {
    }

    /** 三档预设：流畅优先 / 均衡 / 画质优先。 */
    static final String[] PROFILE_IDS = {"smooth", "balanced", "quality"};

    /** options.txt 里允许被改的键（白名单）。 */
    private static final String[] MANAGED_KEYS = {
            "renderDistance", "simulationDistance", "graphicsMode", "ao", "renderClouds",
            "particles", "entityShadows", "entityDistanceScaling", "biomeBlendRadius",
            "maxFps", "enableVsync", "mipmapLevels"
    };

    static String profileName(String id, boolean en) {
        switch (id) {
            case "smooth": return en ? "FPS first" : "流畅优先";
            case "quality": return en ? "Quality first" : "画质优先";
            default: return en ? "Balanced" : "均衡";
        }
    }

    static String profileDesc(String id, boolean en) {
        switch (id) {
            case "smooth": return en ? "8 chunks · fast graphics · no clouds" : "8 区块 · 流畅画质 · 关云";
            case "quality": return en ? "16 chunks · fabulous · shadows on" : "16 区块 · 顶级画质 · 开阴影";
            default: return en ? "12 chunks · fancy · fast clouds" : "12 区块 · 精致画质 · 快速云";
        }
    }

    // ---------------- 硬件 ----------------

    static long totalRamMb() {
        try {
            java.lang.management.OperatingSystemMXBean os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            if (os instanceof com.sun.management.OperatingSystemMXBean) {
                return ((com.sun.management.OperatingSystemMXBean) os).getTotalMemorySize() / (1024L * 1024L);
            }
        } catch (Throwable ignored) {
        }
        return 8192L;
    }

    static int cores() {
        return Math.max(2, Runtime.getRuntime().availableProcessors());
    }

    /** 按物理内存给一个"够用但不贪"的堆上限。 */
    static int recommendMemoryMb() {
        long total = totalRamMb();
        int mb;
        if (total <= 4096) mb = 1536;
        else if (total <= 8192) mb = 3072;
        else if (total <= 12288) mb = 4096;
        else if (total <= 16384) mb = 5120;
        else if (total <= 24576) mb = 6144;
        else if (total <= 32768) mb = 8192;
        else mb = 10240;
        // 永远别超过物理内存的一半，否则系统自己开始换页，反而更卡
        return (int) Math.min(mb, Math.max(1536, total / 2));
    }

    static String recommendMemory() {
        return (recommendMemoryMb() / 1024) + "G";
    }

    static String hardwareSummary(boolean en) {
        long ram = totalRamMb();
        String ramText = ram >= 1024 ? (ram / 1024) + " GB" : ram + " MB";
        int c = cores();
        return en
                ? "Memory " + ramText + " · " + c + " threads · suggested heap " + recommendMemory()
                : "内存 " + ramText + " · " + c + " 线程 · 建议分配 " + recommendMemory();
    }

    // ---------------- JVM 参数 ----------------

    /**
     * 启动参数。都是 G1 上的常规调优，对客户端安全：
     * 短命对象多 → 加大新生代和 Region；世界加载的突发分配 → 预留空间 + 提前 touch。
     */
    static List<String> jvmFlags(String javaExe, String maxMemory, boolean aggressive) {
        List<String> out = new ArrayList<>();
        int major = 0;
        try {
            major = JavaRuntime.majorVersion(javaExe);
        } catch (Throwable ignored) {
        }
        out.add("-XX:+UseG1GC");
        out.add("-XX:+ParallelRefProcEnabled");
        out.add("-XX:MaxGCPauseMillis=50");
        out.add("-XX:+UnlockExperimentalVMOptions");
        out.add("-XX:G1NewSizePercent=20");
        out.add("-XX:G1MaxNewSizePercent=40");
        out.add("-XX:G1HeapRegionSize=32M");
        out.add("-XX:G1ReservePercent=20");
        out.add("-XX:G1MixedGCCountTarget=4");
        out.add("-XX:InitiatingHeapOccupancyPercent=15");
        out.add("-XX:G1MixedGCLiveThresholdPercent=90");
        out.add("-XX:G1RSetUpdatingPauseTimePercent=5");
        out.add("-XX:SurvivorRatio=32");
        out.add("-XX:MaxTenuringThreshold=1");
        out.add("-XX:+DisableExplicitGC");
        out.add("-Dfile.encoding=UTF-8");
        out.add("-Dstdout.encoding=UTF-8");
        out.add("-Dstderr.encoding=UTF-8");
        if (aggressive) {
            // 启动时就把堆全部摸一遍：起得慢一点，进世界后不会再因为"第一次碰到新内存"卡一下
            out.add("-XX:+AlwaysPreTouch");
        }
        if (major >= 17) {
            // Java 17+ 才有这几个 String/CHM 相关的细节优化，低版本传了会直接启动失败
            out.add("-XX:+UseStringDeduplication");
        }
        return out;
    }

    static String flagsPreview(String javaExe, String maxMemory, boolean aggressive) {
        StringBuilder sb = new StringBuilder("java ");
        sb.append("-Xmx").append(maxMemory);
        for (String f : jvmFlags(javaExe, maxMemory, aggressive)) sb.append(' ').append(f);
        sb.append(" ... -jar minecraft.jar");
        return sb.toString();
    }

    // ---------------- options.txt ----------------

    static final class Result {
        boolean ok;
        String message;
        final List<String> changes = new ArrayList<>();

        String report(boolean en) {
            StringBuilder sb = new StringBuilder(message == null ? "" : message).append('\n');
            if (!changes.isEmpty()) {
                sb.append(en ? "Changed:\n" : "本次改动：\n");
                for (String c : changes) sb.append("  · ").append(c).append('\n');
            }
            return sb.toString();
        }
    }

    private static Map<String, String> desired(String profile) {
        Map<String, String> m = new LinkedHashMap<>();
        switch (profile) {
            case "smooth" -> {
                m.put("renderDistance", "8");
                m.put("simulationDistance", "6");
                m.put("graphicsMode", "0");
                m.put("ao", "false");
                m.put("renderClouds", "\"false\"");
                m.put("particles", "2");
                m.put("entityShadows", "false");
                m.put("entityDistanceScaling", "0.5");
                m.put("biomeBlendRadius", "0");
                m.put("maxFps", "120");
                m.put("enableVsync", "false");
                m.put("mipmapLevels", "3");
            }
            case "quality" -> {
                m.put("renderDistance", "16");
                m.put("simulationDistance", "10");
                m.put("graphicsMode", "2");
                m.put("ao", "true");
                m.put("renderClouds", "\"true\"");
                m.put("particles", "0");
                m.put("entityShadows", "true");
                m.put("entityDistanceScaling", "1.0");
                m.put("biomeBlendRadius", "5");
                m.put("maxFps", "165");
                m.put("enableVsync", "true");
                m.put("mipmapLevels", "4");
            }
            default -> {
                m.put("renderDistance", "12");
                m.put("simulationDistance", "8");
                m.put("graphicsMode", "1");
                m.put("ao", "true");
                m.put("renderClouds", "\"fast\"");
                m.put("particles", "1");
                m.put("entityShadows", "false");
                m.put("entityDistanceScaling", "0.75");
                m.put("biomeBlendRadius", "2");
                m.put("maxFps", "144");
                m.put("enableVsync", "false");
                m.put("mipmapLevels", "4");
            }
        }
        return m;
    }

    static File optionsFile(File gameDir) {
        return new File(gameDir, "options.txt");
    }

    static File backupFile(File gameDir) {
        return new File(gameDir, "options.txt.xl-backup");
    }

    static boolean hasBackup(File gameDir) {
        return backupFile(gameDir).isFile();
    }

    /** 把当前 options.txt 的几项关键值读出来，给界面显示。 */
    static String inspect(File gameDir, boolean en) {
        File f = optionsFile(gameDir);
        if (!f.isFile()) return en ? "No options.txt yet (game never started)" : "还没有 options.txt（游戏没启动过）";
        Map<String, String> lines = read(f);
        StringBuilder sb = new StringBuilder();
        if (en) {
            sb.append("Now: view ").append(clean(lines.get("renderDistance"), "?"))
              .append(" · sim ").append(clean(lines.get("simulationDistance"), "?"))
              .append(" · graphics ").append(graphicsText(lines.get("graphicsMode"), true))
              .append(" · particles ").append(particlesText(lines.get("particles"), true))
              .append(" · cap ").append(clean(lines.get("maxFps"), "?")).append(" FPS");
        } else {
            sb.append("当前：");
            sb.append("视距 ").append(clean(lines.get("renderDistance"), "?"));
            sb.append(" · 模拟 ").append(clean(lines.get("simulationDistance"), "?"));
            sb.append(" · 画质 ").append(graphicsText(lines.get("graphicsMode"), false));
            sb.append(" · 粒子 ").append(particlesText(lines.get("particles"), false));
            sb.append(" · 上限 ").append(clean(lines.get("maxFps"), "?")).append(" FPS");
        }
        return sb.toString();
    }

    private static String clean(String v, String fallback) {
        if (v == null) return fallback;
        return v.replace("\"", "").trim();
    }

    private static String graphicsText(String v, boolean en) {
        switch (clean(v, "1")) {
            case "0": return en ? "fast" : "流畅";
            case "2": return en ? "fabulous" : "顶级";
            default: return en ? "fancy" : "精致";
        }
    }

    private static String particlesText(String v, boolean en) {
        switch (clean(v, "0")) {
            case "2": return en ? "minimal" : "最少";
            case "1": return en ? "decreased" : "减少";
            default: return en ? "all" : "全部";
        }
    }

    private static Map<String, String> read(File file) {
        Map<String, String> map = new LinkedHashMap<>();
        if (!file.isFile()) return map;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int colon = line.indexOf(':');
                if (colon <= 0) continue;
                map.put(line.substring(0, colon), line.substring(colon + 1));
            }
        } catch (IOException ignored) {
        }
        return map;
    }

    /**
     * 应用某个档位。首次应用前把原文件存成 options.txt.xl-backup，
     * 以后每次只覆盖备份里没有的键，保证"还原"能回到动手之前。
     */
    static Result applyProfile(File gameDir, String profileId) {
        Result r = new Result();
        if (gameDir == null) {
            r.message = "找不到游戏目录";
            return r;
        }
        if (!gameDir.isDirectory() && !gameDir.mkdirs()) {
            r.message = "无法创建游戏目录：" + gameDir;
            return r;
        }
        File opt = optionsFile(gameDir);
        try {
            if (!opt.isFile()) {
                // 没启动过游戏，那就只写我们要的这几项，游戏第一次启动会自动补齐其余
                StringBuilder sb = new StringBuilder("version:0\n");
                for (Map.Entry<String, String> e : desired(profileId).entrySet()) {
                    sb.append(e.getKey()).append(':').append(e.getValue()).append('\n');
                }
                try (Writer w = new OutputStreamWriter(new FileOutputStream(opt), StandardCharsets.UTF_8)) {
                    w.write(sb.toString());
                }
                r.ok = true;
                r.message = "已生成 options.txt（" + profileName(profileId, false) + "）";
                r.changes.add("新建文件，写入 " + MANAGED_KEYS.length + " 项");
                return r;
            }

            File backup = backupFile(gameDir);
            if (!backup.isFile()) {
                try (InputStream in = new FileInputStream(opt); OutputStream out = new FileOutputStream(backup)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
            }

            List<String> kept = new ArrayList<>();
            Set<String> wrote = new HashSet<>();
            Map<String, String> want = desired(profileId);
            Map<String, String> old = new LinkedHashMap<>();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(opt), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    int colon = line.indexOf(':');
                    if (colon <= 0) {
                        kept.add(line);
                        continue;
                    }
                    String key = line.substring(0, colon);
                    String oldVal = line.substring(colon + 1);
                    if (want.containsKey(key)) {
                        old.put(key, oldVal);
                        kept.add(key + ":" + want.get(key));
                        wrote.add(key);
                    } else {
                        kept.add(line);
                    }
                }
            }
            for (Map.Entry<String, String> e : want.entrySet()) {
                if (!wrote.contains(e.getKey())) {
                    old.put(e.getKey(), "（原本没有）");
                    kept.add(e.getKey() + ":" + e.getValue());
                    wrote.add(e.getKey());
                }
            }
            try (Writer w = new OutputStreamWriter(new FileOutputStream(opt), StandardCharsets.UTF_8)) {
                for (String line : kept) w.write(line + "\n");
            }

            r.ok = true;
            r.message = "已应用「" + profileName(profileId, false) + "」"
                    + "（备份：options.txt.xl-backup）";
            for (String key : MANAGED_KEYS) {
                String before = old.get(key);
                if (before == null) continue;
                String after = want.get(key);
                if (after == null) continue;
                if (!before.equals(after)) {
                    r.changes.add(key + "：" + before.replace("\"", "") + " → " + after.replace("\"", ""));
                }
            }
            if (r.changes.isEmpty()) r.message = "这档设置和当前完全一致，没有需要改的。";
            return r;
        } catch (IOException ex) {
            r.message = "写入失败：" + ex.getMessage();
            return r;
        }
    }

    /** 回到第一次优化之前的状态。 */
    static Result restore(File gameDir) {
        Result r = new Result();
        File backup = backupFile(gameDir);
        if (!backup.isFile()) {
            r.message = "没有备份可还原（还没优化过）";
            return r;
        }
        try {
            File opt = optionsFile(gameDir);
            try (InputStream in = new FileInputStream(backup); OutputStream out = new FileOutputStream(opt)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            r.ok = true;
            r.message = "已还原到优化前的 options.txt";
            return r;
        } catch (IOException ex) {
            r.message = "还原失败：" + ex.getMessage();
            return r;
        }
    }

    /** 扫一下 mods 目录，看看有没有装同类性能模组，避免重复优化或白装。 */
    static List<String> perfMods(File gameDir) {
        List<String> found = new ArrayList<>();
        File mods = new File(gameDir, "mods");
        if (!mods.isDirectory()) return found;
        String[] names = {
                "sodium", "embeddium", "rubidium", "lithium", "ferritecore", "krypton",
                "starlight", "entityculling", "modernfix", "immediatelyfast", "memoryleakfix",
                "badoptimizations", "c2me", "nvidium", "iris"
        };
        File[] files = mods.listFiles();
        if (files == null) return found;
        for (File f : files) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (!n.endsWith(".jar") && !n.endsWith(".jar.disabled")) continue;
            for (String key : names) {
                if (n.contains(key) && !found.contains(key)) found.add(key);
            }
        }
        return found;
    }

    /** 一句人话：现在这台机器该给多少内存、装没装性能模组。 */
    static String diagnose(File gameDir, String currentMax, boolean en) {
        StringBuilder sb = new StringBuilder();
        int rec = recommendMemoryMb();
        int cur = parseMb(currentMax);
        sb.append(en ? "Suggested heap " : "建议分配 ").append(rec / 1024).append("G");
        if (cur > 0) {
            sb.append(en ? ", now " : "，当前 ").append(currentMax);
            if (cur > rec * 2 && cur > 4096) {
                sb.append(en ? " (too much, GC pauses get longer)" : "（偏大，GC 停顿反而更长）");
            } else if (cur < rec / 2 && cur < 2048) {
                sb.append(en ? " (too little, may stutter)" : "（偏小，容易卡顿）");
            }
        }
        List<String> mods = perfMods(gameDir);
        if (!mods.isEmpty()) {
            sb.append(en ? " · performance mods: " : " · 已装性能模组：").append(String.join(", ", mods));
        }
        return sb.toString();
    }

    static int parseMb(String text) {
        if (text == null) return 0;
        String t = text.trim().toUpperCase(Locale.ROOT);
        try {
            if (t.endsWith("G")) return (int) (Double.parseDouble(t.substring(0, t.length() - 1)) * 1024);
            if (t.endsWith("M")) return (int) Double.parseDouble(t.substring(0, t.length() - 1));
            return (int) Long.parseLong(t);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
