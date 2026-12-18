import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.table.*;

public class SettingsDialog extends JDialog {
    private final File configFile;
    private final Properties config;
    private final JComboBox<String> javaCombo = new JComboBox<>();
    private final JTextField gameDirField  = new JTextField(30);
    private final JTextField memoryField   = new JTextField(6);
    private final JComboBox<String> threadCombo = new JComboBox<>(new String[]{"8", "16", "32", "64"});
    private final JTextField versionDisplay = new JTextField(10);
    private final JTextField cacheDirField = new JTextField(30);
    private final JComboBox<String> languageCombo = new JComboBox<>(new String[]{"中文", "English"});
    private final JCheckBox exportGameLogsCheck = new JCheckBox();
    private final JCheckBox internalBrowserCheck = new JCheckBox();
    private final JComboBox<String> backgroundCombo = new JComboBox<>();
    private final DefaultTableModel envModel;
    private final JTable envTable;

    public SettingsDialog(JFrame owner, File configFile, Properties config) {
        super(owner, "en".equalsIgnoreCase(config.getProperty("language", "zh")) ? "Global Settings" : "全局设置", true);
        this.configFile = configFile; this.config = config;
        versionDisplay.setText(config.getProperty("versionId", "1.21.1")); versionDisplay.setEditable(false); versionDisplay.setBackground(new Color(240, 240, 240));
        memoryField.setText(config.getProperty("maxMemory", "2G")); gameDirField.setText(config.getProperty("gameDir", "")); threadCombo.setSelectedItem(config.getProperty("downloadThreads", "16")); cacheDirField.setText(config.getProperty("downloadCacheDir", "")); languageCombo.setSelectedIndex("en".equalsIgnoreCase(config.getProperty("language", "zh")) ? 1 : 0);
        exportGameLogsCheck.setSelected(Boolean.parseBoolean(config.getProperty("exportGameLogs", "false")));
        internalBrowserCheck.setSelected(Boolean.parseBoolean(config.getProperty("internalBrowserEnabled", "false")));
        populateBackgroundChoices();
        envModel = new DefaultTableModel(new Object[]{"变量名", "变量值"}, 0);
        List<String> envKeys = new ArrayList<>(); for (String key : config.stringPropertyNames()) if (key.startsWith("env.")) envKeys.add(key);
        Collections.sort(envKeys); for (String key : envKeys) envModel.addRow(new Object[]{key.substring(4), config.getProperty(key)});
        envTable = new JTable(envModel); envTable.setRowHeight(24);
        buildUI(); scanAllJavas(); pack(); setLocationRelativeTo(owner);
    }

    private void buildUI() {
        setLayout(new BorderLayout(10, 10)); JPanel mainPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints(); gc.insets = new Insets(8, 8, 8, 8); gc.anchor = GridBagConstraints.WEST; gc.fill = GridBagConstraints.HORIZONTAL;

        JPanel basic = new JPanel(new GridBagLayout()); basic.setBorder(BorderFactory.createTitledBorder("基础设置"));
        GridBagConstraints bgc = new GridBagConstraints(); bgc.insets = new Insets(4, 4, 4, 4); bgc.anchor = GridBagConstraints.WEST;
        bgc.gridx = 0; bgc.gridy = 0; basic.add(new JLabel("当前游戏版本:"), bgc); bgc.gridx = 1; basic.add(versionDisplay, bgc);
        bgc.gridx = 2; basic.add(new JLabel("最大内存:"), bgc); bgc.gridx = 3; basic.add(memoryField, bgc);
        bgc.gridx = 0; bgc.gridy = 1; basic.add(new JLabel("下载线程数:"), bgc); bgc.gridx = 1; basic.add(threadCombo, bgc);
        bgc.gridx = 0; bgc.gridy = 2; basic.add(new JLabel("游戏目录:"), bgc);
        bgc.gridx = 1; bgc.gridwidth = 3; bgc.fill = GridBagConstraints.HORIZONTAL; bgc.weightx = 1; basic.add(gameDirField, bgc);
        bgc.gridx = 4; bgc.gridwidth = 1; bgc.weightx = 0; bgc.fill = GridBagConstraints.NONE; JButton browseGame = new ModernButton("浏览..."); basic.add(browseGame, bgc);
        browseGame.addActionListener(e -> { JFileChooser fc = new JFileChooser(); fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY); if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) gameDirField.setText(fc.getSelectedFile().getAbsolutePath().replace('\\', '/')); });
        bgc.gridx = 0; bgc.gridy = 3; bgc.gridwidth = 1; bgc.fill = GridBagConstraints.NONE; basic.add(new JLabel("界面语言 / Language:"), bgc);
        bgc.gridx = 1; bgc.gridwidth = 1; bgc.fill = GridBagConstraints.NONE; basic.add(languageCombo, bgc);
        bgc.gridx = 0; bgc.gridy = 4; bgc.gridwidth = 1; bgc.fill = GridBagConstraints.NONE; basic.add(new JLabel("下载缓存文件夹:"), bgc);
        bgc.gridx = 1; bgc.gridwidth = 3; bgc.fill = GridBagConstraints.HORIZONTAL; basic.add(cacheDirField, bgc);
        bgc.gridx = 4; bgc.gridwidth = 1; bgc.fill = GridBagConstraints.NONE; JButton browseCache = new ModernButton("浏览..."); basic.add(browseCache, bgc);
        browseCache.addActionListener(e -> { JFileChooser fc = new JFileChooser(); fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY); if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) cacheDirField.setText(fc.getSelectedFile().getAbsolutePath().replace('\\', '/')); });
        boolean english = "en".equalsIgnoreCase(config.getProperty("language", "zh"));
        bgc.gridx = 0; bgc.gridy = 5; bgc.gridwidth = 2; bgc.fill = GridBagConstraints.NONE;
        basic.add(new JLabel(english ? "Export game logs after exit:" : "游戏结束后自动导出日志:"), bgc); bgc.gridx = 2; basic.add(exportGameLogsCheck, bgc);
        bgc.gridx = 0; bgc.gridy = 6; bgc.gridwidth = 2;
        basic.add(new JLabel(english ? "Use embedded modern browser (experimental):" : "打开内置现代浏览器（实验，默认关闭）:"), bgc); bgc.gridx = 2; basic.add(internalBrowserCheck, bgc);
        internalBrowserCheck.setToolTipText(english
            ? "Uses the native browser engine (WebView2 on Windows, WebKit on macOS, WebKitGTK on Linux). Disabled by default."
            : "使用系统原生浏览器内核（Windows WebView2、macOS WebKit、Linux WebKitGTK），默认关闭。");
        bgc.gridx = 0; bgc.gridy = 7; bgc.gridwidth = 2;
        basic.add(new JLabel(english ? "Launcher background:" : "启动器背景:"), bgc);
        bgc.gridx = 2; bgc.gridwidth = 3; bgc.fill = GridBagConstraints.HORIZONTAL;
        basic.add(backgroundCombo, bgc);

        JPanel javaPanel = new JPanel(new GridBagLayout()); javaPanel.setBorder(BorderFactory.createTitledBorder("Java 运行环境 (智能识别)"));
        GridBagConstraints jgc = new GridBagConstraints(); jgc.insets = new Insets(4, 4, 4, 4); jgc.anchor = GridBagConstraints.WEST; jgc.fill = GridBagConstraints.HORIZONTAL;
        jgc.gridx = 0; jgc.gridy = 0; javaPanel.add(new JLabel("选择 Java:"), jgc);
        jgc.gridx = 1; jgc.weightx = 1; javaCombo.setPreferredSize(new Dimension(450, 26)); javaPanel.add(javaCombo, jgc);
        jgc.gridx = 2; jgc.weightx = 0; jgc.fill = GridBagConstraints.NONE; JButton refreshJavaBtn = new ModernButton("重新扫描"); javaPanel.add(refreshJavaBtn, jgc);
        jgc.gridx = 0; jgc.gridy = 1; jgc.gridwidth = 3;
        JLabel hint = new JLabel("提示: 1.20.5+需Java 21，1.18~1.20.4需Java 17，1.16.5及以下需Java 8"); hint.setForeground(Color.GRAY); javaPanel.add(hint, jgc);
        refreshJavaBtn.addActionListener(e -> scanAllJavas());

        JPanel envPanel = new JPanel(new BorderLayout(4, 4)); envPanel.setBorder(BorderFactory.createTitledBorder("环境变量 / 软渲染设置"));
        JPanel mesaNoticePanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        mesaNoticePanel.add(new JLabel("<html><font color='red'>Mesa3D (软渲染)：</font>当因显卡驱动过旧、无核显等原因导致游戏崩溃黑屏时，可尝试点击下方按钮注入 Mesa3D 软渲染环境变量。</html>"));
        envPanel.add(mesaNoticePanel, BorderLayout.NORTH);
        envPanel.add(new JScrollPane(envTable), BorderLayout.CENTER);
        JPanel envBtns = new JPanel(new FlowLayout(FlowLayout.LEFT)); JButton addBtn = new ModernButton("添加"); JButton delBtn = new ModernButton("删除"); JButton mesaBtn = new ModernButton("一键注入 Mesa3D"); mesaBtn.setForeground(new Color(0, 122, 204));
        envBtns.add(addBtn); envBtns.add(delBtn); envBtns.add(mesaBtn); envPanel.add(envBtns, BorderLayout.SOUTH);
        addBtn.addActionListener(e -> envModel.addRow(new Object[]{"", ""})); delBtn.addActionListener(e -> { int r = envTable.getSelectedRow(); if (r >= 0) envModel.removeRow(r); });
        mesaBtn.addActionListener(e -> { envModel.addRow(new Object[]{"LIBGL_ALWAYS_SOFTWARE", "true"}); envModel.addRow(new Object[]{"MESA_GL_VERSION_OVERRIDE", "4.6COMPAT"}); envModel.addRow(new Object[]{"MESA_GLSL_VERSION_OVERRIDE", "460"}); });

        JPanel terracottaPanel = createTerracottaPanel();

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT)); JButton saveBtn = new ModernButton("保存并关闭"); JButton cancelBtn = new ModernButton("取消"); bottom.add(saveBtn); bottom.add(cancelBtn);
        saveBtn.addActionListener(e -> {
            if (envTable.isEditing()) envTable.getCellEditor().stopCellEditing();
            for (String key : new ArrayList<>(config.stringPropertyNames())) if (key.startsWith("env.")) config.remove(key);
            for (int i = 0; i < envModel.getRowCount(); i++) { String name = String.valueOf(envModel.getValueAt(i, 0)).trim(); if (!name.isEmpty()) config.setProperty("env." + name, String.valueOf(envModel.getValueAt(i, 1))); }
            config.setProperty("maxMemory", memoryField.getText().trim()); config.setProperty("gameDir", gameDirField.getText().trim()); config.setProperty("downloadThreads", (String) threadCombo.getSelectedItem()); config.setProperty("downloadCacheDir", cacheDirField.getText().trim()); config.setProperty("language", languageCombo.getSelectedIndex() == 1 ? "en" : "zh");
            config.setProperty("exportGameLogs", Boolean.toString(exportGameLogsCheck.isSelected()));
            config.setProperty("internalBrowserEnabled", Boolean.toString(internalBrowserCheck.isSelected()));
            config.setProperty("launcherBackground", (String) backgroundCombo.getSelectedItem());
            String sel = (String) javaCombo.getSelectedItem(); if (sel != null) { int idx = sel.indexOf("  ["); config.setProperty("javaPath", (idx != -1 ? sel.substring(0, idx) : sel).trim()); }
            try (Writer w = new OutputStreamWriter(new FileOutputStream(configFile), StandardCharsets.UTF_8)) { config.store(w, "MinimalLauncher config"); } catch (IOException ex) { JOptionPane.showMessageDialog(this, "保存失败: " + ex.getMessage()); return; }
            dispose();
        });
        cancelBtn.addActionListener(e -> dispose());

        gc.gridx = 0; gc.gridy = 0; mainPanel.add(basic, gc); gc.gridy = 1; mainPanel.add(javaPanel, gc); gc.gridy = 2; gc.weighty = 1; gc.fill = GridBagConstraints.BOTH; mainPanel.add(envPanel, gc);
        gc.gridy = 3; gc.weighty = 0; gc.fill = GridBagConstraints.HORIZONTAL; mainPanel.add(terracottaPanel, gc);
        add(new JScrollPane(mainPanel), BorderLayout.CENTER); add(bottom, BorderLayout.SOUTH); setPreferredSize(new Dimension(850, 760));
    }

    private JPanel createTerracottaPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createTitledBorder("陶瓦联机 / Terracotta"));
        boolean english = "en".equalsIgnoreCase(config.getProperty("language", "zh"));
        JLabel attribution = new JLabel("<html>" + (english
            ? "Minecraft multiplayer by <b>Terracotta</b> (burningtnt). Licensed under AGPL-3.0-or-later with project exceptions."
            : "Minecraft 联机组件 <b>Terracotta（陶瓦联机）</b>，作者 burningtnt；遵循 AGPL-3.0-or-later 及项目例外条款。")
            + " <a href='https://gitee.com/burningtnt/Terracotta/releases'>Gitee 国内镜像 / Releases</a></html>");
        attribution.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        attribution.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) {
                try { Desktop.getDesktop().browse(java.net.URI.create("https://gitee.com/burningtnt/Terracotta/releases")); }
                catch (Exception ex) { JOptionPane.showMessageDialog(SettingsDialog.this, ex.getMessage(), "Terracotta", JOptionPane.ERROR_MESSAGE); }
            }
        });

        JLabel status = new JLabel();
        JProgressBar progress = new JProgressBar(0, 100);
        progress.setStringPainted(true);
        JButton download = new ModernButton(english ? "Download / Update Terracotta" : "下载 / 更新陶瓦联机");
        JButton launch = new ModernButton(english ? "Open Terracotta" : "打开陶瓦联机");
        File installed = null;
        String inspectionError = null;
        try { installed = TerracottaManager.findInstalledExecutable(); }
        catch (IOException ex) { inspectionError = ex.getMessage(); }
        launch.setEnabled(installed != null);
        status.setText(inspectionError != null
            ? (english ? "Unable to inspect installation: " : "无法检查安装状态: ") + inspectionError
            : installed == null
                ? (english ? "Not installed. The Windows release will be downloaded from Gitee first." : "尚未安装；点击下载后优先从 Gitee 国内镜像获取 Windows 版本。")
                : (english ? "Installed: " : "已安装: ") + installed.getAbsolutePath());

        download.addActionListener(event -> {
            download.setEnabled(false);
            status.setText(english ? "Checking official release..." : "正在检查官方发行版...");
            DownloadProgressDialog downloadProgress = new DownloadProgressDialog(this,
                english ? "Download Terracotta" : "下载陶瓦联机");
            downloadProgress.update(-1, english ? "Checking release metadata..." : "正在检查发行版信息...");
            downloadProgress.show();
            new Thread(() -> {
                try {
                    File executable = TerracottaManager.downloadAndInstall((percent, detail) -> SwingUtilities.invokeLater(() -> {
                        progress.setValue(percent);
                        progress.setString(detail);
                        downloadProgress.update(percent, detail);
                    }));
                    downloadProgress.complete(english ? "Terracotta is ready." : "陶瓦联机已准备就绪。");
                    SwingUtilities.invokeLater(() -> {
                        launch.setEnabled(true);
                        status.setText((english ? "Ready: " : "已准备就绪: ") + executable.getAbsolutePath());
                        download.setEnabled(true);
                    });
                } catch (Exception ex) {
                    downloadProgress.fail((english ? "Download failed: " : "下载失败: ") + ex.getMessage());
                    SwingUtilities.invokeLater(() -> {
                        status.setText((english ? "Download failed: " : "下载失败: ") + ex.getMessage());
                        download.setEnabled(true);
                    });
                }
            }, "terracotta-install").start();
        });
        launch.addActionListener(event -> {
            try {
                Process process = TerracottaManager.launch(TerracottaManager.findInstalledExecutable());
                status.setText((english ? "Terracotta started (PID " : "陶瓦联机已启动 (PID ") + process.pid() + ")");
            } catch (Exception ex) {
                status.setText((english ? "Unable to start: " : "无法启动: ") + ex.getMessage());
            }
        });

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        controls.add(download); controls.add(launch); controls.add(progress);
        JPanel lower = new JPanel(new BorderLayout(4, 4));
        lower.add(status, BorderLayout.NORTH); lower.add(controls, BorderLayout.CENTER);
        panel.add(attribution, BorderLayout.NORTH); panel.add(lower, BorderLayout.CENTER);
        return panel;
    }

    private void populateBackgroundChoices() {
        backgroundCombo.addItem("random");
        backgroundCombo.addItem("none");
        File imageDir = LauncherAPI.getLauncherImageDirectory();
        File[] images = imageDir.listFiles((dir, name) -> name.matches("(?i).+\\.(png|jpg|jpeg|gif|bmp)"));
        if (images != null) {
            Arrays.sort(images, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            for (File image : images) backgroundCombo.addItem(image.getName());
        }
        String current = config.getProperty("launcherBackground", "random");
        if (((DefaultComboBoxModel<String>) backgroundCombo.getModel()).getIndexOf(current) < 0) current = "random";
        backgroundCombo.setSelectedItem(current);
        boolean english = "en".equalsIgnoreCase(config.getProperty("language", "zh"));
        backgroundCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if ("random".equals(value)) setText(english ? "Random image from img" : "从 img 随机选择");
                else if ("none".equals(value)) setText(english ? "No background" : "无背景");
                return this;
            }
        });
    }

    private void scanAllJavas() {
        javaCombo.removeAllItems(); List<String> foundJavas = new ArrayList<>();
        foundJavas.add(System.getProperty("java.home") + File.separator + "bin" + File.separator + "javaw.exe");
        String[] paths = {"C:\\Program Files\\Java", "C:\\Program Files\\Eclipse Adoptium", "C:\\Program Files\\Microsoft", "C:\\Program Files\\Zulu", "D:\\Program Files\\Java"};
        for (String basePath : paths) {
            File baseDir = new File(basePath); if (baseDir.exists()) { File[] subs = baseDir.listFiles(); if (subs != null) for (File sub : subs) { File j = new File(sub, "bin/javaw.exe"); if (j.exists() && !foundJavas.contains(j.getAbsolutePath())) foundJavas.add(j.getAbsolutePath()); } }
        }
        for (String path : foundJavas) javaCombo.addItem(path + "  [" + getJavaVersion(path) + "]");
        String savedJava = config.getProperty("javaPath", "").trim();
        if (!savedJava.isEmpty()) for (int i = 0; i < javaCombo.getItemCount(); i++) if (javaCombo.getItemAt(i).startsWith(savedJava)) { javaCombo.setSelectedIndex(i); break; }
    }

    private String getJavaVersion(String javaPath) {
        try {
            Process p = new ProcessBuilder(javaPath, "-version").redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) { String line = reader.readLine(); if (line != null && line.contains("\"")) return "Java " + line.substring(line.indexOf("\"") + 1, line.lastIndexOf("\"")); }
        } catch (Exception ignored) {}
        return "Unknown";
    }
}