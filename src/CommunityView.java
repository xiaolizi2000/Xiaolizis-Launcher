import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;

/**
 * 「社区」页：游玩档案 + 服务器实时状态（MOTD ping）+ 一键进服 + 最近截图。
 *
 * <p>这三块都是主流启动器里少见的组合：把“我在这个启动器里玩了多少、常去的服活不活、
 * 上次的截图在哪”放在同一个页面，减少玩家到处翻目录的次数。</p>
 */
public final class CommunityView extends JPanel {

    private final Properties config;
    private final boolean english;
    private final java.util.function.Consumer<String> quickJoin;
    private final Runnable openScreenshots;

    private final JPanel column = new JPanel();
    private final JPanel statsRow = new JPanel(new GridLayout(1, 3, 12, 0));
    private final JPanel serverList = new JPanel();
    private final JPanel shotsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));
    private final JLabel headerLine = new JLabel();
    private final JLabel headerSub = new JLabel();
    private final List<ServerEntry> servers = new ArrayList<>();
    private final ExecutorService pool = Executors.newFixedThreadPool(6, runnable -> {
        Thread thread = new Thread(runnable, "server-ping");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean pinging = new AtomicBoolean(false);

    public static final class ServerEntry {
        public final String name;
        public final String address;
        public ServerPinger.Status status;
        ServerEntry(String name, String address) { this.name = name; this.address = address; }
        String line() { return name + "|" + address; }
    }

    public CommunityView(Properties config, boolean english,
            java.util.function.Consumer<String> quickJoin, Runnable openScreenshots) {
        this.config = config;
        this.english = english;
        this.quickJoin = quickJoin;
        this.openScreenshots = openScreenshots;
        setOpaque(false);
        setLayout(new BorderLayout(0, 12));
        setBorder(new EmptyBorder(4, 16, 4, 16));

        add(header(), BorderLayout.NORTH);

        column.setOpaque(false);
        column.setLayout(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 0; gc.weightx = 1; gc.fill = GridBagConstraints.HORIZONTAL;
        gc.insets = new Insets(0, 0, 12, 0);
        gc.gridy = 0; column.add(statsCard(), gc);
        gc.gridy = 1; column.add(serversCard(), gc);
        gc.gridy = 2; column.add(shotsCard(), gc);
        gc.gridy = 3; gc.weighty = 1; gc.fill = GridBagConstraints.BOTH;
        JPanel filler = new JPanel();
        filler.setOpaque(false);
        column.add(filler, gc);

        JScrollPane scroll = new JScrollPane(column);
        scroll.setBorder(null);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(scroll, BorderLayout.CENTER);

        loadServers();
        refreshStats();
        rebuildServers();
        loadShots();
        pingAll();
    }

    @Override public void removeNotify() {
        super.removeNotify();
        pool.shutdownNow();
    }

    // ---------------- 头部 ----------------

    private JPanel header() {
        UiKit.GlassPanel panel = new UiKit.GlassPanel(new BorderLayout(12, 0));
        panel.setGlass(Color.WHITE, 190);
        panel.setArc(22);
        panel.setBorder(new EmptyBorder(14, 18, 14, 18));

        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(english ? "Community" : "社区");
        title.setFont(UiKit.font(Font.BOLD, 18));
        title.setForeground(UiKit.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerLine.setFont(UiKit.font(Font.BOLD, 13));
        headerLine.setForeground(UiKit.ACCENT);
        headerLine.setAlignmentX(Component.LEFT_ALIGNMENT);
        headerSub.setFont(UiKit.font(Font.PLAIN, 12));
        headerSub.setForeground(UiKit.MUTED);
        headerSub.setAlignmentX(Component.LEFT_ALIGNMENT);
        text.add(title);
        text.add(Box.createVerticalStrut(4));
        text.add(headerLine);
        text.add(Box.createVerticalStrut(2));
        text.add(headerSub);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        actions.setOpaque(false);
        JButton refresh = UiKit.secondary(english ? "Refresh" : "刷新状态");
        refresh.putClientProperty("glass.skip", Boolean.TRUE);
        refresh.addActionListener(event -> {
            refreshStats();
            pingAll();
        });
        actions.add(refresh);
        panel.add(text, BorderLayout.CENTER);
        panel.add(actions, BorderLayout.EAST);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 110));
        return panel;
    }

    // ---------------- 游玩档案 ----------------

    private JPanel statsCard() {
        UiKit.GlassPanel card = new UiKit.GlassPanel(new BorderLayout(0, 10));
        card.setGlass(Color.WHITE, 186);
        card.setArc(22);
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel head = new JPanel();
        head.setOpaque(false);
        head.setLayout(new BoxLayout(head, BoxLayout.X_AXIS));
        JLabel title = new JLabel(english ? "Play record" : "游玩档案");
        title.setFont(UiKit.font(Font.BOLD, 14));
        title.setForeground(UiKit.TEXT);
        JLabel tip = new JLabel(english ? "  local only" : "  仅保存在本机");
        tip.setFont(UiKit.font(Font.PLAIN, 11));
        tip.setForeground(UiKit.MUTED);
        head.add(title);
        head.add(tip);
        head.add(Box.createHorizontalGlue());

        statsRow.setOpaque(false);
        statsRow.setPreferredSize(new Dimension(0, 58));
        card.add(head, BorderLayout.NORTH);
        card.add(statsRow, BorderLayout.CENTER);
        return card;
    }

    private void refreshStats() {
        statsRow.removeAll();
        long total = PlayStats.totalMillis();
        int streak = PlayStats.streak();
        int best = PlayStats.bestStreak();
        int launches = PlayStats.launches();

        statsRow.add(statBox(english ? "Total play time" : "累计游戏时长",
            total <= 0 ? (english ? "Not yet" : "还没开始") : PlayStats.human(total),
            english ? "counted since first launch" : "从第一次启动开始累计"));
        statsRow.add(statBox(english ? "Launch streak" : "连续启动",
            streak <= 0 ? (english ? "0 day" : "0 天") : (english ? streak + " day(s)" : streak + " 天"),
            (english ? "best " : "最长 ") + Math.max(best, streak) + (english ? " day(s)" : " 天")));
        statsRow.add(statBox(english ? "Launches" : "启动次数",
            String.valueOf(launches),
            (english ? "today " : "今天 ") + PlayStats.todayLaunches() + (english ? "" : " 次")));
        statsRow.revalidate();
        statsRow.repaint();

        headerLine.setText((english ? "Played " : "已陪伴 ") + PlayStats.human(total)
            + (english ? " · streak " : " · 连续 ") + streak + (english ? " day(s)" : " 天"));
        headerSub.setText(english
            ? "Server status is sampled live by the launcher, no login needed."
            : "服务器状态由启动器实时握手探测，不需要登录。");
    }

    private JPanel statBox(String label, String value, String sub) {
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        JLabel caption = new JLabel(label);
        caption.setFont(UiKit.font(Font.PLAIN, 11));
        caption.setForeground(UiKit.MUTED);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel big = new JLabel(value);
        big.setFont(UiKit.font(Font.BOLD, 19));
        big.setForeground(UiKit.ACCENT);
        big.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel note = new JLabel(sub);
        note.setFont(UiKit.font(Font.PLAIN, 11));
        note.setForeground(UiKit.MUTED);
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.add(caption);
        box.add(Box.createVerticalStrut(3));
        box.add(big);
        box.add(Box.createVerticalStrut(2));
        box.add(note);
        return box;
    }

    // ---------------- 服务器 ----------------

    private JPanel serversCard() {
        UiKit.GlassPanel card = new UiKit.GlassPanel(new BorderLayout(0, 8));
        card.setGlass(Color.WHITE, 186);
        card.setArc(22);
        card.setBorder(new EmptyBorder(14, 16, 12, 16));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(english ? "Servers" : "服务器");
        title.setFont(UiKit.font(Font.BOLD, 14));
        title.setForeground(UiKit.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel tip = new JLabel(english
            ? "One click writes the address into this launch, no more typing"
            : "点「进入」直接把地址带进本次启动，不用再手动输入");
        tip.setFont(UiKit.font(Font.PLAIN, 11));
        tip.setForeground(UiKit.MUTED);
        tip.setAlignmentX(Component.LEFT_ALIGNMENT);
        titles.add(title);
        titles.add(tip);
        JButton add = UiKit.secondary(english ? "Add" : "添加服务器");
        add.putClientProperty("glass.skip", Boolean.TRUE);
        add.addActionListener(event -> addServer());
        head.add(titles, BorderLayout.CENTER);
        head.add(add, BorderLayout.EAST);

        serverList.setOpaque(false);
        serverList.setLayout(new BoxLayout(serverList, BoxLayout.Y_AXIS));

        card.add(head, BorderLayout.NORTH);
        card.add(serverList, BorderLayout.CENTER);
        return card;
    }

    private void rebuildServers() {
        serverList.removeAll();
        if (servers.isEmpty()) {
            JLabel empty = new JLabel(english
                ? "No server yet. Add one to see its live status."
                : "还没有服务器，添加一个就能看到实时状态。");
            empty.setFont(UiKit.font(Font.PLAIN, 12));
            empty.setForeground(UiKit.MUTED);
            empty.setBorder(new EmptyBorder(6, 0, 6, 0));
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            serverList.add(empty);
        }
        for (ServerEntry entry : servers) serverList.add(serverRow(entry));
        serverList.revalidate();
        serverList.repaint();
    }

    private JPanel serverRow(ServerEntry entry) {
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setOpaque(false);
        row.setBorder(new EmptyBorder(8, 0, 8, 0));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 68));
        row.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel dot = new JLabel(new StatusDot(entry.status == null ? null : entry.status.online));
        dot.setPreferredSize(new Dimension(18, 18));
        row.add(dot, BorderLayout.WEST);

        JPanel center = new JPanel();
        center.setOpaque(false);
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        JLabel name = new JLabel(entry.name);
        name.setFont(UiKit.font(Font.BOLD, 13));
        name.setForeground(UiKit.TEXT);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        String detail;
        if (entry.status == null) detail = english ? "checking..." : "探测中…";
        else if (!entry.status.online) detail = (english ? "offline · " : "离线 · ") + entry.address;
        else {
            String motd = entry.status.motd.replace('\n', ' ');
            if (motd.length() > 30) motd = motd.substring(0, 30) + "…";
            detail = entry.status.onlinePlayers + " / " + entry.status.maxPlayers
                + (english ? " online · " : " 人在线 · ") + entry.status.latency + " ms";
            if (!motd.isEmpty()) detail += "  ·  " + motd;
        }
        JLabel info = new JLabel(detail);
        info.setFont(UiKit.font(Font.PLAIN, 11));
        info.setForeground(UiKit.MUTED);
        info.setAlignmentX(Component.LEFT_ALIGNMENT);
        center.add(name);
        center.add(Box.createVerticalStrut(2));
        center.add(info);
        row.add(center, BorderLayout.CENTER);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        right.setOpaque(false);
        JButton join = UiKit.secondary(english ? "Join" : "进入");
        join.putClientProperty("glass.skip", Boolean.TRUE);
        join.addActionListener(event -> {
            if (quickJoin != null) quickJoin.accept(entry.address);
        });
        JButton remove = UiKit.secondary(english ? "Remove" : "移除");
        remove.putClientProperty("glass.skip", Boolean.TRUE);
        remove.addActionListener(event -> {
            servers.remove(entry);
            saveServers();
            rebuildServers();
        });
        right.add(join);
        right.add(remove);
        row.add(right, BorderLayout.EAST);
        return row;
    }

    private void addServer() {
        JTextField nameField = new JTextField(english ? "My server" : "我的服务器", 18);
        JTextField addressField = new JTextField("mc.hypixel.net", 18);
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));
        form.add(new JLabel(english ? "Name" : "名称"));
        form.add(nameField);
        form.add(Box.createVerticalStrut(6));
        form.add(new JLabel(english ? "Address (host or host:port)" : "地址（域名或 域名:端口）"));
        form.add(addressField);
        int result = JOptionPane.showConfirmDialog(this, form,
            english ? "Add server" : "添加服务器", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;
        String address = addressField.getText().trim();
        if (address.isEmpty()) return;
        String name = nameField.getText().trim();
        if (name.isEmpty()) name = address;
        ServerEntry entry = new ServerEntry(name, address);
        servers.add(entry);
        saveServers();
        rebuildServers();
        pingOne(entry);
    }

    private void pingAll() {
        if (pinging.getAndSet(true)) return;
        List<ServerEntry> snapshot = new ArrayList<>(servers);
        for (ServerEntry entry : snapshot) entry.status = null;
        rebuildServers();
        if (snapshot.isEmpty()) { pinging.set(false); return; }
        new Thread(() -> {
            int index = 0;
            for (ServerEntry entry : snapshot) {
                final int slot = index++;
                pool.submit(() -> {
                    ServerPinger.Status status = ServerPinger.ping(entry.address, 3500);
                    entry.status = status;
                    SwingUtilities.invokeLater(() -> {
                        if (slot >= 0) rebuildServers();
                    });
                });
            }
            pinging.set(false);
        }, "server-ping-dispatch").start();
    }

    private void pingOne(ServerEntry entry) {
        pool.submit(() -> {
            entry.status = ServerPinger.ping(entry.address, 3500);
            SwingUtilities.invokeLater(this::rebuildServers);
        });
    }

    private File serverFile() {
        return new File(System.getProperty("user.home"), ".xiaolizi" + File.separator + "servers.txt");
    }

    private void loadServers() {
        servers.clear();
        File file = serverFile();
        if (!file.isFile()) {
            // 首次进入给一个示例，避免空页
            servers.add(new ServerEntry("Hypixel", "mc.hypixel.net"));
            saveServers();
            return;
        }
        try {
            for (String line : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                int split = trimmed.indexOf('|');
                if (split <= 0) continue;
                servers.add(new ServerEntry(trimmed.substring(0, split), trimmed.substring(split + 1)));
            }
        } catch (IOException ignored) {}
    }

    private void saveServers() {
        File file = serverFile();
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) parent.mkdirs();
        StringBuilder builder = new StringBuilder();
        for (ServerEntry entry : servers) builder.append(entry.line()).append(System.lineSeparator());
        try {
            Files.write(file.toPath(), builder.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {}
    }

    // ---------------- 截图 ----------------

    private JPanel shotsCard() {
        UiKit.GlassPanel card = new UiKit.GlassPanel(new BorderLayout(0, 8));
        card.setGlass(Color.WHITE, 186);
        card.setArc(22);
        card.setBorder(new EmptyBorder(14, 16, 14, 16));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(english ? "Recent screenshots" : "最近截图");
        title.setFont(UiKit.font(Font.BOLD, 14));
        title.setForeground(UiKit.TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel tip = new JLabel(english
            ? "Read from this version's screenshots folder"
            : "自动读取当前游戏目录的 screenshots 文件夹");
        tip.setFont(UiKit.font(Font.PLAIN, 11));
        tip.setForeground(UiKit.MUTED);
        tip.setAlignmentX(Component.LEFT_ALIGNMENT);
        titles.add(title);
        titles.add(tip);

        JButton open = UiKit.secondary(english ? "Open folder" : "打开文件夹");
        open.putClientProperty("glass.skip", Boolean.TRUE);
        open.addActionListener(event -> { if (openScreenshots != null) openScreenshots.run(); });
        head.add(titles, BorderLayout.CENTER);
        head.add(open, BorderLayout.EAST);

        shotsRow.setOpaque(false);
        card.add(head, BorderLayout.NORTH);
        card.add(shotsRow, BorderLayout.CENTER);
        return card;
    }

    private void loadShots() {
        shotsRow.removeAll();
        File dir = new File(LauncherAPI.getMinecraftDir(config), "screenshots");
        File[] files = dir.listFiles((parent, name) -> {
            String lower = name.toLowerCase();
            return lower.endsWith(".png") || lower.endsWith(".jpg");
        });
        if (files == null || files.length == 0) {
            JLabel empty = new JLabel(english
                ? "No screenshot yet — press F2 in game."
                : "还没有截图，游戏里按 F2 就能拍。");
            empty.setFont(UiKit.font(Font.PLAIN, 12));
            empty.setForeground(UiKit.MUTED);
            shotsRow.add(empty);
            shotsRow.revalidate();
            shotsRow.repaint();
            return;
        }
        List<File> sorted = new ArrayList<>(List.of(files));
        sorted.sort(Comparator.comparingLong(File::lastModified).reversed());
        List<File> picked = sorted.subList(0, Math.min(6, sorted.size()));
        for (File file : picked) {
            ShotThumb thumb = new ShotThumb(file);
            shotsRow.add(thumb);
        }
        shotsRow.revalidate();
        shotsRow.repaint();
        new Thread(() -> {
            for (Component component : shotsRow.getComponents()) {
                if (component instanceof ShotThumb) ((ShotThumb) component).load();
            }
        }, "shot-thumbs").start();
    }

    /** 160×90 缩略图，点击用系统看图工具打开。 */
    private final class ShotThumb extends JPanel {
        private static final int W = 136, H = 77;
        private final File file;
        private BufferedImage image;

        ShotThumb(File file) {
            this.file = file;
            setOpaque(false);
            setPreferredSize(new Dimension(W, H));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText(file.getName());
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent event) {
                    try {
                        if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(file);
                    } catch (Exception ignored) {}
                }
            });
        }

        void load() {
            try {
                BufferedImage source = ImageIO.read(file);
                if (source == null) return;
                BufferedImage scaled = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
                Graphics2D g2 = scaled.createGraphics();
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                double scale = Math.max(W / (double) source.getWidth(), H / (double) source.getHeight());
                int w = (int) Math.round(source.getWidth() * scale);
                int h = (int) Math.round(source.getHeight() * scale);
                g2.drawImage(source, (W - w) / 2, (H - h) / 2, w, h, null);
                g2.dispose();
                image = scaled;
                SwingUtilities.invokeLater(this::repaint);
            } catch (Exception ignored) {}
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.clip(new java.awt.geom.RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 14, 14));
            if (image != null) {
                g2.drawImage(image, 0, 0, getWidth(), getHeight(), null);
            } else {
                g2.setColor(new Color(0, 0, 0, 26));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
            }
            g2.dispose();
        }
    }

    /** 服务器在线状态小圆点。 */
    private static final class StatusDot implements Icon {
        private final Boolean online;
        StatusDot(Boolean online) { this.online = online; }
        @Override public int getIconWidth() { return 10; }
        @Override public int getIconHeight() { return 10; }
        @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color color = online == null ? new Color(0xB8C2BB)
                : (online ? new Color(0x2FC46A) : new Color(0xD45A5A));
            g2.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 60));
            g2.fillOval(x - 3, y - 3, 16, 16);
            g2.setColor(color);
            g2.fillOval(x, y, 10, 10);
            g2.dispose();
        }
    }
}
