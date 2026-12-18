package com.xiaolizi.companion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * 超级省电 / 自适应降载（1.21.1 版）。
 *
 * <p>26.3 那套会连 Sodium、Iris、光影预设一起改，还依赖一批 26.x 才有的 Options 字段。
 * 1.21.1 的 {@link Options} 只有图形模式、粒子、云、渲染距离这几项，所以按本版能力重写：
 * 开启时把画质压到能跑满帧的水平并备份 options.txt，关闭时原样还原。</p>
 */
public final class SuperExtreme {

    private static final Logger LOG = LoggerFactory.getLogger("xiaolizi-companion/super-extreme");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final String CONFIG_REL = "config/xiaolizi-companion/super-extreme.json";
    private static final String BACKUP_NAME = "options.super-extreme.bak";

    private static long lastSampleAt;
    private static int lowFpsSamples;

    private SuperExtreme() {
    }

    // ------------------------------------------------------------------ 开关

    public static boolean enabled() {
        JsonObject json = read();
        return json.has("enabled") && json.get("enabled").getAsBoolean();
    }

    public static String label() {
        return enabled() ? "开（已降载）" : "关";
    }

    public static void toggle() {
        Minecraft mc = Minecraft.getInstance();
        boolean next = !enabled();
        JsonObject json = read();
        json.addProperty("enabled", next);
        write(json);
        if (next) {
            apply(mc, true);
        } else {
            restore(mc);
        }
    }

    // ------------------------------------------------------------------ 心跳

    public static void tick(Minecraft mc) {
        if (mc == null || mc.options == null || mc.level == null) return;
        if (!enabled()) return;
        long now = System.currentTimeMillis();
        if (now - lastSampleAt < 2000L) return;
        lastSampleAt = now;

        int fps = mc.getFps();
        if (fps > 0 && fps < 35) {
            lowFpsSamples++;
            if (lowFpsSamples >= 3) {
                degradeOnce(mc);
                lowFpsSamples = 0;
            }
        } else {
            lowFpsSamples = 0;
        }
    }

    // ------------------------------------------------------------------ 降载

    private static void apply(Minecraft mc, boolean first) {
        Options o = mc.options;
        if (first) {
            backup(mc);
            capture(o);
        }
        int changed = applyOptions(o);
        if (changed > 0) {
            o.save();
            LOG.info("[xl-se] 已降载 {} 项", changed);
        }
    }

    private static int applyOptions(Options o) {
        int changed = 0;
        changed += set(o.graphicsMode(), GraphicsStatus.FAST) ? 1 : 0;
        changed += set(o.particles(), ParticleStatus.MINIMAL) ? 1 : 0;
        changed += set(o.cloudStatus(), CloudStatus.OFF) ? 1 : 0;
        changed += set(o.entityShadows(), false) ? 1 : 0;
        changed += set(o.ambientOcclusion(), false) ? 1 : 0;
        changed += set(o.mipmapLevels(), 0) ? 1 : 0;
        if (o.renderDistance().get() > 8) {
            changed += set(o.renderDistance(), 8) ? 1 : 0;
        }
        if (o.simulationDistance().get() > 6) {
            changed += set(o.simulationDistance(), 6) ? 1 : 0;
        }
        return changed;
    }

    /** 再降一档：只动渲染距离，最低 4。 */
    private static void degradeOnce(Minecraft mc) {
        Options o = mc.options;
        int current = o.renderDistance().get();
        if (current <= 4) return;
        int next = Math.max(4, current - 2);
        o.renderDistance().set(next);
        o.save();
        LOG.info("[xl-se] 帧率持续偏低，渲染距离降到 {}", next);
    }

    private static <T> boolean set(net.minecraft.client.OptionInstance<T> option, T value) {
        if (option == null) return false;
        if (java.util.Objects.equals(option.get(), value)) return false;
        option.set(value);
        return true;
    }

    // ------------------------------------------------------------------ 备份与还原

    private static File backupFile(Minecraft mc) {
        File dir = new File(mc.gameDirectory, "config/xiaolizi-companion");
        if (!dir.exists() && !dir.mkdirs()) {
            LOG.warn("[xl-se] 无法创建配置目录 {}", dir);
        }
        return new File(dir, BACKUP_NAME);
    }

    private static void backup(Minecraft mc) {
        File source = new File(mc.gameDirectory, "options.txt");
        File target = backupFile(mc);
        if (!source.isFile() || target.isFile()) return;
        try {
            Files.copy(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.warn("[xl-se] 备份 options.txt 失败", e);
        }
    }

    private static void capture(Options o) {
        JsonObject json = read();
        JsonObject snap = new JsonObject();
        snap.addProperty("graphicsMode", String.valueOf(o.graphicsMode().get()));
        snap.addProperty("particles", String.valueOf(o.particles().get()));
        snap.addProperty("cloudStatus", String.valueOf(o.cloudStatus().get()));
        snap.addProperty("entityShadows", o.entityShadows().get());
        snap.addProperty("ambientOcclusion", o.ambientOcclusion().get());
        snap.addProperty("mipmapLevels", o.mipmapLevels().get());
        snap.addProperty("renderDistance", o.renderDistance().get());
        snap.addProperty("simulationDistance", o.simulationDistance().get());
        json.add("snapshot", snap);
        write(json);
    }

    private static void restore(Minecraft mc) {
        File backup = backupFile(mc);
        File target = new File(mc.gameDirectory, "options.txt");
        try {
            if (backup.isFile()) {
                Files.copy(backup.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                mc.options.load();
                LOG.info("[xl-se] 已从备份还原 options.txt");
            } else {
                restoreFromSnapshot(mc.options);
            }
        } catch (Exception e) {
            LOG.warn("[xl-se] 还原失败，改用快照", e);
            restoreFromSnapshot(mc.options);
        }
    }

    private static void restoreFromSnapshot(Options o) {
        JsonObject json = read();
        if (!json.has("snapshot") || !json.get("snapshot").isJsonObject()) return;
        JsonObject snap = json.getAsJsonObject("snapshot");
        try {
            if (snap.has("graphicsMode")) {
                set(o.graphicsMode(), GraphicsStatus.valueOf(snap.get("graphicsMode").getAsString()));
            }
            if (snap.has("particles")) {
                set(o.particles(), ParticleStatus.valueOf(snap.get("particles").getAsString()));
            }
            if (snap.has("cloudStatus")) {
                set(o.cloudStatus(), CloudStatus.valueOf(snap.get("cloudStatus").getAsString()));
            }
            if (snap.has("entityShadows")) set(o.entityShadows(), snap.get("entityShadows").getAsBoolean());
            if (snap.has("ambientOcclusion")) set(o.ambientOcclusion(), snap.get("ambientOcclusion").getAsBoolean());
            if (snap.has("mipmapLevels")) set(o.mipmapLevels(), snap.get("mipmapLevels").getAsInt());
            if (snap.has("renderDistance")) set(o.renderDistance(), snap.get("renderDistance").getAsInt());
            if (snap.has("simulationDistance")) set(o.simulationDistance(), snap.get("simulationDistance").getAsInt());
            o.save();
        } catch (Exception e) {
            LOG.warn("[xl-se] 快照回填失败", e);
        }
    }

    // ------------------------------------------------------------------ 配置文件

    private static File configFile(Minecraft mc) {
        return new File(mc.gameDirectory, CONFIG_REL);
    }

    private static JsonObject read() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return new JsonObject();
        File f = configFile(mc);
        if (!f.isFile()) return new JsonObject();
        try {
            String text = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            JsonObject obj = GSON.fromJson(text, JsonObject.class);
            return obj == null ? new JsonObject() : obj;
        } catch (Exception e) {
            return new JsonObject();
        }
    }

    private static void write(JsonObject json) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        File f = configFile(mc);
        try {
            File parent = f.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) return;
            Files.write(f.toPath(), GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            LOG.warn("[xl-se] 写入配置失败", e);
        }
    }
}
