import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 支持 HTTP Range 分段并发、断点续传、失败重试的下载引擎。
 * 单线程时 Chrome 也是一个连接，所以大文件必须靠多连接分段才能拉满带宽。
 */
public final class HttpDownloader {

    /** 小于这个大小不值得分段，握手开销比省下的时间还多。 */
    public static final long SEGMENT_THRESHOLD = 192L * 1024;
    public static final long MIN_CHUNK = 128L * 1024;
    private static final int BUFFER_SIZE = 64 * 1024;
    private static final int MAX_SEGMENTS = 8;
    private static final int RETRIES = 3;
    private static final String USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36";

    private HttpDownloader() {}

    public interface Control {
        boolean isCancelled();
        void onBytes(long done, long total);
    }

    /** 探测结果：是否支持分段、总长度、最终 URL。 */
    public static final class Probe {
        public final boolean ranges;
        public final long length;
        public final String url;
        Probe(boolean ranges, long length, String url) {
            this.ranges = ranges;
            this.length = length;
            this.url = url;
        }
    }

    public static Probe probe(String url) {
        HttpURLConnection connection = null;
        try {
            connection = open(url, "bytes=0-0", 15000, 20000);
            int status = connection.getResponseCode();
            long length = connection.getContentLengthLong();
            boolean ranges = false;
            if (status == 206) {
                ranges = true;
                String range = connection.getHeaderField("Content-Range");
                if (range != null) {
                    int slash = range.lastIndexOf('/');
                    if (slash > 0) {
                        try { length = Long.parseLong(range.substring(slash + 1).trim()); }
                        catch (NumberFormatException ignored) {}
                    }
                }
            } else if (status == 200) {
                String accept = connection.getHeaderField("Accept-Ranges");
                ranges = accept != null && accept.toLowerCase(Locale.ROOT).contains("bytes");
            } else {
                return new Probe(false, -1, url);
            }
            return new Probe(ranges && length > 0, length, connection.getURL().toString());
        } catch (Exception ex) {
            return new Probe(false, -1, url);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public static void download(String url, File target, Control control) throws IOException {
        download(url, target, control, 4);
    }

    /**
     * 下载到 target。大文件按 Range 切段并发；断点续传靠 target.part.N 保留已有分段。
     *
     * @param maxConnections 单个文件允许的最大并发连接数
     */
    public static void download(String url, File target, Control control, int maxConnections) throws IOException {
        download(url, target, control, maxConnections, -1);
    }

    /**
     * @param knownLength 已知的远端文件大小（来自元数据），可省掉一次探测请求；
     *                    传 -1 表示未知，需要 Range 探测。
     */
    public static void download(String url, File target, Control control, int maxConnections, long knownLength)
            throws IOException {
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null) Files.createDirectories(parent.toPath());
        if (target.isFile() && target.length() > 0) {
            if (control != null) control.onBytes(target.length(), target.length());
            return;
        }
        if (knownLength > 0) {
            int segments = (int) Math.max(2, Math.min(Math.min(MAX_SEGMENTS, maxConnections), knownLength / MIN_CHUNK + 1));
            if (knownLength >= SEGMENT_THRESHOLD && maxConnections > 1) {
                try {
                    downloadSegments(url, target, knownLength, segments, control);
                    return;
                } catch (IOException ex) {
                    if (control != null && control.isCancelled()) throw ex;
                    deleteParts(target);
                }
            }
            downloadSingle(url, target, control, knownLength);
            return;
        }
        Probe probe = probe(url);
        long length = probe.length;
        boolean multipart = probe.ranges && length >= SEGMENT_THRESHOLD && maxConnections > 1;
        if (!multipart) {
            downloadSingle(probe.url, target, control, length);
            return;
        }
        int segments = (int) Math.max(2, Math.min(Math.min(MAX_SEGMENTS, maxConnections), length / MIN_CHUNK + 1));
        try {
            downloadSegments(probe.url, target, length, segments, control);
        } catch (IOException ex) {
            if (control != null && control.isCancelled()) throw ex;
            // 分段失败时退回单连接，至少保证能下完
            deleteParts(target);
            downloadSingle(probe.url, target, control, length);
        }
    }

    private static void downloadSingle(String url, File target, Control control, long expected) throws IOException {
        File temporary = new File(target.getAbsolutePath() + ".part");
        IOException last = null;
        for (int attempt = 1; attempt <= RETRIES; attempt++) {
            HttpURLConnection connection = null;
            try {
                connection = open(url, null, 15000, 30000);
                int status = connection.getResponseCode();
                if (status != 200 && status != 206) throw new IOException("HTTP " + status);
                long length = expected > 0 ? expected : connection.getContentLengthLong();
                long written = 0;
                try (InputStream input = new BufferedInputStream(connection.getInputStream(), BUFFER_SIZE);
                     BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(temporary), BUFFER_SIZE)) {
                    byte[] buffer = new byte[BUFFER_SIZE];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        if (control != null && control.isCancelled()) throw new IOException("下载已取消");
                        output.write(buffer, 0, read);
                        written += read;
                        if (control != null) control.onBytes(written, length > 0 ? length : written);
                    }
                }
                if (written == 0) throw new IOException("下载内容为空");
                if (length > 0 && written < length) throw new IOException("下载不完整: " + written + "/" + length);
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                if (control != null) control.onBytes(written, written);
                return;
            } catch (IOException ex) {
                last = ex;
                if (control != null && control.isCancelled()) break;
                sleep(400L * attempt);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }
        Files.deleteIfExists(temporary.toPath());
        throw last != null ? last : new IOException("下载失败");
    }

    private static void downloadSegments(String url, File target, long length, int segments, Control control)
            throws IOException {
        long chunk = (length + segments - 1) / segments;
        List<File> parts = new ArrayList<>();
        List<long[]> ranges = new ArrayList<>();
        for (int i = 0; i < segments; i++) {
            long start = i * chunk;
            if (start >= length) break;
            long end = Math.min(length - 1, start + chunk - 1);
            parts.add(new File(target.getAbsolutePath() + ".part." + i));
            ranges.add(new long[]{start, end});
        }
        AtomicLong done = new AtomicLong(0);
        for (File part : parts) if (part.isFile()) done.addAndGet(part.length());

        ExecutorService pool = Executors.newFixedThreadPool(parts.size(), runnable -> {
            Thread thread = new Thread(runnable, "xdownload");
            thread.setDaemon(true);
            return thread;
        });
        final IOException[] failure = new IOException[1];
        final CountDownLatch latch = new CountDownLatch(parts.size());
        final long total = length;
        final long notifyStart = System.currentTimeMillis();
        final long[] lastNotify = {notifyStart};
        if (control != null) control.onBytes(done.get(), total);
        for (int i = 0; i < parts.size(); i++) {
            final int index = i;
            pool.submit(() -> {
                try {
                    downloadPart(url, parts.get(index), ranges.get(index)[0], ranges.get(index)[1], done, total, control, lastNotify);
                } catch (IOException ex) {
                    synchronized (failure) { if (failure[0] == null) failure[0] = ex; }
                } finally {
                    latch.countDown();
                }
            });
        }
        pool.shutdown();
        try {
            latch.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException("下载被中断", ex);
        }
        if (control != null && control.isCancelled()) {
            throw new IOException("下载已取消");
        }
        if (failure[0] != null) throw failure[0];

        File merged = new File(target.getAbsolutePath() + ".part");
        try (BufferedOutputStream output = new BufferedOutputStream(new FileOutputStream(merged), BUFFER_SIZE)) {
            for (File part : parts) {
                if (!part.isFile()) throw new IOException("缺少分段文件: " + part.getName());
                Files.copy(part.toPath(), output);
            }
        }
        if (merged.length() != length) throw new IOException("分段合并后大小不符: " + merged.length() + "/" + length);
        Files.move(merged.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        for (File part : parts) Files.deleteIfExists(part.toPath());
        if (control != null) control.onBytes(length, length);
    }

    private static void downloadPart(String url, File part, long start, long end, AtomicLong done, long total,
            Control control, long[] lastNotify) throws IOException {
        long existing = part.isFile() ? part.length() : 0;
        if (existing >= end - start + 1) return;
        long from = start + existing;
        IOException last = null;
        for (int attempt = 1; attempt <= RETRIES; attempt++) {
            HttpURLConnection connection = null;
            try {
                connection = open(url, "bytes=" + from + "-" + end, 15000, 30000);
                if (connection.getResponseCode() != 206 && connection.getResponseCode() != 200) {
                    throw new IOException("HTTP " + connection.getResponseCode());
                }
                try (RandomAccessFile file = new RandomAccessFile(part, "rw");
                     InputStream input = new BufferedInputStream(connection.getInputStream(), BUFFER_SIZE)) {
                    file.seek(existing);
                    byte[] buffer = new byte[BUFFER_SIZE];
                    int read;
                    while ((read = input.read(buffer)) != -1) {
                        if (control != null && control.isCancelled()) throw new IOException("下载已取消");
                        file.write(buffer, 0, read);
                        long now = done.addAndGet(read);
                        notifyProgress(control, now, total, lastNotify);
                    }
                }
                if (part.length() < end - start + 1) throw new IOException("分段未下载完整");
                return;
            } catch (IOException ex) {
                last = ex;
                if (control != null && control.isCancelled()) break;
                sleep(500L * attempt);
                existing = part.isFile() ? part.length() : 0;
                from = start + existing;
                if (existing >= end - start + 1) return;
            } finally {
                if (connection != null) connection.disconnect();
            }
        }
        throw last != null ? last : new IOException("分段下载失败");
    }

    private static void notifyProgress(Control control, long done, long total, long[] lastNotify) {
        if (control == null) return;
        long now = System.currentTimeMillis();
        if (now - lastNotify[0] >= 150) {
            lastNotify[0] = now;
            control.onBytes(done, total);
        }
    }

    private static HttpURLConnection open(String url, String range, int connectTimeout, int readTimeout) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        connection.setRequestProperty("Accept", "*/*");
        connection.setRequestProperty("Accept-Encoding", "identity");
        connection.setConnectTimeout(connectTimeout);
        connection.setReadTimeout(readTimeout);
        if (range != null) connection.setRequestProperty("Range", range);
        return connection;
    }

    private static void deleteParts(File target) {
        File[] parts = target.getAbsoluteFile().getParentFile() == null ? null
            : target.getAbsoluteFile().getParentFile().listFiles((dir, name) -> name.startsWith(target.getName() + ".part"));
        if (parts != null) for (File part : parts) { try { Files.deleteIfExists(part.toPath()); } catch (IOException ignored) {} }
    }

    private static void sleep(long millis) {
        try { Thread.sleep(millis); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
    }

    /** 按文件大小和用户线程数算出合理连接数：小文件 1 个，大文件最多 8 个。 */
    public static int connectionsFor(long length, int configured) {
        int limit = Math.max(1, Math.min(MAX_SEGMENTS, configured));
        if (length < SEGMENT_THRESHOLD) return 1;
        return (int) Math.max(2, Math.min(limit, length / (3L * 1024 * 1024)));
    }
}

