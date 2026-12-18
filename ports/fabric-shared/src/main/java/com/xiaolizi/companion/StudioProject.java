package com.xiaolizi.companion;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 剪辑室项目：时间线、五类轨道、外部素材、关键帧与导出设置。
 *
 * <p>数据是纯 JSON，不绑定 Minecraft 的保存系统：项目跟着 config 走，
 * 拷到别的机器也能继续剪。</p>
 */
public final class StudioProject {

    public static final int TRACK_V1 = 0;
    public static final int TRACK_V2 = 1;
    public static final int TRACK_TEXT = 2;
    public static final int TRACK_CAM = 3;
    public static final int TRACK_AUDIO = 4;
    /** 演员轨：每个演员一格，按关键帧走位。 */
    public static final int TRACK_ACTOR = 5;
    public static final int TRACK_COUNT = 6;
    public static final String[] TRACK_NAMES = {"主画面", "叠加层", "字幕", "相机", "音频", "演员"};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public int version = 3;
    public String name = "未命名项目";
    public int fps = 30;
    public int width = 1280;
    public int height = 720;
    public double duration = 12.0;
    public List<Media> media = new ArrayList<>();
    public List<Clip> clips = new ArrayList<>();
    public List<Cam> camera = new ArrayList<>();
    /** 演员：贴着素材的“人”，位置/缩放/旋转/透明度全部走关键帧。 */
    public List<Actor> actors = new ArrayList<>();
    public boolean[] trackMute = new boolean[TRACK_COUNT];
    public boolean[] trackLock = new boolean[TRACK_COUNT];

    /** 导出设置：0 表示跟随工程画布。 */
    public int exportWidth = 0;
    public int exportHeight = 0;
    public int exportFps = 0;
    public int exportQuality = 1; // 0 流畅 / 1 标准 / 2 高清
    public double rangeIn = 0;
    public double rangeOut = 0;

    public static Path root() {
        return Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config").resolve("xiaolizi-studio");
    }

    public static Path mediaDir() {
        return root().resolve("media");
    }

    public static Path cacheDir() {
        return root().resolve("cache");
    }

    public static Path exportDir() {
        return root().resolve("exports");
    }

    public static Path projectFile() {
        return root().resolve("project.json");
    }

    public static StudioProject load() {
        StudioProject p = null;
        try {
            Path f = projectFile();
            if (Files.isRegularFile(f)) {
                try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                    p = GSON.fromJson(r, StudioProject.class);
                }
            }
        } catch (Throwable ignored) {
        }
        if (p == null) p = new StudioProject();
        p.fix();
        return p;
    }

    public static StudioProject load(Path file) {
        StudioProject p = null;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p = GSON.fromJson(r, StudioProject.class);
        } catch (Throwable ignored) {
        }
        if (p == null) p = new StudioProject();
        p.fix();
        return p;
    }

    public void fix() {
        if (version <= 0) version = 3;
        if (name == null || name.isBlank()) name = "未命名项目";
        if (fps < 12) fps = 30;
        if (fps > 60) fps = 60;
        if (width < 320) width = 1280;
        if (height < 180) height = 720;
        if (duration < 1) duration = 12;
        if (media == null) media = new ArrayList<>();
        if (clips == null) clips = new ArrayList<>();
        if (camera == null) camera = new ArrayList<>();
        if (actors == null) actors = new ArrayList<>();
        if (trackMute == null || trackMute.length != TRACK_COUNT) trackMute = new boolean[TRACK_COUNT];
        if (trackLock == null || trackLock.length != TRACK_COUNT) trackLock = new boolean[TRACK_COUNT];
        if (exportQuality < 0 || exportQuality > 2) exportQuality = 1;
        if (exportWidth < 0) exportWidth = 0;
        if (exportHeight < 0) exportHeight = 0;
        if (exportFps < 0) exportFps = 0;
        if (rangeIn < 0) rangeIn = 0;
        if (rangeOut < 0) rangeOut = 0;
        for (Media m : media) m.fix();
        for (Clip c : clips) c.fix();
        for (Actor a : actors) a.fix();
        camera.removeIf(c -> c == null);
        for (Cam c : camera) c.fix();
        camera.sort((a, b) -> Double.compare(a.t, b.t));
    }

    public void save() {
        try {
            Files.createDirectories(root());
            Files.createDirectories(mediaDir());
            Files.createDirectories(cacheDir());
            Files.createDirectories(exportDir());
            try (Writer w = Files.newBufferedWriter(projectFile(), StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
        } catch (Throwable ignored) {
        }
    }

    public void saveAs(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            GSON.toJson(this, w);
        }
    }

    public StudioProject copy() {
        return GSON.fromJson(GSON.toJson(this), StudioProject.class);
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static StudioProject fromJson(String json) {
        StudioProject p = null;
        try {
            p = GSON.fromJson(json, StudioProject.class);
        } catch (Throwable ignored) {
        }
        if (p == null) p = new StudioProject();
        p.fix();
        return p;
    }

    public Media findMedia(String id) {
        if (id == null) return null;
        for (Media m : media) if (id.equals(m.id)) return m;
        return null;
    }

    public Clip findClip(String id) {
        if (id == null) return null;
        for (Clip c : clips) if (id.equals(c.id)) return c;
        return null;
    }

    public double end() {
        double e = Math.max(1.0, duration);
        for (Clip c : clips) e = Math.max(e, c.start + c.length);
        return e;
    }

    public double outWidth() {
        int w = exportWidth > 0 ? exportWidth : width;
        return Math.max(16, w % 2 == 0 ? w : w + 1);
    }

    public double outHeight() {
        int h = exportHeight > 0 ? exportHeight : height;
        return Math.max(16, h % 2 == 0 ? h : h + 1);
    }

    public int outFps() {
        return exportFps > 0 ? exportFps : fps;
    }

    public double rangeStart() {
        return Math.max(0, Math.min(end() - 0.1, rangeIn));
    }

    public double rangeEnd() {
        double e = end();
        if (rangeOut <= rangeIn + 0.05) return e;
        return Math.max(rangeStart() + 0.1, Math.min(e, rangeOut));
    }

    public static String newId() {
        return Long.toString(System.nanoTime(), 36);
    }

    // ---------------------------------------------------------------- 数据

    public static final class Media {
        public String id = newId();
        public String name = "素材";
        public String type = "video";     // video / image / audio
        public String path = "";
        public String thumb = "";
        public int width = 1280;
        public int height = 720;
        public double duration = 5.0;
        public long bytes;

        public void fix() {
            if (id == null || id.isBlank()) id = newId();
            if (name == null || name.isBlank()) name = "素材";
            if (type == null || type.isBlank()) type = "video";
            if (path == null) path = "";
            if (thumb == null) thumb = "";
            if (width < 1) width = 1280;
            if (height < 1) height = 720;
            if (duration < 0.05) duration = 5.0;
        }

        public Path file() {
            try {
                return Path.of(path);
            } catch (Throwable t) {
                return null;
            }
        }
    }

    /** 一个关键帧：时间相对片段起点，所有可动画属性一起记录。 */
    public static final class Kf {
        public double t = 0;
        public double x = 0;
        public double y = 0;
        public double w = 1;
        public double h = 1;
        public double opacity = 1;
        public double rotation = 0;
        public double volume = 1;

        public Kf() {
        }

        public Kf(double t, Clip c) {
            this.t = t;
            this.x = c.x;
            this.y = c.y;
            this.w = c.w;
            this.h = c.h;
            this.opacity = c.opacity;
            this.rotation = c.rotation;
            this.volume = c.volume;
        }
    }

    public static final class Clip {
        public String id = newId();
        public String mediaId = "";
        public int track = TRACK_V1;
        public double start = 0;      // 秒
        public double length = 4;     // 秒
        public double srcIn = 0;      // 素材入点，秒
        public double speed = 1;      // 0.25 - 4
        public double x = 0;          // 画面坐标，0..1
        public double y = 0;
        public double w = 1;
        public double h = 1;
        public double opacity = 1;
        public double rotation = 0;
        public int filter = 0;        // 0 原片 / 1 黑白 / 2 暖色 / 3 冷色 / 4 褪色 / 5 高对比 / 6 低饱和 / 7 复古 / 8 夜景 / 9 胶片 / 10 鲜亮
        public double fadeIn = 0;
        public double fadeOut = 0;
        public String text = "";
        public int fontSize = 48;
        public int textColor = 0xFFFFFFFF;
        public int align = 1;         // 0 左 / 1 中 / 2 右
        public int textBg = 0;        // 0 无 / 1 黑条 / 2 圆角底
        public int textStroke = 0;    // 0 无 / 1 描边 / 2 阴影
        public int textAnim = 0;      // 0 无 / 1 淡入 / 2 上浮 / 3 打字机
        public int transitionIn = 0;  // 0 无 / 1 淡入 / 2 左滑 / 3 右滑 / 4 上滑 / 5 缩放 / 6 擦除
        public int transitionOut = 0;
        public double transitionDur = 0.35;
        public double volume = 1;
        public boolean muted;
        public int blend = 0;         // 0 正常 / 1 滤色 / 2 正片叠底 / 3 叠加
        public double corner = 0;     // 圆角，0..0.5（相对短边）
        public List<Kf> keys = new ArrayList<>();

        public void fix() {
            if (id == null || id.isBlank()) id = newId();
            if (mediaId == null) mediaId = "";
            if (track < 0 || track >= TRACK_COUNT) track = TRACK_V1;
            if (start < 0) start = 0;
            if (length < 0.1) length = 0.1;
            if (srcIn < 0) srcIn = 0;
            if (speed < 0.25) speed = 0.25;
            if (speed > 4) speed = 4;
            if (w < 0.01) w = 0.01;
            if (h < 0.01) h = 0.01;
            if (opacity < 0) opacity = 0;
            if (opacity > 1) opacity = 1;
            if (fadeIn < 0) fadeIn = 0;
            if (fadeOut < 0) fadeOut = 0;
            if (fontSize < 8) fontSize = 48;
            if (textColor == 0) textColor = 0xFFFFFFFF;
            if (text == null) text = "";
            if (textBg < 0 || textBg > 2) textBg = 0;
            if (textStroke < 0 || textStroke > 2) textStroke = 0;
            if (textAnim < 0 || textAnim > 3) textAnim = 0;
            if (transitionIn < 0 || transitionIn > 6) transitionIn = 0;
            if (transitionOut < 0 || transitionOut > 6) transitionOut = 0;
            if (transitionDur < 0.05) transitionDur = 0.35;
            if (volume < 0) volume = 0;
            if (volume > 2) volume = 2;
            if (blend < 0 || blend > 3) blend = 0;
            if (corner < 0) corner = 0;
            if (corner > 0.5) corner = 0.5;
            if (keys == null) keys = new ArrayList<>();
            keys.removeIf(k -> k == null);
            for (Kf k : keys) {
                if (k.t < 0) k.t = 0;
            }
            keys.sort((a, b) -> Double.compare(a.t, b.t));
        }

        public boolean isText() {
            return track == TRACK_TEXT;
        }

        public boolean isAudio() {
            return track == TRACK_AUDIO;
        }

        public Clip copy() {
            return GSON.fromJson(GSON.toJson(this), Clip.class);
        }

        /** 关键帧插值：返回 {x,y,w,h,opacity,rotation,volume}。 */
        public double[] sample(double local) {
            if (keys == null || keys.isEmpty()) {
                return new double[]{x, y, w, h, opacity, rotation, volume};
            }
            Kf a = null;
            Kf b = null;
            for (Kf k : keys) {
                if (k.t <= local) a = k;
                if (k.t >= local) {
                    b = k;
                    break;
                }
            }
            if (a == null && b == null) return new double[]{x, y, w, h, opacity, rotation, volume};
            if (a == null) a = b;
            if (b == null) b = a;
            double span = b.t - a.t;
            double f = span <= 0.0001 ? 1 : (local - a.t) / span;
            f = Math.max(0, Math.min(1, f));
            return new double[]{
                    a.x + (b.x - a.x) * f,
                    a.y + (b.y - a.y) * f,
                    a.w + (b.w - a.w) * f,
                    a.h + (b.h - a.h) * f,
                    a.opacity + (b.opacity - a.opacity) * f,
                    a.rotation + (b.rotation - a.rotation) * f,
                    a.volume + (b.volume - a.volume) * f
            };
        }
    }

    /**
     * 演员：场景里的一个“人”。位置、大小、旋转、透明度全部是通道，
     * 关键帧之间按线性或平滑（Hermite 切线）插值，和 BBS 的 actor 关键帧同一套思路。
     */
    public static final class Actor {
        public String id = newId();
        public String name = "演员";
        public String mediaId = "";
        public int layer = 1;          // 0 场景层（画面之下）/ 1 前景层（画面之上）
        public double x = 0.5;
        public double y = 0.5;
        public double w = 0.28;
        public double h = 0.5;
        public double rotation = 0;
        public double opacity = 1;
        public int ease = 1;           // 0 线性 / 1 平滑
        public List<ActorKf> keys = new ArrayList<>();

        public void fix() {
            if (id == null || id.isBlank()) id = newId();
            if (name == null || name.isBlank()) name = "演员";
            if (mediaId == null) mediaId = "";
            if (layer < 0 || layer > 1) layer = 1;
            if (w < 0.01) w = 0.01;
            if (h < 0.01) h = 0.01;
            if (opacity < 0) opacity = 0;
            if (opacity > 1) opacity = 1;
            if (ease < 0 || ease > 1) ease = 1;
            if (keys == null) keys = new ArrayList<>();
            keys.removeIf(k -> k == null);
            for (ActorKf k : keys) if (k.t < 0) k.t = 0;
            keys.sort((a, b) -> Double.compare(a.t, b.t));
        }

        public double firstKey() {
            return keys == null || keys.isEmpty() ? 0 : keys.get(0).t;
        }

        public double lastKey() {
            return keys == null || keys.isEmpty() ? 0 : keys.get(keys.size() - 1).t;
        }

        /** 返回 {x,y,w,h,rotation,opacity}。 */
        public double[] sample(double t) {
            if (keys == null || keys.isEmpty()) {
                return new double[]{x, y, w, h, rotation, opacity};
            }
            int n = keys.size();
            double[] ts = new double[n];
            double[] ch = new double[n];
            for (int i = 0; i < n; i++) ts[i] = keys.get(i).t;
            double[] out = new double[6];
            for (int c = 0; c < 6; c++) {
                for (int i = 0; i < n; i++) ch[i] = switch (c) {
                    case 0 -> keys.get(i).x;
                    case 1 -> keys.get(i).y;
                    case 2 -> keys.get(i).w;
                    case 3 -> keys.get(i).h;
                    case 4 -> keys.get(i).rotation;
                    default -> keys.get(i).opacity;
                };
                out[c] = spline(t, ts, ch, ease == 1);
            }
            out[2] = Math.max(0.01, out[2]);
            out[3] = Math.max(0.01, out[3]);
            out[5] = Math.max(0, Math.min(1, out[5]));
            return out;
        }

        public Actor copy() {
            return GSON.fromJson(GSON.toJson(this), Actor.class);
        }
    }

    /** 演员的一个关键帧：整通道一起记。 */
    public static final class ActorKf {
        public double t = 0;
        public double x = 0.5;
        public double y = 0.5;
        public double w = 0.28;
        public double h = 0.5;
        public double rotation = 0;
        public double opacity = 1;

        public ActorKf() {
        }

        public ActorKf(double t, Actor a) {
            this.t = t;
            double[] s = a.sample(t);
            this.x = s[0];
            this.y = s[1];
            this.w = s[2];
            this.h = s[3];
            this.rotation = s[4];
            this.opacity = s[5];
        }
    }

    /** 相机某一时刻的状态：平移、缩放、滚转。 */
    public static final class Shot {
        public double x;
        public double y;
        public double zoom = 1;
        public double roll;
    }

    /**
     * 相机采样：x/y 是画面平移（0..1 比例），rx 当垂直俯仰（向下为正），
     * ry 当水平转向，rz 当滚转，fov 换算成缩放倍率（70° = 1.0 倍）。
     * 没有关键帧时返回静止镜头，不影响原画面。
     */
    public static Shot cameraAt(List<Cam> list, double t) {
        Shot s = new Shot();
        if (list == null || list.isEmpty()) return s;
        int n = list.size();
        double[] ts = new double[n];
        double[] px = new double[n];
        double[] py = new double[n];
        double[] pf = new double[n];
        double[] pr = new double[n];
        for (int i = 0; i < n; i++) {
            Cam c = list.get(i);
            ts[i] = c.t;
            px[i] = c.x + c.ry / 90.0 * 0.30;
            py[i] = c.y - c.rx / 90.0 * 0.30;
            pf[i] = c.fov;
            pr[i] = c.rz;
        }
        double x = spline(t, ts, px, true);
        double y = spline(t, ts, py, true);
        double fov = spline(t, ts, pf, true);
        double roll = spline(t, ts, pr, true);
        s.x = x;
        s.y = y;
        s.roll = roll;
        double half = Math.toRadians(Math.max(10, Math.min(130, fov)) / 2.0);
        s.zoom = Math.max(0.4, Math.min(6.0, Math.tan(Math.toRadians(35)) / Math.tan(half)));
        return s;
    }

    /**
     * 非均匀时间轴上的插值：线性直接连线；平滑用单调 Hermite 切线，
     * 首尾切线取 0，中间取相邻两点的差分斜率，过冲更小，不会把演员甩出画面。
     */
    static double spline(double t, double[] ts, double[] vs, boolean smooth) {
        int n = ts.length;
        if (n == 0) return 0;
        if (n == 1 || t <= ts[0]) return vs[0];
        if (t >= ts[n - 1]) return vs[n - 1];
        int i = 0;
        while (i < n - 2 && ts[i + 1] <= t) i++;
        double h = ts[i + 1] - ts[i];
        if (h <= 1e-6) return vs[i + 1];
        double f = (t - ts[i]) / h;
        if (!smooth) return vs[i] + (vs[i + 1] - vs[i]) * f;
        double m0 = i == 0 ? 0 : (vs[i + 1] - vs[i - 1]) / (ts[i + 1] - ts[i - 1]) * h;
        double m1 = i + 1 == n - 1 ? 0 : (vs[i + 2] - vs[i]) / (ts[i + 2] - ts[i]) * h;
        double f2 = f * f;
        double f3 = f2 * f;
        return (2 * f3 - 3 * f2 + 1) * vs[i] + (f3 - 2 * f2 + f) * m0
                + (-2 * f3 + 3 * f2) * vs[i + 1] + (f3 - f2) * m1;
    }

    public static final class Cam {
        public double t = 0;
        public double x;
        public double y;
        public double z;
        public float rx;
        public float ry;
        public float rz;
        public float fov = 70;
        public int ease = 1;           // 0 线性 / 1 平滑

        public void fix() {
            if (t < 0) t = 0;
            if (fov < 10) fov = 70;
            if (fov > 130) fov = 130;
            if (ease < 0 || ease > 1) ease = 1;
        }

        public Cam copy() {
            return GSON.fromJson(GSON.toJson(this), Cam.class);
        }
    }
}
