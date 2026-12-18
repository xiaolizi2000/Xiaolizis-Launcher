package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

/**
 * 步进音序器：8 条通道 × 最多 32 步，模仿 FL Studio 的通道机架。
 *
 * <p>乐器直接用原版音符盒音色（底鼓/军鼓/踩镲/贝斯/钢琴/铃声/木琴/电子），
 * 每条通道可以单独静音和微调音高（半音），不打任何额外音频资源。
 * 播放走独立线程，按 {@code 60000 / BPM / 4} 毫秒推进一步，节拍不依赖帧率，
 * 因此卡帧和掉帧都不会把节奏拖慢。图案存在 {@code config/xiaolizi-sequencer.txt}。</p>
 */
public final class Sequencer {

    public static final int CHANNELS = 8;
    public static final int MAX_STEPS = 32;

    /** 通道名：和 {@link #SOUNDS} 一一对应。 */
    public static final String[] NAMES = {
            "底鼓", "军鼓", "踩镲", "贝斯", "钢琴", "铃声", "木琴", "电子"
    };

    /** 每个通道的音色。 */
    private static final Holder<SoundEvent>[] SOUNDS = new Holder[]{
            SoundEvents.NOTE_BLOCK_BASEDRUM,
            SoundEvents.NOTE_BLOCK_SNARE,
            SoundEvents.NOTE_BLOCK_HAT,
            SoundEvents.NOTE_BLOCK_BASS,
            SoundEvents.NOTE_BLOCK_HARP,
            SoundEvents.NOTE_BLOCK_BELL,
            SoundEvents.NOTE_BLOCK_XYLOPHONE,
            SoundEvents.NOTE_BLOCK_BIT
    };

    /** 每个通道的基准音高（原版音符盒 pitch 只在 0.5~2.0 之间）。 */
    private static final float[] BASE_PITCH = {0.7f, 1.0f, 1.6f, 0.6f, 1.0f, 1.2f, 1.0f, 1.0f};

    private static final boolean[][] STEPS = new boolean[CHANNELS][MAX_STEPS];
    private static final int[] SEMITONE = new int[CHANNELS];
    private static final boolean[] MUTED = new boolean[CHANNELS];

    private static int bpm = 120;
    private static int length = 16;

    private static volatile boolean playing;
    private static volatile int currentStep = -1;
    private static volatile Thread worker;

    private Sequencer() {
    }

    // ------------------------------------------------------------ 图案读写

    public static boolean step(int channel, int index) {
        return index >= 0 && index < MAX_STEPS && STEPS[channel][index];
    }

    public static void setStep(int channel, int index, boolean on) {
        if (index >= 0 && index < MAX_STEPS) STEPS[channel][index] = on;
    }

    public static boolean muted(int channel) {
        return MUTED[channel];
    }

    public static void toggleMute(int channel) {
        MUTED[channel] = !MUTED[channel];
    }

    public static int semitone(int channel) {
        return SEMITONE[channel];
    }

    /** 每条通道单独移调，范围 −12 ~ +12 半音。 */
    public static void shift(int channel, int delta) {
        SEMITONE[channel] = Math.max(-12, Math.min(12, SEMITONE[channel] + delta));
    }

    public static int bpm() {
        return bpm;
    }

    public static void setBpm(int value) {
        bpm = Math.max(40, Math.min(240, value));
    }

    public static int length() {
        return length;
    }

    public static void setLength(int value) {
        length = Math.max(4, Math.min(MAX_STEPS, value));
    }

    public static int channelCount() {
        return CHANNELS;
    }

    public static String channelName(int channel) {
        return NAMES[channel];
    }

    // ------------------------------------------------------------ 播放

    public static boolean playing() {
        return playing;
    }

    public static int currentStep() {
        return currentStep;
    }

    public static void toggle() {
        if (playing) stop();
        else start();
    }

    public static void start() {
        if (playing) return;
        playing = true;
        Thread t = new Thread(Sequencer::loop, "xiaolizi-sequencer");
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    public static void stop() {
        playing = false;
        currentStep = -1;
        worker = null;
    }

    /** 节拍循环：每步自己算睡多久，BPM 改了下一拍就生效。 */
    private static void loop() {
        int step = 0;
        long next = System.nanoTime();
        while (playing) {
            fire(step);
            currentStep = step;
            step = (step + 1) % Math.max(1, length);
            long interval = 60_000_000_000L / Math.max(1, bpm * 4L);
            next += interval;
            long sleep = next - System.nanoTime();
            if (sleep > 0) {
                LockSupport.parkNanos(sleep);
            } else {
                // 落后太多就别追了，重新对齐，免得一下子把所有步补齐
                next = System.nanoTime();
            }
        }
        currentStep = -1;
    }

    private static void fire(int step) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        for (int ch = 0; ch < CHANNELS; ch++) {
            if (MUTED[ch] || !STEPS[ch][step]) continue;
            float pitch = (float) (BASE_PITCH[ch] * Math.pow(2.0, SEMITONE[ch] / 12.0));
            pitch = Math.max(0.5f, Math.min(2.0f, pitch));
            final float p = pitch;
            final Holder<SoundEvent> sound = SOUNDS[ch];
            mc.execute(() -> {
                try {
                    mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, p, 1.0f));
                } catch (Throwable ignored) {
                }
            });
        }
    }

    // ------------------------------------------------------------ 存取

    private static File file() {
        Minecraft mc = Minecraft.getInstance();
        File dir = new File(mc.gameDirectory, "config");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return new File(mc.gameDirectory, "xiaolizi-sequencer.txt");
        }
        return new File(dir, "xiaolizi-sequencer.txt");
    }

    public static boolean save() {
        StringBuilder sb = new StringBuilder();
        sb.append("bpm=").append(bpm).append('\n');
        sb.append("len=").append(length).append('\n');
        for (int ch = 0; ch < CHANNELS; ch++) {
            sb.append("ch=").append(ch)
                    .append(";semi=").append(SEMITONE[ch])
                    .append(";mute=").append(MUTED[ch] ? 1 : 0)
                    .append(";");
            for (int i = 0; i < MAX_STEPS; i++) sb.append(STEPS[ch][i] ? '1' : '0');
            sb.append('\n');
        }
        try {
            Files.writeString(file().toPath(), sb.toString(), StandardCharsets.UTF_8);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean load() {
        try {
            File f = file();
            if (!f.isFile()) return false;
            List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            for (String line : lines) {
                line = line.trim();
                if (line.startsWith("bpm=")) {
                    setBpm(Integer.parseInt(line.substring(4).trim()));
                } else if (line.startsWith("len=")) {
                    setLength(Integer.parseInt(line.substring(4).trim()));
                } else if (line.startsWith("ch=")) {
                    String[] parts = line.split(";");
                    int ch = Integer.parseInt(parts[0].substring(3).trim());
                    if (ch < 0 || ch >= CHANNELS) continue;
                    for (int i = 1; i < parts.length; i++) {
                        String seg = parts[i];
                        if (seg.startsWith("semi=")) {
                            SEMITONE[ch] = Math.max(-12, Math.min(12, Integer.parseInt(seg.substring(5).trim())));
                        } else if (seg.startsWith("mute=")) {
                            MUTED[ch] = "1".equals(seg.substring(5).trim());
                        } else if (seg.length() >= MAX_STEPS) {
                            for (int i2 = 0; i2 < MAX_STEPS; i2++) {
                                STEPS[ch][i2] = seg.charAt(i2) == '1';
                            }
                        }
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 清空图案（保留 BPM 和步数）。 */
    public static void clear() {
        for (int ch = 0; ch < CHANNELS; ch++) {
            for (int i = 0; i < MAX_STEPS; i++) STEPS[ch][i] = false;
        }
    }
}
