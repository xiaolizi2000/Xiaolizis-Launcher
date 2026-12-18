import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 全启动器共用的动画引擎：一个 60fps 定时器驱动所有补间，空闲时自动停表。
 *
 * <p>为什么不用一堆各自的 Timer：每多一个 16ms 定时器就多一条 EDT 唤醒链，
 * 节奏互相错开时画面就是一顿一顿的（PCL 那种"丝"来自统一的帧节奏）。
 * 这里把补间集中到一条时间线上，所有组件在同一帧里更新、同一帧里重绘。</p>
 */
public final class Anim {

    private static final int FRAME_MS = 16;
    private static final List<Task> TASKS = new ArrayList<>();
    private static Timer timer;
    private static long lastTick;

    private Anim() {}

    public interface Step { void at(float t); }

    public static float easeOutCubic(float t) {
        float p = 1f - t;
        return 1f - p * p * p;
    }

    public static float easeInOutCubic(float t) {
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    public static float easeOutQuint(float t) {
        return 1f - (float) Math.pow(1f - t, 5);
    }

    public static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    /** 跑一段补间：t 已经过缓动，直接拿去插值即可。 */
    public static void run(int durationMs, Step step) {
        run(durationMs, Anim::easeOutCubic, step, null);
    }

    public static void run(int durationMs, Ease ease, Step step, Runnable done) {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeLater(() -> run(durationMs, ease, step, done));
            return;
        }
        Task task = new Task();
        task.start = System.currentTimeMillis();
        task.duration = Math.max(1, durationMs);
        task.ease = ease;
        task.step = step;
        task.done = done;
        TASKS.add(task);
        ensureRunning();
    }

    public interface Ease { float apply(float t); }

    private static void ensureRunning() {
        if (timer == null) timer = new Timer(FRAME_MS, event -> tick());
        if (!timer.isRunning()) {
            lastTick = System.currentTimeMillis();
            timer.start();
        }
    }

    private static void tick() {
        long now = System.currentTimeMillis();
        lastTick = now;
        Iterator<Task> iterator = TASKS.iterator();
        List<Runnable> finished = new ArrayList<>();
        while (iterator.hasNext()) {
            Task task = iterator.next();
            float raw = Math.min(1f, (now - task.start) / (float) task.duration);
            float eased = task.ease.apply(raw);
            try {
                task.step.at(eased);
            } catch (RuntimeException ignored) {
                // 组件在动画途中被移除时不再打断整条时间线
            }
            if (raw >= 1f) {
                iterator.remove();
                if (task.done != null) finished.add(task.done);
            }
        }
        for (Runnable runnable : finished) {
            try {
                runnable.run();
            } catch (RuntimeException ignored) {
            }
        }
        if (TASKS.isEmpty() && timer != null) timer.stop();
    }

    private static final class Task {
        long start;
        int duration;
        Ease ease;
        Step step;
        Runnable done;
    }
}
