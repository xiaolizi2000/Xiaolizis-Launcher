import com.google.gson.*;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

public class ToolsDialog extends JDialog {
    private final Properties config;
    private final JComboBox<String> mainVersionCombo;
    private final MinimalLauncher parent;
    private final LauncherAPI.Logger logger;
    private JTextField browserAddress;
    private Runnable browserNavigate;
    private JTabbedPane toolTabs;
    private final Map<String, ImageIcon> modIconCache = new ConcurrentHashMap<>();
    private final Set<String> modIconsLoading = ConcurrentHashMap.newKeySet();
    private final Map<String, CachedBrowserPage> browserPageCache = Collections.synchronizedMap(
        new LinkedHashMap<String, CachedBrowserPage>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, CachedBrowserPage> eldest) {
                return size() > 24;
            }
        });

    public ToolsDialog(MinimalLauncher owner, Properties config, JComboBox<String> versionCombo) {
        this(owner, config, versionCombo, true);
        setSize(800, 600); setLocationRelativeTo(owner);
    }

    private ToolsDialog(MinimalLauncher owner, Properties config, JComboBox<String> versionCombo, boolean modal) {
        super(owner, "启动器工具箱", modal);
        this.parent = owner; this.config = config; this.mainVersionCombo = versionCombo;
        this.logger = new LauncherAPI.Logger() { public void log(String msg) { owner.logInfo(msg); } public void logError(String msg) { owner.logError(msg); } };
        if (modal) add(createTabs(), BorderLayout.CENTER);
    }

    public JTabbedPane createTabs() {
        JTabbedPane tabs = new JTabbedPane();
        toolTabs = tabs;
        tabs.addTab("📥 下载原版", createVanillaPanel());
        tabs.addTab("⚙️ 安装 Mod 加载器", createLoaderPanel());
        tabs.addTab("🧩 资源中心", createResourcePanel());
        tabs.addTab(parent.isEnglish() ? "🌐 Minecraft Websites" : "🌐 Minecraft 工具与网站", createWebToolsPanel());
        tabs.addTab(parent.isEnglish() ? "🌍 Internal Browser" : "🌍 内置网页浏览器", browserPlaceholder());
        tabs.addTab(parent.isEnglish() ? "🧍 Offline Skin" : "🧍 离线皮肤", createOfflineSkinPanel());
        JPanel gameSettings = createGameSettingsPanel();
        tabs.addTab(parent.isEnglish() ? "🎮 Game Settings" : "🎮 游戏内设置", gameSettings);
        JPanel versionSettings = createVersionSettingsPanel();
        tabs.addTab(parent.isEnglish() ? "🛠️ Version Settings" : "🛠️ 版本设置", versionSettings);
        mainVersionCombo.addActionListener(event -> {
            for (int i = 0; i < tabs.getTabCount(); i++) {
                String title = tabs.getTitleAt(i);
                if (title.contains("Game Settings") || title.contains("游戏内设置")) {
                    tabs.setComponentAt(i, createGameSettingsPanel());
                } else if (title.contains("Version Settings") || title.contains("版本设置")) {
                    tabs.setComponentAt(i, createVersionSettingsPanel());
                }
            }
        });
        tabs.addTab(parent.isEnglish() ? "📁 Game Folder" : "📁 游戏目录", createGameFolderPanel());
        tabs.addTab(parent.isEnglish() ? "📦 Modpack Transfer" : "📦 MOD 整合包", createModpackPanel());
        tabs.addTab(parent.isEnglish() ? "🔗 Custom Download" : "🔗 自定义直链下载", createCustomPanel());
        tabs.setFont(new Font(Font.DIALOG, Font.PLAIN, 13));
        installLazyBrowserTab(tabs);
        return tabs;
    }

    /**
     * 内置浏览器是 SWT_AWT 嵌入的重量级原生窗口，启动时就创建会浮在普通 Swing 组件之上
     * （主页上白白一块）。这里先放占位面板，等用户第一次点开这个页签再真正创建。
     */
    private JPanel browserPlaceholder() {
        JPanel placeholder = new JPanel(new GridBagLayout());
        placeholder.setOpaque(false);
        JLabel hint = new JLabel(parent.isEnglish()
            ? "The built-in browser starts when this tab is opened."
            : "点开这个页签后才会启动内置浏览器。");
        hint.setForeground(new Color(0x6B7A70));
        hint.setFont(hint.getFont().deriveFont(Font.PLAIN, 13f));
        placeholder.add(hint);
        return placeholder;
    }

    private void installLazyBrowserTab(JTabbedPane tabs) {
        int browserIndex = -1;
        for (int i = 0; i < tabs.getTabCount(); i++) {
            String title = tabs.getTitleAt(i);
            if (title == null) continue;
            if (title.contains("内置网页浏览器") || title.contains("Internal Browser")) { browserIndex = i; break; }
        }
        if (browserIndex < 0) return;
        final int index = browserIndex;
        final boolean[] created = {false};
        tabs.addChangeListener(event -> {
            if (created[0] || tabs.getSelectedIndex() != index) return;
            created[0] = true;
            SwingUtilities.invokeLater(() -> {
                tabs.setComponentAt(index, createModernBrowserPanel());
                tabs.revalidate();
                tabs.repaint();
            });
        });
    }

    public static JTabbedPane createTabs(MinimalLauncher owner, Properties config, JComboBox<String> versionCombo) {
        return new ToolsDialog(owner, config, versionCombo, false).createTabs();
    }
    private JPanel createVanillaPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8)); panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        DefaultListModel<VersionEntry> model = new DefaultListModel<>();
        JList<VersionEntry> versionList = new JList<>(model);
        versionList.setCellRenderer(new VersionRenderer());
        versionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JTextField searchField = new JTextField(18);
        JComboBox<String> typeFilter = new JComboBox<>(new String[]{"全部", "正式版", "快照", "旧版 Beta", "旧版 Alpha"});
        JButton refreshButton = new ModernButton("刷新版本列表");
        JButton downloadButton = new ModernButton("下载选中版本");
        downloadButton.setEnabled(false);
        JLabel status = new JLabel("正在读取 Mojang 版本清单...");
        java.util.List<VersionEntry> allVersions = new ArrayList<>();
        File manifestFile = new File(LauncherAPI.getMinecraftDir(config), "version_manifest.json");

        Runnable applyFilter = () -> {
            String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
            String filter = (String) typeFilter.getSelectedItem();
            model.clear();
            for (VersionEntry version : allVersions) {
                boolean typeMatches = "全部".equals(filter)
                    || ("正式版".equals(filter) && "release".equals(version.type))
                    || ("快照".equals(filter) && "snapshot".equals(version.type))
                    || ("旧版 Beta".equals(filter) && "old_beta".equals(version.type))
                    || ("旧版 Alpha".equals(filter) && "old_alpha".equals(version.type));
                if (typeMatches && version.id.toLowerCase(Locale.ROOT).contains(query)) model.addElement(version);
            }
        };
        Runnable loadVersions = () -> {
            refreshButton.setEnabled(false);
            status.setText("正在加载版本列表...");
            new Thread(() -> {
                boolean[] displayedCachedVersions = {false};
                try {
                    String cached = LauncherAPI.readCachedText(manifestFile);
                    if (cached != null) {
                        try {
                            java.util.List<VersionEntry> cachedVersions = parseVersionManifest(cached);
                            displayedCachedVersions[0] = true;
                            SwingUtilities.invokeLater(() -> {
                                allVersions.clear(); allVersions.addAll(cachedVersions); applyFilter.run();
                                status.setText("已从缓存加载 " + cachedVersions.size() + " 个版本，正在检查更新...");
                            });
                        } catch (RuntimeException ignored) {
                            displayedCachedVersions[0] = false;
                        }
                    }
                    boolean changed = LauncherAPI.refreshCachedText(
                        "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json", manifestFile);
                    String latest = LauncherAPI.readCachedText(manifestFile);
                    java.util.List<VersionEntry> loaded = parseVersionManifest(latest);
                    SwingUtilities.invokeLater(() -> {
                        if (!displayedCachedVersions[0] || changed) {
                            allVersions.clear(); allVersions.addAll(loaded); applyFilter.run();
                        }
                        status.setText((changed ? "已更新" : "已检查") + "版本清单，共 " + loaded.size() + " 个版本");
                        refreshButton.setEnabled(true);
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        status.setText((displayedCachedVersions[0] ? "使用缓存；更新失败: " : "版本列表加载失败: ") + ex.getMessage());
                        refreshButton.setEnabled(true);
                    });
                }
            }, "version-list-loader").start();
        };
        refreshButton.addActionListener(e -> loadVersions.run());
        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { applyFilter.run(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { applyFilter.run(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { applyFilter.run(); }
        });
        typeFilter.addActionListener(e -> applyFilter.run());
        versionList.addListSelectionListener(e -> downloadButton.setEnabled(versionList.getSelectedValue() != null));
        downloadButton.addActionListener(e -> {
            VersionEntry selected = versionList.getSelectedValue();
            if (selected == null) return;
            downloadButton.setEnabled(false);
            DownloadManager.submit("Minecraft " + selected.id, "原版游戏文件 · 官方/BMC 镜像双源",
                LauncherAPI.getMinecraftDir(config), "版本", task -> {
                LauncherAPI.downloadVanillaVersion(selected.id, config, logger, DownloadManager.listener(task));
                parent.logInfo("[下载器] 版本 " + selected.id + " 下载完成！");
                task.progress(100, 100, "文件补全完成");
                SwingUtilities.invokeLater(parent::scanVersions);
            });
            downloadButton.setEnabled(versionList.getSelectedValue() != null);
        });

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("搜索版本:")); top.add(searchField); top.add(typeFilter); top.add(refreshButton);
        JPanel bottom = new JPanel(new BorderLayout(8, 0));
        bottom.add(status, BorderLayout.CENTER); bottom.add(downloadButton, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH); panel.add(new JScrollPane(versionList), BorderLayout.CENTER); panel.add(bottom, BorderLayout.SOUTH);
        loadVersions.run();
        return panel;
    }

    private static final class VersionEntry {
        private final String id;
        private final String type;
        private final String releaseTime;
        private VersionEntry(String id, String type, String releaseTime) { this.id = id; this.type = type; this.releaseTime = releaseTime; }
    }

    private final class VersionRenderer extends DefaultListCellRenderer {
        @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
            super.getListCellRendererComponent(list, value, index, selected, focus);
            VersionEntry entry = (VersionEntry) value;
            String type = "release".equals(entry.type) ? "正式版" : "snapshot".equals(entry.type) ? "快照" : entry.type;
            setText(entry.id + "  ·  " + type + "  ·  " + (entry.releaseTime.length() >= 10 ? entry.releaseTime.substring(0, 10) : entry.releaseTime));
            Icon icon = LauncherAPI.getMinecraftVersionIcon(entry.id, entry.type, 32);
            setIcon(icon == null ? new MinecraftIcon() : icon);
            setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 6));
            return this;
        }

    }

    private static java.util.List<VersionEntry> parseVersionManifest(String content) {
        JsonArray versions = JsonParser.parseString(content).getAsJsonObject().getAsJsonArray("versions");
        java.util.List<VersionEntry> loaded = new ArrayList<>();
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            loaded.add(new VersionEntry(version.get("id").getAsString(),
                version.get("type").getAsString(),
                version.has("releaseTime") ? version.get("releaseTime").getAsString() : ""));
        }
        return loaded;
    }

    private static final class MinecraftIcon implements Icon {
        public int getIconWidth() { return 32; }
        public int getIconHeight() { return 32; }
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            graphics.setColor(new Color(91, 61, 43)); graphics.fillRect(x + 2, y + 10, 28, 20);
            graphics.setColor(new Color(75, 156, 63)); graphics.fillRect(x + 2, y + 5, 28, 8);
            graphics.setColor(new Color(118, 190, 73)); graphics.fillRect(x + 2, y + 5, 28, 3);
            graphics.setColor(new Color(66, 112, 52)); graphics.drawRect(x + 2, y + 5, 27, 24);
            graphics.setColor(new Color(122, 85, 60)); graphics.drawLine(x + 10, y + 13, x + 10, y + 28);
            graphics.drawLine(x + 21, y + 13, x + 21, y + 28);
        }
    }

    private String buildModrinthSearchUrl(String query, String type, String mcVer, String loader) throws Exception {
        JsonArray facets = new JsonArray();
        JsonArray projectType = new JsonArray(); projectType.add("project_type:" + type); facets.add(projectType);
        JsonArray gameVersion = new JsonArray(); gameVersion.add("versions:" + mcVer); facets.add(gameVersion);
        if (!"任意加载器".equals(loader) && "mod".equals(type)) {
            JsonArray loaderFacet = new JsonArray();
            loaderFacet.add("loaders:" + loader.toLowerCase(Locale.ROOT));
            facets.add(loaderFacet);
        }
        return ModrinthApi.base() + "/v2/search?query=" + URLEncoder.encode(query, StandardCharsets.UTF_8)
            + "&facets=" + URLEncoder.encode(new com.google.gson.Gson().toJson(facets), StandardCharsets.UTF_8)
            + "&index=downloads&limit=30";
    }

    private JPanel createLoaderPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10)); panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JComboBox<String> loaderCombo = new JComboBox<>(new String[]{"Fabric", "Forge", "NeoForge"});
        JComboBox<String> loaderVersionCombo = new JComboBox<>();
        loaderVersionCombo.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                setIcon(new LoaderIcon((String) loaderCombo.getSelectedItem()));
                return this;
            }
        });
        JLabel loaderIcon = new JLabel(new LoaderIcon("Fabric"));
        JButton refreshButton = new ModernButton("刷新版本");
        JButton installButton = new ModernButton("安装选中加载器版本");
        JLabel status = new JLabel("请选择加载器版本");
        JPanel selector = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        selector.add(loaderIcon); selector.add(new JLabel("加载器:")); selector.add(loaderCombo);
        selector.add(new JLabel("可用版本:")); selector.add(loaderVersionCombo); selector.add(refreshButton);
        JPanel footer = new JPanel(new BorderLayout()); footer.add(status, BorderLayout.CENTER); footer.add(installButton, BorderLayout.EAST);
        panel.add(selector, BorderLayout.NORTH); panel.add(footer, BorderLayout.SOUTH);

        Runnable refreshVersions = () -> {
            String selectedVersion = (String) mainVersionCombo.getSelectedItem();
            String loader = (String) loaderCombo.getSelectedItem();
            if (selectedVersion == null || loader == null) return;
            refreshButton.setEnabled(false); installButton.setEnabled(false);
            loaderIcon.setIcon(new LoaderIcon(loader));
            status.setText("正在读取 " + selectedVersion + " 的原版基础版本...");
            new Thread(() -> {
                java.util.List<String> cachedVersions = null;
                String mcVersion = null;
                try {
                    mcVersion = LauncherAPI.getBaseMinecraftVersionId(selectedVersion, config);
                    String baseVersion = mcVersion;
                    SwingUtilities.invokeLater(() -> {
                        if (selectedVersion.equals(mainVersionCombo.getSelectedItem()) && loader.equals(loaderCombo.getSelectedItem())) {
                            status.setText("正在加载 " + loader + " for Minecraft " + baseVersion + "...");
                        }
                    });
                    cachedVersions = LauncherAPI.getLoaderVersions(loader, mcVersion, config);
                    String requestVersion = mcVersion;
                    java.util.List<String> initialVersions = cachedVersions;
                    SwingUtilities.invokeLater(() -> {
                        if (!loader.equals(loaderCombo.getSelectedItem()) || !selectedVersion.equals(mainVersionCombo.getSelectedItem())) return;
                        updateLoaderVersionList(loaderVersionCombo, installButton, status, initialVersions,
                            "Minecraft " + requestVersion + " 缓存已加载，正在检查更新");
                        refreshButton.setEnabled(true);
                    });
                    java.util.List<String> latestVersions = LauncherAPI.refreshLoaderVersions(loader, mcVersion, config);
                    SwingUtilities.invokeLater(() -> {
                        if (!loader.equals(loaderCombo.getSelectedItem()) || !selectedVersion.equals(mainVersionCombo.getSelectedItem())) return;
                        updateLoaderVersionList(loaderVersionCombo, installButton, status, latestVersions, "Minecraft " + requestVersion + " 最新版本");
                        refreshButton.setEnabled(true);
                    });
                } catch (Exception ex) {
                    java.util.List<String> fallbackVersions = cachedVersions;
                    String selectedBase = mcVersion == null ? selectedVersion : mcVersion;
                    SwingUtilities.invokeLater(() -> {
                        if (!loader.equals(loaderCombo.getSelectedItem()) || !selectedVersion.equals(mainVersionCombo.getSelectedItem())) return;
                        if (fallbackVersions != null && !fallbackVersions.isEmpty()) {
                            updateLoaderVersionList(loaderVersionCombo, installButton, status, fallbackVersions,
                                "Minecraft " + selectedBase + " 使用缓存；更新失败: " + ex.getMessage());
                        } else {
                            status.setText("加载版本失败: " + ex.getMessage());
                        }
                        refreshButton.setEnabled(true);
                    });
                }
            }, "loader-version-list").start();
        };
        loaderCombo.addActionListener(e -> refreshVersions.run());
        refreshButton.addActionListener(e -> refreshVersions.run());
        installButton.addActionListener(e -> {
            String loader = (String) loaderCombo.getSelectedItem();
            String selectedVersion = (String) loaderVersionCombo.getSelectedItem();
            String selectedMinecraftVersion = (String) mainVersionCombo.getSelectedItem();
            if (loader == null || selectedVersion == null || selectedMinecraftVersion == null) return;
            runLoaderTask(loader, selectedMinecraftVersion, selectedVersion, (mcVersion, loaderVersion, progress) -> {
                if ("Fabric".equals(loader)) LauncherAPI.installFabric(mcVersion, loaderVersion, config, logger, progress);
                else if ("Forge".equals(loader)) LauncherAPI.installForge(mcVersion, loaderVersion, config, logger, progress);
                else LauncherAPI.installNeoForge(mcVersion, loaderVersion, config, logger, progress);
            });
        });
        refreshVersions.run();
        return panel;
    }

    private static void updateLoaderVersionList(JComboBox<String> versionCombo, JButton installButton,
            JLabel status, java.util.List<String> versions, String message) {
        versionCombo.removeAllItems();
        for (String version : versions) versionCombo.addItem(version);
        status.setText(versions.isEmpty() ? "该 Minecraft 版本没有可用加载器版本" : message + "，共 " + versions.size() + " 个");
        installButton.setEnabled(!versions.isEmpty());
    }

    private void runLoaderTask(String name, String selectedMinecraftVersion, String loaderVersion, LoaderTask task) {
        int choice = JOptionPane.showConfirmDialog(this, "确定为版本 " + selectedMinecraftVersion + " 安装 " + name + " " + loaderVersion + " 吗？\n这可能需要几分钟时间。", "确认安装", JOptionPane.YES_NO_OPTION);
        if (choice != JOptionPane.YES_OPTION) return;
        parent.logInfo("[加载器] 开始安装 " + name + " " + loaderVersion + " 到 " + selectedMinecraftVersion + "...");
        DownloadManager.submit(name + " " + loaderVersion, "加载器 · " + selectedMinecraftVersion, null, "加载器", t -> {
            String baseVersion = LauncherAPI.getBaseMinecraftVersionId(selectedMinecraftVersion, config);
            t.progress(0, 100, "基于 Minecraft " + baseVersion + " 安装…");
            task.run(baseVersion, loaderVersion, DownloadManager.listener(t));
            parent.logInfo("[加载器] " + name + " " + loaderVersion + " 安装完成！");
            t.progress(100, 100, "安装成功");
            SwingUtilities.invokeLater(parent::scanVersions);
        });
    }

    private JPanel createResourcePanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JComboBox<String> typeCombo = new JComboBox<>(new String[]{"模组 (Mods)", "光影 (Shaders)", "材质包 (Resource Packs)"});
        JTextField searchField = new JTextField(20); JButton searchBtn = new ModernButton("搜索");
        JComboBox<String> loaderCombo = new JComboBox<>(new String[]{"任意加载器", "Fabric", "Forge", "NeoForge"});
        JButton openBtn = new ModernButton("打开 Modrinth");
        top.add(new JLabel("类型:")); top.add(typeCombo); top.add(new JLabel("加载器:")); top.add(loaderCombo); top.add(searchField); top.add(searchBtn); top.add(openBtn);
        openBtn.addActionListener(e -> openBrowser("https://modrinth.com/" + (typeCombo.getSelectedIndex() == 1 ? "shaders" : typeCombo.getSelectedIndex() == 2 ? "resourcepacks" : "mods")));
        DefaultListModel<ModrinthProject> listModel = new DefaultListModel<>();
        JList<ModrinthProject> list = new JList<>(listModel);
        list.setCellRenderer(new ModrinthProjectRenderer(list));
        list.setFixedCellHeight(64);
        JButton dlBtn = new ModernButton("下载选中项"); dlBtn.setEnabled(false);
        JLabel status = new JLabel("留空搜索词可按下载热度浏览热门项目");
        JPanel bottom = new JPanel(new BorderLayout(8, 0)); bottom.add(status, BorderLayout.CENTER); bottom.add(dlBtn, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH); panel.add(new JScrollPane(list), BorderLayout.CENTER); panel.add(bottom, BorderLayout.SOUTH);
        java.util.concurrent.atomic.AtomicInteger searchSequence = new java.util.concurrent.atomic.AtomicInteger();

        searchBtn.addActionListener(e -> {
            String query = searchField.getText().trim();
            String type = typeCombo.getSelectedIndex() == 1 ? "shader" : (typeCombo.getSelectedIndex() == 2 ? "resourcepack" : "mod");
            String loader = (String) loaderCombo.getSelectedItem();
            String mcVersion = (String) mainVersionCombo.getSelectedItem();
            if (mcVersion == null) {
                status.setText("请先在首页选择一个游戏版本，再搜索资源");
                return;
            }
            int requestId = searchSequence.incrementAndGet();
            listModel.clear(); dlBtn.setEnabled(false); status.setText(query.isEmpty() ? "正在获取热门项目..." : "正在搜索...");
            new Thread(() -> {
                try {
                    String baseVersion = LauncherAPI.getBaseMinecraftVersionId(mcVersion, config);
                    String api = buildModrinthSearchUrl(query, type, baseVersion, loader);
                    JsonArray hits = JsonParser.parseString(LauncherAPI.httpGet(api)).getAsJsonObject().getAsJsonArray("hits");
                    java.util.List<ModrinthProject> projects = new ArrayList<>();
                    for (JsonElement element : hits) {
                        JsonObject project = element.getAsJsonObject();
                        projects.add(new ModrinthProject(
                            project.get("project_id").getAsString(),
                            project.get("slug").getAsString(),
                            project.get("title").getAsString(),
                            project.has("description") ? project.get("description").getAsString() : "",
                            project.get("downloads").getAsLong(),
                            project.has("icon_url") && !project.get("icon_url").isJsonNull() ? project.get("icon_url").getAsString() : null));
                    }
                    SwingUtilities.invokeLater(() -> {
                        if (searchSequence.get() != requestId) return;
                        listModel.clear(); for (ModrinthProject project : projects) listModel.addElement(project);
                        status.setText(projects.isEmpty() ? "没有找到匹配项目" : (query.isEmpty() ? "Minecraft " + baseVersion + " 热门项目 " : "Minecraft " + baseVersion + " 搜索结果 ") + projects.size() + " 个，按下载量排序");
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        if (searchSequence.get() != requestId) return;
                        listModel.clear(); status.setText("搜索失败: " + ex.getMessage());
                    });
                }
            }, "modrinth-search").start();
        });

        list.setSelectionMode(javax.swing.ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) dlBtn.setEnabled(!list.getSelectedValuesList().isEmpty());
        });

        dlBtn.addActionListener(e -> {
            java.util.List<ModrinthProject> chosen = list.getSelectedValuesList();
            if (chosen.isEmpty()) return;
            int selectedType = typeCombo.getSelectedIndex();
            String selectedLoader = (String) loaderCombo.getSelectedItem();
            String chosenVersion = (String) mainVersionCombo.getSelectedItem();
            if (chosenVersion == null) {
                status.setText("请先在首页选择一个游戏版本，再下载资源");
                return;
            }
            final String dirName = selectedType == 1 ? "shaderpacks" : (selectedType == 2 ? "resourcepacks" : "mods");
            final File targetDir = new File(LauncherAPI.getGameDirectory(config, chosenVersion), dirName);
            final String title = chosen.size() == 1 ? chosen.get(0).title : chosen.size() + " 个资源";
            dlBtn.setEnabled(false);
            status.setText("已加入下载中心，正在解析适配版本…");
            DownloadManager.submit(title, "Modrinth · " + chosenVersion + " · " + dirName, targetDir, "模组", task -> {
                String targetGameVersion = LauncherAPI.getBaseMinecraftVersionId(chosenVersion, config);
                String loaderFilter = selectedType != 0 || "任意加载器".equals(selectedLoader) ? null : selectedLoader;
                java.util.List<String> projectQueue = new ArrayList<>();
                java.util.Set<String> visitedProjects = new java.util.LinkedHashSet<>();
                java.util.LinkedHashMap<String, JsonObject> downloadFiles = new java.util.LinkedHashMap<>();
                java.util.LinkedHashMap<String, String[]> projectFiles = new java.util.LinkedHashMap<>();
                for (ModrinthProject project : chosen) { projectQueue.add(project.id); visitedProjects.add(project.id); }
                int resolved = 0;
                while (!projectQueue.isEmpty() && resolved < 80) {
                    String projectId = projectQueue.remove(0);
                    task.progress(resolved, Math.max(4, chosen.size() * 2), "解析依赖 " + projectId);
                    JsonObject version = findModrinthVersion(projectId, targetGameVersion, loaderFilter);
                    if (version == null) {
                        task.progress(resolved, Math.max(4, chosen.size() * 2), "跳过 " + projectId + "（无适配版本）");
                        resolved++;
                        continue;
                    }
                    collectVersionFiles(version, downloadFiles, projectQueue, visitedProjects);
                    String primaryName = primaryFileName(version);
                    if (primaryName != null) projectFiles.put(projectId, new String[]{primaryName, projectId});
                    resolved++;
                }
                if (downloadFiles.isEmpty()) throw new IOException("找不到适配 Minecraft " + targetGameVersion + " 的文件");
                if (!targetDir.isDirectory() && !targetDir.mkdirs()) throw new IOException("无法创建目录: " + targetDir);
                int index = 0;
                int totalFiles = downloadFiles.size();
                for (java.util.Map.Entry<String, JsonObject> entry : downloadFiles.entrySet()) {
                    String url = entry.getKey();
                    String name = new File(entry.getValue().get("filename").getAsString()).getName();
                    File output = new File(targetDir, name);
                    index++;
                    if (output.isFile() && entry.getValue().has("size")
                            && output.length() == entry.getValue().get("size").getAsLong()) {
                        parent.logInfo("[工具箱] 已存在，跳过: " + name);
                        task.progress(index, totalFiles, "已存在 " + name);
                        continue;
                    }
                    final int barIndex = index;
                    long knownSize = entry.getValue().has("size") ? entry.getValue().get("size").getAsLong() : -1;
                    boolean downloaded = LauncherAPI.downloadFileWithProgress(url, output,
                        (percent, detail) -> task.progress((long) Math.round((barIndex - 1 + Math.max(0, percent) / 100.0) * 100), totalFiles * 100L, name + " · " + detail),
                        config.getProperty("downloadCacheDir", ""), knownSize);
                    if (!downloaded) throw new IOException("下载失败: " + name);
                    parent.logInfo("[工具箱] 资源下载完成: " + output.getAbsolutePath());
                    task.progress(index, totalFiles, "完成 " + name);
                }
                if (selectedType == 0) {
                    for (java.util.Map.Entry<String, String[]> entry : projectFiles.entrySet()) {
                        File file = new File(targetDir, entry.getValue()[0]);
                        if (file.isFile()) {
                            ModpackManager.recordModrinthDownload(targetDir, file, entry.getKey(), entry.getValue()[1]);
                        }
                    }
                }
                task.progress(100, 100, "下载完成 " + totalFiles + " 个文件");
                SwingUtilities.invokeLater(() -> status.setText("下载完成: " + totalFiles + " 个文件（含依赖）"));
            });
            dlBtn.setEnabled(!list.getSelectedValuesList().isEmpty());
        });
        searchBtn.doClick();
        return panel;
    }

    private String safeLoader(String versionId) {
        try { return LauncherAPI.getLoaderForVersion(versionId, config); } catch (Exception ex) { return "vanilla"; }
    }

    private String safeBaseVersion(String versionId) {
        try { return LauncherAPI.getBaseMinecraftVersionId(versionId, config); } catch (Exception ex) { return versionId; }
    }

    /** 取该项目下与目标游戏版本 / 加载器都匹配的最新文件版本（prefer primary）。 */
    private static JsonObject findModrinthVersion(String projectId, String gameVersion, String loader) throws Exception {
        JsonArray versions = ModrinthApi.projectVersions(projectId);
        for (JsonElement element : versions) {
            JsonObject version = element.getAsJsonObject();
            boolean gameMatches = false;
            if (version.has("game_versions")) {
                for (JsonElement game : version.getAsJsonArray("game_versions")) {
                    if (gameVersion.equals(game.getAsString())) { gameMatches = true; break; }
                }
            }
            if (!gameMatches) continue;
            if (loader != null && version.has("loaders")) {
                boolean loaderMatches = false;
                for (JsonElement entry : version.getAsJsonArray("loaders")) {
                    if (loader.equalsIgnoreCase(entry.getAsString())) { loaderMatches = true; break; }
                }
                if (!loaderMatches) continue;
            }
            if (version.has("files") && version.getAsJsonArray("files").size() > 0) return version;
        }
        return null;
    }

    private static String primaryFileName(JsonObject version) {
        if (!version.has("files")) return null;
        JsonArray files = version.getAsJsonArray("files");
        if (files.size() == 0) return null;
        JsonObject fallback = files.get(0).getAsJsonObject();
        for (JsonElement element : files) {
            JsonObject file = element.getAsJsonObject();
            if (file.has("primary") && file.get("primary").getAsBoolean()) return file.get("filename").getAsString();
        }
        return fallback.get("filename").getAsString();
    }

    /** 收集该版本的下载文件（primary + 附加文件）并把必需依赖排进队列。 */
    private static void collectVersionFiles(JsonObject version, java.util.Map<String, JsonObject> out,
            java.util.List<String> queue, java.util.Set<String> visited) {
        if (version.has("files")) {
            for (JsonElement element : version.getAsJsonArray("files")) {
                JsonObject file = element.getAsJsonObject();
                if (!file.has("url") || !file.has("filename")) continue;
                String name = file.get("filename").getAsString();
                if (name.toLowerCase(Locale.ROOT).endsWith(".jar")) out.put(file.get("url").getAsString(), file);
            }
        }
        if (version.has("dependencies")) {
            for (JsonElement element : version.getAsJsonArray("dependencies")) {
                JsonObject dependency = element.getAsJsonObject();
                if (!dependency.has("project_id") || dependency.get("project_id").isJsonNull()) continue;
                if (dependency.has("dependency_type") && "optional".equals(dependency.get("dependency_type").getAsString())) continue;
                String projectId = dependency.get("project_id").getAsString();
                if (visited.add(projectId)) queue.add(projectId);
            }
        }
    }

    private JPanel createModpackPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        JTextArea help = new JTextArea(
            "把当前选中的源版本模组迁移到另一个已安装加载器版本。启动器会通过 Modrinth 项目标识查找目标 Minecraft 版本和加载器对应的文件。\n"
            + "例如：从 NeoForge 源版本迁移到 Fabric 目标版本时，只下载同时支持目标 Minecraft 版本与 Fabric 的 Sodium、Iris 等模组；不兼容模组会跳过，不会复制源 JAR。\n"
            + "源和目标版本的 mods 目录相互独立。也可以导出/导入标识符文件，或将整合包分享给其他用户。"
        );
        help.setEditable(false); help.setLineWrap(true); help.setWrapStyleWord(true); help.setOpaque(false);
        JTextField modsDirectoryField = new JTextField(34);
        JButton browseMods = new ModernButton(parent.isEnglish() ? "Choose MOD folder..." : "选择 MOD 文件夹...");
        JButton refreshMods = new ModernButton(parent.isEnglish() ? "Scan folder" : "扫描文件夹");
        DefaultListModel<ModpackManager.ModInfo> modPreviewModel = new DefaultListModel<>();
        JList<ModpackManager.ModInfo> modPreview = new JList<>(modPreviewModel);
        modPreview.setFixedCellHeight(58);
        modPreview.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                ModpackManager.ModInfo mod = (ModpackManager.ModInfo) value;
                String identifier = mod.modId.isEmpty() ? mod.fileName : mod.modId;
                setText("<html><b>" + escapeHtml(mod.name) + "</b> &nbsp; <span style='color:gray'>"
                    + escapeHtml(identifier) + "</span><br><span style='color:gray'>" + escapeHtml(mod.fileName)
                    + (mod.error.isEmpty() ? "" : " — " + escapeHtml(mod.error)) + "</span></html>");
                Icon icon = mod.icon != null ? mod.icon : LauncherAPI.getLauncherIcon("grass", 44);
                setIcon(icon);
                setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
                return this;
            }
        });
        JTextArea report = new JTextArea(parent.isEnglish()
            ? "Choose a folder to preview its JAR mods. Export uses this folder."
            : "选择文件夹后会显示其中的 MOD 和图标；导出时将读取此文件夹。");
        report.setEditable(false); report.setLineWrap(true); report.setWrapStyleWord(true);
        report.setRows(4);
        java.util.concurrent.atomic.AtomicInteger previewSequence = new java.util.concurrent.atomic.AtomicInteger();
        Runnable scanMods = () -> {
            File sourceDirectory = new File(modsDirectoryField.getText().trim());
            int scanId = previewSequence.incrementAndGet();
            refreshMods.setEnabled(false);
            new Thread(() -> {
                try {
                    java.util.List<ModpackManager.ModInfo> found = ModpackManager.scanMods(sourceDirectory);
                    SwingUtilities.invokeLater(() -> {
                        if (previewSequence.get() != scanId) return;
                        modPreviewModel.clear();
                        for (ModpackManager.ModInfo mod : found) modPreviewModel.addElement(mod);
                        report.setText(found.isEmpty()
                            ? (parent.isEnglish() ? "No JAR mods found in " : "此文件夹中没有找到 JAR 模组：") + sourceDirectory
                            : (parent.isEnglish() ? "Found " : "已扫描到 ") + found.size()
                                + (parent.isEnglish() ? " mod JAR(s). Export will read this folder." : " 个 MOD JAR。导出将读取此文件夹。"));
                        refreshMods.setEnabled(true);
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        if (previewSequence.get() != scanId) return;
                        modPreviewModel.clear();
                        report.setText((parent.isEnglish() ? "Unable to scan folder: " : "扫描文件夹失败：") + ex.getMessage());
                        refreshMods.setEnabled(true);
                    });
                }
            }, "modpack-folder-scan").start();
        };
        Runnable selectCurrentVersionMods = () -> {
            String selectedVersion = (String) mainVersionCombo.getSelectedItem();
            if (selectedVersion == null || selectedVersion.isBlank()) selectedVersion = config.getProperty("versionId", "1.21.1");
            modsDirectoryField.setText(new File(LauncherAPI.getGameDirectory(config, selectedVersion), "mods").getAbsolutePath());
            scanMods.run();
        };
        browseMods.addActionListener(event -> {
            JFileChooser chooser = new JFileChooser(modsDirectoryField.getText().trim());
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            chooser.setDialogTitle(parent.isEnglish() ? "Choose a folder containing MOD JARs" : "选择存有 MOD 的文件夹");
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                modsDirectoryField.setText(chooser.getSelectedFile().getAbsolutePath());
                scanMods.run();
            }
        });
        refreshMods.addActionListener(event -> scanMods.run());
        mainVersionCombo.addActionListener(event -> selectCurrentVersionMods.run());
        JPanel folderControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        folderControls.add(new JLabel(parent.isEnglish() ? "MOD folder:" : "MOD 文件夹:"));
        folderControls.add(modsDirectoryField);
        folderControls.add(browseMods);
        folderControls.add(refreshMods);
        JPanel header = new JPanel(new BorderLayout(4, 6));
        header.add(help, BorderLayout.NORTH);
        header.add(folderControls, BorderLayout.SOUTH);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 10));
        JComboBox<InstalledModVersion> targetVersionCombo = new JComboBox<>();
        targetVersionCombo.setPreferredSize(new Dimension(270, 28));
        targetVersionCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                setText(value == null ? "" : value.toString());
                return this;
            }
        });
        JButton refreshTargets = new ModernButton(parent.isEnglish() ? "Refresh targets" : "刷新目标版本");
        JButton migrateButton = new ModernButton(parent.isEnglish() ? "Migrate current version mods" : "迁移当前版本模组");
        JButton exportButton = new ModernButton(parent.isEnglish() ? "Export selected folder" : "导出所选文件夹 MOD");
        JButton importButton = new ModernButton(parent.isEnglish() ? "Import modpack" : "导入 MOD 整合包");
        actions.add(new JLabel(parent.isEnglish() ? "Target version:" : "目标版本:"));
        actions.add(targetVersionCombo);
        actions.add(refreshTargets);
        actions.add(migrateButton);
        actions.add(exportButton); actions.add(importButton);

        JCheckBox migrateConfigs = new JCheckBox(parent.isEnglish() ? "config" : "配置", true);
        JCheckBox migrateOptions = new JCheckBox(parent.isEnglish() ? "game options" : "游戏设置", true);
        JCheckBox migrateServers = new JCheckBox(parent.isEnglish() ? "servers" : "服务器", true);
        JCheckBox migratePacks = new JCheckBox(parent.isEnglish() ? "resource packs" : "资源包", true);
        JCheckBox migrateShaders = new JCheckBox(parent.isEnglish() ? "shaders" : "光影", false);
        JPanel migrateScope = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        migrateScope.add(new JLabel(parent.isEnglish() ? "Also migrate:" : "同时迁移:"));
        for (JCheckBox box : new JCheckBox[]{migrateConfigs, migrateOptions, migrateServers, migratePacks, migrateShaders}) {
            box.setOpaque(false);
            migrateScope.add(box);
        }
        JSplitPane previewAndReport = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
            new JScrollPane(modPreview), new JScrollPane(report));
        previewAndReport.setResizeWeight(0.7);
        panel.add(header, BorderLayout.NORTH);
        panel.add(previewAndReport, BorderLayout.CENTER);
        JPanel southStack = new JPanel(new BorderLayout());
        southStack.add(migrateScope, BorderLayout.NORTH);
        southStack.add(actions, BorderLayout.SOUTH);
        panel.add(southStack, BorderLayout.SOUTH);
        selectCurrentVersionMods.run();

        Runnable loadTargets = () -> {
            refreshTargets.setEnabled(false);
            targetVersionCombo.removeAllItems();
            new Thread(() -> {
                java.util.List<InstalledModVersion> targets = new ArrayList<>();
                File versionsDirectory = new File(LauncherAPI.getMinecraftDir(config), "versions");
                File[] versions = versionsDirectory.listFiles(File::isDirectory);
                if (versions != null) {
                    Arrays.sort(versions, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
                    for (File versionDirectory : versions) {
                        String targetId = versionDirectory.getName();
                        if (!new File(versionDirectory, targetId + ".json").isFile()) continue;
                        try {
                            String loader = LauncherAPI.getLoaderForVersion(targetId, config);
                            if (!"Vanilla".equals(loader)) targets.add(new InstalledModVersion(targetId, loader));
                        } catch (Exception ex) {
                            parent.logError("[MOD 整合包] 无法识别目标版本 " + targetId + ": " + ex.getMessage());
                        }
                    }
                }
                SwingUtilities.invokeLater(() -> {
                    targetVersionCombo.removeAllItems();
                    for (InstalledModVersion target : targets) targetVersionCombo.addItem(target);
                    refreshTargets.setEnabled(true);
                    if (targets.isEmpty()) report.setText("没有找到已安装 Fabric、Forge 或 NeoForge 的目标版本。请先安装目标版本的 Mod 加载器。");
                });
            }, "modpack-target-scan").start();
        };
        refreshTargets.addActionListener(event -> loadTargets.run());

        migrateButton.addActionListener(event -> {
            String sourceVersion = (String) mainVersionCombo.getSelectedItem();
            InstalledModVersion target = (InstalledModVersion) targetVersionCombo.getSelectedItem();
            if (sourceVersion == null || target == null) {
                report.setText("请先选择源版本并选择一个已安装加载器的目标版本。");
                return;
            }
            if (sourceVersion.equals(target.versionId)) {
                report.setText("源版本和目标版本相同，请选择不同的目标版本。");
                return;
            }
            migrateButton.setEnabled(false);
            exportButton.setEnabled(false);
            importButton.setEnabled(false);
            report.setText("正在将 " + sourceVersion + " 的模组迁移到 " + target + " ...");
            MigrationService.Options options = new MigrationService.Options();
            options.mods = true;
            options.configs = migrateConfigs.isSelected();
            options.gameSettings = migrateOptions.isSelected();
            options.servers = migrateServers.isSelected();
            options.resourcepacks = migratePacks.isSelected();
            options.shaderpacks = migrateShaders.isSelected();
            String sourceLoader = safeLoader(sourceVersion);
            String sourceGameVersion = safeBaseVersion(sourceVersion);
            String targetGameVersion = safeBaseVersion(target.versionId);
            File sourceGameDir = LauncherAPI.getGameDirectory(config, sourceVersion);
            File targetDirectory = new File(LauncherAPI.getMinecraftDir(config), "launcher-instances/" + target.versionId);
            DownloadManager.submit("迁移 " + sourceVersion + " → " + target.versionId,
                "Minecraft " + targetGameVersion + " · " + target.loader, targetDirectory, "迁移", task -> {
                    MigrationService.Result result = MigrationService.migrate(sourceGameDir, sourceVersion, sourceLoader,
                        targetDirectory, targetGameVersion, target.loader, config.getProperty("downloadCacheDir", ""),
                        options, new MigrationService.Observer() {
                            @Override public void update(int percent, String detail) {
                                task.progress(Math.max(0, percent), 100, detail);
                            }
                            @Override public boolean cancelled() { return task.isCancelRequested(); }
                        });
                    if (!result.importedMods.isEmpty()) {
                        ModpackManager.writeInstanceMarker(targetDirectory, target.versionId, target.loader);
                    }
                    StringBuilder summary = new StringBuilder("迁移完成 · ").append(result.summaryLine()).append('\n');
                    summary.append("来源: ").append(sourceVersion).append(" (MC ").append(sourceGameVersion).append(") / ").append(sourceLoader)
                        .append("\n目标: ").append(target.versionId).append(" (MC ").append(targetGameVersion).append(") / ").append(target.loader);
                    for (String name : result.importedMods) summary.append("\n  ✓ ").append(name);
                    if (!result.skippedMods.isEmpty()) summary.append("\n未迁移: ").append(result.skippedMods.size());
                    for (String reason : result.skippedMods) summary.append("\n  - ").append(reason);
                    for (String warning : result.warnings) summary.append("\n  ! ").append(warning);
                    String message = summary.toString();
                    task.progress(100, 100, result.summaryLine());
                    SwingUtilities.invokeLater(() -> {
                        report.setText(message);
                        selectCurrentVersionMods.run();
                    });
                    parent.logInfo("[MOD 迁移] " + sourceVersion + " -> " + target.versionId + "，" + result.summaryLine());
                });
        });

        exportButton.addActionListener(e -> {
            String versionId = (String) mainVersionCombo.getSelectedItem();
            if (versionId == null) return;
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("导出 MOD 整合包");
            chooser.setSelectedFile(new File("xiaolizi-" + versionId + "-mods.json"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            try {
                String loader = LauncherAPI.getLoaderForVersion(versionId, config);
                File modsDirectory = new File(modsDirectoryField.getText().trim());
                if (!modsDirectory.isDirectory()) {
                    throw new IOException("MOD 文件夹不存在或无法访问: " + modsDirectory);
                }
                String gameVersion = LauncherAPI.getBaseMinecraftVersionId(versionId, config);
                JsonObject manifest = ModpackManager.exportModpack(modsDirectory, gameVersion, loader);
                File output = chooser.getSelectedFile();
                if (!output.getName().toLowerCase(Locale.ROOT).endsWith(".json")) output = new File(output.getParentFile(), output.getName() + ".json");
                Files.writeString(output.toPath(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(manifest), StandardCharsets.UTF_8);
                report.setText("已导出 " + manifest.getAsJsonArray("mods").size() + " 个 MOD 标识符：\n" + output.getAbsolutePath());
            } catch (Exception ex) {
                report.setText("导出失败: " + ex.getMessage());
                parent.logError("[MOD 整合包] 导出失败: " + ex.getMessage());
            }
        });

        importButton.addActionListener(e -> {
            String versionId = (String) mainVersionCombo.getSelectedItem();
            if (versionId == null) return;
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("选择 MOD 整合包 JSON");
            if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
            importButton.setEnabled(false);
            File manifestFile = chooser.getSelectedFile();
            DownloadProgressDialog progress = new DownloadProgressDialog(parent, "导入 MOD 整合包");
            progress.show();
            new Thread(() -> {
                try {
                    String loader = LauncherAPI.getLoaderForVersion(versionId, config);
                    if ("Vanilla".equals(loader)) {
                        throw new IOException("当前版本未安装 Fabric、Forge 或 NeoForge 加载器，无法导入 MOD。");
                    }
                    File instanceDirectory = new File(LauncherAPI.getMinecraftDir(config), "launcher-instances/" + versionId);
                    String gameVersion = LauncherAPI.getBaseMinecraftVersionId(versionId, config);
                    ModpackManager.ImportReport result = ModpackManager.importModpack(
                        manifestFile, instanceDirectory, gameVersion, loader,
                        config.getProperty("downloadCacheDir", ""), progress.listener());
                    if (!result.imported.isEmpty()) ModpackManager.writeInstanceMarker(instanceDirectory, versionId, loader);
                    StringBuilder summary = new StringBuilder("版本: ").append(versionId).append(" / ").append(loader)
                        .append("\n成功导入: ").append(result.imported.size());
                    for (String name : result.imported) summary.append("\n  ✓ ").append(name);
                    summary.append("\n跳过: ").append(result.skipped.size());
                    for (String reason : result.skipped) summary.append("\n  - ").append(reason);
                    String message = summary.toString();
                    progress.complete("导入结束：成功 " + result.imported.size() + "，跳过 " + result.skipped.size());
                    SwingUtilities.invokeLater(() -> report.setText(message));
                    parent.logInfo("[MOD 整合包] 导入完成，成功 " + result.imported.size() + "，跳过 " + result.skipped.size());
                } catch (Exception ex) {
                    progress.fail("导入失败: " + ex.getMessage());
                    SwingUtilities.invokeLater(() -> report.setText("导入失败: " + ex.getMessage()));
                    parent.logError("[MOD 整合包] 导入失败: " + ex.getMessage());
                } finally {
                    SwingUtilities.invokeLater(() -> importButton.setEnabled(true));
                }
            }, "modpack-import").start();
        });
        loadTargets.run();
        return panel;
    }

    private static final class InstalledModVersion {
        private final String versionId;
        private final String loader;
        private InstalledModVersion(String versionId, String loader) {
            this.versionId = versionId;
            this.loader = loader;
        }
        @Override public String toString() { return versionId + " (" + loader + ")"; }
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static final class ModrinthProject {
        private final String id, slug, title, description, iconUrl;
        private final long downloads;
        private ModrinthProject(String id, String slug, String title, String description, long downloads, String iconUrl) {
            this.id = id; this.slug = slug; this.title = title; this.description = description; this.downloads = downloads; this.iconUrl = iconUrl;
        }
    }

    private final class ModrinthProjectRenderer extends DefaultListCellRenderer {
        private final JList<ModrinthProject> list;
        private ModrinthProjectRenderer(JList<ModrinthProject> list) { this.list = list; }
        @Override public Component getListCellRendererComponent(JList<?> source, Object value, int index, boolean selected, boolean focus) {
            super.getListCellRendererComponent(source, value, index, selected, focus);
            ModrinthProject project = (ModrinthProject) value;
            setText(localizedModName(project.slug, project.title) + "  ·  " + String.format(Locale.ROOT, "%,d", project.downloads)
                + " downloads  |  " + project.description);
            ImageIcon icon = project.iconUrl == null ? null : modIconCache.get(project.iconUrl);
            setIcon(icon == null ? new LoaderIcon("M") : icon);
            setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 6));
            if (project.iconUrl != null && icon == null && modIconsLoading.add(project.iconUrl)) loadModIcon(project.iconUrl);
            return this;
        }
    }

    private void loadModIcon(String url) {
        new Thread(() -> {
            try {
                java.net.HttpURLConnection connection = (java.net.HttpURLConnection) java.net.URI.create(url).toURL().openConnection();
                connection.setConnectTimeout(8000); connection.setReadTimeout(8000);
                try (InputStream input = connection.getInputStream()) {
                    BufferedImage image = ImageIO.read(input);
                    if (image != null) modIconCache.put(url, new ImageIcon(image.getScaledInstance(40, 40, Image.SCALE_SMOOTH)));
                }
            } catch (Exception ex) {
                parent.logNormal("模组图标加载失败: " + ex.getMessage());
            } finally {
                modIconsLoading.remove(url);
                SwingUtilities.invokeLater(() -> {
                    for (int i = 0; i < toolTabs.getTabCount(); i++) {
                        if (toolTabs.getComponentAt(i) instanceof JPanel) {
                            JComponent component = (JComponent) toolTabs.getComponentAt(i);
                            component.repaint();
                        }
                    }
                });
            }
        }, "mod-icon-loader").start();
    }

    private String localizedModName(String slug, String fallback) {
        Map<String, String> translations = new HashMap<>();
        translations.put("sodium", "钠 / Sodium");
        translations.put("lithium", "锂 / Lithium");
        translations.put("iris", "鸢尾花 / Iris");
        translations.put("fabric-api", "Fabric API（Fabric 模组接口）");
        translations.put("jei", "物品管理器 / JEI");
        translations.put("xaeros-minimap", "Xaero 小地图 / Xaero's Minimap");
        translations.put("xaeros-world-map", "Xaero 世界地图 / Xaero's World Map");
        translations.put("modmenu", "模组菜单 / Mod Menu");
        translations.put("create", "机械动力 / Create");
        translations.put("appleskin", "苹果皮 / AppleSkin");
        return translations.getOrDefault(slug.toLowerCase(Locale.ROOT), fallback);
    }

    private JPanel createWebToolsPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel links = new JPanel(new GridLayout(0, 2, 10, 10));
        addWebButton(links, "Modrinth 模组", "https://modrinth.com/mods");
        addWebButton(links, "CurseForge 模组", "https://www.curseforge.com/minecraft/mc-mods");
        addWebButton(links, "Forge 官网", "https://files.minecraftforge.net/");
        addWebButton(links, "NeoForge 官网", "https://neoforged.net/");
        addWebButton(links, "Fabric 官网", "https://fabricmc.net/");
        addWebButton(links, "MCWiki", "https://zh.minecraft.wiki/");
        panel.add(links, BorderLayout.NORTH);

        JPanel mapPanel = new JPanel(new GridBagLayout());
        mapPanel.setBorder(BorderFactory.createTitledBorder("世界地图与遗迹查询"));
        GridBagConstraints gc = new GridBagConstraints(); gc.insets = new Insets(5, 5, 5, 5); gc.fill = GridBagConstraints.HORIZONTAL;
        JTextField seedField = new JTextField(20); JTextField xField = new JTextField("0", 8); JTextField zField = new JTextField("0", 8);
        JComboBox<String> dimensionCombo = new JComboBox<>(new String[]{"主世界", "下界", "末地"});
        gc.gridx = 0; gc.gridy = 0; mapPanel.add(new JLabel("世界种子:"), gc); gc.gridx = 1; gc.gridwidth = 3; mapPanel.add(seedField, gc);
        gc.gridx = 0; gc.gridy = 1; gc.gridwidth = 1; mapPanel.add(new JLabel("X:"), gc); gc.gridx = 1; mapPanel.add(xField, gc);
        gc.gridx = 2; mapPanel.add(new JLabel("Z:"), gc); gc.gridx = 3; mapPanel.add(zField, gc);
        gc.gridx = 0; gc.gridy = 2; mapPanel.add(new JLabel("维度:"), gc); gc.gridx = 1; mapPanel.add(dimensionCombo, gc);
        JButton mapBtn = new ModernButton("打开 ChunkBase 地图"); JButton ruinBtn = new ModernButton("查询遗迹与结构");
        gc.gridx = 2; mapPanel.add(mapBtn, gc); gc.gridx = 3; mapPanel.add(ruinBtn, gc);

        mapBtn.addActionListener(e -> openBrowser("https://www.chunkbase.com/apps/seed-map#seed=" + urlEncode(seedField.getText().trim()) + "&platform=java&dimension=" + dimensionCombo.getSelectedIndex()));
        ruinBtn.addActionListener(e -> openBrowser("https://www.chunkbase.com/apps/seed-map#seed=" + urlEncode(seedField.getText().trim()) + "&platform=java&dimension=" + dimensionCombo.getSelectedIndex() + "&x=" + urlEncode(xField.getText().trim()) + "&z=" + urlEncode(zField.getText().trim())));
        panel.add(mapPanel, BorderLayout.CENTER);
        return panel;
    }

    private String urlEncode(String text) {
        try { return URLEncoder.encode(text, StandardCharsets.UTF_8.name()).replace("+", "%20"); } catch (Exception e) { return text; }
    }

    private void addWebButton(JPanel panel, String title, String url) {
        JButton button = new ModernButton(title); button.addActionListener(e -> openBrowser(url)); panel.add(button);
    }

    private void openBrowser(String url) {
        if (Boolean.parseBoolean(config.getProperty("internalBrowserEnabled", "false"))) {
            if (browserAddress != null) browserAddress.setText(url);
            if (toolTabs != null) {
                for (int i = 0; i < toolTabs.getTabCount(); i++) {
                    if (toolTabs.getTitleAt(i).contains("Browser") || toolTabs.getTitleAt(i).contains("浏览器")) { toolTabs.setSelectedIndex(i); break; }
                }
            }
            if (browserNavigate != null) browserNavigate.run();
            return;
        }
        try {
            Desktop.getDesktop().browse(java.net.URI.create(url));
        } catch (Exception ex) {
            parent.logError((parent.isEnglish() ? "Unable to open website: " : "无法打开网页: ") + ex.getMessage());
        }
    }

    private JPanel createBrowserPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        JTextField address = new JTextField("https://modrinth.com/mods");
        browserAddress = address;
        JButton back = new ModernButton(parent.isEnglish() ? "Back" : "后退");
        JButton go = new ModernButton(parent.isEnglish() ? "Go" : "访问");
        JButton openExternal = new ModernButton(parent.isEnglish() ? "Open externally" : "用系统浏览器打开");
        JEditorPane page = new JEditorPane(); page.setEditable(false); page.setContentType("text/html");
        page.setText(parent.isEnglish()
            ? "<html><body><h3>Experimental built-in browser</h3><p>Many modern websites require JavaScript and may not render here. Use the address bar to try a page, or disable this option in Global Settings to open links in your system browser.</p></body></html>"
            : "<html><body><h3>内置浏览器（实验）</h3><p>许多现代网站需要 JavaScript，可能无法在此显示。可在地址栏尝试访问；关闭全局设置中的实验选项后，网页链接会使用系统浏览器打开。</p></body></html>");
        java.util.List<java.net.URL> history = new java.util.ArrayList<>();
        java.util.concurrent.atomic.AtomicInteger navigationSequence = new java.util.concurrent.atomic.AtomicInteger();
        Runnable navigate = () -> {
            if (!Boolean.parseBoolean(config.getProperty("internalBrowserEnabled", "false"))) {
                openBrowser(address.getText().trim());
                return;
            }
            String requestedAddress = address.getText().trim();
            int requestId = navigationSequence.incrementAndGet();
            new Thread(() -> {
                try {
                    java.net.URL url = java.net.URI.create(requestedAddress).toURL();
                    String protocol = url.getProtocol();
                    if (!"http".equalsIgnoreCase(protocol) && !"https".equalsIgnoreCase(protocol)) {
                        throw new IllegalArgumentException(parent.isEnglish() ? "Only HTTP and HTTPS URLs are supported." : "仅支持 HTTP 和 HTTPS 网页地址。");
                    }
                    SwingUtilities.invokeLater(() -> {
                        if (navigationSequence.get() == requestId) {
                            history.add(url);
                            page.setText("<html><body style='font-family:sans-serif'><b>"
                                + (parent.isEnglish() ? "Loading..." : "正在加载...") + "</b></body></html>");
                        }
                    });
                    CachedBrowserPage cached = browserPageCache.get(url.toString());
                    if (cached != null && System.currentTimeMillis() - cached.createdAt < 300_000) {
                        SwingUtilities.invokeLater(() -> {
                            if (navigationSequence.get() != requestId) return;
                            renderHtml(page, url, cached.html);
                            address.setText(url.toString());
                        });
                        return;
                    }
                    java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 XiaoliziLauncher");
                    connection.setRequestProperty("Accept-Encoding", "gzip");
                    connection.setConnectTimeout(10000); connection.setReadTimeout(15000);
                    try {
                        int responseCode = connection.getResponseCode();
                        if (responseCode < 200 || responseCode >= 400) throw new IOException("HTTP " + responseCode);
                        try (InputStream raw = connection.getInputStream();
                             InputStream in = "gzip".equalsIgnoreCase(connection.getContentEncoding())
                                 ? new java.util.zip.GZIPInputStream(raw) : raw) {
                            byte[] bytes = in.readNBytes(2_000_001);
                            if (bytes.length > 2_000_000) throw new IOException("Page exceeds the 2 MB preview limit.");
                            String html = new String(bytes, browserCharset(connection.getContentType()));
                            browserPageCache.put(url.toString(), new CachedBrowserPage(html, System.currentTimeMillis()));
                            SwingUtilities.invokeLater(() -> {
                                if (navigationSequence.get() != requestId) return;
                                renderHtml(page, url, html);
                            });
                        }
                    } finally {
                        connection.disconnect();
                    }
                    SwingUtilities.invokeLater(() -> {
                        if (navigationSequence.get() == requestId) address.setText(url.toString());
                    });
                } catch (Exception ex) {
                    SwingUtilities.invokeLater(() -> {
                        if (navigationSequence.get() == requestId) page.setText("<html><body><h3>"
                            + (parent.isEnglish() ? "Unable to load page" : "无法加载网页")
                            + "</h3><p>" + escapeHtml(ex.getMessage() == null ? ex.toString() : ex.getMessage())
                            + "</p></body></html>");
                    });
                }
            }).start();
        };
        back.addActionListener(e -> { if (history.size() > 1) { history.remove(history.size() - 1); address.setText(history.remove(history.size() - 1).toString()); navigate.run(); } });
        go.addActionListener(e -> navigate.run()); address.addActionListener(e -> navigate.run());
        openExternal.addActionListener(e -> openBrowser(address.getText().trim()));
        page.addHyperlinkListener(e -> { if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) { address.setText(e.getURL().toString()); navigate.run(); } });
        JPanel top = new JPanel(new BorderLayout(7, 0)) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(255, 255, 255, 178));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g2.setColor(new Color(255, 255, 255, 210));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
                g2.dispose();
                super.paintComponent(graphics);
            }
        };
        top.setOpaque(false);
        top.setBorder(BorderFactory.createEmptyBorder(7, 8, 7, 8));
        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        navigation.setOpaque(false); navigation.add(back); navigation.add(go);
        top.add(navigation, BorderLayout.WEST); top.add(address, BorderLayout.CENTER); top.add(openExternal, BorderLayout.EAST);
        address.putClientProperty("JComponent.roundRect", true);
        JPanel browserBody = new JPanel(new BorderLayout());
        browserBody.setOpaque(false);
        browserBody.add(new JScrollPane(page), BorderLayout.CENTER);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));
        panel.setOpaque(false);
        panel.add(top, BorderLayout.NORTH); panel.add(browserBody, BorderLayout.CENTER);
        browserNavigate = navigate;
        return panel;
    }

    private JPanel createModernBrowserPanel() {
        ModernBrowserPanel panel = new ModernBrowserPanel(parent.isEnglish());
        browserAddress = panel.getAddressField();
        browserNavigate = panel::navigateCurrentAddress;
        return panel;
    }

    private java.nio.charset.Charset browserCharset(String contentType) {
        if (contentType != null) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(?i)charset\\s*=\\s*[\"']?([^;\"'\\s]+)")
                .matcher(contentType);
            if (matcher.find()) {
                try { return java.nio.charset.Charset.forName(matcher.group(1)); }
                catch (IllegalArgumentException ex) { parent.logNormal("网页声明了未知字符编码: " + matcher.group(1)); }
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static final class CachedBrowserPage {
        private final String html;
        private final long createdAt;
        private CachedBrowserPage(String html, long createdAt) {
            this.html = html;
            this.createdAt = createdAt;
        }
    }

    private JPanel createOfflineSkinPanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        JLabel[] previews = new JLabel[2];
        JTextField[] paths = new JTextField[2];
        File[] selectedSkins = new File[2];
        String[] modelNames = parent.isEnglish()
            ? new String[]{"Classic / wide arms", "Slim / narrow arms"}
            : new String[]{"Classic / 粗手臂纹理", "Slim / 细手臂纹理"};
        JLabel status = new JLabel(parent.isEnglish()
            ? "Creates and enables a vanilla resource pack for the selected game directory."
            : "为当前版本生成并启用原版资源包，无需安装模组或皮肤加载器。");
        JButton apply = new ModernButton(parent.isEnglish() ? "Create and enable resource pack" : "生成并启用资源包");
        JPanel controls = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(6, 6, 6, 6); gc.fill = GridBagConstraints.HORIZONTAL; gc.anchor = GridBagConstraints.WEST;
        for (int i = 0; i < 2; i++) {
            final int skinIndex = i;
            previews[i] = new JLabel(parent.isEnglish() ? "No skin selected" : "尚未选择皮肤", SwingConstants.CENTER);
            previews[i].setPreferredSize(new Dimension(168, 150));
            previews[i].setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(185, 195, 205)),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
            paths[i] = new JTextField();
            paths[i].setEditable(false);
            JButton choose = new ModernButton(parent.isEnglish() ? "Choose PNG..." : "选择 PNG...");
            gc.gridx = 0; gc.gridy = i; gc.weightx = 0; controls.add(new JLabel(modelNames[i] + ":"), gc);
            gc.gridx = 1; gc.weightx = 1; controls.add(paths[i], gc);
            gc.gridx = 2; gc.weightx = 0; controls.add(choose, gc);
            gc.gridx = 3; controls.add(previews[i], gc);
            choose.addActionListener(event -> {
                JFileChooser chooser = new JFileChooser();
                chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("PNG skin (64x64 or 64x32)", "png"));
                if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
                File file = chooser.getSelectedFile();
                try {
                    previews[skinIndex].setIcon(OfflineSkinManager.preview(file, 120));
                    previews[skinIndex].setText("");
                    paths[skinIndex].setText(file.getAbsolutePath());
                    selectedSkins[skinIndex] = file;
                    status.setText(parent.isEnglish()
                        ? "Skin image validated. The selected game profile still controls player model geometry."
                        : "皮肤格式正确；玩家手臂模型仍由游戏配置决定，资源包不修改模型几何。");
                } catch (IOException ex) {
                    selectedSkins[skinIndex] = null;
                    previews[skinIndex].setIcon(null);
                    previews[skinIndex].setText(parent.isEnglish() ? "Invalid skin image" : "皮肤图片无效");
                    status.setText((parent.isEnglish() ? "Invalid skin: " : "皮肤文件无效：") + ex.getMessage());
                }
            });
        }
        gc.gridx = 0; gc.gridy = 2; gc.gridwidth = 4;
        controls.add(new JLabel(parent.isEnglish()
            ? "<html>Select separate 64x64 or legacy 64x32 textures for classic and slim models. If one is omitted, the other is used for both. Resource packs replace textures only; Minecraft/profile settings determine arm geometry and official custom skins are not overridden.</html>"
            : "<html>可分别为 Classic 和 Slim 模型选择 64x64 或旧版 64x32 纹理；只选一张时会同时用于两种纹理。资源包只替换纹理，手臂粗细仍由 Minecraft/玩家配置决定；正版账号的自定义皮肤不受此资源包控制。</html>"), gc);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        actions.add(apply);
        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.setOpaque(false);
        content.add(status, BorderLayout.NORTH);
        content.add(controls, BorderLayout.CENTER);
        content.add(actions, BorderLayout.SOUTH);
        panel.add(content, BorderLayout.CENTER);

        apply.addActionListener(event -> {
            String version = (String) mainVersionCombo.getSelectedItem();
            if (version == null || (selectedSkins[0] == null && selectedSkins[1] == null)) {
                status.setText(parent.isEnglish() ? "Select a game version and skin PNG first." : "请先选择游戏版本和皮肤 PNG。");
                return;
            }
            try {
                File gameDir = LauncherAPI.getGameDirectory(config, version);
                File applied = OfflineSkinManager.apply(selectedSkins[0], selectedSkins[1], gameDir, version);
                status.setText(parent.isEnglish()
                    ? "Resource pack enabled. Restart the game to apply it: " + applied.getAbsolutePath()
                    : "资源包已启用，请重新启动游戏以应用：" + applied.getAbsolutePath());
                parent.logInfo("[离线皮肤] 已生成并启用资源包: " + applied.getAbsolutePath());
            } catch (IOException ex) {
                status.setText((parent.isEnglish() ? "Unable to create resource pack: " : "生成资源包失败：") + ex.getMessage());
                parent.logError("[离线皮肤] " + ex.getMessage());
            }
        });
        return panel;
    }

    private void renderHtml(JEditorPane page, java.net.URL url, String html) {
        try {
            javax.swing.text.html.HTMLEditorKit kit = (javax.swing.text.html.HTMLEditorKit) page.getEditorKit();
            javax.swing.text.html.HTMLDocument document = (javax.swing.text.html.HTMLDocument) kit.createDefaultDocument();
            document.setBase(url);
            kit.read(new StringReader(html), document, 0);
            page.setDocument(document);
            page.setCaretPosition(0);
        } catch (Exception ex) {
            page.setText("<html><body><h3>" + (parent.isEnglish() ? "Unable to display page" : "无法显示网页") + "</h3><p>" + ex.getMessage() + "</p></body></html>");
        }
    }

    private JPanel createGameFolderPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        File gameRoot = LauncherAPI.getMinecraftDir(config).getAbsoluteFile();
        JTextField folderField = new JTextField();
        folderField.setEditable(false);
        DefaultListModel<File> files = new DefaultListModel<>();
        JList<File> fileList = new JList<>(files);
        fileList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                File file = (File) value;
                setText((file.isDirectory() ? "📁 " : "📄 ") + file.getName());
                setFont(new Font(Font.DIALOG, Font.PLAIN, 13));
                return this;
            }
        });
        JTextArea editor = new JTextArea();
        java.awt.Font editorFont = UIManager.getFont("defaultFont");
        editor.setFont((editorFont == null ? UiKit.font(Font.PLAIN, 13) : editorFont).deriveFont(Font.PLAIN, 13f));
        JLabel fileStatus = new JLabel(parent.isEnglish()
            ? "Select a text file to preview and edit it."
            : "选择文本文件即可预览和编辑。");
        JButton refresh = new ModernButton(parent.isEnglish() ? "Refresh" : "刷新");
        JButton up = new ModernButton(parent.isEnglish() ? "Up" : "上级");
        JButton save = new ModernButton(parent.isEnglish() ? "Save file" : "保存文件");
        save.setEnabled(false);
        File[] currentDirectory = {gameRoot};
        File[] selectedFile = {null};
        final int maxEditableBytes = 2 * 1024 * 1024;
        java.util.Set<String> editableExtensions = new java.util.HashSet<>(java.util.Arrays.asList(
            "txt", "json", "properties", "cfg", "toml", "yaml", "yml", "log", "xml", "md", "html", "css", "js", "bat", "sh", "ini"));

        Runnable load = () -> {
            files.clear();
            selectedFile[0] = null;
            save.setEnabled(false);
            editor.setText("");
            File folder = currentDirectory[0];
            folderField.setText(folder.getAbsolutePath());
            try {
                File canonicalRoot = gameRoot.getCanonicalFile();
                File canonicalFolder = folder.getCanonicalFile();
                String rootPath = canonicalRoot.getPath() + File.separator;
                if (!canonicalFolder.equals(canonicalRoot) && !canonicalFolder.getPath().startsWith(rootPath)) {
                    throw new IOException("Folder is outside the Minecraft directory.");
                }
                File[] children = folder.listFiles();
                if (children == null) throw new IOException("Unable to read folder: " + folder);
                java.util.Arrays.sort(children, java.util.Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
                for (File child : children) files.addElement(child);
                fileStatus.setText(parent.isEnglish()
                    ? "Select a text file to preview and edit it. Files larger than 2 MB are read-only."
                    : "选择文本文件即可预览和编辑；超过 2 MB 的文件仅显示信息。");
            } catch (IOException ex) {
                fileStatus.setText((parent.isEnglish() ? "Unable to list folder: " : "无法读取文件夹：") + ex.getMessage());
                parent.logError("[文件预览] " + ex.getMessage());
            }
        };
        refresh.addActionListener(event -> load.run());
        up.addActionListener(event -> {
            File parentDirectory = currentDirectory[0].getParentFile();
            if (parentDirectory == null) return;
            try {
                String rootPath = gameRoot.getCanonicalPath();
                String parentPath = parentDirectory.getCanonicalPath();
                if (!parentPath.equals(rootPath) && !parentPath.startsWith(rootPath + File.separator)) return;
                currentDirectory[0] = parentDirectory;
                load.run();
            } catch (IOException ex) {
                fileStatus.setText((parent.isEnglish() ? "Unable to open parent folder: " : "无法打开上级文件夹：") + ex.getMessage());
            }
        });
        fileList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        fileList.addListSelectionListener(event -> {
            if (event.getValueIsAdjusting()) return;
            File file = fileList.getSelectedValue();
            selectedFile[0] = null;
            save.setEnabled(false);
            if (file == null) return;
            if (file.isDirectory()) {
                editor.setText(parent.isEnglish()
                    ? "Double-click to open this folder."
                    : "双击以打开此文件夹。");
                fileStatus.setText(parent.isEnglish() ? "Folder selected." : "已选择文件夹。");
                return;
            }
            try {
                File canonicalRoot = gameRoot.getCanonicalFile();
                File canonicalFile = file.getCanonicalFile();
                if (!canonicalFile.getPath().startsWith(canonicalRoot.getPath() + File.separator)) {
                    throw new IOException("File is outside the Minecraft directory.");
                }
                long length = Files.size(canonicalFile.toPath());
                String name = file.getName();
                int dot = name.lastIndexOf('.');
                String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
                if (!editableExtensions.contains(extension)) {
                    editor.setText("");
                    fileStatus.setText((parent.isEnglish() ? "Preview/edit is supported for text files only: " : "仅支持预览和编辑文本文件：")
                        + file.getName());
                } else if (length > maxEditableBytes) {
                    editor.setText("");
                    fileStatus.setText((parent.isEnglish() ? "File exceeds the 2 MB editing limit: " : "文件超过 2 MB 编辑上限：")
                        + file.getName());
                } else {
                    editor.setText(Files.readString(canonicalFile.toPath(), StandardCharsets.UTF_8));
                    editor.setCaretPosition(0);
                    selectedFile[0] = canonicalFile;
                    save.setEnabled(true);
                    fileStatus.setText((parent.isEnglish() ? "Editing UTF-8 text file: " : "正在编辑 UTF-8 文本文件：")
                        + file.getName());
                }
            } catch (IOException ex) {
                editor.setText("");
                fileStatus.setText((parent.isEnglish() ? "Unable to preview file: " : "无法预览文件：") + ex.getMessage());
                parent.logError("[文件预览] " + ex.getMessage());
            }
        });
        fileList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) {
                if (event.getClickCount() != 2) return;
                File file = fileList.getSelectedValue();
                if (file == null || !file.isDirectory()) return;
                try {
                    String rootPath = gameRoot.getCanonicalPath();
                    String targetPath = file.getCanonicalPath();
                    if (!targetPath.startsWith(rootPath + File.separator)) {
                        throw new IOException("Folder is outside the Minecraft directory.");
                    }
                    currentDirectory[0] = file;
                    load.run();
                } catch (IOException ex) {
                    fileStatus.setText((parent.isEnglish() ? "Unable to open folder: " : "无法打开文件夹：") + ex.getMessage());
                }
            }
        });
        save.addActionListener(event -> {
            File file = selectedFile[0];
            if (file == null) return;
            try {
                File canonicalRoot = gameRoot.getCanonicalFile();
                if (!file.getCanonicalPath().startsWith(canonicalRoot.getPath() + File.separator)) {
                    throw new IOException("File is outside the Minecraft directory.");
                }
                Files.writeString(file.toPath(), editor.getText(), StandardCharsets.UTF_8);
                fileStatus.setText((parent.isEnglish() ? "Saved: " : "已保存：") + file.getName());
                parent.logInfo("[文件预览] 已保存 " + file.getAbsolutePath());
            } catch (IOException ex) {
                fileStatus.setText((parent.isEnglish() ? "Unable to save file: " : "保存文件失败：") + ex.getMessage());
                parent.logError("[文件预览] " + ex.getMessage());
            }
        });
        JPanel top = new JPanel(new BorderLayout(5, 5));
        top.add(folderField, BorderLayout.CENTER);
        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        navigation.add(up);
        navigation.add(refresh);
        top.add(navigation, BorderLayout.EAST);
        JScrollPane editorScroll = new JScrollPane(editor);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(fileList), editorScroll);
        split.setResizeWeight(0.28);
        JPanel bottom = new JPanel(new BorderLayout(8, 4));
        bottom.add(fileStatus, BorderLayout.CENTER);
        bottom.add(save, BorderLayout.EAST);
        panel.add(top, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);
        panel.add(bottom, BorderLayout.SOUTH);
        load.run();
        return panel;
    }

    private JPanel createGameSettingsPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        String v = (String) mainVersionCombo.getSelectedItem();
        if (v == null || v.isBlank()) v = config.getProperty("versionId", "1.21.1");
        File options = new File(LauncherAPI.getGameDirectory(config, v), "options.txt");
        if (!options.exists()) {
            try {
                Files.createDirectories(options.getParentFile().toPath());
                Files.writeString(options.toPath(), "", StandardCharsets.UTF_8);
            } catch (IOException ex) {
                parent.logError("无法创建游戏设置文件: " + ex.getMessage());
            }
        }
        final File optionsFile = options;

        java.util.LinkedHashMap<String, String> values = readOptions(optionsFile);
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints(); gc.insets = new Insets(5, 5, 5, 5); gc.anchor = GridBagConstraints.WEST;

        JCheckBox fullscreen = booleanSetting("fullscreen", values, parent.isEnglish() ? "Fullscreen" : "全屏");
        JCheckBox vsync = booleanSetting("enableVsync", values, parent.isEnglish() ? "Enable VSync" : "垂直同步");
        JCheckBox subtitles = booleanSetting("showSubtitles", values, parent.isEnglish() ? "Show subtitles" : "显示字幕");
        JCheckBox viewBob = booleanSetting("bobView", values, parent.isEnglish() ? "View bobbing" : "视角摇晃");
        JCheckBox autoJump = booleanSetting("autoJump", values, parent.isEnglish() ? "Auto jump" : "自动跳跃");
        JCheckBox smoothCamera = booleanSetting("smoothCamera", values, parent.isEnglish() ? "Smooth camera" : "平滑视角");

        JSpinner renderDistance = new JSpinner(new SpinnerNumberModel(parseInt(values.get("renderDistance"), 12), 2, 32, 1));
        JSpinner simulationDistance = new JSpinner(new SpinnerNumberModel(parseInt(values.get("simulationDistance"), 12), 2, 32, 1));
        JSpinner maxFps = new JSpinner(new SpinnerNumberModel(parseInt(values.get("maxFps"), 120), 10, 260, 10));
        JSpinner guiScale = new JSpinner(new SpinnerNumberModel(parseInt(values.get("guiScale"), 0), 0, 6, 1));
        JSlider sensitivity = new JSlider(0, 100, (int) (parseDouble(values.get("mouseSensitivity"), 0.5) * 100));
        double storedFov = Math.max(0, Math.min(1, parseDouble(values.get("fov"), 0.5)));
        JSpinner fov = new JSpinner(new SpinnerNumberModel((int) Math.round(30 + storedFov * 80), 30, 110, 1));
        JSlider brightness = new JSlider(0, 100, (int) Math.round(Math.max(0, Math.min(1, parseDouble(values.get("gamma"), 0.5))) * 100));
        JComboBox<String> graphics = new JComboBox<>(new String[]{"fast", "fancy", "fabulous", "custom"});
        graphics.setSelectedItem(values.getOrDefault("graphicsPreset", "fancy"));
        JComboBox<String> clouds = new JComboBox<>(new String[]{"true", "fast", "fancy", "false"});
        String storedClouds = values.getOrDefault("renderClouds", "\"true\"");
        clouds.setSelectedItem(storedClouds.replace("\"", ""));
        JComboBox<String> particles = new JComboBox<>(new String[]{"0", "1", "2"});
        particles.setSelectedItem(values.getOrDefault("particles", "0"));
        JCheckBox entityShadows = booleanSetting("entityShadows", values, parent.isEnglish() ? "Entity shadows" : "实体阴影");
        JSlider masterVolume = new JSlider(0, 100, (int) (parseDouble(values.get("soundCategory_master"), 1) * 100));
        JSlider musicVolume = new JSlider(0, 100, (int) (parseDouble(values.get("soundCategory_music"), 1) * 100));
        JSlider weatherVolume = new JSlider(0, 100, (int) (parseDouble(values.get("soundCategory_weather"), 1) * 100));

        int row = 0;
        addSetting(form, gc, row++, fullscreen, vsync); addSetting(form, gc, row++, subtitles, viewBob);
        addSetting(form, gc, row++, autoJump, smoothCamera);
        addSetting(form, gc, row++, (parent.isEnglish() ? "Render distance" : "渲染距离"), renderDistance, (parent.isEnglish() ? "Simulation distance" : "模拟距离"), simulationDistance);
        addSetting(form, gc, row++, (parent.isEnglish() ? "Maximum FPS" : "最大帧率"), maxFps, (parent.isEnglish() ? "GUI scale" : "界面缩放"), guiScale);
        addSetting(form, gc, row++, parent.isEnglish() ? "Field of view" : "视野", fov,
            parent.isEnglish() ? "Graphics" : "画面品质", graphics);
        addSetting(form, gc, row++, parent.isEnglish() ? "Clouds" : "云", clouds,
            parent.isEnglish() ? "Particles (All / Decreased / Minimal)" : "粒子（全部 / 减少 / 最少）", particles);
        addSetting(form, gc, row++, entityShadows, new JLabel(""));
        addSliderSetting(form, gc, row++, parent.isEnglish() ? "Brightness" : "亮度", brightness);
        addSliderSetting(form, gc, row++, parent.isEnglish() ? "Mouse sensitivity" : "鼠标灵敏度", sensitivity);
        addSliderSetting(form, gc, row++, parent.isEnglish() ? "Master volume" : "主音量", masterVolume);
        addSliderSetting(form, gc, row++, parent.isEnglish() ? "Music volume" : "音乐音量", musicVolume);
        addSliderSetting(form, gc, row, parent.isEnglish() ? "Weather volume" : "天气音量", weatherVolume);

        JButton save = new ModernButton(parent.isEnglish() ? "Save Game Settings" : "保存游戏设置");
        save.addActionListener(e -> {
            java.util.LinkedHashMap<String, String> output = readOptions(optionsFile);
            output.put("fullscreen", String.valueOf(fullscreen.isSelected())); output.put("enableVsync", String.valueOf(vsync.isSelected()));
            output.put("showSubtitles", String.valueOf(subtitles.isSelected())); output.put("bobView", String.valueOf(viewBob.isSelected()));
            output.put("autoJump", String.valueOf(autoJump.isSelected())); output.put("smoothCamera", String.valueOf(smoothCamera.isSelected()));
            output.put("renderDistance", String.valueOf(renderDistance.getValue())); output.put("simulationDistance", String.valueOf(simulationDistance.getValue()));
            output.put("maxFps", String.valueOf(maxFps.getValue())); output.put("guiScale", String.valueOf(guiScale.getValue()));
            output.put("mouseSensitivity", String.format(java.util.Locale.ROOT, "%.2f", sensitivity.getValue() / 100.0));
            output.put("fov", String.format(java.util.Locale.ROOT, "%.2f", (((Integer) fov.getValue()) - 30) / 80.0));
            output.put("gamma", String.format(java.util.Locale.ROOT, "%.2f", brightness.getValue() / 100.0));
            output.put("graphicsPreset", String.valueOf(graphics.getSelectedItem()));
            output.put("renderClouds", "\"" + clouds.getSelectedItem() + "\"");
            output.put("particles", String.valueOf(particles.getSelectedItem()));
            output.put("entityShadows", String.valueOf(entityShadows.isSelected()));
            output.put("soundCategory_master", String.format(java.util.Locale.ROOT, "%.2f", masterVolume.getValue() / 100.0));
            output.put("soundCategory_music", String.format(java.util.Locale.ROOT, "%.2f", musicVolume.getValue() / 100.0));
            output.put("soundCategory_weather", String.format(java.util.Locale.ROOT, "%.2f", weatherVolume.getValue() / 100.0));
            if (writeOptions(optionsFile, output)) {
                parent.logInfo(parent.isEnglish() ? "[Game Settings] Saved: " + optionsFile.getAbsolutePath() : "[游戏设置] 已保存: " + optionsFile.getAbsolutePath());
            } else {
                JOptionPane.showMessageDialog(this,
                    parent.isEnglish() ? "Unable to save options.txt. Check the log for details." : "无法保存 options.txt，请查看日志详情。",
                    parent.isEnglish() ? "Save failed" : "保存失败", JOptionPane.ERROR_MESSAGE);
            }
        });

        JLabel location = new JLabel(parent.isEnglish() ? "Editing: " : "正在编辑: "); location.setText(location.getText() + optionsFile.getAbsolutePath());
        JPanel bottom = new JPanel(new BorderLayout()); bottom.add(location, BorderLayout.CENTER); bottom.add(save, BorderLayout.EAST);
        panel.add(new JScrollPane(form), BorderLayout.CENTER); panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createVersionSettingsPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(7, 7, 7, 7);
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.anchor = GridBagConstraints.WEST;
        String version = (String) mainVersionCombo.getSelectedItem();
        if (version == null || version.isBlank()) version = config.getProperty("versionId", "1.21.1");
        final String versionId = version;
        String prefix = "version." + versionId + ".";
        JTextField javaPath = new JTextField(config.getProperty(prefix + "javaPath", ""), 32);
        JTextField maxMemory = new JTextField(config.getProperty(prefix + "maxMemory", ""), 10);
        JButton browse = new ModernButton(parent.isEnglish() ? "Browse..." : "浏览...");
        browse.addActionListener(event -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
            if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                javaPath.setText(chooser.getSelectedFile().getAbsolutePath());
            }
        });
        gc.gridx = 0; gc.gridy = 0; panel.add(new JLabel(parent.isEnglish() ? "Version:" : "当前版本:"), gc);
        gc.gridx = 1; gc.gridwidth = 2; panel.add(new JLabel(versionId), gc);
        gc.gridx = 0; gc.gridy = 1; gc.gridwidth = 1; panel.add(new JLabel(parent.isEnglish() ? "Java executable:" : "Java 可执行文件:"), gc);
        gc.gridx = 1; panel.add(javaPath, gc); gc.gridx = 2; panel.add(browse, gc);
        gc.gridx = 0; gc.gridy = 2; panel.add(new JLabel(parent.isEnglish() ? "Maximum memory:" : "最大内存:"), gc);
        gc.gridx = 1; panel.add(maxMemory, gc);
        gc.gridx = 0; gc.gridy = 3; gc.gridwidth = 3;
        panel.add(new JLabel(parent.isEnglish()
            ? "Blank values use Global Settings. Example memory: 4G. These overrides apply only to this version."
            : "留空时使用全局设置。内存示例：4G。此处的覆盖项仅对当前版本生效。"), gc);
        JButton save = new ModernButton(parent.isEnglish() ? "Save Version Settings" : "保存版本设置");
        save.addActionListener(event -> {
            String memory = maxMemory.getText().trim();
            if (!memory.isEmpty() && !memory.matches("(?i)\\d+[KMG]?")) {
                JOptionPane.showMessageDialog(this,
                    parent.isEnglish() ? "Enter memory such as 2048M or 4G." : "请输入如 2048M 或 4G 的内存值。",
                    parent.isEnglish() ? "Invalid memory" : "内存格式错误", JOptionPane.ERROR_MESSAGE);
                return;
            }
            putVersionOverride(prefix + "javaPath", javaPath.getText().trim());
            putVersionOverride(prefix + "maxMemory", memory);
            LauncherAPI.saveConfig(config);
            parent.logInfo(parent.isEnglish() ? "[Version Settings] Saved for " + versionId : "[版本设置] 已保存：" + versionId);
        });
        gc.gridx = 0; gc.gridy = 4; gc.gridwidth = 3; gc.anchor = GridBagConstraints.EAST;
        panel.add(save, gc);
        return panel;
    }

    private void putVersionOverride(String key, String value) {
        if (value.isEmpty()) config.remove(key);
        else config.setProperty(key, value);
    }

    private void addSliderSetting(JPanel panel, GridBagConstraints gc, int row, String label, JSlider slider) {
        gc.gridx = 0; gc.gridy = row; gc.gridwidth = 1; panel.add(new JLabel(label), gc);
        gc.gridx = 1; gc.gridwidth = 3; gc.fill = GridBagConstraints.HORIZONTAL; panel.add(slider, gc);
        gc.gridwidth = 1;
    }

    private java.util.LinkedHashMap<String, String> readOptions(File file) {
        java.util.LinkedHashMap<String, String> result = new java.util.LinkedHashMap<>();
        if (!file.isFile()) return result;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line; while ((line = reader.readLine()) != null) { int i = line.indexOf(':'); if (i > 0) result.put(line.substring(0, i), line.substring(i + 1)); }
        } catch (IOException ex) {
            parent.logError("无法读取游戏设置文件 " + file.getAbsolutePath() + ": " + ex.getMessage());
        }
        return result;
    }

    private boolean writeOptions(File file, java.util.LinkedHashMap<String, String> options) {
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
            for (java.util.Map.Entry<String, String> entry : options.entrySet()) writer.write(entry.getKey() + ":" + entry.getValue() + "\n");
            return true;
        } catch (IOException ex) {
            parent.logError("Cannot save game settings: " + ex.getMessage());
            return false;
        }
    }

    private JCheckBox booleanSetting(String key, java.util.Map<String, String> values, String label) { return new JCheckBox(label, parseBoolean(values.get(key), false)); }
    private boolean parseBoolean(String value, boolean fallback) { return value == null ? fallback : "true".equalsIgnoreCase(value) || "1".equals(value); }
    private int parseInt(String value, int fallback) { try { return Integer.parseInt(value); } catch (Exception e) { return fallback; } }
    private double parseDouble(String value, double fallback) { try { return Double.parseDouble(value); } catch (Exception e) { return fallback; } }
    private void addSetting(JPanel panel, GridBagConstraints gc, int row, JComponent first, JComponent second) { gc.gridwidth=1; gc.gridx=0; gc.gridy=row; panel.add(first,gc); gc.gridx=1; gc.gridy=row; panel.add(second,gc); }
    private void addSetting(JPanel panel, GridBagConstraints gc, int row, String label1, JComponent first, String label2, JComponent second) { gc.gridwidth=1; gc.gridx=0; gc.gridy=row; panel.add(new JLabel(label1),gc); gc.gridx=1; panel.add(first,gc); gc.gridx=2; panel.add(new JLabel(label2),gc); gc.gridx=3; panel.add(second,gc); }

    private JPanel createCustomPanel() {
        JPanel panel = new JPanel(new GridBagLayout()); GridBagConstraints gc = new GridBagConstraints(); gc.insets = new Insets(5, 5, 5, 5); gc.fill = GridBagConstraints.HORIZONTAL;
        JTextField urlField = new JTextField(30); JTextField pathField = new JTextField(30);
        pathField.setText(new File(LauncherAPI.getMinecraftDir(config), "custom").getAbsolutePath().replace('\\', '/'));
        JButton browseBtn = new ModernButton("浏览"); JButton dlBtn = new ModernButton("下载");
        gc.gridx=0; gc.gridy=0; panel.add(new JLabel("下载直链:"), gc); gc.gridx=1; gc.gridwidth=2; panel.add(urlField, gc);
        gc.gridx=0; gc.gridy=1; gc.gridwidth=1; panel.add(new JLabel("保存到:"), gc); gc.gridx=1; panel.add(pathField, gc); gc.gridx=2; panel.add(browseBtn, gc);
        gc.gridx=0; gc.gridy=2; gc.gridwidth=3; panel.add(dlBtn, gc);
        browseBtn.addActionListener(e -> { JFileChooser fc = new JFileChooser(); fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY); if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) pathField.setText(fc.getSelectedFile().getAbsolutePath().replace('\\', '/')); });
        
        dlBtn.addActionListener(e -> {
            String url = urlField.getText().trim(); if (url.isEmpty()) return;
            String fn = url.substring(url.lastIndexOf('/') + 1); if (fn.isEmpty()) fn = "file.dat";
            
            // === 修复了这里的 Lambda 问题 ===
            final String finalFn = fn;
            
            File out = new File(pathField.getText().trim(), finalFn);
            DownloadProgressDialog progress = new DownloadProgressDialog(parent, "下载 " + finalFn);
            progress.show();
            new Thread(() -> {
                parent.logInfo("[工具箱] 开始下载直链...");
                boolean ok = LauncherAPI.downloadFileWithProgress(url, out,
                    (p, detail) -> {
                        parent.logNormal("[" + finalFn + "] " + p + "% (" + detail + ")");
                        progress.update(p, detail);
                    }, config.getProperty("downloadCacheDir", ""));
                if (ok) {
                    progress.complete("下载完成: " + finalFn);
                    parent.logInfo("[工具箱] 下载完成: " + out.getAbsolutePath());
                } else {
                    progress.fail("下载失败: " + finalFn);
                    parent.logError("[工具箱] 下载失败: " + url);
                }
            }).start();
        });
        return panel;
    }
    private static final class LoaderIcon implements Icon {
        private final String label;
        private final ImageIcon resourceIcon;
        private LoaderIcon(String label) { this.label = label; this.resourceIcon = LauncherAPI.getVersionIcon(label, 36); }
        public int getIconWidth() { return 36; }
        public int getIconHeight() { return 36; }
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            if (resourceIcon != null) {
                resourceIcon.paintIcon(component, graphics, x, y);
                return;
            }
            Graphics2D g2 = (Graphics2D) graphics.create();
            Color color = "Fabric".equalsIgnoreCase(label) ? new Color(65, 155, 210)
                : "Forge".equalsIgnoreCase(label) ? new Color(210, 105, 45)
                : "NeoForge".equalsIgnoreCase(label) ? new Color(135, 80, 175) : new Color(90, 150, 90);
            g2.setColor(color); g2.fillRoundRect(x + 2, y + 2, 32, 32, 8, 8);
            g2.setColor(Color.WHITE); g2.setFont(g2.getFont().deriveFont(Font.BOLD, 16f));
            String text = label.length() > 0 ? label.substring(0, 1).toUpperCase(Locale.ROOT) : "?";
            FontMetrics metrics = g2.getFontMetrics();
            g2.drawString(text, x + (36 - metrics.stringWidth(text)) / 2, y + (36 + metrics.getAscent() - metrics.getDescent()) / 2);
            g2.dispose();
        }
    }

    private interface LoaderTask { void run(String mcVer, String loaderVersion, LauncherAPI.ProgressListener progress) throws Exception; }
}




