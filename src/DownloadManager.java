import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 全局下载任务中心：所有下载（原版/依赖/陶瓦/模组/迁移）都登记成任务，
 * 由下载页统一展示进度、速度、取消与重试。
 */
public final class DownloadManager {

    public enum Status { QUEUED, RUNNING, DONE, FAILED, CANCELLED, PAUSED }

    @FunctionalInterface
    public interface Body {
        /** 任务体，通过 task.progress(...) 上报进度；抛出异常即视为失败。 */
        void run(Task task) throws Exception;
    }

    public static final class Task {
        private static final AtomicInteger SEQUENCE = new AtomicInteger(1);
        public final int seq = SEQUENCE.getAndIncrement();
        public final String title;
        public final String subtitle;
        public final File target;
        public final String category;
        private final Body body;
        private volatile Status status = Status.QUEUED;
        private volatile long done;
        private volatile long total;
        private volatile String detail = "";
        private volatile String error = "";
        private volatile long speed;
        private volatile long startedAt;
        private volatile long finishedAt;
        private volatile boolean cancelRequested;
        private volatile boolean retryRequested;
        private long lastSampleAt;
        private long lastSampleDone;

        Task(String title, String subtitle, File target, String category, Body body) {
            this.title = title == null ? "下载任务" : title;
            this.subtitle = subtitle == null ? "" : subtitle;
            this.target = target;
            this.category = category == null ? "其他" : category;
            this.body = body;
        }

        public Status status() { return status; }
        public long done() { return done; }
        public long total() { return total; }
        public String detail() { return detail; }
        public String error() { return error; }
        public long speed() { return speed; }
        public long startedAt() { return startedAt; }
        public long finishedAt() { return finishedAt; }
        public boolean isCancelRequested() { return cancelRequested; }

        public int percent() {
            long size = total > 0 ? total : (done > 0 ? done : 0);
            if (size <= 0) return status == Status.DONE ? 100 : 0;
            return (int) Math.max(0, Math.min(100, done * 100 / size));
        }

        public long etaSeconds() {
            if (speed <= 0 || total <= 0 || done >= total) return -1;
            return (total - done) / speed;
        }

        public void cancel() { if (!isFinished()) cancelRequested = true; }

        public void requestRetry() { retryRequested = true; }

        public boolean isFinished() {
            return status == Status.DONE || status == Status.FAILED || status == Status.CANCELLED;
        }

        /** 任务体上报进度：自动算实时速度（按两次采样的差值）。 */
        public void progress(long bytesDone, long bytesTotal, String text) {
            long now = System.currentTimeMillis();
            if (now - lastSampleAt >= 500) {
                long deltaBytes = bytesDone - lastSampleDone;
                long deltaTime = Math.max(1, now - lastSampleAt);
                speed = Math.max(0, deltaBytes * 1000 / deltaTime);
                lastSampleAt = now;
                lastSampleDone = bytesDone;
            }
            done = Math.max(done, bytesDone);
            if (bytesTotal > 0) total = bytesTotal;
            if (text != null && !text.isEmpty()) detail = text;
        }

        void setTotal(long bytes) { if (bytes > 0) this.total = bytes; }
    }

    private static final List<Task> TASKS = new CopyOnWriteArrayList<>();
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final AtomicInteger RUNNING = new AtomicInteger();
    private static ExecutorService POOL;
    private static int configuredThreads = 8;

    private DownloadManager() {}

    public static synchronized void configure(int threads) {
        configuredThreads = Math.max(1, Math.min(16, threads));
        if (POOL != null) POOL.shutdownNow();
        POOL = null;
    }

    private static synchronized ExecutorService pool() {
        if (POOL == null) {
            int size = Math.max(2, Math.min(4, configuredThreads));
            POOL = Executors.newFixedThreadPool(size, runnable -> {
                Thread thread = new Thread(runnable, "download-task");
                thread.setDaemon(true);
                return thread;
            });
        }
        return POOL;
    }

    public static int configuredThreads() { return configuredThreads; }

    public static void addListener(Runnable listener) {
        if (listener != null && !LISTENERS.contains(listener)) LISTENERS.add(listener);
    }

    public static void removeListener(Runnable listener) { LISTENERS.remove(listener); }

    public static List<Task> tasks() { return new ArrayList<>(TASKS); }

    public static List<Task> tasksByCategory(String category) {
        List<Task> result = new ArrayList<>();
        for (Task task : TASKS) if (task.category.equals(category)) result.add(task);
        return result;
    }

    public static int runningCount() {
        int count = 0;
        for (Task task : TASKS) if (task.status == Status.RUNNING) count++;
        return count;
    }

    public static long totalSpeed() {
        long speed = 0;
        for (Task task : TASKS) if (task.status == Status.RUNNING) speed += task.speed;
        return speed;
    }

    public static Task submit(String title, String subtitle, File target, String category, Body body) {
        Task task = new Task(title, subtitle, target, category, body);
        TASKS.add(task);
        start(task);
        notifyListeners();
        return task;
    }

    private static void start(final Task task) {
        task.status = Status.QUEUED;
        task.cancelRequested = false;
        pool().submit(() -> {
            if (task.cancelRequested) {
                task.status = Status.CANCELLED;
                task.finishedAt = System.currentTimeMillis();
                notifyListeners();
                return;
            }
            task.status = Status.RUNNING;
            task.startedAt = System.currentTimeMillis();
            task.lastSampleAt = task.startedAt;
            RUNNING.incrementAndGet();
            notifyListeners();
            try {
                task.body.run(task);
                if (task.cancelRequested) {
                    task.status = Status.CANCELLED;
                } else {
                    task.status = Status.DONE;
                    if (task.total <= 0) task.total = task.done;
                    task.done = Math.max(task.done, task.total);
                    task.detail = "已完成";
                }
            } catch (Throwable ex) {
                if (task.cancelRequested) {
                    task.status = Status.CANCELLED;
                    task.detail = "已取消";
                } else {
                    task.status = Status.FAILED;
                    task.error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                    task.detail = "失败：" + task.error;
                }
            } finally {
                RUNNING.decrementAndGet();
                task.finishedAt = System.currentTimeMillis();
                task.speed = 0;
                notifyListeners();
            }
        });
    }

    public static void retry(Task task) {
        if (task == null || !task.isFinished()) return;
        task.error = "";
        task.detail = "重新排队…";
        task.done = 0;
        task.total = 0;
        task.speed = 0;
        task.finishedAt = 0;
        start(task);
        notifyListeners();
    }

    public static void cancel(Task task) { if (task != null) { task.cancel(); notifyListeners(); } }

    public static void clearFinished() {
        for (Task task : TASKS) if (task.isFinished()) TASKS.remove(task);
        notifyListeners();
    }

    public static void clearAll() {
        for (Task task : TASKS) if (!task.isFinished()) task.cancel();
        TASKS.clear();
        notifyListeners();
    }

    public static void notifyListeners() {
        for (Runnable listener : LISTENERS) {
            try { listener.run(); } catch (Throwable ignored) {}
        }
    }

    /** 把任务包成 LauncherAPI 的进度回调，供老代码零改动接入任务中心。 */
    public static LauncherAPI.ProgressListener listener(Task task) {
        return (percent, detail) -> {
            if (task == null) return;
            long total = task.total();
            if (total <= 0) task.progress(Math.max(0, Math.min(100, percent)), 100, detail);
            else task.progress(total * Math.max(0, Math.min(100, percent)) / 100, total, detail);
        };
    }
}
