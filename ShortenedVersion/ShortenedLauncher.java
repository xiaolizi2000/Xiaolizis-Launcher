import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public final class ShortenedLauncher extends JFrame {
    private static final String CONFIG_NAME = "shortened.properties";
    private static final String[][] DEFAULT_APIS = {
        {"minecraftManifest", "Minecraft 版本清单", "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json"},
        {"minecraftResources", "Minecraft 资源下载", "https://resources.download.minecraft.net"},
        {"fabricBase", "Fabric API", "https://meta.fabricmc.net"},
        {"forgeMetadata", "Forge API", "https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml"},
        {"neoForgeVersions", "NeoForge API", "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge"},
        {"modrinthBase", "Modrinth API", "https://api.modrinth.com/v2"}
    };

    private final Properties config = new Properties();
    private final File configFile = new File(CONFIG_NAME);
    private final JTextField versionField = new JTextField("1.21.1", 10);
    private final JTextField usernameField = new JTextField("Player", 12);
    private final JTextField memoryField = new JTextField("4G", 5);
    private final JTextField gameDirField = new JTextField(32);
    private final JTextField javaPathField = new JTextField(32);
    private final JTextField cacheDirField = new JTextField(32);
    private final JTextField downloadThreadsField = new JTextField("8", 5);
    private final JButton launchButton = new JButton("补全文件并启动");
    private final JLabel statusLabel = new JLabel("就绪");
    private final JProgressBar progressBar = new JProgressBar();
    private final JTextArea logArea = new JTextArea();

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ShortenedLauncher().setVisible(true));
    }

    private ShortenedLauncher() {
        super("Xiaolizi 精简版启动器");
        loadConfig();
        buildUi();
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(690, 480));
        setSize(780, 560);
        setLocationRelativeTo(null);
    }

    private void loadConfig() {
        if (configFile.isFile()) {
            try (java.io.Reader reader = Files.newBufferedReader(configFile.toPath(), StandardCharsets.UTF_8)) {
                config.load(reader);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "读取配置失败: " + ex.getMessage(), "配置错误", JOptionPane.ERROR_MESSAGE);
            }
        }
        for (String[] api : DEFAULT_APIS) config.putIfAbsent("api." + api[0], api[2]);
        versionField.setText(config.getProperty("versionId", "1.21.1"));
        usernameField.setText(config.getProperty("username", "Player"));
        memoryField.setText(config.getProperty("maxMemory", "4G"));
        gameDirField.setText(config.getProperty("gameDir", ""));
        javaPathField.setText(config.getProperty("javaPath", ""));
        cacheDirField.setText(config.getProperty("downloadCacheDir", ""));
        downloadThreadsField.setText(config.getProperty("downloadThreads", "8"));
    }

    private void buildUi() {
        setLayout(new BorderLayout(10, 10));
        JPanel settings = new JPanel(new GridBagLayout());
        settings.setBorder(BorderFactory.createTitledBorder("启动设置"));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 8, 6, 8);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0; c.gridy = 0; settings.add(new JLabel("Minecraft 版本:"), c);
        c.gridx = 1; c.weightx = 1; settings.add(versionField, c);
        c.gridx = 2; c.weightx = 0; settings.add(new JLabel("离线用户名:"), c);
        c.gridx = 3; c.weightx = 1; settings.add(usernameField, c);
        c.gridx = 0; c.gridy = 1; c.weightx = 0; settings.add(new JLabel("最大内存:"), c);
        c.gridx = 1; settings.add(memoryField, c);
        c.gridx = 2; settings.add(new JLabel("Java 路径 (可选):"), c);
        c.gridx = 3; JPanel javaRow = new JPanel(new BorderLayout(5, 0)); javaRow.add(javaPathField, BorderLayout.CENTER);
        JButton browseJava = new JButton("浏览"); browseJava.addActionListener(event -> chooseJava()); javaRow.add(browseJava, BorderLayout.EAST); settings.add(javaRow, c);
        c.gridx = 0; c.gridy = 2; settings.add(new JLabel("游戏目录:"), c);
        c.gridx = 1; c.gridwidth = 3; JPanel gameRow = new JPanel(new BorderLayout(5, 0)); gameRow.add(gameDirField, BorderLayout.CENTER);
        JButton browseGame = new JButton("浏览"); browseGame.addActionListener(event -> chooseGameDirectory()); gameRow.add(browseGame, BorderLayout.EAST); settings.add(gameRow, c);
        c.gridx = 0; c.gridy = 3; c.gridwidth = 1; settings.add(new JLabel("本地文件缓存:"), c);
        c.gridx = 1; c.gridwidth = 3; JPanel cacheRow = new JPanel(new BorderLayout(5, 0)); cacheRow.add(cacheDirField, BorderLayout.CENTER);
        JButton browseCache = new JButton("浏览"); browseCache.addActionListener(event -> chooseCacheDirectory()); cacheRow.add(browseCache, BorderLayout.EAST); settings.add(cacheRow, c);
        c.gridx = 0; c.gridy = 4; c.gridwidth = 1; settings.add(new JLabel("下载线程:"), c);
        c.gridx = 1; c.gridwidth = 1; settings.add(downloadThreadsField, c);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        launchButton.addActionListener(event -> completeAndLaunch());
        JButton apiButton = new JButton("API 设置 / 测试");
        apiButton.addActionListener(event -> openApiSettings());
        actions.add(launchButton);
        actions.add(apiButton);
        actions.add(progressBar);
        progressBar.setPreferredSize(new Dimension(140, 18));
        progressBar.setIndeterminate(false);

        logArea.setEditable(false);
        logArea.setLineWrap(true);
        logArea.setWrapStyleWord(true);
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("运行日志"));
        JPanel footer = new JPanel(new BorderLayout());
        footer.add(actions, BorderLayout.CENTER);
        footer.add(statusLabel, BorderLayout.SOUTH);

        add(settings, BorderLayout.NORTH);
        add(logScroll, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
    }

    private void chooseGameDirectory() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            gameDirField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void chooseJava() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            javaPathField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void chooseCacheDirectory() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            cacheDirField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private void completeAndLaunch() {
        String version = versionField.getText().trim();
        String username = usernameField.getText().trim();
        String memory = memoryField.getText().trim().toUpperCase();
        config.setProperty("versionId", version);
        config.setProperty("username", username);
        config.setProperty("maxMemory", memory);
        config.setProperty("gameDir", gameDirField.getText().trim());
        config.setProperty("javaPath", javaPathField.getText().trim());
        config.setProperty("downloadCacheDir", cacheDirField.getText().trim());
        config.setProperty("downloadThreads", downloadThreadsField.getText().trim());
        saveConfig();
        launchButton.setEnabled(false);
        progressBar.setIndeterminate(true);
        statusLabel.setText("正在检查 API 并补全游戏文件...");
        logArea.setText("");

        Thread worker = new Thread(() -> {
            try {
                Process process = ShortCore.completeAndLaunch(version, username, memory, config, new ShortCore.Logger() {
                    public void log(String message) { appendLog(message); }
                    public void error(String message) { appendLog("[错误] " + message); }
                });
                appendLog("Minecraft 进程已启动。");
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                        process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) appendLog(line);
                }
                int exitCode = process.waitFor();
                SwingUtilities.invokeLater(() -> statusLabel.setText("游戏已退出，代码 " + exitCode));
            } catch (Exception ex) {
                appendLog("[启动失败] " + ex.getMessage());
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("补全或启动失败");
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "启动失败", JOptionPane.ERROR_MESSAGE);
                });
            } finally {
                SwingUtilities.invokeLater(() -> {
                    progressBar.setIndeterminate(false);
                    launchButton.setEnabled(true);
                });
            }
        }, "shortened-launch");
        worker.setDaemon(true);
        worker.start();
    }

    private void openApiSettings() {
        Map<String, JTextField> fields = new LinkedHashMap<>();
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 6, 5, 6);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0; c.weightx = 0;
        c.gridy = 0; panel.add(new JLabel("服务"), c);
        c.gridx = 1; c.weightx = 1; panel.add(new JLabel("API 地址"), c);
        c.gridx = 2; c.weightx = 0; panel.add(new JLabel("连通性"), c);

        for (int i = 0; i < DEFAULT_APIS.length; i++) {
            String[] api = DEFAULT_APIS[i];
            c.gridy = i + 1; c.gridx = 0; c.weightx = 0; panel.add(new JLabel(api[1]), c);
            JTextField field = new JTextField(config.getProperty("api." + api[0], api[2]), 42);
            fields.put(api[0], field);
            c.gridx = 1; c.weightx = 1; panel.add(field, c);
            JButton test = new JButton("测试");
            JLabel result = new JLabel(" ");
            test.addActionListener(event -> {
                String address = apiTestAddress(api[0], field.getText().trim());
                if (address.isEmpty()) {
                    result.setText("请输入有效地址");
                    return;
                }
                test.setEnabled(false);
                result.setText("连接中...");
                new Thread(() -> {
                    try {
                        String message = ShortCore.testApi(address);
                        SwingUtilities.invokeLater(() -> result.setText(message));
                    } catch (Exception ex) {
                        SwingUtilities.invokeLater(() -> result.setText("失败: " + ex.getMessage()));
                    } finally {
                        SwingUtilities.invokeLater(() -> test.setEnabled(true));
                    }
                }, "api-connectivity-test").start();
            });
            JPanel testCell = new JPanel(new BorderLayout(5, 0));
            testCell.add(test, BorderLayout.WEST);
            testCell.add(result, BorderLayout.CENTER);
            c.gridx = 2; c.weightx = 0; panel.add(testCell, c);
        }
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JScrollPane scroll = new JScrollPane(panel);
        scroll.setPreferredSize(new Dimension(850, 330));
        int answer = JOptionPane.showConfirmDialog(this, scroll,
            "可配置 API 接口（修改后保存；测试不会更改配置）", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (answer == JOptionPane.OK_OPTION) {
            for (Map.Entry<String, JTextField> entry : fields.entrySet()) {
                String value = entry.getValue().getText().trim();
                if (!value.isEmpty()) config.setProperty("api." + entry.getKey(), value);
            }
            saveConfig();
            appendLog("API 配置已保存。");
        }
    }

    private String apiTestAddress(String key, String configured) {
        if (configured.isEmpty()) return "";
        String base = configured.replaceAll("/+$", "");
        switch (key) {
            case "fabricBase": return base + "/v2/versions/loader/1.21.1";
            case "modrinthBase": return base + "/search?limit=1";
            case "minecraftResources": return base;
            default: return configured;
        }
    }

    private void saveConfig() {
        try (java.io.Writer writer = Files.newBufferedWriter(configFile.toPath(), StandardCharsets.UTF_8)) {
            config.store(writer, "Xiaolizi shortened launcher");
        } catch (Exception ex) {
            appendLog("[配置错误] " + ex.getMessage());
        }
    }

    private void appendLog(String message) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(message + System.lineSeparator());
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }
}
