import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;

/**
 * 主窗口内的设置页（不再是独立弹窗）。
 * 视觉走 UiKit 的毛玻璃卡片：分区卡片 + 圆角输入框 + 主按钮保存。
 */
class SettingsView extends JPanel {

    private final Properties config;
    private final boolean english;
    private final Runnable onSaved;
    private final Window owner;

    private final JTextField gameDirField = new JTextField();
    private final JTextField cacheDirField = new JTextField();
    private final JTextField memoryField = new JTextField();
    private final JComboBox<String> javaCombo = new JComboBox<>();
    private final JComboBox<String> threadCombo = new JComboBox<>(new String[]{"8", "16", "32", "64"});
    private final JComboBox<String> languageCombo = new JComboBox<>(new String[]{"简体中文", "English"});
    private final JComboBox<String> backgroundCombo = new JComboBox<>();
    private final JCheckBox exportGameLogsCheck = new JCheckBox();
    private final JCheckBox internalBrowserCheck = new JCheckBox();
    private final JComboBox<String> welcomeCombo = new JComboBox<>();
    /** 欢迎界面三种模式 → launcher.properties 里的 welcomeMode 值。 */
    private static final String[] WELCOME_MODES = {"once", "always", "off"};
    private final JTextArea envArea = new JTextArea(4, 30);
    private final JLabel terracottaStatus = new JLabel(" ");
    private final JProgressBar terracottaProgress = new JProgressBar(0, 100);
    private final JLabel savedHint = new JLabel(" ");
    private final JCheckBox perfJvmCheck = new JCheckBox();
    private final JCheckBox perfPreTouchCheck = new JCheckBox();
    private final JTextArea perfArea = new JTextArea(6, 40);
    private final JLabel perfHint = new JLabel(" ");
    private final JCheckBox musicEnabledCheck = new JCheckBox();
    private final JSlider musicVolumeSlider = new JSlider(0, 100, 70);
    private final JLabel musicVolumeLabel = new JLabel("70%");
    private final JTextField musicFolderField = new JTextField();
    private final JComboBox<String> musicCardSecondsCombo = new JComboBox<>(new String[]{"5", "8", "10", "12", "20", "0"});
    private final JComboBox<String> musicCardAnimCombo = new JComboBox<>(new String[]{"0.6", "0.9", "1.2", "1.6", "2.2", "3.0"});
    private final JCheckBox musicFlatCheck = new JCheckBox();
    private final JCheckBox musicDuckCheck = new JCheckBox();
    private final JCheckBox musicCaptionCheck = new JCheckBox();
    private final JLabel musicSyncHint = new JLabel(" ");

    SettingsView(Properties config, boolean english, Window owner, Runnable onSaved) {
        super(new BorderLayout(0, 12));
        this.config = config;
        this.english = english;
        this.owner = owner;
        this.onSaved = onSaved;
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(4, 16, 4, 16));

        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        boolean slow = "1".equals(System.getProperty("splashStats"));
        long mark = System.currentTimeMillis();
        stack.add(sectionHeader());
        stack.add(Box.createVerticalStrut(12));
        if (slow) { System.out.println("[settings] header=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }
        stack.add(basicSection());
        stack.add(Box.createVerticalStrut(12));
        if (slow) { System.out.println("[settings] basic=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }
        stack.add(appearanceSection());
        stack.add(Box.createVerticalStrut(12));
        if (slow) { System.out.println("[settings] appearance=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }
        stack.add(javaSection());
        stack.add(Box.createVerticalStrut(12));
        if (slow) { System.out.println("[settings] java=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }
        stack.add(perfSection());
        stack.add(Box.createVerticalStrut(12));
        if (slow) { System.out.println("[settings] perf=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }
        stack.add(musicSection());
        stack.add(Box.createVerticalStrut(12));
        if (slow) { System.out.println("[settings] music=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }
        stack.add(advancedSection());
        stack.add(Box.createVerticalStrut(12));
        if (slow) { System.out.println("[settings] advanced=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }
        stack.add(terracottaSection());
        stack.add(Box.createVerticalGlue());
        if (slow) { System.out.println("[settings] terracotta=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }

        JScrollPane scroll = new JScrollPane(stack);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.getVerticalScrollBar().setOpaque(false);
        add(scroll, BorderLayout.CENTER);
        reload();
        if (slow) { System.out.println("[settings] reload=" + (System.currentTimeMillis() - mark)); }
    }

    /** 从 config 重新读取所有控件（外部改动后调用）。 */
    void reload() {
        gameDirField.setText(config.getProperty("gameDir", ""));
        cacheDirField.setText(config.getProperty("downloadCacheDir", ""));
        memoryField.setText(config.getProperty("maxMemory", "2G"));
        threadCombo.setSelectedItem(config.getProperty("downloadThreads", "16"));
        if (threadCombo.getSelectedIndex() < 0) threadCombo.setSelectedIndex(1);
        languageCombo.setSelectedIndex("en".equalsIgnoreCase(config.getProperty("language", "zh")) ? 1 : 0);
        exportGameLogsCheck.setSelected(Boolean.parseBoolean(config.getProperty("exportGameLogs", "false")));
        internalBrowserCheck.setSelected(Boolean.parseBoolean(config.getProperty("internalBrowserEnabled", "false")));
        welcomeCombo.setModel(new DefaultComboBoxModel<>(english
            ? new String[]{"Only on first launch", "Always open", "Never"}
            : new String[]{"仅此一次", "始终打开", "关闭"}));
        String welcomeMode = config.getProperty("welcomeMode", "once");
        int welcomeIndex = 0;
        for (int i = 0; i < WELCOME_MODES.length; i++) {
            if (WELCOME_MODES[i].equalsIgnoreCase(welcomeMode)) { welcomeIndex = i; break; }
        }
        welcomeCombo.setSelectedIndex(welcomeIndex);
        fillEnvArea();
        fillBackgroundChoices();
        scanJavas();
        refreshTerracottaStatus();
        perfJvmCheck.setSelected(Boolean.parseBoolean(config.getProperty("perf.jvm", "true")));
        perfPreTouchCheck.setSelected(Boolean.parseBoolean(config.getProperty("perf.pretouch", "false")));
        reloadMusic();
        refreshPerfText();
        savedHint.setText(" ");
    }

    // ---------------- 分区 ----------------

    /** 外观：主题色、毛玻璃浓度、以及"自定义皮肤"式的即时重开。 */
    private UiKit.GlassPanel appearanceSection() {
        UiKit.GlassPanel panel = card(english ? "Appearance" : "外观与个性化",
            english ? "applies after restart" : "重启界面后生效");
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));

        JLabel themeLabel = new JLabel(english ? "Theme accent" : "主题色");
        themeLabel.setFont(UiKit.font(Font.PLAIN, 12));
        themeLabel.setForeground(UiKit.MUTED);
        themeLabel.setAlignmentX(Component.LEFT_ALIGNMENT);

        String[][] presets = {
            {"多巴胺绿", "1FC97A", "0C8A56"},
            {"草绿", "3F9E5B", "37713C"},
            {"湖蓝", "2F8FD8", "1F5F93"},
            {"暮紫", "7C5CD6", "4B3A87"},
            {"暖橙", "E0803C", "9A5322"},
            {"石墨", "4B5563", "2F3742"},
            {"樱花", "E06B9B", "8E3F63"}
        };
        String accentInit = config.getProperty("theme.accent", "3F9E5B");
        String sidebarInit = config.getProperty("theme.sidebar", "37713C");
        final String[] chosen = {accentInit, sidebarInit};

        JPanel swatches = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        swatches.setOpaque(false);
        swatches.setAlignmentX(Component.LEFT_ALIGNMENT);
        java.util.List<JButton> chips = new java.util.ArrayList<>();
        for (String[] preset : presets) {
            JButton chip = new JButton(preset[0]);
            chip.setFont(UiKit.font(Font.PLAIN, 12));
            chip.setForeground(Color.WHITE);
            chip.setBackground(new Color(Integer.parseInt(preset[1], 16)));
            chip.setOpaque(true);
            chip.setContentAreaFilled(true);
            chip.setBorderPainted(false);
            chip.setFocusPainted(false);
            chip.putClientProperty("glass.skip", Boolean.TRUE);
            chip.setPreferredSize(new Dimension(78, 30));
            chip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            chip.addActionListener(e -> {
                chosen[0] = preset[1];
                chosen[1] = preset[2];
                for (JButton other : chips) other.setBorderPainted(false);
                chip.setBorderPainted(true);
                chip.setBorder(BorderFactory.createLineBorder(UiKit.TEXT, 2, true));
                savedHint.setText(english ? "Theme selected, hit Apply to restart" : "已选择主题，点“应用并重启界面”生效");
            });
            chips.add(chip);
            swatches.add(chip);
        }
        JButton custom = UiKit.secondary(english ? "Custom..." : "自定义…");
        custom.putClientProperty("glass.skip", Boolean.TRUE);
        custom.addActionListener(e -> {
            Color picked = JColorChooser.showDialog(this, english ? "Pick accent color" : "选择强调色",
                new Color(Integer.parseInt(chosen[0], 16)));
            if (picked == null) return;
            chosen[0] = String.format("%06X", picked.getRGB() & 0xFFFFFF);
            chosen[1] = String.format("%06X", UiKit.mix(picked, Color.BLACK, 0.35f).getRGB() & 0xFFFFFF);
            for (JButton other : chips) other.setBorderPainted(false);
            savedHint.setText(english ? "Custom color ready, hit Apply" : "已选自定义色，点“应用并重启界面”生效");
        });
        swatches.add(custom);

        JPanel glassRow = new JPanel(new BorderLayout(10, 0));
        glassRow.setOpaque(false);
        glassRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel glassLabel = new JLabel(english ? "Frosted glass" : "毛玻璃浓度");
        glassLabel.setFont(UiKit.font(Font.PLAIN, 12));
        glassLabel.setForeground(UiKit.MUTED);
        glassLabel.setPreferredSize(new Dimension(96, 20));
        JSlider glass = new JSlider(120, 240, Integer.parseInt(config.getProperty("theme.glassAlpha", "182")));
        glass.setOpaque(false);
        JLabel glassValue = new JLabel(String.valueOf(glass.getValue()));
        glassValue.setFont(UiKit.font(Font.PLAIN, 12));
        glassValue.setForeground(UiKit.TEXT);
        glassValue.setPreferredSize(new Dimension(36, 20));
        glass.addChangeListener(e -> glassValue.setText(String.valueOf(glass.getValue())));
        JPanel glassRight = new JPanel(new BorderLayout(6, 0));
        glassRight.setOpaque(false);
        glassRight.add(glass, BorderLayout.CENTER);
        glassRight.add(glassValue, BorderLayout.EAST);
        glassRow.add(glassLabel, BorderLayout.WEST);
        glassRow.add(glassRight, BorderLayout.CENTER);
        glassRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));

        JPanel applyRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        applyRow.setOpaque(false);
        applyRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton pickBackground = UiKit.secondary(english ? "Custom wallpaper..." : "自定义壁纸…");
        pickBackground.putClientProperty("glass.skip", Boolean.TRUE);
        pickBackground.addActionListener(e -> chooseWallpaper());
        JButton resetBackground = UiKit.secondary(english ? "Random wallpaper" : "换回随机壁纸");
        resetBackground.putClientProperty("glass.skip", Boolean.TRUE);
        resetBackground.addActionListener(e -> {
            config.setProperty("launcherBackground", "random");
            save();
        });
        applyRow.add(pickBackground);
        applyRow.add(resetBackground);
        JButton apply = new JButton(english ? "Apply and restart UI" : "应用并重启界面");
        UiKit.stylePrimary(apply);
        apply.setPreferredSize(new Dimension(180, 34));
        apply.addActionListener(e -> {
            config.setProperty("theme.accent", chosen[0]);
            config.setProperty("theme.sidebar", chosen[1]);
            config.setProperty("theme.glassAlpha", String.valueOf(glass.getValue()));
            LauncherAPI.saveConfig(config);
            Window window = SwingUtilities.getWindowAncestor(this);
            if (window != null) window.dispose();
            MinimalLauncher relaunch = new MinimalLauncher();
            relaunch.setVisible(true);
        });
        applyRow.add(apply);

        box.add(themeLabel);
        box.add(swatches);
        box.add(Box.createVerticalStrut(4));
        box.add(glassRow);
        box.add(applyRow);
        panel.add(box, BorderLayout.CENTER);
        return panel;
    }

    private JPanel sectionHeader() {
        JPanel head = new JPanel(new BorderLayout(12, 0));
        head.setOpaque(false);

        JPanel texts = new JPanel(new BorderLayout());
        texts.setOpaque(false);
        JLabel title = new JLabel(english ? "Settings" : "设置");
        title.setFont(UiKit.font(Font.BOLD, 22));
        title.setForeground(UiKit.TEXT);
        JLabel sub = new JLabel(english
            ? "Everything applies to this launcher; changes are written to launcher.properties."
            : "所有修改都保存在 launcher.properties，保存后立即生效。");
        sub.setFont(UiKit.font(Font.PLAIN, 12));
        sub.setForeground(UiKit.MUTED);
        texts.add(title, BorderLayout.NORTH);
        texts.add(sub, BorderLayout.SOUTH);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        actions.setOpaque(false);
        savedHint.setFont(UiKit.font(Font.PLAIN, 12));
        savedHint.setForeground(UiKit.ACCENT);
        JButton reset = UiKit.secondary(english ? "Discard" : "放弃修改");
        reset.putClientProperty("glass.skip", Boolean.TRUE);
        reset.addActionListener(e -> reload());
        JButton save = new JButton(english ? "Save" : "保存设置");
        UiKit.stylePrimary(save);
        save.setPreferredSize(new Dimension(140, 40));
        save.addActionListener(e -> save());
        actions.add(savedHint);
        actions.add(reset);
        actions.add(save);

        head.add(texts, BorderLayout.CENTER);
        head.add(actions, BorderLayout.EAST);
        head.setAlignmentX(Component.LEFT_ALIGNMENT);
        head.setMaximumSize(new Dimension(Integer.MAX_VALUE, 60));
        return head;
    }

    private UiKit.GlassPanel card(String title, String subtitle) {
        UiKit.GlassPanel panel = new UiKit.GlassPanel(new BorderLayout(0, 10));
        panel.setGlass(Color.WHITE, UiKit.GLASS_ALPHA);
        panel.setArc(20);
        panel.setBorder(BorderFactory.createEmptyBorder(14, 18, 16, 18));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        JLabel name = new JLabel(title);
        name.setFont(UiKit.font(Font.BOLD, 14));
        name.setForeground(UiKit.TEXT);
        head.add(name, BorderLayout.WEST);
        if (subtitle != null && !subtitle.isEmpty()) {
            JLabel hint = new JLabel(subtitle);
            hint.setFont(UiKit.font(Font.PLAIN, 11));
            hint.setForeground(UiKit.MUTED);
            head.add(hint, BorderLayout.EAST);
        }
        panel.add(head, BorderLayout.NORTH);
        return panel;
    }

    private JPanel grid() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setOpaque(false);
        return panel;
    }

    private int row(JPanel grid, int y, String label, JComponent control) {
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 0; gc.gridy = y;
        gc.anchor = GridBagConstraints.WEST;
        gc.insets = new Insets(4, 0, 4, 12);
        JLabel tag = new JLabel(label);
        tag.setFont(UiKit.font(Font.PLAIN, 12));
        tag.setForeground(UiKit.MUTED);
        tag.setPreferredSize(new Dimension(96, 20));
        grid.add(tag, gc);

        gc.gridx = 1; gc.weightx = 1; gc.fill = GridBagConstraints.HORIZONTAL;
        gc.insets = new Insets(4, 0, 4, 0);
        grid.add(control, gc);
        return y + 1;
    }

    private JTextField input(JTextField field) {
        field.setFont(UiKit.font(Font.PLAIN, 13));
        field.setForeground(UiKit.TEXT);
        field.setBackground(new Color(255, 255, 255, 232));
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0xCB, 0xD5, 0xCD), 1, true),
            BorderFactory.createEmptyBorder(5, 9, 5, 9)));
        field.putClientProperty("JComponent.roundRect", Boolean.TRUE);
        field.putClientProperty("JTextField.padding", new Insets(4, 8, 4, 8));
        return field;
    }

    private JComboBox<String> combo(JComboBox<String> box) {
        box.setFont(UiKit.font(Font.PLAIN, 13));
        box.setForeground(UiKit.TEXT);
        box.setBackground(new Color(255, 255, 255, 232));
        box.putClientProperty("JComponent.roundRect", Boolean.TRUE);
        return box;
    }

    private JCheckBox check(JCheckBox box, String text) {
        box.setText(text);
        box.setFont(UiKit.font(Font.PLAIN, 13));
        box.setForeground(UiKit.TEXT);
        box.setOpaque(false);
        box.setFocusPainted(false);
        return box;
    }

    // ---------------- 各分区 ----------------

    private JPanel basicSection() {
        UiKit.GlassPanel panel = card(english ? "Basics" : "基础设置", null);
        JPanel grid = grid();
        int y = 0;

        JPanel dirRow = new JPanel(new BorderLayout(8, 0));
        dirRow.setOpaque(false);
        dirRow.add(input(gameDirField), BorderLayout.CENTER);
        JButton browse = UiKit.secondary(english ? "Browse" : "浏览");
        browse.putClientProperty("glass.skip", Boolean.TRUE);
        browse.addActionListener(e -> chooseDir(gameDirField));
        dirRow.add(browse, BorderLayout.EAST);
        y = row(grid, y, english ? "Game folder" : "游戏目录", dirRow);

        y = row(grid, y, english ? "Max memory" : "最大内存", input(memoryField));
        y = row(grid, y, english ? "Download threads" : "下载线程", combo(threadCombo));
        y = row(grid, y, english ? "Background" : "启动器背景", combo(backgroundCombo));
        y = row(grid, y, english ? "Language" : "界面语言", combo(languageCombo));

        JPanel toggles = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        toggles.setOpaque(false);
        toggles.add(check(exportGameLogsCheck, english ? "Export game log after exit" : "游戏结束后自动导出日志"));
        toggles.add(Box.createHorizontalStrut(18));
        toggles.add(check(internalBrowserCheck, english ? "Enable embedded browser" : "启用内置现代浏览器"));
        y = row(grid, y, "", toggles);

        JPanel welcomeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        welcomeRow.setOpaque(false);
        welcomeRow.add(combo(welcomeCombo));
        JLabel welcomeHint = new JLabel(english
            ? "welcome.html opens in the built-in browser"
            : "首次启动用内置浏览器打开欢迎页 res/welcome.html");
        welcomeHint.setFont(UiKit.font(Font.PLAIN, 11));
        welcomeHint.setForeground(UiKit.MUTED);
        welcomeRow.add(welcomeHint);
        y = row(grid, y, english ? "Welcome screen" : "欢迎界面", welcomeRow);

        panel.add(grid, BorderLayout.CENTER);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        return panel;
    }

    private JPanel javaSection() {
        UiKit.GlassPanel panel = card(english ? "Java runtime" : "Java 运行环境",
            english ? "auto-detected" : "自动识别");
        JPanel grid = grid();
        JPanel javaRow = new JPanel(new BorderLayout(8, 0));
        javaRow.setOpaque(false);
        javaRow.add(combo(javaCombo), BorderLayout.CENTER);
        JButton rescan = UiKit.secondary(english ? "Rescan" : "重新扫描");
        rescan.putClientProperty("glass.skip", Boolean.TRUE);
        rescan.addActionListener(e -> {
            UiKit.SpinnerIcon spinner = new UiKit.SpinnerIcon(rescan, 15, UiKit.ACCENT);
            rescan.setIcon(spinner);
            rescan.setIconTextGap(6);
            rescan.setHorizontalTextPosition(SwingConstants.RIGHT);
            rescan.setText(english ? "Scanning..." : "扫描中…");
            javax.swing.Timer timer = new javax.swing.Timer(520, event -> {
                ((javax.swing.Timer) event.getSource()).stop();
                scanJavas();
                spinner.stop();
                rescan.setIcon(null);
                rescan.setText(english ? "Rescan" : "重新扫描");
            });
            timer.setRepeats(false);
            timer.start();
        });
        javaRow.add(rescan, BorderLayout.EAST);
        int y = row(grid, y0(), english ? "Java" : "选择 Java", javaRow);

        JPanel getRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        getRow.setOpaque(false);
        JButton get17 = UiKit.secondary(english ? "Get Java 17" : "一键下载 Java 17");
        JButton get21 = UiKit.secondary(english ? "Get Java 21" : "一键下载 Java 21");
        get17.putClientProperty("glass.skip", Boolean.TRUE);
        get21.putClientProperty("glass.skip", Boolean.TRUE);
        JLabel installHint = new JLabel(english ? "OpenJDK · Huawei Cloud mirror" : "官方 OpenJDK · 华为云镜像，通常 20~30 秒");
        installHint.setFont(UiKit.font(Font.PLAIN, 11));
        installHint.setForeground(UiKit.MUTED);
        get17.addActionListener(e -> installJava(17, installHint));
        get21.addActionListener(e -> installJava(21, installHint));
        getRow.add(get17);
        getRow.add(get21);
        getRow.add(installHint);
        y = row(grid, y, english ? "One-click install" : "一键安装", getRow);

        JLabel hint = new JLabel(english
            ? "1.20.5+ needs Java 21 · 1.18–1.20.4 needs Java 17 · 1.16.5 and below need Java 8"
            : "提示：1.20.5+ 需要 Java 21，1.18~1.20.4 需要 Java 17，1.16.5 及以下需要 Java 8");
        hint.setFont(UiKit.font(Font.PLAIN, 11));
        hint.setForeground(UiKit.MUTED);
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 1; gc.gridy = y; gc.anchor = GridBagConstraints.WEST;
        grid.add(hint, gc);

        panel.add(grid, BorderLayout.CENTER);
        return panel;
    }

    private int y0() { return 0; }

    // ---------------- 性能优化 ----------------

    /** 原版游戏的性能调优：JVM 参数 + options.txt，不要求装任何模组。 */
    private JPanel perfSection() {
        UiKit.GlassPanel panel = card(english ? "Performance (vanilla)" : "性能优化（原版）",
                english ? "JVM flags + options.txt · reversible" : "只改启动参数与画面设置 · 可一键还原");

        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));

        JLabel hw = new JLabel(PerfTuner.hardwareSummary(english));
        hw.setFont(UiKit.font(Font.PLAIN, 12));
        hw.setForeground(UiKit.TEXT);
        hw.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(hw);
        body.add(Box.createVerticalStrut(8));

        JPanel memRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        memRow.setOpaque(false);
        JLabel memHint = new JLabel(english
                ? "Heap too small stutters, too big makes GC pauses longer."
                : "内存太小会卡顿，太大会让 GC 停顿更长。");
        memHint.setFont(UiKit.font(Font.PLAIN, 11));
        memHint.setForeground(UiKit.MUTED);
        memRow.add(memHint);
        JButton useRec = UiKit.secondary(english ? "Use " + PerfTuner.recommendMemory() : "用 " + PerfTuner.recommendMemory());
        useRec.putClientProperty("glass.skip", Boolean.TRUE);
        useRec.addActionListener(e -> {
            memoryField.setText(PerfTuner.recommendMemory());
            perfHint.setForeground(UiKit.ACCENT);
            perfHint.setText(english ? "Heap set to " + PerfTuner.recommendMemory() + " (remember to save)" : "已填成 " + PerfTuner.recommendMemory() + "（记得点保存）");
        });
        memRow.add(useRec);
        memRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(memRow);
        body.add(Box.createVerticalStrut(10));

        JLabel profileLabel = new JLabel(english ? "Graphics profile" : "画面档位");
        profileLabel.setFont(UiKit.font(Font.BOLD, 12));
        profileLabel.setForeground(UiKit.TEXT);
        profileLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(profileLabel);
        body.add(Box.createVerticalStrut(6));

        JPanel profiles = new JPanel(new GridLayout(1, 3, 8, 0));
        profiles.setOpaque(false);
        profiles.setAlignmentX(Component.LEFT_ALIGNMENT);
        profiles.setMaximumSize(new Dimension(Integer.MAX_VALUE, 58));
        for (String id : PerfTuner.PROFILE_IDS) {
            JButton button = profileButton(id);
            profiles.add(button);
        }
        body.add(profiles);
        body.add(Box.createVerticalStrut(10));

        JPanel jvmRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        jvmRow.setOpaque(false);
        jvmRow.add(check(perfJvmCheck, english ? "JVM tuning (G1)" : "启动参数调优（G1 分代）"));
        jvmRow.add(Box.createHorizontalStrut(16));
        jvmRow.add(check(perfPreTouchCheck, english ? "Pre-touch heap" : "内存预 touch（启动稍慢，进世界更稳）"));
        jvmRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(jvmRow);
        body.add(Box.createVerticalStrut(8));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton oneClick = new JButton(english ? "Optimize now" : "一键优化");
        UiKit.stylePrimary(oneClick);
        oneClick.putClientProperty("glass.skip", Boolean.TRUE);
        oneClick.addActionListener(e -> optimizeAll());
        actions.add(oneClick);
        JButton restore = UiKit.secondary(english ? "Restore options.txt" : "还原画面设置");
        restore.putClientProperty("glass.skip", Boolean.TRUE);
        restore.addActionListener(e -> {
            PerfTuner.Result r = PerfTuner.restore(perfGameDir());
            perfHint.setForeground(r.ok ? UiKit.ACCENT : new Color(0xC0392B));
            perfHint.setText(r.message);
            refreshPerfText();
        });
        actions.add(restore);
        JButton preview = UiKit.secondary(english ? "Show launch flags" : "看启动参数");
        preview.putClientProperty("glass.skip", Boolean.TRUE);
        preview.addActionListener(e -> {
            perfArea.setText(PerfTuner.flagsPreview(currentJavaPath(), memoryField.getText().trim(), perfPreTouchCheck.isSelected()));
            perfArea.setCaretPosition(0);
        });
        actions.add(preview);
        actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(actions);
        body.add(Box.createVerticalStrut(8));

        perfHint.setFont(UiKit.font(Font.PLAIN, 11));
        perfHint.setForeground(UiKit.MUTED);
        perfHint.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(perfHint);
        body.add(Box.createVerticalStrut(6));

        perfArea.setEditable(false);
        perfArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        perfArea.setForeground(UiKit.TEXT);
        perfArea.setBackground(new Color(255, 255, 255, 210));
        perfArea.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        perfArea.setLineWrap(true);
        perfArea.setWrapStyleWord(true);
        JScrollPane scroll = new JScrollPane(perfArea);
        scroll.setBorder(BorderFactory.createLineBorder(new Color(0xCB, 0xD5, 0xCD)));
        scroll.getViewport().setOpaque(false);
        scroll.setOpaque(false);
        scroll.setPreferredSize(new Dimension(0, 104));
        scroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 104));
        scroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(scroll);

        panel.add(body, BorderLayout.CENTER);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        return panel;
    }

    /** 一个档位按钮：上面档名、下面一句话说明，点一下立刻写 options.txt。 */
    private JButton profileButton(String id) {
        JButton button = new JButton("<html><div style='text-align:center'><b>" + PerfTuner.profileName(id, english)
                + "</b><br><span style='font-size:9px'>" + PerfTuner.profileDesc(id, english) + "</span></div></html>");
        button.setFont(UiKit.font(Font.PLAIN, 12));
        button.setForeground(UiKit.TEXT);
        button.setBackground(new Color(255, 255, 255, 232));
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0xCB, 0xD5, 0xCD), 1, true),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        button.putClientProperty("glass.skip", Boolean.TRUE);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> {
            File dir = perfGameDir();
            PerfTuner.Result r = PerfTuner.applyProfile(dir, id);
            if (r.ok) {
                config.setProperty("perf.profile", id);
                // 流畅档顺手把内存拉到建议值，避免"降了画质却没给够内存"这种半吊子优化
                if ("smooth".equals(id)) memoryField.setText(PerfTuner.recommendMemory());
                config.setProperty("maxMemory", memoryField.getText().trim());
                LauncherAPI.saveConfig(config);
            }
            perfHint.setForeground(r.ok ? UiKit.ACCENT : new Color(0xC0392B));
            perfHint.setText(enShort(r.message));
            perfArea.setText(r.report(english));
            perfArea.setCaretPosition(0);
            refreshPerfText(false);
        });
        return button;
    }

    private String enShort(String text) {
        return text == null ? "" : text;
    }

    /**
     * 一键优化：内存给到建议值、打开 JVM 调优、画面走"均衡"档，然后立刻存盘。
     * 只动白名单里的键，且原 options.txt 会先备份，后悔了可以点还原。
     */
    private void optimizeAll() {
        String rec = PerfTuner.recommendMemory();
        memoryField.setText(rec);
        perfJvmCheck.setSelected(true);
        PerfTuner.Result r = PerfTuner.applyProfile(perfGameDir(), "balanced");
        config.setProperty("maxMemory", rec);
        config.setProperty("perf.jvm", "true");
        config.setProperty("perf.profile", "balanced");
        LauncherAPI.saveConfig(config);
        perfHint.setForeground(r.ok ? UiKit.ACCENT : new Color(0xC0392B));
        perfHint.setText(r.ok
                ? (english ? "Done: heap " + rec + " · JVM tuning on · balanced graphics. Restart the game to take effect."
                           : "已优化：内存 " + rec + " · 已开 JVM 调优 · 画质走均衡档。重启游戏后生效。")
                : r.message);
        perfArea.setText(r.report(english));
        perfArea.setCaretPosition(0);
    }

    private File perfGameDir() {
        String g = gameDirField.getText() == null ? "" : gameDirField.getText().trim();
        if (!g.isEmpty()) return new File(g);
        try {
            return LauncherAPI.getMinecraftDir(config);
        } catch (Throwable t) {
            return new File(".");
        }
    }

    private String currentJavaPath() {
        String selected = (String) javaCombo.getSelectedItem();
        if (selected != null && !selected.startsWith("(") && !selected.startsWith("（")) {
            int idx = selected.indexOf("  [");
            return (idx > 0 ? selected.substring(0, idx) : selected).trim();
        }
        try {
            return LauncherAPI.getGameJava(config);
        } catch (Throwable t) {
            return "java";
        }
    }

    /** 诊断文字 + 当前画面设置；quiet=true 时只刷新诊断那一行。 */
    private void refreshPerfText() {
        refreshPerfText(true);
    }

    private void refreshPerfText(boolean withDiagnose) {
        File dir = perfGameDir();
        StringBuilder sb = new StringBuilder();
        sb.append(PerfTuner.diagnose(dir, memoryField.getText().trim(), english)).append('\n');
        sb.append(PerfTuner.inspect(dir, english)).append('\n');
        if (PerfTuner.hasBackup(dir)) {
            sb.append(english ? "Backup exists: options.txt.xl-backup" : "已有备份：options.txt.xl-backup");
        } else {
            sb.append(english ? "No backup yet (will be created on first apply)" : "还没有备份（首次应用时自动创建）");
        }
        String current = perfArea.getText();
        if (!withDiagnose && current != null && !current.trim().isEmpty() && current.contains("→")) {
            return; // 保留"本次改动"的清单，别立刻覆盖掉
        }
        perfArea.setText(sb.toString());
        perfArea.setCaretPosition(0);
    }

    /**
     * 音乐：和游戏内「Xiaolizi 设置」是同一份值。
     * 保存时写进游戏目录的 launcher.properties，模组启动时读它；游戏里改了也会回写到这里。
     */
    private JPanel musicSection() {
        UiKit.GlassPanel panel = card(english ? "Music" : "音乐",
            english ? "shared with the game" : "与游戏里的音乐设置同一份");
        JPanel grid = grid();
        int y = 0;

        JPanel toggleRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        toggleRow.setOpaque(false);
        toggleRow.add(check(musicEnabledCheck, english ? "Play local music in game" : "进游戏播放本地音乐"));
        y = row(grid, y, "", toggleRow);

        JPanel volumeRow = new JPanel(new BorderLayout(8, 0));
        volumeRow.setOpaque(false);
        musicVolumeSlider.setOpaque(false);
        musicVolumeSlider.setMajorTickSpacing(25);
        musicVolumeSlider.setPaintTicks(true);
        musicVolumeSlider.addChangeListener(e -> musicVolumeLabel.setText(musicVolumeSlider.getValue() + "%"));
        musicVolumeLabel.setFont(UiKit.font(Font.PLAIN, 12));
        musicVolumeLabel.setForeground(UiKit.MUTED);
        musicVolumeLabel.setPreferredSize(new Dimension(46, 22));
        volumeRow.add(musicVolumeSlider, BorderLayout.CENTER);
        volumeRow.add(musicVolumeLabel, BorderLayout.EAST);
        y = row(grid, y, english ? "Volume" : "音量", volumeRow);

        JPanel folderRow = new JPanel(new BorderLayout(8, 0));
        folderRow.setOpaque(false);
        folderRow.add(input(musicFolderField), BorderLayout.CENTER);
        JButton browseMusic = UiKit.secondary(english ? "Browse" : "浏览");
        browseMusic.putClientProperty("glass.skip", Boolean.TRUE);
        browseMusic.addActionListener(e -> chooseDir(musicFolderField));
        folderRow.add(browseMusic, BorderLayout.EAST);
        y = row(grid, y, english ? "Music folder" : "音乐文件夹", folderRow);

        JPanel cardRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        cardRow.setOpaque(false);
        cardRow.add(combo(musicCardSecondsCombo));
        JLabel cardTag = new JLabel(english ? "seconds on screen" : "秒（0 = 不自动收起）");
        cardTag.setFont(UiKit.font(Font.PLAIN, 11));
        cardTag.setForeground(UiKit.MUTED);
        cardRow.add(cardTag);
        y = row(grid, y, english ? "Card stays" : "卡片停留", cardRow);

        JPanel animRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        animRow.setOpaque(false);
        animRow.add(combo(musicCardAnimCombo));
        JLabel animTag = new JLabel(english ? "slide / fade in and out" : "滑入与收起时长，越长越慢");
        animTag.setFont(UiKit.font(Font.PLAIN, 11));
        animTag.setForeground(UiKit.MUTED);
        animRow.add(animTag);
        y = row(grid, y, english ? "Card animation" : "卡片动画", animRow);

        JPanel flags = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        flags.setOpaque(false);
        flags.add(check(musicFlatCheck, english ? "Flat bar at the bottom" : "底部扁平播放条"));
        flags.add(Box.createHorizontalStrut(18));
        flags.add(check(musicDuckCheck, english ? "Lower vanilla music" : "放本地音乐时压低原版音乐"));
        y = row(grid, y, "", flags);

        JPanel captionRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        captionRow.setOpaque(false);
        captionRow.add(check(musicCaptionCheck, english ? "Mod subtitles under the title" : "模组隐藏式字幕（歌词随歌名显示）"));
        y = row(grid, y, "", captionRow);

        musicSyncHint.setFont(UiKit.font(Font.PLAIN, 11));
        musicSyncHint.setForeground(UiKit.MUTED);
        y = row(grid, y, "", musicSyncHint);

        panel.add(grid, BorderLayout.CENTER);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        return panel;
    }

    /** 音乐控件从共享文件（游戏目录 launcher.properties）回填，没有就用本地配置的默认值。 */
    private void reloadMusic() {
        Properties shared = LauncherAPI.readLauncherProperties(config);
        musicEnabledCheck.setSelected(!"false".equalsIgnoreCase(
            shared.getProperty("music.enabled", config.getProperty("music.enabled", "true"))));
        int volume = 70;
        try { volume = Integer.parseInt(shared.getProperty("music.volume", config.getProperty("music.volume", "70")).trim()); } catch (Exception ignored) {}
        musicVolumeSlider.setValue(Math.max(0, Math.min(100, volume)));
        musicVolumeLabel.setText(musicVolumeSlider.getValue() + "%");
        musicFolderField.setText(shared.getProperty("music.folder", config.getProperty("music.folder", "music")));
        musicCardSecondsCombo.setSelectedItem(shared.getProperty("music.cardSeconds", config.getProperty("music.cardSeconds", "5")));
        musicCardAnimCombo.setSelectedItem(shared.getProperty("music.cardAnim", config.getProperty("music.cardAnim", "0.9")));
        musicFlatCheck.setSelected(!"false".equalsIgnoreCase(shared.getProperty("music.flatBar", config.getProperty("music.flatBar", "true"))));
        musicDuckCheck.setSelected(!"false".equalsIgnoreCase(shared.getProperty("music.duckVanilla", config.getProperty("music.duckVanilla", "true"))));
        musicCaptionCheck.setSelected(!"false".equalsIgnoreCase(shared.getProperty("music.modCaption", config.getProperty("music.modCaption", "true"))));
        musicSyncHint.setText(english
            ? "<html><font color='gray'>Saved into launcher.properties inside the game folder — the mod reads the same file.</font></html>"
            : "<html><font color='gray'>保存时写进游戏目录的 launcher.properties，进游戏即刻生效；在游戏里改了，这里保存一下也会同步回来。</font></html>");
    }

    private JPanel advancedSection() {
        UiKit.GlassPanel panel = card(english ? "Advanced" : "高级",
            english ? "cache · env vars" : "缓存 · 环境变量");
        JPanel grid = grid();
        int y = 0;

        JPanel cacheRow = new JPanel(new BorderLayout(8, 0));
        cacheRow.setOpaque(false);
        cacheRow.add(input(cacheDirField), BorderLayout.CENTER);
        JButton browse = UiKit.secondary(english ? "Browse" : "浏览");
        browse.putClientProperty("glass.skip", Boolean.TRUE);
        browse.addActionListener(e -> chooseDir(cacheDirField));
        cacheRow.add(browse, BorderLayout.EAST);
        y = row(grid, y, english ? "Download cache" : "下载缓存", cacheRow);

        envArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        envArea.setForeground(UiKit.TEXT);
        envArea.setBackground(new Color(255, 255, 255, 232));
        envArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        envArea.setToolTipText(english ? "One KEY=VALUE per line" : "每行一条 KEY=VALUE");
        JScrollPane envScroll = new JScrollPane(envArea);
        envScroll.setPreferredSize(new Dimension(0, 96));
        envScroll.setBorder(BorderFactory.createLineBorder(new Color(0xCB, 0xD5, 0xCD)));
        envScroll.getViewport().setOpaque(false);
        envScroll.setOpaque(false);

        JPanel envWrap = new JPanel(new BorderLayout(0, 6));
        envWrap.setOpaque(false);
        envWrap.add(envScroll, BorderLayout.CENTER);
        JPanel envButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        envButtons.setOpaque(false);
        JButton mesa = UiKit.secondary(english ? "Inject Mesa3D" : "一键注入 Mesa3D");
        mesa.putClientProperty("glass.skip", Boolean.TRUE);
        mesa.addActionListener(e -> injectMesa());
        envButtons.add(mesa);
        envWrap.add(envButtons, BorderLayout.SOUTH);
        y = row(grid, y, english ? "Env vars" : "环境变量", envWrap);

        panel.add(grid, BorderLayout.CENTER);
        return panel;
    }

    private JPanel terracottaSection() {
        UiKit.GlassPanel panel = card(english ? "Terracotta multiplayer" : "陶瓦联机",
            english ? "burningtnt · AGPL-3.0" : "作者 burningtnt · AGPL-3.0");

        JPanel body = new JPanel(new BorderLayout(0, 8));
        body.setOpaque(false);
        terracottaStatus.setFont(UiKit.font(Font.PLAIN, 11));
        terracottaStatus.setForeground(UiKit.MUTED);
        terracottaProgress.setStringPainted(true);
        terracottaProgress.setPreferredSize(new Dimension(180, 16));
        terracottaProgress.setVisible(false);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        controls.setOpaque(false);
        JButton download = UiKit.secondary(english ? "Download / update" : "下载 / 更新");
        download.putClientProperty("glass.skip", Boolean.TRUE);
        JButton launch = UiKit.secondary(english ? "Open" : "打开");
        launch.putClientProperty("glass.skip", Boolean.TRUE);
        controls.add(download);
        controls.add(launch);
        controls.add(terracottaProgress);

        download.addActionListener(e -> downloadTerracotta(download, launch));
        launch.addActionListener(e -> {
            try {
                Process process = TerracottaManager.launch(TerracottaManager.findInstalledExecutable());
                terracottaStatus.setText((english ? "Started, PID " : "已启动，PID ") + process.pid());
            } catch (Exception ex) {
                terracottaStatus.setText((english ? "Unable to start: " : "无法启动：") + ex.getMessage());
            }
        });

        body.add(terracottaStatus, BorderLayout.NORTH);
        body.add(controls, BorderLayout.CENTER);
        panel.add(body, BorderLayout.CENTER);
        return panel;
    }

    private void downloadTerracotta(JButton download, JButton launch) {
        download.setEnabled(false);
        terracottaProgress.setVisible(true);
        terracottaProgress.setValue(0);
        terracottaStatus.setText(english ? "Checking official release..." : "正在检查官方发行版...");
        final DownloadManager.Task[] holder = new DownloadManager.Task[1];
        LauncherAPI.ProgressListener inline = (percent, detail) -> {
            DownloadManager.Task t = holder[0];
            if (t != null) t.progress(Math.max(0, percent), 100, detail);
            SwingUtilities.invokeLater(() -> {
                terracottaProgress.setValue(Math.max(0, percent));
                terracottaProgress.setString(detail);
            });
        };
        holder[0] = DownloadManager.submit(english ? "Terracotta (online play)" : "陶瓦联机",
            "Terracotta · 联机组件", TerracottaManager.getInstallDirectory(), "联机", t -> {
                File exe = TerracottaManager.downloadAndInstall(inline);
                t.progress(100, 100, (english ? "Installed: " : "已安装：") + exe.getAbsolutePath());
            });
        final Runnable[] self = new Runnable[1];
        self[0] = () -> {
            DownloadManager.Task t = holder[0];
            if (t == null || !t.isFinished()) return;
            DownloadManager.removeListener(self[0]);
            SwingUtilities.invokeLater(() -> {
                terracottaProgress.setVisible(false);
                download.setEnabled(true);
                if (t.status() == DownloadManager.Status.DONE) {
                    terracottaStatus.setText((english ? "Ready: " : "已就绪：") + TerracottaManager.getInstallDirectory().getAbsolutePath());
                    launch.setEnabled(true);
                } else {
                    String reason = t.error() == null ? t.detail() : t.error();
                    terracottaStatus.setText((english ? "Download failed: " : "下载失败：") + reason + (english ? " (see Downloads)" : "（详情见下载中心）"));
                }
            });
        };
        DownloadManager.addListener(self[0]);
    }

    // ---------------- 数据 ----------------

    private void chooseWallpaper() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(english ? "Choose launcher wallpaper" : "选择启动器壁纸");
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
            english ? "Images (png/jpg/jpeg/bmp/gif)" : "图片（png/jpg/jpeg/bmp/gif）", "png", "jpg", "jpeg", "bmp", "gif"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File file = chooser.getSelectedFile();
        if (file == null || !file.isFile()) return;
        config.setProperty("launcherBackground", "abs:" + file.getAbsolutePath());
        save();
    }

    private void chooseDir(JTextField target) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            target.setText(chooser.getSelectedFile().getAbsolutePath().replace('\\', '/'));
        }
    }

    private void fillEnvArea() {
        StringBuilder sb = new StringBuilder();
        List<String> keys = new ArrayList<>();
        for (String key : config.stringPropertyNames()) if (key.startsWith("env.")) keys.add(key);
        Collections.sort(keys);
        for (String key : keys) sb.append(key.substring(4)).append('=').append(config.getProperty(key)).append('\n');
        envArea.setText(sb.toString().trim());
    }

    private void injectMesa() {
        String text = envArea.getText();
        StringBuilder sb = new StringBuilder(text == null ? "" : text.trim());
        if (sb.length() > 0) sb.append('\n');
        sb.append("LIBGL_ALWAYS_SOFTWARE=true\n");
        sb.append("MESA_GL_VERSION_OVERRIDE=4.6COMPAT\n");
        sb.append("MESA_GLSL_VERSION_OVERRIDE=460");
        envArea.setText(sb.toString());
    }

    private void fillBackgroundChoices() {
        String current = config.getProperty("launcherBackground", "random");
        backgroundCombo.removeAllItems();
        backgroundCombo.addItem("random");
        backgroundCombo.addItem("none");
        File dir = LauncherAPI.getLauncherImageDirectory();
        File[] images = dir.listFiles((d, name) -> name.matches("(?i).+\\.(png|jpg|jpeg|gif|bmp)"));
        if (images != null) {
            Arrays.sort(images, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File image : images) backgroundCombo.addItem(image.getName());
        }
        final boolean en = "en".equalsIgnoreCase(config.getProperty("language", "zh"));
        backgroundCombo.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                    boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if ("random".equals(value)) setText(en ? "Random from img" : "从 img 随机选择");
                else if ("none".equals(value)) setText(en ? "None" : "无背景");
                return this;
            }
        });
        int idx = ((DefaultComboBoxModel<String>) backgroundCombo.getModel()).getIndexOf(current);
        backgroundCombo.setSelectedIndex(Math.max(0, idx));
    }

    private void refreshTerracottaStatus() {
        // 找安装位置要翻目录，也挪到后台，别拖慢设置页首帧
        new Thread(() -> {
            String text;
            try {
                File installed = TerracottaManager.findInstalledExecutable();
                text = installed == null
                    ? (english ? "Not installed. Windows build is fetched from Gitee first." : "尚未安装；下载时优先从 Gitee 国内镜像获取。")
                    : (english ? "Installed: " : "已安装：") + installed.getAbsolutePath();
            } catch (Exception ex) {
                text = (english ? "Unable to inspect: " : "无法检查安装状态：") + ex.getMessage();
            }
            String finalText = text;
            SwingUtilities.invokeLater(() -> terracottaStatus.setText(finalText));
        }, "terracotta-probe").start();
    }

    private void scanJavas() {
        List<String> found = discoverJavaExecutables();
        javaCombo.removeAllItems();
        javaCombo.addItem(english ? "(auto detect)" : "（自动检测）");
        for (String path : found) javaCombo.addItem(path);
        String saved = config.getProperty("javaPath", "").trim();
        if (!saved.isEmpty()) {
            for (int i = 0; i < javaCombo.getItemCount(); i++) {
                if (String.valueOf(javaCombo.getItemAt(i)).startsWith(saved)) { javaCombo.setSelectedIndex(i); break; }
            }
        }
        // 版本号要给每个候选起一次子进程（每个 100~300ms），放在 EDT 上就是设置页卡一秒。
        // 这里先只填路径，版本号在后台探到哪个补哪个。
        if (found.isEmpty()) return;
        new Thread(() -> {
            List<String> labels = new ArrayList<>();
            for (String path : found) labels.add(path + "  [" + javaVersion(path) + "]");
            SwingUtilities.invokeLater(() -> {
                @SuppressWarnings("unchecked")
                DefaultComboBoxModel<String> model = (DefaultComboBoxModel<String>) javaCombo.getModel();
                if (model.getSize() != found.size() + 1) return;
                for (int i = 0; i < found.size(); i++) {
                    if (!found.get(i).equals(model.getElementAt(i + 1))) return;
                }
                for (int i = 0; i < found.size(); i++) {
                    model.removeElementAt(i + 1);
                    model.insertElementAt(labels.get(i), i + 1);
                }
            });
        }, "java-version-probe").start();
    }

    /** 只做文件系统探测（快），不启动任何子进程。 */
    private List<String> discoverJavaExecutables() {
        List<String> found = new ArrayList<>();
        String exe = System.getProperty("os.name", "").toLowerCase().contains("win") ? "javaw.exe" : "java";
        found.add(System.getProperty("java.home") + File.separator + "bin" + File.separator + exe);
        for (String path : JavaRuntime.installedByLauncher()) {
            String exePath = path.substring(0, path.indexOf('|'));
            if (!found.contains(exePath)) found.add(exePath);
        }
        String[] bases = {"C:\\Program Files\\Java", "C:\\Program Files\\Eclipse Adoptium",
            "C:\\Program Files\\Microsoft", "C:\\Program Files\\Zulu", "D:\\Program Files\\Java"};
        for (String base : bases) {
            File dir = new File(base);
            if (!dir.exists()) continue;
            File[] subs = dir.listFiles();
            if (subs == null) continue;
            for (File sub : subs) {
                File java = new File(sub, "bin/" + exe);
                if (java.exists() && !found.contains(java.getAbsolutePath())) found.add(java.getAbsolutePath());
            }
        }
        String home = System.getenv("JAVA_HOME");
        if (home != null && !home.isEmpty()) {
            File java = new File(home, "bin/" + exe);
            if (java.exists() && !found.contains(java.getAbsolutePath())) found.add(java.getAbsolutePath());
        }
        return found;
    }

    /** 一键安装 Java（走下载中心任务，华为云镜像）。 */
    private void installJava(int major, JLabel status) {
        status.setForeground(UiKit.MUTED);
        status.setText(english ? "Queued Java " + major + "..." : "已加入下载中心：Java " + major);
        String title = (english ? "Install Java " : "安装 Java ") + major;
        DownloadManager.submit(title, "OpenJDK " + major + " · 华为云镜像", JavaRuntime.managedRoot(), "java", task -> {
            String exe = JavaRuntime.install(major, new JavaRuntime.Sink() {
                public void progress(long done, long total, String detail) { task.progress(done, total, detail); }
                public boolean cancelled() { return task.isCancelRequested(); }
            });
            SwingUtilities.invokeLater(() -> {
                config.setProperty("javaPath", exe);
                LauncherAPI.saveConfig(config);
                scanJavas();
                for (int i = 0; i < javaCombo.getItemCount(); i++) {
                    if (javaCombo.getItemAt(i).startsWith(exe)) { javaCombo.setSelectedIndex(i); break; }
                }
                status.setForeground(UiKit.ACCENT);
                status.setText(english ? "Java " + major + " ready" : "Java " + major + " 已就绪");
            });
        });
    }

    private String javaVersion(String path) {
        try {
            Process process = new ProcessBuilder(path, "-version").redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line = reader.readLine();
                if (line != null && line.contains("\"")) {
                    return "Java " + line.substring(line.indexOf('"') + 1, line.lastIndexOf('"'));
                }
            }
        } catch (Exception ignored) {}
        return english ? "Unknown" : "未知";
    }

    private void save() {
        for (String key : new ArrayList<>(config.stringPropertyNames())) {
            if (key.startsWith("env.")) config.remove(key);
        }
        String env = envArea.getText();
        if (env != null) {
            for (String line : env.split("\\R")) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                config.setProperty("env." + line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
        }
        config.setProperty("maxMemory", memoryField.getText().trim());
        config.setProperty("gameDir", gameDirField.getText().trim());
        config.setProperty("downloadThreads", String.valueOf(threadCombo.getSelectedItem()));
        config.setProperty("downloadCacheDir", cacheDirField.getText().trim());
        config.setProperty("language", languageCombo.getSelectedIndex() == 1 ? "en" : "zh");
        config.setProperty("exportGameLogs", Boolean.toString(exportGameLogsCheck.isSelected()));
        config.setProperty("internalBrowserEnabled", Boolean.toString(internalBrowserCheck.isSelected()));
        config.setProperty("perf.jvm", Boolean.toString(perfJvmCheck.isSelected()));
        config.setProperty("perf.pretouch", Boolean.toString(perfPreTouchCheck.isSelected()));
        int welcomeIndex2 = Math.max(0, Math.min(WELCOME_MODES.length - 1, welcomeCombo.getSelectedIndex()));
        config.setProperty("welcomeMode", WELCOME_MODES[welcomeIndex2]);
        config.setProperty("launcherBackground", String.valueOf(backgroundCombo.getSelectedItem()));
        String selectedJava = (String) javaCombo.getSelectedItem();
        if (selectedJava == null || selectedJava.startsWith("(") || selectedJava.startsWith("（")) {
            // 选“自动检测”时清空，交给启动前按版本需求挑一个合适的
            config.setProperty("javaPath", "");
        } else {
            int idx = selectedJava.indexOf("  [");
            config.setProperty("javaPath", (idx > 0 ? selectedJava.substring(0, idx) : selectedJava).trim());
        }
        // 音乐设置：和游戏内的音乐设置是同一份
        config.setProperty("music.enabled", Boolean.toString(musicEnabledCheck.isSelected()));
        config.setProperty("music.volume", Integer.toString(musicVolumeSlider.getValue()));
        config.setProperty("music.folder", musicFolderField.getText().trim());
        config.setProperty("music.cardSeconds", String.valueOf(musicCardSecondsCombo.getSelectedItem()));
        config.setProperty("music.cardAnim", String.valueOf(musicCardAnimCombo.getSelectedItem()));
        config.setProperty("music.flatBar", Boolean.toString(musicFlatCheck.isSelected()));
        config.setProperty("music.duckVanilla", Boolean.toString(musicDuckCheck.isSelected()));
        config.setProperty("music.modCaption", Boolean.toString(musicCaptionCheck.isSelected()));
        try (Writer writer = new OutputStreamWriter(new FileOutputStream("launcher.properties"), StandardCharsets.UTF_8)) {
            config.store(writer, "MinimalLauncher config");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, (english ? "Save failed: " : "保存失败：") + ex.getMessage());
            return;
        }
        // 推进游戏目录的共享文件：启动游戏前也再写一次，模组读的就是这一份
        LauncherAPI.syncLauncherProperties(config,
            LauncherAPI.getGameDirectory(config, config.getProperty("versionId", "1.21.1")));
        savedHint.setText(english ? "Saved." : "已保存。");
        if (onSaved != null) onSaved.run();
    }
}
