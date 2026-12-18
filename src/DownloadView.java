import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * 下载中心页：承载所有下载任务（原版/依赖/陶瓦/模组/迁移），
 * 每行显示进度、实时速度、剩余时间，并可取消 / 重试 / 打开所在目录。
 */
public final class DownloadView extends JPanel {

    private final Properties config;
    private final boolean english;
    private final Runnable saveConfig;
    private final Runnable openVanilla;
    private final Runnable openResourceCenter;
    private final Runnable startTerracotta;

    private final JPanel list = new JPanel();
    private final JLabel summary = new JLabel();
    private final JLabel summarySub = new JLabel();
    private final Map<Integer, TaskRow> rows = new HashMap<>();
    private final JComboBox<String> threadCombo = new JComboBox<>(new String[]{"4", "8", "12", "16"});
    private final javax.swing.Timer ticker;
    private final Runnable managerListener = this::onManagerChanged;
    private final JPanel emptyCard;
    private int lastSignature = -1;

    public DownloadView(Properties config, boolean english, Runnable saveConfig,
            Runnable openVanilla, Runnable openResourceCenter, Runnable startTerracotta) {
        this.config = config;
        this.english = english;
        this.saveConfig = saveConfig;
        this.openVanilla = openVanilla;
        this.openResourceCenter = openResourceCenter;
        this.startTerracotta = startTerracotta;
        setOpaque(false);
        setLayout(new BorderLayout(0, 12));
        setBorder(new EmptyBorder(4, 16, 4, 16));

        JPanel header = header();
        add(header, BorderLayout.NORTH);

        list.setOpaque(false);
        list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(scroll, BorderLayout.CENTER);

        emptyCard = emptyCard();
        list.add(emptyCard);
        list.add(Box.createVerticalGlue());

        ticker = new javax.swing.Timer(450, event -> refresh());
        ticker.start();
        DownloadManager.addListener(managerListener);
        refresh();
    }

    @Override public void removeNotify() {
        ticker.stop();
        DownloadManager.removeListener(managerListener);
        super.removeNotify();
    }

    /** 进入下载页时强制重建一次任务列表，避免签名缓存导致看不到新任务。 */
    public void refreshNow() {
        lastSignature = -1;
        refresh();
    }

    private JPanel header() {        UiKit.GlassPanel panel = new UiKit.GlassPanel(new BorderLayout(12, 0));
        panel.setGlass(Color.WHITE, 190);
        panel.setArc(22);
        panel.setBorder(new EmptyBorder(14, 18, 14, 18));

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(english ? "Downloads" : "下载中心");
        title.setFont(UiKit.font(Font.BOLD, 18));
        title.setForeground(UiKit.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        summary.setFont(UiKit.font(Font.BOLD, 13));
        summary.setForeground(UiKit.ACCENT);
        summary.setAlignmentX(Component.LEFT_ALIGNMENT);
        summarySub.setFont(UiKit.font(Font.PLAIN, 12));
        summarySub.setForeground(UiKit.MUTED);
        summarySub.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(title);
        text.add(Box.createVerticalStrut(4));
        text.add(summary);
        text.add(Box.createVerticalStrut(2));
        text.add(summarySub);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        actions.setOpaque(false);
        JLabel threadLabel = new JLabel(english ? "Connections" : "并发连接");
        threadLabel.setFont(UiKit.font(Font.PLAIN, 12));
        threadLabel.setForeground(UiKit.MUTED);
        int current = LauncherAPI.getDownloadThreads();
        String configured = config.getProperty("downloadThreads");
        if (configured != null) {
            try { current = Integer.parseInt(configured.trim()); } catch (NumberFormatException ignored) { }
        }
        threadCombo.setSelectedItem(String.valueOf(Math.max(4, Math.min(16, current))));
        if (threadCombo.getSelectedItem() == null) threadCombo.setSelectedItem("8");
        threadCombo.setPreferredSize(new Dimension(66, 28));
        threadCombo.addActionListener(event -> {
            try {
                int threads = Integer.parseInt((String) threadCombo.getSelectedItem());
                config.setProperty("downloadThreads", String.valueOf(threads));
                LauncherAPI.setDownloadThreads(threads);
                if (saveConfig != null) saveConfig.run();
            } catch (Exception ignored) {}
        });
        JButton clear = UiKit.secondary(english ? "Clear finished" : "清理已完成");
        clear.putClientProperty("glass.skip", Boolean.TRUE);
        clear.addActionListener(event -> DownloadManager.clearFinished());
        JButton cancelAll = UiKit.secondary(english ? "Cancel all" : "全部取消");
        cancelAll.putClientProperty("glass.skip", Boolean.TRUE);
        cancelAll.addActionListener(event -> {
            for (DownloadManager.Task task : DownloadManager.tasks()) task.cancel();
        });
        actions.add(threadLabel);
        actions.add(threadCombo);
        actions.add(cancelAll);
        actions.add(clear);

        panel.add(text, BorderLayout.WEST);
        panel.add(actions, BorderLayout.EAST);
        return panel;
    }

    private JPanel emptyCard() {
        UiKit.GlassPanel panel = new UiKit.GlassPanel(new BorderLayout(0, 12));
        panel.setGlass(Color.WHITE, 176);
        panel.setArc(18);
        panel.setBorder(new EmptyBorder(26, 24, 26, 24));
        JLabel title = new JLabel(english ? "No download tasks yet" : "还没有下载任务");
        title.setFont(UiKit.font(Font.BOLD, 15));
        title.setForeground(UiKit.TEXT);
        JLabel hint = new JLabel(english
            ? "Version installs, libraries, Terracotta, mods and migrations all show up here."
            : "安装版本、补依赖、陶瓦联机、下载模组、跨版本迁移都会在这里排队显示。");
        hint.setFont(UiKit.font(Font.PLAIN, 12));
        hint.setForeground(UiKit.MUTED);
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(title);
        text.add(Box.createVerticalStrut(6));
        text.add(hint);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton vanilla = UiKit.secondary(english ? "Install version" : "下载原版");
        vanilla.putClientProperty("glass.skip", Boolean.TRUE);
        vanilla.addActionListener(event -> { if (openVanilla != null) openVanilla.run(); });
        JButton mods = UiKit.secondary(english ? "Resource center" : "资源中心");
        mods.putClientProperty("glass.skip", Boolean.TRUE);
        mods.addActionListener(event -> { if (openResourceCenter != null) openResourceCenter.run(); });
        JButton terracotta = UiKit.secondary(english ? "Download Terracotta" : "下载陶瓦联机");
        terracotta.putClientProperty("glass.skip", Boolean.TRUE);
        terracotta.addActionListener(event -> { if (startTerracotta != null) startTerracotta.run(); });
        actions.add(vanilla);
        actions.add(mods);
        actions.add(terracotta);

        panel.add(text, BorderLayout.NORTH);
        panel.add(actions, BorderLayout.SOUTH);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 150));
        return panel;
    }

    private void onManagerChanged() {
        SwingUtilities.invokeLater(this::refresh);
    }

    private void refresh() {
        List<DownloadManager.Task> tasks = DownloadManager.tasks();
        int signature = tasks.size();
        for (DownloadManager.Task task : tasks) signature = signature * 31 + task.seq + task.status().ordinal();
        if (signature != lastSignature) {
            lastSignature = signature;
            rebuild(tasks);
        }
        for (DownloadManager.Task task : tasks) {
            TaskRow row = rows.get(task.seq);
            if (row != null) row.update(task);
        }
        long speed = DownloadManager.totalSpeed();
        int running = DownloadManager.runningCount();
        int total = tasks.size();
        summary.setText(running > 0
            ? (english ? "Downloading " + running + " task(s)" : "正在下载 " + running + " 个任务")
            : (english ? "Idle" : "空闲"));
        summary.setForeground(running > 0 ? UiKit.ACCENT : UiKit.MUTED);
        summarySub.setText((english ? "Total speed " : "总速度 ") + LauncherAPI.formatSize(speed) + "/s"
            + (english ? "   ·   tasks " : "   ·   任务 ") + total);
        boolean showEmpty = tasks.isEmpty();
        emptyCard.setVisible(showEmpty);
    }

    private void rebuild(List<DownloadManager.Task> tasks) {
        rows.clear();
        list.removeAll();
        if (tasks.isEmpty()) {
            list.add(emptyCard);
            list.add(Box.createVerticalGlue());
        } else {
            for (DownloadManager.Task task : tasks) {
                TaskRow row = new TaskRow(task);
                rows.put(task.seq, row);
                list.add(row);
                list.add(Box.createVerticalStrut(10));
            }
            list.add(Box.createVerticalGlue());
        }
        list.revalidate();
        list.repaint();
    }

    /** 单条任务卡片。 */
    private final class TaskRow extends UiKit.GlassPanel {
        private final DownloadManager.Task task;
        private final JLabel titleLabel = new JLabel();
        private final JLabel detailLabel = new JLabel();
        private final JLabel percentLabel = new JLabel();
        private final SlimBar bar = new SlimBar();
        private final JButton cancelButton = UiKit.secondary("取消");
        private final JButton retryButton = UiKit.secondary("重试");
        private final JButton openButton = UiKit.secondary("打开");

        TaskRow(DownloadManager.Task task) {
            super(new BorderLayout(12, 0));
            this.task = task;
            setGlass(Color.WHITE, 186);
            setArc(18);
            setBorder(new EmptyBorder(12, 14, 12, 14));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 92));
            setAlignmentX(Component.LEFT_ALIGNMENT);

            JLabel icon = new JLabel(new MinimalLauncher.LauncherIcon(iconType(task.category), 26, UiKit.ACCENT));
            icon.setPreferredSize(new Dimension(34, 34));
            add(icon, BorderLayout.WEST);

            JPanel center = new JPanel();
            center.setOpaque(false);
            center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
            titleLabel.setText(task.title);
            titleLabel.setFont(UiKit.font(Font.BOLD, 14));
            titleLabel.setForeground(UiKit.TEXT);
            titleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            detailLabel.setFont(UiKit.font(Font.PLAIN, 12));
            detailLabel.setForeground(UiKit.MUTED);
            detailLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            bar.setAlignmentX(Component.LEFT_ALIGNMENT);
            center.add(titleLabel);
            center.add(Box.createVerticalStrut(3));
            center.add(detailLabel);
            center.add(Box.createVerticalStrut(7));
            center.add(bar);
            add(center, BorderLayout.CENTER);

            JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
            right.setOpaque(false);
            percentLabel.setFont(UiKit.font(Font.BOLD, 13));
            percentLabel.setForeground(UiKit.TEXT);
            percentLabel.setPreferredSize(new Dimension(46, 20));
            percentLabel.setHorizontalAlignment(SwingConstants.RIGHT);
            cancelButton.putClientProperty("glass.skip", Boolean.TRUE);
            retryButton.putClientProperty("glass.skip", Boolean.TRUE);
            openButton.putClientProperty("glass.skip", Boolean.TRUE);
            cancelButton.setMargin(new Insets(3, 10, 3, 10));
            retryButton.setMargin(new Insets(3, 10, 3, 10));
            openButton.setMargin(new Insets(3, 10, 3, 10));
            cancelButton.addActionListener(event -> DownloadManager.cancel(task));
            retryButton.addActionListener(event -> DownloadManager.retry(task));
            openButton.addActionListener(event -> {
                File target = task.target;
                if (target == null) return;
                File folder = target.isDirectory() ? target : target.getAbsoluteFile().getParentFile();
                try { Desktop.getDesktop().open(folder); }
                catch (Exception ex) {
                    JOptionPane.showMessageDialog(DownloadView.this, "无法打开目录: " + ex.getMessage());
                }
            });
            right.add(percentLabel);
            right.add(cancelButton);
            right.add(retryButton);
            right.add(openButton);
            add(right, BorderLayout.EAST);
            update(task);
        }

        void update(DownloadManager.Task task) {
            int percent = task.percent();
            bar.setValue(percent, task.status());
            percentLabel.setText(task.status() == DownloadManager.Status.DONE ? "100%"
                : task.status() == DownloadManager.Status.FAILED ? "失败"
                : task.status() == DownloadManager.Status.CANCELLED ? "已停止"
                : percent + "%");
            percentLabel.setForeground(task.status() == DownloadManager.Status.FAILED
                ? new Color(0xB4432F) : UiKit.TEXT);

            String detail = task.detail();
            if (task.status() == DownloadManager.Status.RUNNING && task.speed() > 0) {
                detail = LauncherAPI.formatSize(task.done()) + " / "
                    + (task.total() > 0 ? LauncherAPI.formatSize(task.total()) : "?")
                    + "  ·  " + LauncherAPI.formatSize(task.speed()) + "/s";
                long eta = task.etaSeconds();
                if (eta > 0) detail += "  ·  剩余 " + (eta >= 60 ? (eta / 60 + " 分 " + eta % 60 + " 秒") : (eta + " 秒"));
                if (!task.detail().isEmpty()) detail += "  ·  " + task.detail();
            }
            detailLabel.setText(detail);

            cancelButton.setVisible(!task.isFinished());
            cancelButton.setEnabled(!task.isFinished() && !task.isCancelRequested());
            retryButton.setVisible(task.isFinished()
                && (task.status() == DownloadManager.Status.FAILED || task.status() == DownloadManager.Status.CANCELLED));
            openButton.setVisible(task.status() == DownloadManager.Status.DONE && task.target != null);
            revalidate();
        }
    }

    private static int iconType(String category) {
        if ("版本".equals(category)) return MinimalLauncher.LauncherIcon.VERSION;
        if ("模组".equals(category) || "资源".equals(category)) return MinimalLauncher.LauncherIcon.MODS;
        if ("迁移".equals(category)) return MinimalLauncher.LauncherIcon.REFRESH;
        return MinimalLauncher.LauncherIcon.DOWNLOAD;
    }

    /** 细长圆角进度条，按状态变色。 */
    private static final class SlimBar extends JComponent {
        private int value;
        private DownloadManager.Status status = DownloadManager.Status.QUEUED;

        SlimBar() { setPreferredSize(new Dimension(10, 6)); setMaximumSize(new Dimension(Integer.MAX_VALUE, 6)); }

        void setValue(int value, DownloadManager.Status status) {
            this.value = Math.max(0, Math.min(100, value));
            this.status = status;
            repaint();
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) { g2.dispose(); return; }
            g2.setColor(new Color(0, 0, 0, 26));
            g2.fillRoundRect(0, 0, w, h, h, h);
            Color fill = status == DownloadManager.Status.FAILED ? new Color(0xC0563F)
                : status == DownloadManager.Status.DONE ? UiKit.mix(UiKit.ACCENT, Color.BLACK, 0.1f)
                : UiKit.ACCENT;
            int fillWidth = status == DownloadManager.Status.RUNNING && value == 0 ? w / 8 : Math.max(h, w * value / 100);
            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Float(0, 0, Math.min(w, fillWidth), h, h, h));
            g2.dispose();
        }
    }
}


