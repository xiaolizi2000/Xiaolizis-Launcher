import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.AWTEventListener;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MinimalLauncher extends JFrame {
    private final JTextField usernameField = new JTextField(14);
    private final JComboBox<String> versionCombo = new JComboBox<>();
    private final JTextField memoryField   = new JTextField(5);
    
    private final JTextPane logPane        = new JTextPane();
    private StyledDocument logDoc;
    private SimpleAttributeSet styleInfo, styleError, styleGame, styleNormal;

    private final JButton launchButton = new JButton("启动游戏");
    private final JLabel statusLabel = new JLabel("就绪");
    private final JProgressBar progressBar = new JProgressBar(0, 100);
    private final Properties config;
    private volatile Process runningGameProcess;
    private volatile boolean exitWhenGameEnds;
    private JTabbedPane toolTabs;
    private JLabel footerLabel;
    private static final int WINDOW_ARC = 44;
    private static final int CARD_ARC = 34;
    private JPanel rootPanel;
    private JPanel contentCard;
    // 欢迎层（铺满整个程序）+ 主页新闻卡
    private JPanel welcomeOverlay;
    private ModernBrowserPanel welcomeBrowser;
    private java.awt.event.ComponentAdapter welcomeResizer;
    private JLabel newsVersionLabel;

    private BufferedImage backgroundImage;
    private BufferedImage baseBackdrop, glassBackdrop, bannerGrass;
    /** 切页动效状态：子组件整体透明度与垂直偏移（0/0 表示静止）。 */
    private float viewFade = 1f, viewSlide = 0f;
    /** 切页动效用的整页快照，动画结束即丢弃。 */
    private BufferedImage viewSnapshot;
    private int backdropWidth = -1, backdropHeight = -1;
    private final CardLayout viewCards = new CardLayout();
    private JPanel viewPanel;
    private final List<NavButton> navButtons = new ArrayList<>();
    private JLabel bannerVersionLabel, bannerMemoryLabel, bannerIconLabel;
    private PillLabel bannerBadge;
    private JTextField searchField;
    private JPanel versionRail;
    private NavButton accountNav;
    private NavButton homeNavBtn, versionNavBtn, modsNavBtn, logNavBtn, settingsNavBtn, downloadNavBtn, communityNavBtn;
    private DownloadView downloadView;
    private CommunityView communityView;
    private final java.util.Set<String> builtViews = new java.util.HashSet<>();
    private GrassBlockLogo logoBlock;
    private JLabel quickUpdateIcon;
    private boolean checkingUpdates;
    private UiKit.SpinnerIcon launchSpinner;
    private AvatarBadge homeAvatar;
    private SettingsView settingsView;
    /** 当前界面按哪种语言建出来的；设置页改了语言就靠它判断要不要重建。 */
    private boolean uiEnglish;
    private String currentView = "home";
    private AuthlibAccountManager.Session accountSession;
    private long avatarRequestId;
    private AWTEventListener activityListener;
    private Timer resizeRepaintTimer;
    private SplashOverlay splashOverlay;
    private boolean splashPlayed;
    private boolean splashAnimationDone;
    private boolean buildDone;
    private boolean nudgeGuard;
    private boolean paintFailureReported;

    

    /** 立刻同步刷一帧整窗画面（窗口刚映射 / 需要强刷时用，绕过脏区计算）。 */
    private void paintFrameNow() {
        try {
            if (!isShowing() || getWidth() <= 0 || getHeight() <= 0) { repaint(); return; }
            getRootPane().paintImmediately(0, 0, getWidth(), getHeight());
        } catch (Throwable throwable) {
            reportPaintFailure(throwable);
        }
    }

    /**
     * 无边框透明 + 自定义 shape 的窗口在 Windows 上会丢帧：DWM 合成表面被重建后，
     * Swing 只重画"它认为脏"的那一小块，其余部分在屏幕上就成了空白或旧图，
     * 表现就是「一整页只剩一张卡」「右上角还留着上一次的画面」。
     *
     * <p>把每个脏区都扩成整个 rootPane，代价是每次重绘都要画满一窗，
     * 换来的是无论如何都不会留下没画的地方。</p>
     */
    public static void main(String[] args) {
        try {
            com.formdev.flatlaf.FlatLightLaf.setup();
            LauncherTheme.apply();
            java.awt.Font uiFont = UiKit.font(java.awt.Font.PLAIN, 13);
            UIManager.put("defaultFont", uiFont);
            // 把所有默认字体统一换成 MiSans，保留原来的字号与粗细
            for (Object key : new java.util.ArrayList<>(UIManager.getDefaults().keySet())) {
                Object value = UIManager.get(key);
                if (value instanceof java.awt.Font) {
                    java.awt.Font font = (java.awt.Font) value;
                    UIManager.put(key, uiFont.deriveFont(font.getStyle(), font.getSize2D()));
                }
            }
            UIManager.put("Button.arc", 14);
            UIManager.put("Component.arc", 12);
            UIManager.put("TextComponent.arc", 12);
            UIManager.put("Component.focusWidth", 1);
            UIManager.put("Component.innerFocusWidth", 0);
            UIManager.put("ScrollBar.width", 10);
            UIManager.put("ScrollBar.thumbArc", 10);
            UIManager.put("ScrollBar.trackArc", 10);
            UIManager.put("PopupMenu.borderColor", UiKit.BORDER);
        } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> {
            MinimalLauncher launcher = new MinimalLauncher();
            launcher.setVisible(true);
            // 窗口刚被映射时，DWM 合成出来还要几十毫秒，这段时间屏幕上是"透明洞"。
            // 立刻同步画一帧启动动画，把窗口填满，别让桌面从窗口里透出来。
            launcher.paintFrameNow();
            launcher.playSplash();
            // 界面构建放到动画之后：整棵组件树建一次要两秒，和动画抢 EDT 就是"开始动画太卡"。
            // 这里让动画先独占 EDT 跑完，再开始建界面，建完才摘覆盖层。
            javax.swing.Timer buildTimer = new javax.swing.Timer(Integer.getInteger("buildDelay", 620), event -> {
                ((javax.swing.Timer) event.getSource()).stop();
                launcher.bootBuild();
            });
            buildTimer.setRepeats(false);
            buildTimer.start();
        });
    }

    /**
     * 轻量启动：只把窗口外壳和启动动画立起来就返回，构造函数 300ms 内结束。
     *
     * <p>以前构造函数里就把主页、工具、设置、社区全部建完（实测 2 秒），
     * 窗口要等两秒才出现，动画一开始又跟构建抢 EDT，只能挤出几帧。</p>
     */
    public MinimalLauncher() {
        super("Xiaolizi's Launcher");
        setUndecorated(true);
        // 不透明窗口：per-pixel 透明的窗口在 Windows 上每次呈现都要整块重合成，
        // 悬停、动画、缩放全都不稳（重影、不渲染、卡顿）。圆角交给 setShape 裁。
        setBackground(new Color(0x14301F));
        setIconImage(createAppIcon());
        this.config = LauncherAPI.loadConfig();
        applyThemeFromConfig();
        LauncherAPI.setDownloadThreads(parseInt(config.getProperty("downloadThreads"), 16));
        DownloadManager.configure(Math.max(2, Math.min(4, LauncherAPI.getDownloadThreads() / 4)));
        initLogStyles();
        try {
            LauncherActivityLog.initialize(
                new File(LauncherAPI.getMinecraftDir(config), "logs/xiaolizi-launcher.log"),
                (level, message) -> appendActivityLog(message));
        } catch (IOException ex) {
            System.err.println("无法初始化启动器日志: " + ex.getMessage());
        }
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent event) { onWindowClosing(); }
            @Override public void windowOpened(java.awt.event.WindowEvent event) { playSplash(); }
        });
        // 空壳：整窗先铺主题渐变，启动动画才能在它上面铺满一屏
        JPanel shell = new JPanel() {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setPaint(new GradientPaint(0, 0, UiKit.mix(UiKit.SIDEBAR_TOP, Color.WHITE, 0.16f),
                    getWidth(), getHeight(), UiKit.SIDEBAR_BOTTOM));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        shell.setOpaque(true);
        shell.setBackground(UiKit.SIDEBAR_BOTTOM);
        installWindowDrag(shell);
        setContentPane(shell);
        setSize(1180, 760);
        applyWindowShape();
        setMinimumSize(new Dimension(1040, 640));
        fitToScreen();
        validate();
        prepareSplash();
        // 首次显示 / 从最小化还原 / 缩放后的整窗重绘兜底，必须挂在窗口显示之前
        kickFirstPaint();
    }

    /** 动画跑完之后真正建界面；建完再摘掉启动动画覆盖层（buildDone 由 finishSplash 收尾）。 */
    private void bootBuild() {
        if (buildDone) return;
        long t0 = System.currentTimeMillis();
        boolean S = "1".equals(System.getProperty("splashStats"));
        try {
            buildUI();
            if (S) System.out.println("[boot] buildUI=" + (System.currentTimeMillis() - t0));
            long t1 = System.currentTimeMillis();
            scanVersions();
            if (S) System.out.println("[boot] scanVersions=" + (System.currentTimeMillis() - t1));
            t1 = System.currentTimeMillis();
            applyConfigToUI();
            if (S) System.out.println("[boot] applyConfig=" + (System.currentTimeMillis() - t1));
            t1 = System.currentTimeMillis();
            installActivityTracking();
            installUncaughtExceptionLogging();
            updateAccountButton(null);
            if (S) System.out.println("[boot] misc=" + (System.currentTimeMillis() - t1));
            t1 = System.currentTimeMillis();
            restoreMicrosoftSession();
            if (S) System.out.println("[boot] ms=" + (System.currentTimeMillis() - t1));
        } catch (Throwable throwable) {
            reportPaintFailure(throwable);
        }
        if ("1".equals(System.getProperty("splashStats"))) {
            System.out.println("[init] bootBuild=" + (System.currentTimeMillis() - t0) + "ms");
        }        buildDone = true;
        // 界面是窗口显示之后才建的，windowOpened 早就过去了，这里直接补两帧全窗重绘
        forceFullRepaint();
        finishSplash();
        prebuildLazyViews();
        SwingUtilities.invokeLater(this::maybeShowWelcome);
        if ("1".equals(System.getProperty("openNews"))) SwingUtilities.invokeLater(this::openNewsPage);
        // 调试用：-Dshot=绝对路径 让窗口自己渲染出一张 PNG（截屏工具会被其他窗口遮挡）
        String shotPath = System.getProperty("shot");
        String autoSwitch = System.getProperty("autoSwitch");
        if (autoSwitch != null && !autoSwitch.isBlank()) {
            javax.swing.Timer switchTimer = new javax.swing.Timer(Integer.getInteger("autoSwitchDelay", 3000), event -> {
                ((javax.swing.Timer) event.getSource()).stop();
                SwingUtilities.invokeLater(() -> showView(autoSwitch));
            });
            switchTimer.setRepeats(false);
            switchTimer.start();
        }
        if (shotPath != null && !shotPath.isBlank()) {
            javax.swing.Timer shotTimer = new javax.swing.Timer(Integer.getInteger("shotDelay", 1800), event -> {
                ((javax.swing.Timer) event.getSource()).stop();
                debugShot(shotPath);
            });
            shotTimer.setRepeats(false);
            shotTimer.start();
        }
    }

    /** 启动时按配置里的主题色/毛玻璃浓度初始化 UiKit，必须在 buildUI 之前调用。 */
    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value == null ? "" : value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private void applyThemeFromConfig() {
        try {
            String accent = config.getProperty("theme.accent", "");
            String sidebar = config.getProperty("theme.sidebar", "");
            if (!accent.isEmpty() && !sidebar.isEmpty()) {
                UiKit.setAccent(new Color(Integer.parseInt(accent, 16)), new Color(Integer.parseInt(sidebar, 16)));
            }
            UiKit.GLASS_ALPHA = Integer.parseInt(config.getProperty("theme.glassAlpha", "182"));
        } catch (Exception ignored) {
        }
        // 不透明窗口的底色跟着主题走
        try {
            setBackground(UiKit.SIDEBAR_BOTTOM);
        } catch (Throwable ignored) {}
    }

    /** 已保存 refresh_token 时静默续期，账号头像与启动令牌随之恢复。 */
    private void restoreMicrosoftSession() {
        String refreshToken = config.getProperty("msa.refreshToken", "").trim();
        if (refreshToken.isEmpty()) return;
        String clientId = config.getProperty("msa.clientId", MicrosoftAuth.DEFAULT_CLIENT_ID).trim();
        if (clientId.isEmpty()) clientId = MicrosoftAuth.DEFAULT_CLIENT_ID;
        String finalClientId = clientId;
        new Thread(() -> {
            try {
                MicrosoftAuth.Result result = MicrosoftAuth.refresh(finalClientId, refreshToken, null);
                javax.swing.ImageIcon avatar = MicrosoftLoginDialog.fetchHead(result.skinUrl, 64);
                SwingUtilities.invokeLater(() -> {
                    accountSession = AuthlibAccountManager.createMicrosoftSession(result.username, result.uuid, result.accessToken);
                    usernameField.setText(result.username);
                    updateAccountButton(avatar);
                    config.setProperty("msa.refreshToken", result.refreshToken == null ? refreshToken : result.refreshToken);
                    LauncherAPI.saveConfig(config);
                    LauncherActivityLog.info("[账户] 正版账号已自动续期：" + result.username + "。");
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> updateAccountButton(null));
            }
        }, "msa-restore").start();
    }

    private Image createAppIcon() { return createAppIcon(64); }

    private Image createAppIcon(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int pad = Math.max(2, size / 16);
        g2.setPaint(new GradientPaint(0, 0, new Color(0x8BC34A), size, size, new Color(0x3F8F26)));
        g2.fillRoundRect(pad, pad, size - pad * 2, size - pad * 2, size / 4, size / 4);
        g2.setColor(new Color(0x795548));
        g2.fillRect(size * 3 / 12, size * 7 / 12, size / 2, size * 5 / 12);
        g2.setColor(new Color(0x4CAF50));
        g2.fillRect(size * 3 / 12, size * 5 / 12, size / 2, size * 2 / 12);
        g2.dispose();
        return img;
    }

    private void initLogStyles() {
        logDoc = logPane.getStyledDocument();
        logPane.setEditable(false);
        logPane.setFont(UiKit.font(Font.PLAIN, 13));
        styleNormal = new SimpleAttributeSet(); StyleConstants.setForeground(styleNormal, new Color(50, 50, 50));
        styleInfo = new SimpleAttributeSet(); StyleConstants.setForeground(styleInfo, new Color(0, 122, 204));
        styleError = new SimpleAttributeSet(); StyleConstants.setForeground(styleError, new Color(220, 50, 50));
        styleGame = new SimpleAttributeSet(); StyleConstants.setForeground(styleGame, new Color(80, 80, 80));
    }

    private void buildUI() {
        boolean slow = "1".equals(System.getProperty("splashStats"));
        long mark = System.currentTimeMillis();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);

        rootPanel = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int width = getWidth(), height = getHeight();
                if (width <= 0 || height <= 0) { g2.dispose(); return; }
                g2.setPaint(new GradientPaint(0, 0, UiKit.mix(UiKit.SIDEBAR_TOP, Color.WHITE, 0.22f),
                    width * 0.7f, height, UiKit.SIDEBAR_TOP));
                g2.fillRoundRect(0, 0, width, height, WINDOW_ARC, WINDOW_ARC);
                g2.dispose();
            }
        };
        // 整窗合成时会把整棵组件树重画一遍，这里保持非不透明，四角留给窗口 shape 裁切。
        rootPanel.setOpaque(true);
        rootPanel.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                baseBackdrop = null;
                bannerGrass = null;
                applyWindowShape();
                rootPanel.repaint();
            }
        });
        installWindowDrag(rootPanel);
        setContentPane(rootPanel);
        refreshLauncherBackground();
        if (slow) { System.out.println("[build] shell=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }

        boolean english = isEnglish();
        uiEnglish = english;

        // ---- 左侧图标导航（只放图标，文字只出现在 tooltip 里） ----
        JPanel sidebar = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) { g2.dispose(); return; }
                g2.setPaint(new GradientPaint(0, 0, UiKit.SIDEBAR_TOP, 0, h, UiKit.SIDEBAR_BOTTOM));
                g2.fillRoundRect(-WINDOW_ARC, 0, w + WINDOW_ARC, h, WINDOW_ARC, WINDOW_ARC);
                g2.dispose();
            }
        };
        sidebar.setOpaque(false);
        sidebar.setPreferredSize(new Dimension(96, 0));
        sidebar.setBorder(BorderFactory.createEmptyBorder(20, 6, 18, 6));
        installWindowDrag(sidebar);

        // 8×8 草方块图标，右上角叠账户头像，点击进账号中心
        logoBlock = new GrassBlockLogo(48, this::openAccountCenter);
        JPanel logoRow = new JPanel(new BorderLayout());
        logoRow.setOpaque(false);
        logoRow.setBorder(BorderFactory.createEmptyBorder(0, 0, 24, 0));
        logoRow.add(logoBlock, BorderLayout.CENTER);

        // 导航条自己做不透明背景（侧栏渐变的同一段），
        // 这样按钮 hover 触发的局部重绘会先铺满底色，不会再出现“悬停一个、别的图标消失”。
        JPanel nav = new JPanel() {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                int total = getParent() != null && getParent().getHeight() > 0 ? getParent().getHeight() : getHeight();
                java.awt.Point origin = getParent() == null
                    ? new java.awt.Point(0, 0)
                    : SwingUtilities.convertPoint(this, 0, 0, getParent());
                Color top = UiKit.mix(UiKit.SIDEBAR_TOP, UiKit.SIDEBAR_BOTTOM, origin.y / (float) Math.max(1, total));
                Color bottom = UiKit.mix(UiKit.SIDEBAR_TOP, UiKit.SIDEBAR_BOTTOM,
                    (origin.y + getHeight()) / (float) Math.max(1, total));
                g2.setPaint(new GradientPaint(0, 0, top, 0, getHeight(), bottom));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        nav.setOpaque(true);
        nav.setLayout(new BoxLayout(nav, BoxLayout.Y_AXIS));

        NavButton homeBtn = new NavButton(LauncherIcon.HOME, english ? "Home" : "主页");
        NavButton versionBtn = new NavButton(LauncherIcon.VERSION, english ? "Versions" : "版本管理");
        NavButton accountBtn = new NavButton(LauncherIcon.ACCOUNT, english ? "Account center" : "账号中心");
        accountNav = accountBtn;
        NavButton downloadBtn = new NavButton(LauncherIcon.DOWNLOAD, english ? "Downloads" : "下载中心");
        NavButton communityBtn = new NavButton(LauncherIcon.SERVER, english ? "Community" : "社区");
        NavButton modsBtn = new NavButton(LauncherIcon.MODS, english ? "Mods" : "模组");
        NavButton logBtn = new NavButton(LauncherIcon.LOG, english ? "Launcher log" : "运行日志");
        NavButton settingsBtn = new NavButton(LauncherIcon.GEAR, english ? "Settings" : "设置");
        homeNavBtn = homeBtn; versionNavBtn = versionBtn; modsNavBtn = modsBtn;
        logNavBtn = logBtn; settingsNavBtn = settingsBtn; downloadNavBtn = downloadBtn;
        communityNavBtn = communityBtn;
        for (NavButton button : new NavButton[]{homeBtn, versionBtn, accountBtn, downloadBtn, communityBtn, modsBtn, logBtn, settingsBtn}) navButtons.add(button);

        nav.add(homeBtn); nav.add(Box.createVerticalStrut(8));
        nav.add(versionBtn); nav.add(Box.createVerticalStrut(8));
        nav.add(accountBtn); nav.add(Box.createVerticalStrut(8));
        nav.add(downloadBtn); nav.add(Box.createVerticalStrut(8));
        nav.add(communityBtn); nav.add(Box.createVerticalStrut(8));
        nav.add(modsBtn);
        nav.add(Box.createVerticalGlue());
        nav.add(logBtn); nav.add(Box.createVerticalStrut(8));
        nav.add(settingsBtn);

        sidebar.add(logoRow, BorderLayout.NORTH);
        sidebar.add(nav, BorderLayout.CENTER);

        // ---- 内容区 ----
        // 只有主页和日志现在就建：五个页面一起建 + 一次全树布局实测要两秒，
        // 这是"启动慢、动画卡"的大头。其余页面第一次切过去时再建。
        viewPanel = new JPanel(viewCards);
        viewPanel.setOpaque(false);
        viewPanel.add(buildHomePanel(english), "home");
        builtViews.add("home");
        if (slow) { System.out.println("[build] home=" + (System.currentTimeMillis() - mark)); mark = System.currentTimeMillis(); }
        viewPanel.add(buildLogView(english), "log");
        builtViews.add("log");
        if (slow) { System.out.println("[build] log=" + (System.currentTimeMillis() - mark)); }

        contentCard = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) { g2.dispose(); return; }
                Shape shape = new RoundRectangle2D.Float(0, 0, w, h, CARD_ARC, CARD_ARC);
                int rootW = rootPanel.getWidth(), rootH = rootPanel.getHeight();
                // 尺寸一变（首次布局 / 拖窗口 / 最大化）就得重建，否则卡片里会是一张
                // 尺寸不对的背景图，错位后看起来就像"卡片没画出来、只剩壁纸"。
                if (baseBackdrop == null || rootW != backdropWidth || rootH != backdropHeight) {
                    rebuildBackdrop(rootW, rootH);
                }
                Point origin = SwingUtilities.convertPoint(this, 0, 0, rootPanel);
                // 必须用 clip(shape) 与已有脏区“求交”，不能用 setClip(shape) 覆盖：
                // 覆盖后会画出脏区之外，透明窗口每帧清屏、只回传脏区，
                // 于是鼠标悬停重画一张卡时，整页其它内容就被这张壁纸盖掉了。
                g2.clip(shape);
                if (baseBackdrop != null) {
                    g2.drawImage(baseBackdrop, -origin.x, -origin.y, null);
                    if (backgroundImage != null) {
                        g2.setColor(new Color(255, 255, 255, 82));
                        g2.fillRect(0, 0, w, h);
                    }
                } else {
                    g2.setPaint(new GradientPaint(0, 0, UiKit.BG_TOP, 0, h, UiKit.BG_BOTTOM));
                    g2.fill(shape);
                }
                g2.setColor(new Color(255, 255, 255, 150));
                g2.draw(shape);
                g2.dispose();
            }

            /**
             * 子组件严格裁剪到卡片圆角内：页面里的列表 / 页签 / 滚动区如果自己铺了底色，
             * 超出卡片就会盖到标题条和侧栏上（"页面和上面的打架"）。
             *
             * <p>这里不用 super.paintChildren：默认实现是一整个 for 循环，中间任何一个子组件
             * 抛异常，循环就中断，后面所有兄弟组件都不会再画 —— 屏幕上就是"半个页面空白，
             * 只画出一张卡"。改成逐个组件独立 try/catch，坏掉哪个就跳过哪个。</p>
             */
            @Override
            protected void paintChildren(Graphics graphics) {
                int w = getWidth(), h = getHeight();
                if (w <= 0 || h <= 0) return;
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.clip(new RoundRectangle2D.Float(0, 0, w, h, CARD_ARC, CARD_ARC));
                // 切页动效：整页先拍一张快照，动画期间只贴这张图（每帧一次位图合成），
                // 不再让二十多个毛玻璃面板逐帧重绘 —— 这样才有余量跑满 60fps。
                if (viewFade < 0.999f && viewSnapshot != null && viewPanel != null) {
                    Point viewOrigin = SwingUtilities.convertPoint(viewPanel, 0, 0, this);
                    g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,
                        Math.max(0f, Math.min(1f, viewFade))));
                    g2.drawImage(viewSnapshot, viewOrigin.x, viewOrigin.y + Math.round(viewSlide), null);
                    g2.dispose();
                    return;
                }
                // 交给 Swing 自己去遍历子组件：它会把图形上下文按每个子组件的位置克隆好。
                // 之前手写 for + child.paint(cg) 会把坐标再平移一次，越画越偏，
                // 屏幕上就是一整页向右下叠出来的重影。
                super.paintChildren(g2);
                g2.dispose();
            }
        };
        contentCard.setOpaque(false);
        // 卡片尺寸变化（首次布局、拖动窗口、最大化）必须整块重绘，
        // 否则 paintChildren 的圆角裁剪会沿用旧尺寸的脏区，出现“只有一小块画出来”的残影。
        contentCard.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                contentCard.repaint();
            }
        });

        // ---- 无边框窗口的迷你标题条：可拖拽 + 最小化 / 关闭 ----
        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 4));
        installWindowDrag(titleRow);
        JLabel appTitle = new JLabel("Xiaolizi's Minecraft Launcher 1.4.1");
        appTitle.setFont(UiKit.font(Font.BOLD, 13));
        appTitle.setForeground(new Color(0xF2FBEC));
        appTitle.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 10));
        installWindowDrag(appTitle);

        JPanel windowControls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        windowControls.setOpaque(false);
        JButton minimizeBtn = new JButton(new GlyphIcon(GlyphIcon.MINUS));
        minimizeBtn.setToolTipText(english ? "Minimize" : "最小化");
        minimizeBtn.setPreferredSize(new Dimension(30, 26));
        minimizeBtn.addActionListener(e -> setState(Frame.ICONIFIED));
        JButton closeBtn = new JButton(new GlyphIcon(GlyphIcon.CROSS));
        closeBtn.setToolTipText(english ? "Close" : "关闭");
        closeBtn.setPreferredSize(new Dimension(30, 26));
        closeBtn.addActionListener(e -> onWindowClosing());
        windowControls.add(minimizeBtn);
        windowControls.add(closeBtn);
        JPanel titleCluster = new JPanel();
        titleCluster.setOpaque(false);
        titleCluster.setLayout(new BoxLayout(titleCluster, BoxLayout.X_AXIS));
        appTitle.setAlignmentY(Component.CENTER_ALIGNMENT);
        minimizeBtn.setAlignmentY(Component.CENTER_ALIGNMENT);
        closeBtn.setAlignmentY(Component.CENTER_ALIGNMENT);
        titleCluster.add(appTitle);
        titleCluster.add(windowControls);
        titleRow.add(titleCluster, BorderLayout.EAST);
        contentCard.add(viewPanel, BorderLayout.CENTER);

        JPanel contentWrap = new JPanel(new BorderLayout(0, 8));
        contentWrap.setOpaque(false);
        contentWrap.setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));
        contentWrap.add(titleRow, BorderLayout.NORTH);
        contentWrap.add(contentCard, BorderLayout.CENTER);

        rootPanel.add(sidebar, BorderLayout.WEST);
        rootPanel.add(contentWrap, BorderLayout.CENTER);

        // ---- 底部状态栏 ----
        statusLabel.setFont(UiKit.font(Font.PLAIN, 12));
        footerLabel = new JLabel(" ");
        footerLabel.setFont(UiKit.font(Font.PLAIN, 11));
        footerLabel.setForeground(UiKit.MUTED);
        progressBar.setStringPainted(true);
        progressBar.setPreferredSize(new Dimension(220, 16));
        progressBar.setVisible(false);
        JPanel statusRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
        statusRight.setOpaque(false);
        statusRight.add(footerLabel);
        statusRight.add(progressBar);
        UiKit.GlassPanel statusBar = new UiKit.GlassPanel(new BorderLayout(12, 0));
        statusBar.setOpaque(false);
        statusBar.setGlass(Color.WHITE, 186);
        statusBar.setArc(14);
        statusBar.setBorder(BorderFactory.createEmptyBorder(7, 16, 7, 16));
        statusBar.add(statusLabel, BorderLayout.WEST);
        statusBar.add(statusRight, BorderLayout.EAST);
        JPanel statusWrap = new JPanel(new BorderLayout());
        statusWrap.setOpaque(false);
        statusWrap.setBorder(BorderFactory.createEmptyBorder(0, 16, 12, 16));
        statusWrap.add(statusBar, BorderLayout.CENTER);
        contentCard.add(statusWrap, BorderLayout.SOUTH);

        homeBtn.addActionListener(e -> { showView("home"); setActiveNav(homeBtn); });
        versionBtn.addActionListener(e -> { showTools(0); setActiveNav(versionBtn); });
        downloadBtn.addActionListener(e -> {
            setActiveNav(downloadBtn);
            showView("downloads");
            if (downloadView != null) downloadView.refreshNow();
        });
        accountBtn.addActionListener(e -> openAccountCenter());
        communityBtn.addActionListener(e -> { showView("community"); setActiveNav(communityBtn); });
        modsBtn.addActionListener(e -> { showTools(2); setActiveNav(modsBtn); });
        logBtn.addActionListener(e -> { showView("log"); setActiveNav(logBtn); });
        settingsBtn.addActionListener(e -> {
            setActiveNav(settingsBtn);
            showView("settings");
            if (settingsView != null) settingsView.reload();
        });
        versionCombo.addActionListener(e -> updateBanner());
        launchButton.addActionListener(e -> onLaunchClicked());
        setActiveNav(homeBtn);
        String startView = System.getProperty("startView", "");
        if ("settings".equals(startView)) {
            setActiveNav(settingsBtn);
            showView("settings");
            if (settingsView != null) settingsView.reload();
        } else if ("log".equals(startView)) {
            setActiveNav(logBtn);
            showView("log");
        } else if ("tools".equals(startView)) {
            showTools(2);
            setActiveNav(modsBtn);
        } else if ("downloads".equals(startView)) {
            setActiveNav(downloadBtn);
            showView("downloads");
            if (downloadView != null) downloadView.refreshNow();
        } else if ("community".equals(startView)) {
            setActiveNav(communityBtn);
            showView("community");
        }
        UiKit.glassifyButtons(rootPanel);

        // 窗口尺寸 / 圆角形状 / 启动动画都在构造阶段的空壳里做完了，
        // 这里只把新界面重新布局一次，别再造第二层启动动画。
        validate();
        if (slow) { System.out.println("[build] views=" + (System.currentTimeMillis() - mark)); }
        if (System.getProperty("paintDump") != null) {
            javax.swing.Timer paintTimer = new javax.swing.Timer(2400, e -> {
                ((javax.swing.Timer) e.getSource()).stop();
                try {
                    java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(
                        rootPanel.getWidth(), rootPanel.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    java.awt.Graphics2D g2 = img.createGraphics();
                    rootPanel.paint(g2);
                    g2.dispose();
                    javax.imageio.ImageIO.write(img, "png", new File(System.getProperty("paintDump")));
                    System.err.println("paintDump written");
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            });
            paintTimer.setRepeats(false);
            paintTimer.start();
        }
    }

    /**
     * 无边框 + 透明背景的窗口在首次显示时，子组件的第一帧偶尔没被合成，
     * 表现为图标空白、鼠标划过才出现。窗口真正打开后强制重排重绘两次兜底。
     */
    private void kickFirstPaint() {
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowOpened(java.awt.event.WindowEvent event) {
                forceFullRepaint();
                Timer timer = new Timer(180, ev -> {
                    forceFullRepaint();
                    ((Timer) ev.getSource()).stop();
                });
                timer.setRepeats(false);
                timer.start();
            }

            // 从最小化还原时系统会重建一次表面，同样容易留下半页旧图
            @Override public void windowDeiconified(java.awt.event.WindowEvent event) {
                forceFullRepaint();
            }
        });
        // 拖动改变窗口大小：Windows 在透明 + 自定义 shape 的窗口上经常只重绘增量区域，
        // 表现为页面内容缺失 / 和标题条重叠的残影。停手后做一次全量重排重绘。
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                // 自己抖表面的那 1 像素不算真正的缩放，别让它再触发一轮
                if (nudgeGuard) return;
                // 圆角现在是靠窗口 shape 裁的，尺寸一变就必须重算，否则边缘还按旧尺寸裁
                applyWindowShape();
                // 启动动画期间改窗口大小时让它跟着铺满
                if (splashOverlay != null && splashOverlay.getParent() != null) {
                    splashOverlay.setBounds(0, 0, getWidth(), getHeight());
                }
                if (resizeRepaintTimer == null) {
                    resizeRepaintTimer = new Timer(120, ev -> {
                        ((Timer) ev.getSource()).stop();
                        forceFullRepaint();
                    });
                    resizeRepaintTimer.setRepeats(false);
                }
                resizeRepaintTimer.restart();
            }
        });
    }

    /**
     * 全窗重排 + 同步整屏重绘，用来消掉脏区残留。
     *
     * <p>只用 repaint() 是不够的：它只是往事件队列里塞一个重绘请求，具体画哪一块由
     * RepaintManager 叠脏区算，透明 + 自定义 shape 的窗口上很容易算出偏小的区域，
     * 结果就是屏幕上留着半页旧内容。这里改成 paintImmediately 直接把整块前台缓冲刷一遍。</p>
     */
    private void forceFullRepaint() {
        SwingUtilities.invokeLater(() -> {
            try {
                // 只 invalidate 顶层不够：CardLayout / BoxLayout 里面那几层经常被跳过，
                // 缩放后子页面还按旧尺寸待着，看起来就是"右边的卡片被切掉、下半页空着"。
                deepInvalidate(this);
                invalidate();
                validate();
                if (rootPanel != null) {
                    rootPanel.invalidate();
                    rootPanel.validate();
                    rootPanel.repaint();
                }
                if (contentCard != null) {
                    contentCard.invalidate();
                    contentCard.validate();
                    contentCard.repaint();
                }
            } catch (Throwable throwable) {
                reportPaintFailure(throwable);
            }
            // 同步整屏：整窗合成后一次贴上去，脏区算错也能盖掉
            try {
                paintFrameNow();
            } catch (Throwable throwable) {
                reportPaintFailure(throwable);
            }
            // 不透明窗口不需要这个：抖 1 像素会让表面的扫描行宽和窗口宽不一致，
            // 屏幕上就是一整页错位重影的斜条纹。保留方法但不再调用。
            // nudgeSurface();
        });
    }

    /**
     * 把窗口宽度撑开 1 像素再还原，强制系统重建合成表面并整块重画。
     * 只在缩放停手后调用，肉眼基本看不出来。
     */
    private void nudgeSurface() {
        if (nudgeGuard || !isShowing() || !isUndecorated()) return;
        final Dimension size = getSize();
        if (size.width < 8 || size.height < 8) return;
        nudgeGuard = true;
        setSize(size.width + 1, size.height);
        SwingUtilities.invokeLater(() -> {
            setSize(size.width, size.height);
            SwingUtilities.invokeLater(() -> nudgeGuard = false);
        });
    }

    /** 递归标记整棵组件树失效，配合顶层 validate() 做一次真正的全量布局。 */
    private void deepInvalidate(Component component) {
        if (component instanceof Container) {
            Container container = (Container) component;
            container.invalidate();
            Component[] children = container.getComponents();
            for (int i = 0; i < children.length; i++) deepInvalidate(children[i]);
        }
    }

    private void reportPaintFailure(Throwable throwable) {
        if (paintFailureReported) return;
        paintFailureReported = true;
        try {
            LauncherActivityLog.warning("[界面] 内容区绘制异常，页面可能显示不全：" + throwable);
            throwable.printStackTrace();
        } catch (Throwable ignored) {}
    }

    /** 小屏或高缩放下窗口可能比桌面还大：自动缩小并居中，避免跑到屏幕外。 */
    private void fitToScreen() {
        Rectangle usable;
        try {
            usable = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        } catch (Throwable ignored) {
            usable = null;
        }
        if (usable == null || usable.width < 640 || usable.height < 480) {
            usable = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
        }
        int width = Math.min(1180, Math.max(880, usable.width - 32));
        int height = Math.min(760, Math.max(560, usable.height - 32));
        setSize(width, height);
        setMinimumSize(new Dimension(Math.min(1040, width), Math.min(640, height)));
        setLocation(usable.x + Math.max(0, (usable.width - width) / 2),
                    usable.y + Math.max(0, (usable.height - height) / 2));
        baseBackdrop = null;
        bannerGrass = null;
        applyWindowShape();
    }

    private boolean viewCardsHas(Component component) { return toolTabs != null && toolTabs.isShowing(); }

    /** 首次切到某页时才建那一页（主页、日志在启动时就建好了）。 */
    private void ensureView(String name) {
        if (viewPanel == null || builtViews.contains(name)) return;
        boolean english = isEnglish();
        Component view;
        switch (name) {
            case "tools": view = buildToolsPanel(english); break;
            case "settings": view = buildSettingsPanel(english); break;
            case "downloads": view = buildDownloadPanel(english); break;
            case "community":
                communityView = new CommunityView(config, english, this::quickJoinServer, this::openScreenshotsFolder);
                view = communityView;
                break;
            default: return;
        }
        builtViews.add(name);
        viewPanel.add(view, name);
        viewPanel.revalidate();
        contentCard.revalidate();
        contentCard.repaint();
    }

    /**
     * 主页显示之后，趁用户还在看主页，把剩下几页一页一页建出来。
     * 每页之间留 350ms 空档，鼠标交互不至于连着一秒没响应。
     */
    private void prebuildLazyViews() {
        String[] order = {"tools", "downloads", "community", "settings"};
        schedulePrebuild(order, 0);
    }

    private void schedulePrebuild(String[] order, int index) {
        if (index >= order.length) return;
        Timer timer = new Timer(350, event -> {
            ((Timer) event.getSource()).stop();
            try {
                ensureView(order[index]);
            } catch (Throwable throwable) {
                reportPaintFailure(throwable);
            }
            schedulePrebuild(order, index + 1);
        });
        timer.setRepeats(false);
        timer.start();
    }

    private void setActiveNav(NavButton button) {
        for (NavButton navButton : navButtons) navButton.setActive(navButton == button);
    }

    private void showView(String name) {
        currentView = name;
        ensureView(name);
        viewCards.show(viewPanel, name);
        repaintContent();
        playViewTransition();
    }

    /**
     * 设置页把界面语言改了：整页文字都是建页面时按语言写死的，
     * 不重建就会一直停在旧语言（切成中文后设置页还是英文）。
     * 这里丢掉已建好的页面、按新语言重建，然后把当前页重新显示一遍。
     */
    void applyLanguageChange() {
        if (viewPanel == null) return;
        boolean english = isEnglish();
        if (english == uiEnglish) return;
        uiEnglish = english;
        String view = currentView == null ? "home" : currentView;

        // 侧栏只有 tooltip 带文字
        homeNavBtn.setToolTipText(english ? "Home" : "主页");
        versionNavBtn.setToolTipText(english ? "Versions" : "版本管理");
        downloadNavBtn.setToolTipText(english ? "Downloads" : "下载中心");
        communityNavBtn.setToolTipText(english ? "Community" : "社区");
        modsNavBtn.setToolTipText(english ? "Mods" : "模组");
        logNavBtn.setToolTipText(english ? "Launcher log" : "运行日志");
        settingsNavBtn.setToolTipText(english ? "Settings" : "设置");
        if (accountNav != null) accountNav.setToolTipText(english ? "Account center" : "账号中心");

        builtViews.clear();
        settingsView = null;
        viewPanel.removeAll();
        viewPanel.add(buildHomePanel(english), "home");
        builtViews.add("home");
        viewPanel.add(buildLogView(english), "log");
        builtViews.add("log");
        viewPanel.revalidate();
        viewPanel.repaint();
        showView(view);
        updateBanner();
        updateVersionRail();
        updateFooter();
        if (statusLabel != null) statusLabel.setText(english ? "Interface language changed" : "界面语言已切换");
    }

    /** 切页动效：整页快照淡入 + 8px 上浮，180ms，走统一的动画时间线。 */
    private void playViewTransition() {
        if (contentCard == null || viewPanel == null) return;
        if (Boolean.getBoolean("noAnim")) return;
        int w = viewPanel.getWidth(), h = viewPanel.getHeight();
        if (w <= 0 || h <= 0) return;
        // 先给新页面拍一张快照：动效期间只贴图，避免二十多个毛玻璃面板逐帧重绘
        BufferedImage snapshot = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D snapshotGraphics = snapshot.createGraphics();
        snapshotGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        try {
            viewPanel.paint(snapshotGraphics);
        } catch (RuntimeException ignored) {
            snapshotGraphics.dispose();
            return;
        }
        snapshotGraphics.dispose();
        viewSnapshot = snapshot;
        viewFade = 0f;
        viewSlide = 8f;
        contentCard.repaint();
        Anim.run(180, Anim::easeOutCubic, t -> {
            viewFade = t;
            viewSlide = 8f * (1f - t);
            contentCard.repaint();
        }, () -> {
            viewFade = 1f;
            viewSlide = 0f;
            viewSnapshot = null;
            contentCard.repaint();
        });
    }

    /**
     * CardLayout 切页只重绘"变化"的区域，而这里所有面板都是半透明毛玻璃，
     * 残影会叠在新页面上（表现为页面和标题条打架）。切页后强制整块重绘一次。
     */
    private void repaintContent() {
        if (viewPanel != null) {
            viewPanel.revalidate();
            viewPanel.repaint();
        }
        if (contentCard != null) contentCard.repaint();
        SwingUtilities.invokeLater(() -> {
            if (viewPanel != null) viewPanel.repaint();
            if (contentCard != null) contentCard.repaint();
        });
    }

    /** 切到工具面板并选中指定页签（0 下载原版，2 资源中心）。 */
    private void showTools(int tabIndex) {
        showView("tools");
        if (toolTabs != null && tabIndex >= 0 && tabIndex < toolTabs.getTabCount()) toolTabs.setSelectedIndex(tabIndex);
        for (NavButton navButton : navButtons) navButton.setActive(false);
    }

    /** 给无边框窗口套圆角形状，不支持时静默降级。 */
    private void applyWindowShape() {
        if (getWidth() <= 0 || getHeight() <= 0) return;
        if (System.getProperty("noShape") != null) return;
        try {
            setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), WINDOW_ARC, WINDOW_ARC));
        } catch (Throwable ignored) {}
    }

    /** 无边框窗口没有标题栏，用鼠标拖拽任意空白处移动窗口。 */
    private void installWindowDrag(Component target) {
        final Point[] press = new Point[1];
        target.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event)) press[0] = event.getLocationOnScreen();
            }
        });
        target.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override public void mouseDragged(java.awt.event.MouseEvent event) {
                if (press[0] == null) return;
                Point now = event.getLocationOnScreen();
                setLocation(getX() + now.x - press[0].x, getY() + now.y - press[0].y);
                press[0] = now;
            }
        });
    }

    private JPanel buildHomePanel(boolean english) {
        JPanel home = new JPanel(new BorderLayout(0, 14));
        home.setOpaque(false);
        home.setBorder(BorderFactory.createEmptyBorder(4, 16, 4, 16));

        UiKit.GlassPanel searchChip = new UiKit.GlassPanel(new BorderLayout(10, 0));
        searchChip.setGlass(Color.WHITE, 184);
        searchChip.setArc(18);
        searchChip.setBorder(BorderFactory.createEmptyBorder(10, 18, 10, 18));
        searchChip.setPreferredSize(new Dimension(0, 46));
        JLabel searchIcon = new JLabel(new LauncherIcon(LauncherIcon.SEARCH, 18, new Color(0x55605A)));
        searchField = new JTextField();
        searchField.setOpaque(false);
        searchField.setBorder(BorderFactory.createEmptyBorder());
        searchField.setFont(UiKit.font(Font.PLAIN, 14));
        searchField.putClientProperty("JTextField.placeholderText", english ? "Search versions or mods" : "搜索版本或模组");
        searchField.addActionListener(e -> onSearchSubmitted(english));
        searchChip.add(searchIcon, BorderLayout.WEST);
        searchChip.add(searchField, BorderLayout.CENTER);

        // 内容区左上角：玩家头像，左键进账号中心
        homeAvatar = new AvatarBadge(46, this::openAccountCenter);
        JPanel topRow = new JPanel(new BorderLayout(12, 0));
        topRow.setOpaque(false);
        topRow.add(homeAvatar, BorderLayout.WEST);
        topRow.add(searchChip, BorderLayout.CENTER);
        home.add(topRow, BorderLayout.NORTH);

        JPanel stack = new JPanel();
        stack.setOpaque(false);
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));

        JPanel banner = buildBanner(english);
        banner.setAlignmentX(Component.LEFT_ALIGNMENT);
        // 从 272 收到 212：把省下的高度让给下面的新闻卡
        banner.setMaximumSize(new Dimension(Integer.MAX_VALUE, 212));
        banner.setPreferredSize(new Dimension(0, 212));
        stack.add(banner);
        stack.add(Box.createVerticalStrut(12));

        JPanel quick = buildQuickCards(english);
        quick.setAlignmentX(Component.LEFT_ALIGNMENT);
        quick.setMaximumSize(new Dimension(Integer.MAX_VALUE, 104));
        quick.setPreferredSize(new Dimension(0, 104));
        stack.add(quick);
        stack.add(Box.createVerticalStrut(12));

        JPanel lower = new JPanel(new BorderLayout(14, 0));
        lower.setOpaque(false);
        lower.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel rail = buildVersionRail(english);
        rail.setPreferredSize(new Dimension(376, 0));
        rail.setMinimumSize(new Dimension(360, 128));
        lower.add(rail, BorderLayout.WEST);
        JPanel news = buildNewsCard(english);
        lower.add(news, BorderLayout.CENTER);
        lower.setMaximumSize(new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE));
        stack.add(lower);
        home.add(stack, BorderLayout.CENTER);
        return home;
    }

    /**
     * 主页内嵌的「Minecraft 新闻 / 更新日志」：直接用内置网页引擎把官网文章页贴在卡片里，
     * 顶部一行显示当前最新正式版，点「展开」才开独立窗口。
     */
    private JPanel buildNewsCard(boolean english) {
        UiKit.GlassPanel card = new UiKit.GlassPanel(new BorderLayout(0, 8));
        card.setGlass(Color.WHITE, 182);
        card.setArc(20);
        card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JLabel icon = new JLabel(new LauncherIcon(LauncherIcon.NEWS, 17, UiKit.TEXT));
        JLabel title = new JLabel(english ? "Minecraft news" : "Minecraft 新闻");
        title.setFont(UiKit.font(Font.BOLD, 14));
        title.setForeground(UiKit.TEXT);
        newsVersionLabel = new JLabel(english ? "Fetching latest version…" : "正在获取最新版本…");
        newsVersionLabel.setFont(UiKit.font(Font.PLAIN, 11));
        newsVersionLabel.setForeground(UiKit.MUTED);

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        newsVersionLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        titles.add(title);
        titles.add(Box.createVerticalStrut(2));
        titles.add(newsVersionLabel);

        JPanel headLeft = new JPanel(new BorderLayout(8, 0));
        headLeft.setOpaque(false);
        headLeft.add(icon, BorderLayout.WEST);
        headLeft.add(titles, BorderLayout.CENTER);

        JButton expand = UiKit.secondary(english ? "Expand" : "展开");
        expand.setFont(UiKit.font(Font.PLAIN, 12));
        expand.putClientProperty("glass.wide", Boolean.TRUE);
        expand.addActionListener(e -> openNewsPage());

        JPanel head = new JPanel(new BorderLayout(8, 0));
        head.setOpaque(false);
        head.add(headLeft, BorderLayout.CENTER);
        head.add(expand, BorderLayout.EAST);

        ModernBrowserPanel inline = new ModernBrowserPanel(english, false);
        inline.setBorder(BorderFactory.createEmptyBorder());
        // 官网一进去就是 cookie 同意墙，自动点掉，别让玩家第一眼只看到"接受/拒绝"
        inline.setOnLoadScript("(function(){try{"
            + "var want=/^(接受|同意|全部接受|继续浏览.*|Accept|Accept all|I accept|Continue.*)$/i;"
            + "var els=document.querySelectorAll('button,a,[role=button]');"
            + "for(var i=0;i<els.length;i++){var t=(els[i].textContent||'').trim();"
            + "if(want.test(t)){els[i].click();break;}}"
            + "var st=document.getElementById('xll-clean');"
            + "if(!st){st=document.createElement('style');st.id='xll-clean';"
            + "st.textContent='[class*=cookie],[class*=Cookie],[class*=consent],[class*=promo],"
            + "[role=dialog][aria-modal=true]{display:none!important}"
            + "html,body{overflow-x:hidden!important;background:#101512!important}"
            + "body{zoom:0.68}';"
            + "document.head.appendChild(st);}"
            + "}catch(e){}})();");
        inline.navigate(newsUrl());

        card.add(head, BorderLayout.NORTH);
        card.add(inline, BorderLayout.CENTER);
        loadLatestReleaseInfo();
        return card;
    }

    private String newsUrl() {
        return isEnglish() ? "https://www.minecraft.net/en-us/article" : "https://www.minecraft.net/zh-hans/article";
    }

    /** 从官方版本清单里读「最新正式版 + 发布时间」，顺手填到新闻卡标题下面。 */
    private void loadLatestReleaseInfo() {
        new Thread(() -> {
            String version = null;
            String time = null;
            try {
                java.net.HttpURLConnection connection = (java.net.HttpURLConnection)
                    new java.net.URL("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json").openConnection();
                connection.setConnectTimeout(4000);
                connection.setReadTimeout(6000);
                connection.setRequestProperty("User-Agent", "XiaoliziLauncher/1.4.1");
                String json = new String(connection.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                int latestIndex = json.indexOf("\"latest\"");
                if (latestIndex >= 0) {
                    int releaseIndex = json.indexOf("\"release\"", latestIndex);
                    if (releaseIndex > 0) {
                        int from = json.indexOf('"', json.indexOf(':', releaseIndex) + 1) + 1;
                        version = json.substring(from, json.indexOf('"', from));
                    }
                }
                if (version != null) {
                    int idIndex = json.indexOf("\"id\":\"" + version + "\"");
                    if (idIndex > 0) {
                        int timeIndex = json.indexOf("\"releaseTime\"", idIndex);
                        if (timeIndex > 0) {
                            int from = json.indexOf('"', json.indexOf(':', timeIndex) + 1) + 1;
                            time = json.substring(from, json.indexOf('"', from));
                            if (time.length() >= 10) time = time.substring(0, 10);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            final String finalVersion = version;
            final String finalTime = time;
            if (finalVersion == null) return;
            SwingUtilities.invokeLater(() -> {
                if (newsVersionLabel == null) return;
                String text = isEnglish() ? "Latest release " + finalVersion : "最新正式版 " + finalVersion;
                if (finalTime != null) text += " · " + finalTime;
                newsVersionLabel.setText(text);
            });
        }, "news-version").start();
    }

    private JPanel buildBanner(boolean english) {
        JPanel banner = new JPanel(new BorderLayout(20, 0)) {
            @Override
            protected void paintComponent(Graphics graphics) {
                super.paintComponent(graphics);
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int width = getWidth(), height = getHeight();
                if (width <= 0 || height <= 0) { g2.dispose(); return; }
                java.awt.geom.RoundRectangle2D shape = new java.awt.geom.RoundRectangle2D.Float(0.5f, 0.5f, width - 1f, height - 1f, 24, 24);
                if (bannerGrass == null || bannerGrass.getWidth() != width || bannerGrass.getHeight() != height) {
                    bannerGrass = UiKit.grassTexture(width, height, 11);
                }
                g2.setColor(new Color(15, 23, 42, 46));
                g2.fillRoundRect(2, 5, width - 4, height - 5, 24, 24);
                g2.clip(shape);
                g2.drawImage(bannerGrass, 0, 0, null);
                g2.setColor(new Color(16, 38, 18, 62));
                g2.fill(shape);
                g2.setColor(new Color(255, 255, 255, 70));
                g2.draw(shape);
                g2.dispose();
            }
        };
        banner.setOpaque(false);
        banner.setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 24));
        banner.setCursor(Cursor.getPredefinedCursor(Cursor.DEFAULT_CURSOR));

        bannerIconLabel = new JLabel();
        bannerIconLabel.setPreferredSize(new Dimension(104, 104));
        bannerIconLabel.setHorizontalAlignment(SwingConstants.CENTER);
        bannerIconLabel.setVerticalAlignment(SwingConstants.CENTER);
        bannerIconLabel.setAlignmentY(Component.CENTER_ALIGNMENT);

        bannerVersionLabel = new JLabel("1.21.1");
        bannerVersionLabel.setFont(UiKit.font(Font.BOLD, 34));
        bannerVersionLabel.setForeground(Color.WHITE);
        bannerVersionLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        bannerVersionLabel.setToolTipText(english ? "Click to switch version" : "点击切换版本");
        bannerVersionLabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) { showVersionMenu(bannerVersionLabel, english); }
        });

        bannerBadge = new PillLabel(english ? "Ready" : "已加载");
        bannerMemoryLabel = new JLabel("4 GB");
        bannerMemoryLabel.setFont(UiKit.font(Font.PLAIN, 14));
        bannerMemoryLabel.setForeground(new Color(255, 255, 255, 225));
        bannerMemoryLabel.setIcon(new LauncherIcon(LauncherIcon.DISC, 14, new Color(255, 255, 255, 200)));
        bannerMemoryLabel.setIconTextGap(6);
        bannerMemoryLabel.setText(" 4 GB");
        bannerMemoryLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        bannerMemoryLabel.setToolTipText(english ? "Change memory in settings" : "在设置里修改内存");
        bannerMemoryLabel.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) { openSettingsDialog(); }
        });

        JPanel meta = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        meta.setOpaque(false);
        meta.add(bannerBadge);
        meta.add(Box.createHorizontalStrut(14));
        meta.add(bannerMemoryLabel);

        JPanel identity = new JPanel();
        identity.setOpaque(false);
        identity.setLayout(new BoxLayout(identity, BoxLayout.Y_AXIS));
        bannerVersionLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        meta.setAlignmentX(Component.LEFT_ALIGNMENT);
        identity.add(Box.createVerticalGlue());
        identity.add(bannerVersionLabel);
        identity.add(Box.createVerticalStrut(10));
        identity.add(meta);
        identity.add(Box.createVerticalGlue());

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));
        identity.setAlignmentY(Component.CENTER_ALIGNMENT);
        left.add(bannerIconLabel);
        left.add(Box.createHorizontalStrut(22));
        left.add(identity);

        launchButton.setText(english ? "Launch game" : "启动游戏");
        UiKit.stylePrimary(launchButton);
        launchButton.setFont(UiKit.font(Font.BOLD, 16));
        launchButton.setPreferredSize(new Dimension(196, 52));
        launchButton.setMaximumSize(new Dimension(196, 52));

        JPanel action = new JPanel(new GridBagLayout());
        action.setOpaque(false);
        action.add(launchButton);

        banner.add(left, BorderLayout.WEST);
        banner.add(action, BorderLayout.EAST);
        return banner;
    }

    private JPanel buildVersionRail(boolean english) {
        UiKit.GlassPanel panel = new UiKit.GlassPanel(new BorderLayout(0, 10));
        panel.setGlass(Color.WHITE, 182);
        panel.setArc(20);
        panel.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));

        JLabel title = new JLabel(english ? "Local versions" : "本地版本");
        title.setFont(UiKit.font(Font.BOLD, 14));
        title.setForeground(UiKit.TEXT);
        JLabel hint = new JLabel(english ? "Click a chip to switch" : "点击卡片切换当前版本");
        hint.setFont(UiKit.font(Font.PLAIN, 12));
        hint.setForeground(UiKit.MUTED);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(title, BorderLayout.WEST);
        head.add(hint, BorderLayout.EAST);

        versionRail = new WrapPanel();
        versionRail.setOpaque(false);

        javax.swing.JScrollPane scroll = new javax.swing.JScrollPane(versionRail,
            javax.swing.ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
            javax.swing.ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(6, 0));
        scroll.getVerticalScrollBar().setOpaque(false);

        panel.add(head, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private void updateVersionRail() {
        if (versionRail == null) return;
        versionRail.removeAll();
        boolean english = isEnglish();
        if (versionCombo.getItemCount() == 0) {
            JLabel empty = new JLabel(english ? "No versions yet - open Versions to install one" : "还没有版本，点左侧「版本管理」装一个");
            empty.setFont(UiKit.font(Font.PLAIN, 12));
            empty.setForeground(UiKit.MUTED);
            versionRail.add(empty);
        }
        for (int i = 0; i < versionCombo.getItemCount(); i++) {
            String id = versionCombo.getItemAt(i);
            JButton chip = UiKit.secondary(id);
            chip.setIcon(LauncherAPI.getVersionIcon(id, 18));
            chip.setFont(UiKit.font(Font.PLAIN, 13));
            chip.putClientProperty("glass.wide", Boolean.TRUE);
            if (id.equals(versionCombo.getSelectedItem())) chip.putClientProperty("glass.primary", Boolean.TRUE);
            chip.addActionListener(e -> {
                versionCombo.setSelectedItem(id);
                config.setProperty("versionId", id);
                LauncherAPI.saveConfig(config);
                updateBanner();
                updateVersionRail();
            });
            versionRail.add(chip);
        }
        UiKit.glassifyButtons(versionRail);
        versionRail.revalidate();
        versionRail.repaint();
    }

    private JPanel buildQuickCards(boolean english) {
        JPanel row = new JPanel(new GridLayout(1, 4, 12, 0));
        row.setOpaque(false);
        row.add(quickCard(LauncherIcon.DOWNLOAD, english ? "Install version" : "安装版本", () -> { showTools(0); setActiveNav(versionNavBtn); }));
        row.add(quickCard(LauncherIcon.CUBE, english ? "Manage mods" : "管理模组", () -> { showTools(2); setActiveNav(modsNavBtn); }));
        row.add(quickCard(LauncherIcon.REFRESH, english ? "Check updates" : "检查更新", this::onCheckUpdates));
        row.add(quickCard(LauncherIcon.NEWS, english ? "MC news" : "Minecraft 新闻", this::openNewsPage));
        return row;
    }

    private JPanel quickCard(int iconType, String text, Runnable action) {
        UiKit.GlassPanel card = new UiKit.GlassPanel(new BorderLayout());
        card.setGlass(Color.WHITE, 176);
        card.setArc(18);
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        card.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JLabel icon = new JLabel(new LauncherIcon(iconType, 34, UiKit.ACCENT));
        icon.setAlignmentX(Component.CENTER_ALIGNMENT);
        icon.setHorizontalAlignment(SwingConstants.CENTER);
        if (iconType == LauncherIcon.REFRESH) quickUpdateIcon = icon;
        JLabel label = new JLabel(text);
        label.setFont(UiKit.font(Font.PLAIN, 14));
        label.setForeground(UiKit.TEXT);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
        label.setHorizontalAlignment(SwingConstants.CENTER);

        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.add(icon);
        box.add(Box.createVerticalStrut(8));
        box.add(label);
        card.add(box, BorderLayout.CENTER);

        card.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) { action.run(); }
            @Override public void mouseEntered(java.awt.event.MouseEvent event) { card.setGlass(Color.WHITE, 196); }
            @Override public void mouseExited(java.awt.event.MouseEvent event) { card.setGlass(Color.WHITE, 176); }
        });
        return card;
    }

    private JPanel buildLogView(boolean english) {
        UiKit.GlassPanel panel = new UiKit.GlassPanel(new BorderLayout(0, 10));
        panel.setGlass(Color.WHITE, 186);
        panel.setArc(22);
        panel.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JLabel title = new JLabel(english ? "Launcher log" : "运行日志");
        title.setFont(UiKit.font(Font.BOLD, 15));
        title.setForeground(UiKit.TEXT);

        JButton clear = UiKit.secondary(english ? "Clear" : "清空");
        clear.addActionListener(e -> clearLog());
        JButton export = UiKit.secondary(english ? "Export" : "导出日志");
        export.addActionListener(e -> exportLauncherLog());
        JButton back = UiKit.secondary(english ? "Home" : "返回主页");
        back.addActionListener(e -> { showView("home"); setActiveNav(homeNavBtn); });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(export);
        actions.add(clear);
        actions.add(back);

        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(title, BorderLayout.WEST);
        head.add(actions, BorderLayout.EAST);

        logPane.setFont(UiKit.font(Font.PLAIN, 13));
        logPane.setOpaque(false);
        JScrollPane scroll = new JScrollPane(logPane);
        scroll.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);

        panel.add(head, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildToolsPanel(boolean english) {
        UiKit.GlassPanel panel = new UiKit.GlassPanel(new BorderLayout(0, 10));
        panel.setGlass(Color.WHITE, 182);
        panel.setArc(22);
        panel.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JLabel title = new JLabel(english ? "Tools" : "工具与日志");
        title.setFont(UiKit.font(Font.BOLD, 15));
        title.setForeground(UiKit.TEXT);
        JButton back = UiKit.secondary(english ? "Home" : "返回主页");
        back.addActionListener(e -> { showView("home"); setActiveNav(homeNavBtn); });
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(title, BorderLayout.WEST);
        head.add(back, BorderLayout.EAST);

        toolTabs = ToolsDialog.createTabs(this, config, versionCombo);
        for (int i = 0; i < toolTabs.getTabCount(); i++) toolTabs.setTitleAt(i, stripEmoji(toolTabs.getTitleAt(i)));
        toolTabs.setFont(UiKit.font(Font.PLAIN, 14));
        toolTabs.setTabPlacement(JTabbedPane.LEFT);
        toolTabs.putClientProperty("JTabbedPane.showTabSeparators", Boolean.FALSE);
        toolTabs.putClientProperty("JTabbedPane.tabAreaInsets", new java.awt.Insets(6, 6, 6, 8));
        toolTabs.setBackground(new Color(0, 0, 0, 0));
        toolTabs.setOpaque(false);
        toolTabs.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
        // 切换页签时整块重绘，避免透明页签容器留下上一个页签的残影。
        toolTabs.addChangeListener(event -> SwingUtilities.invokeLater(() -> {
            Component selected = toolTabs.getSelectedComponent();
            if (selected != null) selected.repaint();
            toolTabs.repaint();
            repaintContent();
        }));

        panel.add(head, BorderLayout.NORTH);
        panel.add(toolTabs, BorderLayout.CENTER);
        return panel;
    }


    /** 去掉页签标题里的 emoji 图标，避免 MiSans 缺少字形显示成方框。 */
    private static String stripEmoji(String text) {
        if (text == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            int code = ch;
            boolean symbol = (code >= 0x2190 && code <= 0x2BFF) || (code >= 0xFE00 && code <= 0xFE0F)
                || (code >= 0xD800 && code <= 0xDFFF) || code == 0x200D || code == 0x20E3;
            if (!symbol) out.append(ch);
        }
        return out.toString().replaceAll("^\\s+", "").trim();
    }

    private void onSearchSubmitted(boolean english) {
        String query = searchField == null ? "" : searchField.getText().trim();
        if (query.isEmpty()) return;
        String lower = query.toLowerCase(Locale.ROOT);
        for (int i = 0; i < versionCombo.getItemCount(); i++) {
            String id = versionCombo.getItemAt(i);
            if (id != null && id.toLowerCase(Locale.ROOT).contains(lower)) {
                versionCombo.setSelectedItem(id);
                updateBanner();
                statusLabel.setText((english ? "Selected version: " : "已切换到版本：") + id);
                searchField.setText("");
                return;
            }
        }
        showTools(2);
        setActiveNav(modsNavBtn);
        statusLabel.setText(english ? "No local version matched, opened Resource Center" : "本地没有该版本，已打开资源中心");
    }

    private void onCheckUpdates() {
        if (checkingUpdates) return;
        boolean english = isEnglish();
        if (quickUpdateIcon == null) {
            scanVersions();
            updateBanner();
            statusLabel.setText(english ? "Local versions refreshed: " + versionCombo.getItemCount()
                                        : "已刷新本地版本：" + versionCombo.getItemCount() + " 个");
            return;
        }
        checkingUpdates = true;
        UiKit.SpinnerIcon spinner = new UiKit.SpinnerIcon(quickUpdateIcon, 34, UiKit.ACCENT);
        quickUpdateIcon.setIcon(spinner);
        statusLabel.setText(english ? "Checking updates..." : "正在检查更新…");
        javax.swing.Timer timer = new javax.swing.Timer(760, event -> {
            ((javax.swing.Timer) event.getSource()).stop();
            scanVersions();
            updateBanner();
            updateVersionRail();
            spinner.stop();
            quickUpdateIcon.setIcon(new LauncherIcon(LauncherIcon.REFRESH, 34, UiKit.ACCENT));
            quickUpdateIcon.repaint();
            checkingUpdates = false;
            statusLabel.setText(isEnglish() ? "Local versions refreshed: " + versionCombo.getItemCount()
                                            : "已刷新本地版本：" + versionCombo.getItemCount() + " 个");
        });
        timer.setRepeats(false);
        timer.start();
    }

    private void openAccountDialog() {
        String current = usernameField.getText().trim();
        String value = (String) JOptionPane.showInputDialog(this,
            isEnglish() ? "Offline player name" : "离线游戏名",
            isEnglish() ? "Account" : "账号", JOptionPane.PLAIN_MESSAGE, null, null, current);
        if (value == null) return;
        value = value.trim();
        if (value.isEmpty()) return;
        usernameField.setText(value);
        config.setProperty("username", value);
        LauncherAPI.saveConfig(config);
        statusLabel.setText(isEnglish() ? "Offline name updated: " + value : "离线名已更新：" + value);
    }

    private void openSettingsDialog() {
        if (!navButtons.isEmpty()) setActiveNav(settingsNavBtn);
        showView("settings");
        if (settingsView != null) settingsView.reload();
    }

    /** 下载中心页：所有下载任务同窗口展示。 */
    private JPanel buildDownloadPanel(boolean english) {
        downloadView = new DownloadView(config, english,
            () -> LauncherAPI.saveConfig(config),
            () -> { showTools(0); setActiveNav(versionNavBtn); },
            () -> { showTools(2); setActiveNav(modsNavBtn); },
            () -> startTerracottaDownload(english));
        JPanel host = new JPanel(new BorderLayout());
        host.setOpaque(false);
        host.add(downloadView, BorderLayout.CENTER);
        return host;
    }

    /** 陶瓦联机下载也走统一下载中心，失败原因会直接显示在任务卡片上。 */
    void startTerracottaDownload(boolean english) {
        if (TerracottaManager.isInstalledSafe()) return;
        DownloadManager.submit(english ? "Terracotta (online play)" : "陶瓦联机", "Terracotta · 联机组件",
            TerracottaManager.getInstallDirectory(), "联机", task -> {
                task.progress(0, 100, english ? "Resolving latest release..." : "正在解析最新版本…");
                File executable = TerracottaManager.downloadAndInstall((percent, detail) -> {
                    if (task.isCancelRequested()) throw new RuntimeException("下载已取消");
                    task.progress(Math.max(0, percent), 100, detail);
                });
                task.progress(100, 100, english ? "Installed: " + executable.getName() : "已安装：" + executable.getName());
            });
    }

    /** 设置页：同窗口内的卡片式布局，保存后刷新版本列表与背景。 */    private JPanel buildSettingsPanel(boolean english) {
        settingsView = new SettingsView(config, english, this, () -> {
            scanVersions();
            applyConfigToUI();
            refreshLauncherBackground();
            updateBanner();
            updateVersionRail();
            if (isEnglish() != uiEnglish) {
                // 语言换了：页面文字是建页面时写死的，必须整页重建，否则停在旧语言
                LauncherActivityLog.info("[设置] 界面语言已切换，正在重建界面。");
                SwingUtilities.invokeLater(this::applyLanguageChange);
                return;
            }
            statusLabel.setText(isEnglish() ? "Settings saved" : "设置已保存");
            LauncherActivityLog.info("[设置] 已保存启动器配置。");
        });
        JPanel host = new JPanel(new BorderLayout());
        host.setOpaque(false);
        host.add(settingsView, BorderLayout.CENTER);
        return host;
    }

    private void showVersionMenu(Component anchor, boolean english) {
        JPopupMenu menu = new JPopupMenu();
        if (versionCombo.getItemCount() == 0) {
            JMenuItem empty = new JMenuItem(english ? "No local versions" : "没有本地版本");
            empty.setEnabled(false);
            menu.add(empty);
        }
        for (int i = 0; i < versionCombo.getItemCount(); i++) {
            String id = versionCombo.getItemAt(i);
            JMenuItem item = new JMenuItem(id, LauncherAPI.getVersionIcon(id, 18));
            item.addActionListener(e -> {
                versionCombo.setSelectedItem(id);
                config.setProperty("versionId", id);
                LauncherAPI.saveConfig(config);
                updateBanner();
                updateVersionRail();
            });
            menu.add(item);
        }
        menu.show(anchor, 0, anchor.getHeight() + 4);
    }

    /** 弹窗内容多为延迟构建，等窗口真正打开后再统一套毛玻璃按钮。 */
    private void glassifyDialogOnOpen(Window window) {
        window.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowOpened(java.awt.event.WindowEvent event) {
                UiKit.glassifyButtons(window);
                if (window instanceof JDialog) {
                    JDialog dialog = (JDialog) window;
                    dialog.getContentPane().revalidate();
                    dialog.getContentPane().repaint();
                }
            }
        });
    }

    private void openAccountCenter() {
        String version = (String) versionCombo.getSelectedItem();
        AccountCenterDialog dialog = new AccountCenterDialog(this, isEnglish(), config,
            LauncherAPI.getMinecraftDir(config), version, usernameField.getText(),
            username -> {
                accountSession = null;
                usernameField.setText(username);
                config.setProperty("username", username);
                LauncherAPI.saveConfig(config);
                updateAccountButton(null);
                statusLabel.setText(isEnglish() ? "Offline user selected" : "已选择离线用户");
                LauncherActivityLog.info("[账户] 已选择离线用户：" + username + "。");
            },
            (session, avatar) -> {
                accountSession = session;
                usernameField.setText(session.username);
                updateAccountButton(avatar);
                statusLabel.setText((isEnglish() ? "Signed in as " : "已登录：") + session.username);
                LauncherActivityLog.info("[账户] authlib-injector 登录成功：" + session.username + "。");
            });
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent event) {
                if (accountSession == null) updateAccountButton(null);
            }
        });
        glassifyDialogOnOpen(dialog);
        dialog.setVisible(true);
    }

    private void updateAccountButton(javax.swing.ImageIcon avatar) {
        String name = accountSession == null ? usernameField.getText().trim() : accountSession.username;
        if (name == null || name.isEmpty()) name = "Xiaolizi6767";
        String mode = accountSession == null ? (isEnglish() ? "offline" : "离线")
                                             : (accountSession.isMicrosoft()
                                                ? (isEnglish() ? "Microsoft" : "正版")
                                                : (isEnglish() ? "authlib" : "外置登录"));
        if (accountNav != null) {
            accountNav.setToolTipText((isEnglish() ? "Account center · " : "账号中心 · ") + name + "（" + mode + "）");
            if (accountSession != null) accountNav.setAvatar(avatar);
            else if (avatar != null) accountNav.setAvatar(avatar);
        }
        if (homeAvatar != null) {
            homeAvatar.setToolTipText((isEnglish() ? "Account center · " : "账号中心 · ") + name + "（" + mode + "）");
            if (avatar != null) homeAvatar.setAvatar(avatar);
        }
        if (logoBlock != null) {
            logoBlock.setToolTipText((isEnglish() ? "Account center · " : "账号中心 · ") + name + "（" + mode + "）");
            if (avatar != null) logoBlock.setAvatar(avatar);
        }
        if (accountSession != null) return;
        long requestId = ++avatarRequestId;
        String playerName = name;
        String selectedVersion = (String) versionCombo.getSelectedItem();
        if (selectedVersion == null || selectedVersion.isBlank()) selectedVersion = config.getProperty("versionId", "1.21.1");
        String versionForAvatar = selectedVersion;
        Thread worker = new Thread(() -> {
            javax.swing.ImageIcon offlineAvatar = loadOfflineAvatar(playerName, versionForAvatar);
            SwingUtilities.invokeLater(() -> {
                if (requestId != avatarRequestId || accountSession != null) return;
                if (accountNav != null) accountNav.setAvatar(offlineAvatar);
                if (homeAvatar != null) homeAvatar.setAvatar(offlineAvatar);
                if (logoBlock != null) logoBlock.setAvatar(offlineAvatar);
            });
        }, "launcher-offline-avatar");
        worker.setDaemon(true);
        worker.start();
    }

    private javax.swing.ImageIcon loadOfflineAvatar(String playerName, String version) {
        try {
            String skinPath = config.getProperty("offlineSkin.path", "").trim();
            BufferedImage skin = null;
            if (!skinPath.isEmpty()) {
                File file = new File(skinPath);
                if (file.isFile()) skin = OfflineSkinManager.readSkinImage(file);
            }
            if (skin == null) {
                String selectedSkin = config.getProperty("offlineSkin.default", "Steve");
                java.util.Map<String, OfflineSkinManager.DefaultSkin> available =
                    OfflineSkinManager.findDefaultSkins(LauncherAPI.getMinecraftDir(config), version);
                OfflineSkinManager.DefaultSkin defaultSkin = available.get(selectedSkin.toLowerCase(Locale.ROOT));
                if (defaultSkin == null) defaultSkin = available.get("steve");
                if (defaultSkin == null && !available.isEmpty()) defaultSkin = available.values().iterator().next();
                if (defaultSkin != null) skin = defaultSkin.getTexture("slim".equalsIgnoreCase(config.getProperty("offlineSkin.model", "classic")));
            }
            return skin == null ? null : OfflineSkinManager.createAvatarIcon(skin, 26);
        } catch (IOException | RuntimeException ex) {
            LauncherActivityLog.warning("[账户] 无法载入离线玩家头像「" + playerName + "」：" + ex.getMessage());
            return null;
        }
    }

    private void exportLauncherLog() {
        showView("log");
        setActiveNav(logNavBtn);
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(isEnglish() ? "Export launcher log" : "导出启动器日志");
        chooser.setSelectedFile(new File("xiaolizi-launcher.log"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File destination = chooser.getSelectedFile();
        LauncherActivityLog.info("用户请求导出启动器日志。");
        try {
            LauncherActivityLog.exportTo(destination);
            LauncherActivityLog.info("启动器日志已导出：" + destination.getAbsolutePath());
            JOptionPane.showMessageDialog(this,
                (isEnglish() ? "Launcher log exported to:\n" : "启动器日志已导出到：\n") + destination.getAbsolutePath(),
                isEnglish() ? "Export complete" : "导出完成", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException ex) {
            LauncherActivityLog.error("导出启动器日志失败：" + ex.getMessage());
            JOptionPane.showMessageDialog(this, ex.getMessage(),
                isEnglish() ? "Export failed" : "导出失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void installActivityTracking() {
        activityListener = event -> {
            Object source = event.getSource();
            Window eventWindow = source instanceof Window ? (Window) source
                : source instanceof Component ? SwingUtilities.getWindowAncestor((Component) source) : null;
            boolean belongsToLauncher = false;
            for (Window current = eventWindow; current != null; current = current.getOwner()) {
                if (current == this) { belongsToLauncher = true; break; }
            }
            if (!belongsToLauncher) return;
            if (event instanceof java.awt.event.ActionEvent) {
                if (source instanceof AbstractButton) {
                    String text = ((AbstractButton) source).getText();
                    LauncherActivityLog.info("用户操作：点击按钮「" + (text == null ? "" : text.trim()) + "」。");
                } else if (source instanceof JTextField) {
                    LauncherActivityLog.info("用户操作：提交文本框内容（具体内容未记录）。");
                }
            } else if (event instanceof java.awt.event.ItemEvent && source instanceof JComboBox) {
                LauncherActivityLog.info("用户操作：更改下拉选项。");
            } else if (event instanceof java.awt.event.MouseEvent
                    && event.getID() == java.awt.event.MouseEvent.MOUSE_CLICKED
                    && source instanceof JTabbedPane) {
                JTabbedPane tabs = (JTabbedPane) source;
                int selected = tabs.getSelectedIndex();
                if (selected >= 0) LauncherActivityLog.info("用户操作：切换标签页「" + tabs.getTitleAt(selected) + "」。");
            } else if (event instanceof java.awt.event.WindowEvent) {
                java.awt.event.WindowEvent windowEvent = (java.awt.event.WindowEvent) event;
                if (windowEvent.getID() == java.awt.event.WindowEvent.WINDOW_OPENED) {
                    LauncherActivityLog.info("界面已打开：" + ((Window) source).getClass().getSimpleName() + "。");
                }
            }
        };
        Toolkit.getDefaultToolkit().addAWTEventListener(activityListener,
            AWTEvent.ACTION_EVENT_MASK | AWTEvent.ITEM_EVENT_MASK | AWTEvent.MOUSE_EVENT_MASK | AWTEvent.WINDOW_EVENT_MASK);
    }

    private void installUncaughtExceptionLogging() {
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            LauncherActivityLog.error("线程「" + thread.getName() + "」发生未捕获异常：" + error);
            for (StackTraceElement frame : error.getStackTrace()) LauncherActivityLog.error("    at " + frame);
        });
    }

    private void appendActivityLog(String message) {
        SwingUtilities.invokeLater(() -> {
            try {
                if (logDoc.getLength() > 200_000) logDoc.remove(0, logDoc.getLength() - 150_000);
                logDoc.insertString(logDoc.getLength(), message + System.lineSeparator(), styleNormal);
                logPane.setCaretPosition(logDoc.getLength());
            } catch (BadLocationException ignored) {}
        });
    }

    private void updateBanner() {
        if (bannerVersionLabel == null) return;
        boolean english = isEnglish();
        String version = (String) versionCombo.getSelectedItem();
        if (version == null || version.isEmpty()) {
            bannerVersionLabel.setText(english ? "No version" : "未安装版本");
            bannerIconLabel.setIcon(null);
            bannerBadge.setText(english ? "Not installed" : "未安装");
            bannerBadge.setBackground(new Color(0xB4643A));
            launchButton.setEnabled(false);
        } else {
            bannerVersionLabel.setText(version);
            bannerIconLabel.setIcon(LauncherAPI.getVersionIcon(version, 92));
            boolean installed = new File(new File(LauncherAPI.getMinecraftDir(config), "versions"), version).isDirectory();
            bannerBadge.setText(installed ? (english ? "Ready" : "已加载") : (english ? "Missing" : "未安装"));
            bannerBadge.setBackground(installed ? UiKit.ACCENT : new Color(0xB4643A));
            launchButton.setEnabled(true);
        }
        String memory = memoryField.getText().trim();
        bannerMemoryLabel.setText(" " + (memory.isEmpty() ? "2 GB" : memory.replaceAll("(?i)g$", " GB")));
    }

    private void rebuildBackdrop(int width, int height) {
        if (width <= 0 || height <= 0) return;
        if (width == backdropWidth && height == backdropHeight && baseBackdrop != null) return;
        backdropWidth = width;
        backdropHeight = height;
        baseBackdrop = backgroundImage != null ? UiKit.cover(backgroundImage, width, height) : UiKit.defaultBackdrop(width, height);
        // 半径按窗口宽度自适应，并把饱和度提上去：只模糊会发灰，提纯之后才像 iOS 的材质
        glassBackdrop = UiKit.frost(baseBackdrop, Math.max(26, width / 34));
        UiKit.setGlassSource(glassBackdrop);
    }

    /** 侧栏顶部的 8×8 草方块徽标，右下角叠账户头像，点击进账号中心。 */
    private final class GrassBlockLogo extends JComponent {
        private final int size;
        private final Runnable action;
        private ImageIcon avatar;
        private BufferedImage texture;
        private float press;
        private javax.swing.Timer pressTimer;

        GrassBlockLogo(int size, Runnable action) {
            this.size = size;
            this.action = action;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
            setAlignmentX(Component.CENTER_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("账号中心");
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mousePressed(java.awt.event.MouseEvent event) {
                    if (SwingUtilities.isLeftMouseButton(event)) animatePress(true);
                }
                @Override public void mouseReleased(java.awt.event.MouseEvent event) { animatePress(false); }
                @Override public void mouseExited(java.awt.event.MouseEvent event) { animatePress(false); }
                @Override public void mouseClicked(java.awt.event.MouseEvent event) {
                    if (SwingUtilities.isLeftMouseButton(event) && GrassBlockLogo.this.action != null) {
                        GrassBlockLogo.this.action.run();
                    }
                }
            });
        }

        /** 按下缩一点、松手弹回，键盘之外也能摸到“按下去了”的手感。 */
        private void animatePress(final boolean down) {
            if (pressTimer != null && pressTimer.isRunning()) pressTimer.stop();
            pressTimer = new javax.swing.Timer(16, null);
            pressTimer.addActionListener(event -> {
                float target = down ? 1f : 0f;
                press += (target - press) * 0.35f;
                if (!down && press < 0.04f) {
                    press = 0f;
                    ((javax.swing.Timer) event.getSource()).stop();
                }
                repaint();
            });
            pressTimer.start();
        }

        void setAvatar(ImageIcon icon) { this.avatar = icon; repaint(); }

        /** 8×8 像素草方块贴图：上三行草皮，下面泥土，交界处参差。 */
        private BufferedImage texture() {
            if (texture != null) return texture;
            int[] grass = {0x5FA845, 0x6FBF52, 0x7CCB5B, 0x4E9139, 0x86D263, 0x59A03E};
            int[] dirt = {0x8B6A4A, 0x7A5B3E, 0x9A7A57, 0x6B4F36, 0x84613F, 0x77563A};
            java.util.Random random = new java.util.Random(20261203L);
            BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 8; x++) {
                    int color = y < 3 ? grass[random.nextInt(grass.length)] : dirt[random.nextInt(dirt.length)];
                    if (y == 3 && random.nextFloat() < 0.45f) color = grass[random.nextInt(grass.length)];
                    img.setRGB(x, y, 0xFF000000 | color);
                }
            }
            texture = img;
            return texture;
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            int w = size, h = size;
            // BorderLayout 会把组件撑满整行，画的时候必须自己按 size 居中，否则整块图标贴到左边
            float ox = (getWidth() - size) / 2f, oy = (getHeight() - size) / 2f;
            float scale = 1f - 0.05f * press;
            g2.translate(getWidth() / 2f, getHeight() / 2f);
            g2.scale(scale, scale);
            g2.translate(-getWidth() / 2f, -getHeight() / 2f);
            java.awt.geom.RoundRectangle2D block = new java.awt.geom.RoundRectangle2D.Float(ox, oy + 1, w, h - 2, 14, 14);
            g2.setColor(new Color(15, 23, 42, 40));
            g2.fillRoundRect((int) ox + 1, (int) oy + 4, w - 2, h - 3, 14, 14);
            g2.setClip(block);
            g2.drawImage(texture(), (int) ox, (int) oy + 1, w, h - 2, null);
            g2.setPaint(new GradientPaint(0, oy + 1, new Color(255, 255, 255, 70), 0, oy + h * 0.55f, new Color(255, 255, 255, 0)));
            g2.fill(block);
            g2.setClip(null);
            g2.setColor(new Color(255, 255, 255, 150));
            g2.draw(block);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int box = 20;
            float ax = ox + w - box - 4, ay = oy + h - box - 4;
            java.awt.geom.Ellipse2D badge = new java.awt.geom.Ellipse2D.Float(ax, ay, box, box);
            if (avatar != null) {
                g2.setClip(badge);
                g2.drawImage(avatar.getImage(), (int) ax, (int) ay, box, box, null);
                g2.setClip(null);
            } else {
                g2.setColor(new Color(0x2F6B37));
                g2.fill(badge);
                LauncherIcon.paint(g2, LauncherIcon.ACCOUNT, ax + 3, ay + 3, box - 6, new Color(255, 255, 255, 230));
            }
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(1.6f));
            g2.draw(badge);
            g2.dispose();
        }
    }

    // ---- 启动动画 ----

    /** 窗口打开时铺一层草绿渐变 + 像素草方块 + 进度条，淡入、停一拍、淡出。 */
    /**
     * 启动动画必须在窗口真正显示之前就挂到 layeredPane 上。
     *
     * <p>原来是在 windowOpened 里创建，那时窗口已经画过至少一帧，用户会先看到一帧
     * 还没渲染完的主页，然后才看到加载动画 —— 顺序反了，也正好是"整页空白 + 半张卡"的来源。</p>
     */
    private void prepareSplash() {
        if (System.getProperty("noSplash") != null) return;
        // 启动动画期间把主界面整块藏起来：否则覆盖层每帧重绘都会连带把下面的
        // 二十多个毛玻璃面板重画一遍（模糊贴图 + 阴影），这就是"开始动画太卡"的根因。
        if (rootPanel != null) rootPanel.setVisible(false);
        splashOverlay = new SplashOverlay();
        splashOverlay.setBounds(0, 0, getWidth(), getHeight());
        getLayeredPane().add(splashOverlay, javax.swing.JLayeredPane.POPUP_LAYER);
        getLayeredPane().revalidate();
        getLayeredPane().repaint();
        splashOverlay.startClock();
        // 兜底：动画事件被系统吞掉时，到点也得把界面建起来（已建过就什么都不做，
        // 重复建会把已经挂进窗口的整套面板连同内嵌浏览器一起丢掉，SWT 之后必崩）
        javax.swing.Timer guard = new javax.swing.Timer(3200, event -> {
            ((javax.swing.Timer) event.getSource()).stop();
            if (!buildDone) bootBuild();
        });
        guard.setRepeats(false);
        guard.start();
        if (System.getProperty("splashDump") != null) {
            javax.swing.Timer dumpTimer = new javax.swing.Timer(700, event -> {
                ((javax.swing.Timer) event.getSource()).stop();
                try {
                    BufferedImage img = new BufferedImage(getWidth(), getHeight(), BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g2 = img.createGraphics();
                    if (rootPanel != null) rootPanel.paint(g2);
                    splashOverlay.paint(g2);
                    g2.dispose();
                    ImageIO.write(img, "png", new File(System.getProperty("splashDump")));
                } catch (Throwable throwable) {
                    throwable.printStackTrace();
                }
            });
            dumpTimer.setRepeats(false);
            dumpTimer.start();
        }
    }

    private void playSplash() {
        if (splashOverlay == null || splashPlayed) return;
        splashPlayed = true;
        splashOverlay.play();
    }

    /**
     * 摘掉启动动画并立刻把主页推满整窗。
     *
     * <p>不管动画计时是否被启动阶段的耗时拖慢，这里都保证只执行一次、且交接干净：
     * 移除覆盖层后同步整窗重绘，再补一帧，避免屏幕上留着旧画面或半张主页。</p>
     */
    private void finishSplash() {
        if (splashOverlay == null) return;
        SplashOverlay overlay = splashOverlay;
        splashOverlay = null;
        try {
            if (rootPanel != null && !rootPanel.isVisible()) {
                rootPanel.setVisible(true);
                rootPanel.validate();
            }
            java.awt.Container parent = overlay.getParent();
            if (parent != null) {
                parent.remove(overlay);
                parent.revalidate();
                parent.repaint();
            }
        } catch (Throwable throwable) {
            reportPaintFailure(throwable);
        }
        paintFrameNow();
        SwingUtilities.invokeLater(this::paintFrameNow);
        javax.swing.Timer again = new javax.swing.Timer(150, e -> paintFrameNow());
        again.setRepeats(false);
        again.start();
    }

    // ---------------- 内置浏览器 / 新闻 / 欢迎页 ----------------

    /** 打开一个内置浏览器窗口（用的是 SWT 原生内核，失败会自动退回系统浏览器）。 */
    private JDialog openBrowserWindow(String title, String url) {
        JDialog dialog = new JDialog(this, title, false);
        dialog.setUndecorated(true);
        dialog.setBackground(new Color(0x0F2A1D));
        dialog.setLayout(new BorderLayout());
        dialog.setSize(1080, 740);
        dialog.setLocationRelativeTo(this);
        // 和主界面一样的 16px 圆角 + 细边
        try {
            dialog.setShape(new java.awt.geom.RoundRectangle2D.Double(0, 0, dialog.getWidth(), dialog.getHeight(), 20, 20));
        } catch (Throwable ignored) {}

        ModernBrowserPanel browser = new ModernBrowserPanel(isEnglish());

        JPanel shell = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(0x14331F));
                g2.fill(new java.awt.geom.RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 20, 20));
                g2.dispose();
            }
        };
        shell.setOpaque(false);

        JPanel titleBar = new JPanel(new BorderLayout());
        titleBar.setOpaque(false);
        titleBar.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 18, 6, 10));
        JLabel caption = new JLabel(title);
        caption.setFont(UiKit.font(Font.BOLD, 14f));
        caption.setForeground(new Color(0xEAF6EE));
        titleBar.add(caption, BorderLayout.WEST);

        JLabel close = new JLabel("\u2715", SwingConstants.CENTER) {
            private float hover = 0f;
            {
                setPreferredSize(new Dimension(30, 26));
                setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
                addMouseListener(new java.awt.event.MouseAdapter() {
                    @Override public void mouseEntered(java.awt.event.MouseEvent e) {
                        Anim.run(140, p -> { hover = p; repaint(); });
                    }
                    @Override public void mouseExited(java.awt.event.MouseEvent e) {
                        Anim.run(160, p -> { hover = 1f - p; repaint(); });
                    }
                    @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                        browser.close();
                        dialog.dispose();
                    }
                });
            }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (hover > 0.01f) {
                    g2.setColor(new Color(232, 96, 96, (int) (190 * hover)));
                    g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                }
                g2.setColor(new Color(255, 255, 255, 210));
                g2.setFont(UiKit.font(Font.PLAIN, 13f));
                java.awt.FontMetrics fm = g2.getFontMetrics();
                String text = "\u2715";
                g2.drawString(text, (getWidth() - fm.stringWidth(text)) / 2, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g2.dispose();
            }
        };
        titleBar.add(close, BorderLayout.EAST);

        // 按住标题栏可以拖窗口
        final Point[] dragFrom = {null};
        titleBar.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mousePressed(java.awt.event.MouseEvent e) {
                dragFrom[0] = e.getPoint();
            }
        });
        titleBar.addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override public void mouseDragged(java.awt.event.MouseEvent e) {
                if (dragFrom[0] == null) return;
                Point onScreen = e.getLocationOnScreen();
                dialog.setLocation(onScreen.x - dragFrom[0].x, onScreen.y - dragFrom[0].y);
            }
        });

        shell.add(titleBar, BorderLayout.NORTH);
        shell.add(browser, BorderLayout.CENTER);
        dialog.setContentPane(shell);
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent event) {
                browser.close();
            }
        });
        dialog.addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                try {
                    dialog.setShape(new java.awt.geom.RoundRectangle2D.Double(0, 0, dialog.getWidth(), dialog.getHeight(), 20, 20));
                } catch (Throwable ignored) {}
            }
        });
        if (url != null && !url.isBlank()) browser.navigate(url);
        dialog.setVisible(true);
        return dialog;
    }

    /** 调试用：把当前窗口内容渲染成 PNG，避免外部截屏被其他窗口遮挡。 */
    private void debugShot(String path) {
        try {
            int w = Math.max(1, getWidth());
            int h = Math.max(1, getHeight());
            java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g2 = image.createGraphics();
            try {
                g2.setColor(getBackground());
                g2.fillRect(0, 0, w, h);
                printAll(g2);
            } finally {
                g2.dispose();
            }
            java.io.File file = new java.io.File(path);
            java.io.File parent = file.getParentFile();
            if (parent != null) parent.mkdirs();
            javax.imageio.ImageIO.write(image, "png", file);
        } catch (Throwable throwable) {
            logError("截图失败: " + throwable);
        }
    }

    /** 主页「Minecraft 新闻」：默认就在内置浏览器里打开官网新闻页。 */
    private void openNewsPage() {
        String url = isEnglish()
            ? "https://www.minecraft.net/en-us/article"
            : "https://www.minecraft.net/zh-hans/article";
        logInfo("正在打开 Minecraft 新闻…");
        try {
            openBrowserWindow(isEnglish() ? "Minecraft News" : "Minecraft 新闻", url);
        } catch (Throwable throwable) {
            logError("内置浏览器打不开新闻页，已转系统浏览器: " + throwable.getMessage());
            // 极端情况下（没有 SWT / 图形环境）退回系统浏览器，别让按钮点下去没反应
            try {
                Desktop.getDesktop().browse(java.net.URI.create(url));
            } catch (Exception ex) {
                logError("无法打开新闻页: " + ex.getMessage());
            }
        }
    }

    /** 找欢迎页：优先工程目录的 res，其次打包后的 content/res。 */
    private File welcomeFile() {
        String[] candidates = {"res/welcome.html", "content/res/welcome.html", "res/welcome/welcome.html"};
        for (String candidate : candidates) {
            File file = new File(candidate);
            if (file.isFile()) return file.getAbsoluteFile();
        }
        return null;
    }

    /** 按设置决定这次要不要弹欢迎页：once=只在第一次，always=每次启动，off=不弹。 */
    private void maybeShowWelcome() {
        String mode = config.getProperty("welcomeMode", "once").toLowerCase(Locale.ROOT);
        if ("off".equals(mode)) return;
        if ("once".equals(mode) && Boolean.parseBoolean(config.getProperty("welcomeShown", "false"))) return;
        showWelcomePage();
    }

    private void showWelcomePage() {
        File page = welcomeFile();
        if (page == null) {
            logInfo("没有找到欢迎页文件 res/welcome.html");
            return;
        }
        // 无论用户怎么关，都记一次「已经看过」，避免 once 模式每次启动都来一遍
        config.setProperty("welcomeShown", "true");
        LauncherAPI.saveConfig(config);

        // 欢迎页不再开小窗：直接铺满整个程序（挂在 layeredPane 顶层，像启动动画那样）
        JPanel overlay = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g2 = (Graphics2D) graphics.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(new Color(0x0E2418));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.dispose();
            }
        };
        overlay.setOpaque(false);

        ModernBrowserPanel browser = new ModernBrowserPanel(isEnglish(), page, this::closeWelcomeOverlay, false);
        welcomeBrowser = browser;
        welcomeOverlay = overlay;

        JLabel skip = new JLabel(isEnglish() ? "\u2715" : "\u2715");
        skip.setFont(UiKit.font(Font.PLAIN, 15f));
        skip.setForeground(new Color(255, 255, 255, 200));
        skip.setHorizontalAlignment(SwingConstants.RIGHT);
        skip.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 18));
        skip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        skip.setToolTipText(isEnglish() ? "Skip" : "跳过");
        skip.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent event) { closeWelcomeOverlay(); }
        });

        overlay.add(skip, BorderLayout.NORTH);
        overlay.add(browser, BorderLayout.CENTER);
        overlay.setBounds(0, 0, getWidth(), getHeight());

        welcomeResizer = new java.awt.event.ComponentAdapter() {
            @Override public void componentResized(java.awt.event.ComponentEvent event) {
                if (welcomeOverlay != null && welcomeOverlay.getParent() != null) {
                    welcomeOverlay.setBounds(0, 0, getWidth(), getHeight());
                    welcomeOverlay.revalidate();
                }
            }
        };
        addComponentListener(welcomeResizer);

        getLayeredPane().add(overlay, javax.swing.JLayeredPane.POPUP_LAYER);
        getLayeredPane().revalidate();
        getLayeredPane().repaint();

        // 调试用：-DautoCloseWelcome=4000 到点自动收起欢迎层，验证不会留残影
        String autoClose = System.getProperty("autoCloseWelcome");
        if (autoClose != null && !autoClose.isBlank()) {
            int delay;
            try {
                delay = Integer.parseInt(autoClose.trim());
            } catch (NumberFormatException ex) {
                delay = 4000;
            }
            javax.swing.Timer closer = new javax.swing.Timer(delay, event -> {
                ((javax.swing.Timer) event.getSource()).stop();
                closeWelcomeOverlay();
            });
            closer.setRepeats(false);
            closer.start();
        }
    }

    /** 收起欢迎层（欢迎页里的「进入」按钮和右上角 ✕ 都走这里）。 */
    private void closeWelcomeOverlay() {
        try {
            if (welcomeBrowser != null) welcomeBrowser.close();
        } catch (Throwable ignored) {
        }
        welcomeBrowser = null;
        if (welcomeResizer != null) {
            removeComponentListener(welcomeResizer);
            welcomeResizer = null;
        }
        JPanel overlay = welcomeOverlay;
        welcomeOverlay = null;
        if (overlay != null) {
            java.awt.Container parent = overlay.getParent();
            if (parent != null) {
                parent.remove(overlay);
                parent.revalidate();
                parent.repaint();
            }
        }
        repaint();
    }

    private final class SplashOverlay extends JComponent {
        private final javax.swing.Timer timer;
        private long startedAt = System.currentTimeMillis();
        private float alpha = 1f;
        private float logoScale = 0.82f;
        private BufferedImage blockTexture;
        private final boolean stats = "1".equals(System.getProperty("splashStats"));
        private long firstFrameAt;
        private int frames;
        private long paintNanos;
        private int paintCount;

        SplashOverlay() {
            // 必须是 opaque：它铺满整个窗口，标成不透明后每次 repaint 只需要重画自己这一层，
            // 否则 Swing 会沿着父链把窗口底色和下面的所有面板一起重绘一遍（每帧几十毫秒）。
            setOpaque(true);
            setFocusable(false);
            // 30fps 够了：启动动画只有方块轻推 + 进度流光，60fps 换来的顺滑感看不出来，
            // 但每帧多一倍的渐变填充在低配机上就是明显掉帧。
            timer = new javax.swing.Timer(33, event -> tick());
        }

        void startClock() { timer.start(); }

        void play() {
            // 计时在 prepareSplash 就已经开始，这样 windowOpened 迟到也不会把总时长拖到两秒多；
            // 同时保证窗口真正显示后至少还能看 0.4 秒再做淡出。
            if (System.currentTimeMillis() - startedAt > 700) {
                startedAt = System.currentTimeMillis() - 700;
            }
            alpha = 1f;
            // 先把不透明的首帧直接推到屏幕上，避免窗口刚出现时透出下面的主页
            if (isShowing() && getWidth() > 0 && getHeight() > 0) {
                paintImmediately(0, 0, getWidth(), getHeight());
            }
            timer.start();
        }

        private void tick() {
            long elapsed = System.currentTimeMillis() - startedAt;
            // 界面已经建好就别再硬等满动画时长：0.95 秒的入场够看了
            if (buildDone && elapsed >= 950) {
                timer.stop();
                splashAnimationDone = true;
                finishSplash();
                return;
            }
            if (stats) {
                if (firstFrameAt == 0) firstFrameAt = System.currentTimeMillis();
                frames++;
            }
            // 不做淡出了：窗口是不透明的圆角窗口，半透明覆盖层反复叠在主页上，
            // 每次呈现都会把下一层的页面重新合成一遍，屏幕上就是一整页错位重影。
            // 到点直接摘掉，再整窗刷一帧，交接干净利落。
            alpha = 1f;
            float grow = Math.min(1f, elapsed / 460f);
            logoScale = 0.82f + 0.18f * (1f - (float) Math.pow(1f - grow, 3));
            if (elapsed >= 1180) {
                timer.stop();
                splashAnimationDone = true;
                if (stats) {
                    long span = Math.max(1, System.currentTimeMillis() - firstFrameAt);
                    System.out.println("[splash] frames=" + frames + " span=" + span
                        + "ms avg=" + (span / Math.max(1, frames)) + "ms"
                        + " paint=" + (paintNanos / 1_000_000) + "ms/" + paintCount
                        + " shownAt=" + (firstFrameAt - startedAt) + "ms");
                }
                // 动画停在这一帧等着：界面还在下面建，建完由 bootBuild 摘掉覆盖层，
                // 不能在动画结束时就摘，那样用户会先看到一张空壳再看到主页。
                if (buildDone) finishSplash();
                return;
            }
            repaint();
        }

        private BufferedImage texture() {
            if (blockTexture != null) return blockTexture;
            int[] grass = {0x5FA845, 0x6FBF52, 0x7CCB5B, 0x4E9139, 0x86D263, 0x59A03E};
            int[] dirt = {0x8B6A4A, 0x7A5B3E, 0x9A7A57, 0x6B4F36, 0x84613F, 0x77563A};
            java.util.Random random = new java.util.Random(20261203L);
            blockTexture = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 8; x++) {
                    int color = y < 3 ? grass[random.nextInt(grass.length)] : dirt[random.nextInt(dirt.length)];
                    if (y == 3 && random.nextFloat() < 0.45f) color = grass[random.nextInt(grass.length)];
                    blockTexture.setRGB(x, y, 0xFF000000 | color);
                }
            }
            return blockTexture;
        }

        private BufferedImage base;
        private int baseWidth;
        private int baseHeight;

        /**
         * 渐变底 + 顶部柔光 + 标题 + 进度槽都是静态的，按尺寸烘一张图重复用。
         * 原来每帧新建 RadialGradientPaint 再整窗填一遍，是这个动画最贵的一笔。
         */
        private BufferedImage base(int w, int h) {
            if (base != null && baseWidth == w && baseHeight == h) return base;
            BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = image.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setPaint(new GradientPaint(0, 0, UiKit.mix(UiKit.SIDEBAR_TOP, Color.WHITE, 0.16f), w, h, UiKit.SIDEBAR_BOTTOM));
            g2.fillRect(0, 0, w, h);
            g2.setPaint(new java.awt.RadialGradientPaint(new Point(w / 2, -40), Math.max(w, 720),
                new float[]{0f, 0.55f, 1f},
                new Color[]{new Color(255, 255, 255, 46), new Color(255, 255, 255, 16), new Color(255, 255, 255, 0)}));
            g2.fillRect(0, 0, w, h);

            g2.setColor(new Color(245, 252, 240));
            g2.setFont(UiKit.font(Font.BOLD, 29));
            String title = "Xiaolizi's Launcher";
            FontMetrics metrics = g2.getFontMetrics();
            g2.drawString(title, (w - metrics.stringWidth(title)) / 2, h / 2 + 4);
            g2.setFont(UiKit.font(Font.PLAIN, 14));
            g2.setColor(new Color(235, 246, 228, 200));
            String version = "1.4.1  ·  Minecraft";
            metrics = g2.getFontMetrics();
            g2.drawString(version, (w - metrics.stringWidth(version)) / 2, h / 2 + 32);

            int barW = 240, barH = 7, barX = (w - barW) / 2, barY = h / 2 + 62;
            g2.setColor(new Color(255, 255, 255, 38));
            g2.fillRoundRect(barX, barY, barW, barH, barH, barH);
            g2.dispose();
            base = image;
            baseWidth = w;
            baseHeight = h;
            return base;
        }

        @Override protected void paintComponent(Graphics graphics) {
            long paintStarted = stats ? System.nanoTime() : 0L;
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) { g2.dispose(); return; }
            g2.clip(new RoundRectangle2D.Float(0, 0, w, h, WINDOW_ARC, WINDOW_ARC));
            g2.drawImage(base(w, h), 0, 0, null);

            int block = (int) (78 * logoScale);
            int bx = (w - block) / 2, by = h / 2 - 118;
            g2.setColor(new Color(0, 0, 0, 60));
            g2.fillRoundRect(bx + 3, by + 8, block, block, 18, 18);
            g2.drawImage(texture(), bx, by, block, block, null);
            g2.setColor(new Color(255, 255, 255, 120));
            g2.setStroke(new BasicStroke(2f));
            g2.drawRoundRect(bx, by, block, block, 18, 18);

            // 循环推进的进度条：不骗人，只是告诉用户“在加载”
            int barW = 240, barH = 7, barX = (w - barW) / 2, barY = h / 2 + 62;
            float phase = (System.currentTimeMillis() - startedAt) % 1100f / 1100f;
            int shimmer = 78;
            int fx = (int) (barX - shimmer + (barW + shimmer) * phase);
            Shape oldClip = g2.getClip();
            g2.setClip(new java.awt.geom.RoundRectangle2D.Float(barX, barY, barW, barH, barH, barH));
            g2.setPaint(new GradientPaint(fx, 0, new Color(255, 255, 255, 30),
                fx + shimmer / 2f, 0, new Color(255, 255, 255, 200)));
            g2.fillRect(fx, barY, Math.max(1, fx + shimmer - fx), barH);
            g2.setPaint(new GradientPaint(fx + shimmer / 2f, 0, new Color(255, 255, 255, 200),
                fx + shimmer + 14, 0, new Color(255, 255, 255, 20)));
            g2.fillRect(fx + shimmer / 2, barY, shimmer / 2 + 14, barH);
            g2.setClip(oldClip);
            g2.dispose();
            if (stats) {
                paintNanos += System.nanoTime() - paintStarted;
                paintCount++;
            }
        }
    }

    /** 主页左上角的玩家头像，左键进账号中心。 */
    private final class AvatarBadge extends JComponent {
        private final int size;
        private final Runnable action;
        private ImageIcon avatar;

        AvatarBadge(int size, Runnable action) {
            this.size = size;
            this.action = action;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setToolTipText("账号中心");
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseEntered(java.awt.event.MouseEvent event) { repaint(); }
                @Override public void mouseExited(java.awt.event.MouseEvent event) { repaint(); }
                @Override public void mouseClicked(java.awt.event.MouseEvent event) {
                    if (SwingUtilities.isLeftMouseButton(event) && AvatarBadge.this.action != null) {
                        AvatarBadge.this.action.run();
                    }
                }
            });
        }

        void setAvatar(ImageIcon icon) { this.avatar = icon; repaint(); }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            boolean hover = getMousePosition() != null;
            java.awt.geom.RoundRectangle2D shape = new java.awt.geom.RoundRectangle2D.Float(0.5f, 0.5f, size - 1f, size - 1f, 14, 14);
            g2.setColor(new Color(15, 23, 42, hover ? 46 : 30));
            g2.fillRoundRect(1, 3, size - 2, size - 2, 14, 14);
            g2.setClip(shape);
            if (avatar != null) {
                g2.drawImage(avatar.getImage(), 0, 0, size, size, null);
            } else {
                g2.setColor(new Color(255, 255, 255, 150));
                g2.fill(shape);
                LauncherIcon.paint(g2, LauncherIcon.ACCOUNT, size / 2.0 - 10, size / 2.0 - 10, 20, UiKit.TEXT);
            }
            g2.setClip(null);
            g2.setColor(new Color(255, 255, 255, hover ? 235 : 200));
            g2.setStroke(new BasicStroke(1.6f));
            g2.draw(shape);
            g2.dispose();
        }
    }

    /** 窗口控制用的极简线性图标：减号 / 叉。 */
    private static final class GlyphIcon implements Icon {
        static final int MINUS = 0, CROSS = 1;
        private final int type;
        GlyphIcon(int type) { this.type = type; }
        @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.setColor(UiKit.TEXT);
            g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (type == MINUS) {
                g2.drawLine(x + 2, y + 6, x + 12, y + 6);
            } else {
                g2.drawLine(x + 2, y + 2, x + 12, y + 12);
                g2.drawLine(x + 12, y + 2, x + 2, y + 12);
            }
            g2.dispose();
        }
        @Override public int getIconWidth() { return 15; }
        @Override public int getIconHeight() { return 15; }
    }

    // ---- 侧栏图标按钮 ----
    private final class NavButton extends JButton {
        private final int iconType;
        private boolean active;
        private javax.swing.ImageIcon avatar;

        void setAvatar(javax.swing.ImageIcon avatar) { this.avatar = avatar; repaint(); }

        NavButton(int iconType, String tooltip) {
            this.iconType = iconType;
            setToolTipText(tooltip);
            setText("");
            putClientProperty("glass.skip", Boolean.TRUE);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setPreferredSize(new Dimension(56, 56));
            setMaximumSize(new Dimension(56, 56));
            setAlignmentX(Component.CENTER_ALIGNMENT);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            // 悬停/按下只重绘自己会留下旧像素，连带让整条导航一起重绘
            getModel().addChangeListener(event -> {
                java.awt.Container parent = getParent();
                if (parent != null) parent.repaint();
            });
        }

        void setActive(boolean active) { this.active = active; repaint(); }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int width = getWidth(), height = getHeight(), size = 24;
            float scale = UiKit.pressScale(this);
            if (scale < 0.999f) {
                g2.translate(width / 2.0, height / 2.0);
                g2.scale(scale, scale);
                g2.translate(-width / 2.0, -height / 2.0);
            }
            java.awt.geom.RoundRectangle2D hit = new java.awt.geom.RoundRectangle2D.Float(2, 2, width - 4, height - 4, 16, 16);
            if (active || getModel().isRollover()) {
                g2.setColor(new Color(255, 255, 255, active ? 54 : 26));
                g2.fill(hit);
            }
            if (avatar != null) {
                int box = 28;
                g2.setClip(new java.awt.geom.RoundRectangle2D.Float((width - box) / 2f + 1, (height - box) / 2f + 1, box - 2, box - 2, 10, 10));
                g2.drawImage(avatar.getImage(), (width - box) / 2 + 1, (height - box) / 2 + 1, box - 2, box - 2, null);
                g2.setClip(null);
                g2.setColor(active ? Color.WHITE : new Color(255, 255, 255, 200));
                g2.setStroke(new BasicStroke(1.2f));
                g2.drawRoundRect((width - box) / 2 + 1, (height - box) / 2 + 1, box - 2, box - 2, 10, 10);
            } else {
                LauncherIcon.paint(g2, iconType, (width - size) / 2.0, (height - size) / 2.0, size,
                    active ? Color.WHITE : new Color(255, 255, 255, 210));
            }
            UiKit.paintRipple(g2, this, hit);
            g2.dispose();
        }
    }

    /** 胶囊标签（已加载 / 未安装）。 */
    private static final class PillLabel extends JLabel {
        PillLabel(String text) {
            super(text);
            setOpaque(false);
            setForeground(Color.WHITE);
            setFont(UiKit.font(Font.BOLD, 12));
            setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
            setIcon(new LauncherIcon(LauncherIcon.CHECK, 12, Color.WHITE));
            setIconTextGap(6);
            setBackground(UiKit.ACCENT);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getBackground() == null ? UiKit.ACCENT : getBackground());
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), getHeight(), getHeight());
            g2.dispose();
            super.paintComponent(graphics);
        }
    }

    /** 线性图标（24 网格上描边绘制，不依赖 emoji 字体）。 */
    static final class LauncherIcon implements Icon {
        static final int HOME = 0, VERSION = 1, ACCOUNT = 2, MODS = 3, GEAR = 4,
            SEARCH = 5, DOWNLOAD = 6, CUBE = 7, REFRESH = 8, CHECK = 9, DISC = 10, LOG = 11, SERVER = 12, NEWS = 13;

        private final int type, size;
        private final Color color;

        LauncherIcon(int type, int size, Color color) { this.type = type; this.size = size; this.color = color; }

        @Override public int getIconWidth() { return size; }
        @Override public int getIconHeight() { return size; }

        @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            paint(g2, type, x, y, size, color);
            g2.dispose();
        }

        static void paint(Graphics2D g2, int type, double x, double y, double size, Color color) {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g2.translate(x, y);
            g2.scale(size / 24.0, size / 24.0);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(type == CHECK ? 2.6f : 2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            switch (type) {
                case HOME: {
                    g2.drawPolyline(new int[]{3, 12, 21}, new int[]{11, 4, 11}, 3);
                    g2.drawRoundRect(5, 11, 14, 10, 3, 3);
                    g2.drawLine(12, 16, 12, 21);
                    break;
                }
                case VERSION: {
                    g2.drawRoundRect(7, 3, 14, 8, 3, 3);
                    g2.drawRoundRect(3, 8, 14, 12, 3, 3);
                    g2.drawLine(7, 12, 15, 12);
                    break;
                }
                case ACCOUNT: {
                    g2.drawOval(8, 3, 8, 8);
                    g2.drawArc(4, 14, 16, 12, 0, 180);
                    break;
                }
                case MODS: {
                    g2.drawRoundRect(3, 3, 8, 8, 2, 2);
                    g2.drawRoundRect(13, 3, 8, 8, 2, 2);
                    g2.drawRoundRect(3, 13, 8, 8, 2, 2);
                    g2.fillRoundRect(13, 13, 8, 8, 2, 2);
                    break;
                }
                case GEAR: {
                    g2.drawLine(3, 6, 21, 6);   g2.fillOval(7, 3, 6, 6);
                    g2.drawLine(3, 12, 21, 12); g2.fillOval(13, 9, 6, 6);
                    g2.drawLine(3, 18, 21, 18); g2.fillOval(5, 15, 6, 6);
                    break;
                }
                case SEARCH: {
                    g2.drawOval(4, 4, 12, 12);
                    g2.drawLine(15, 15, 21, 21);
                    break;
                }
                case DOWNLOAD: {
                    g2.drawLine(12, 3, 12, 14);
                    g2.drawPolyline(new int[]{7, 12, 17}, new int[]{10, 15, 10}, 3);
                    g2.drawRoundRect(3, 17, 18, 4, 2, 2);
                    break;
                }
                case CUBE: {
                    g2.drawPolygon(new int[]{12, 21, 12, 3}, new int[]{3, 8, 13, 8}, 4);
                    g2.drawLine(3, 8, 3, 17);
                    g2.drawLine(21, 8, 21, 17);
                    g2.drawLine(12, 13, 12, 21);
                    g2.drawLine(3, 17, 12, 21);
                    g2.drawLine(21, 17, 12, 21);
                    break;
                }
                case REFRESH: {
                    g2.drawArc(3, 3, 18, 18, 70, 290);
                    g2.drawPolyline(new int[]{15, 21, 18}, new int[]{3, 4, 10}, 3);
                    break;
                }
                case CHECK: {
                    g2.drawPolyline(new int[]{4, 10, 20}, new int[]{12, 18, 6}, 3);
                    break;
                }
                case LOG: {
                    g2.drawRoundRect(4, 3, 16, 18, 3, 3);
                    g2.drawLine(8, 9, 16, 9);
                    g2.drawLine(8, 13, 16, 13);
                    g2.drawLine(8, 17, 13, 17);
                    break;
                }
                case DISC: {
                    g2.drawOval(6, 6, 12, 12);
                    g2.fillOval(10, 10, 4, 4);
                    break;
                }
                case SERVER: {
                    g2.drawRoundRect(3, 3, 18, 7, 2, 2);
                    g2.drawRoundRect(3, 14, 18, 7, 2, 2);
                    g2.fillOval(6, 6, 3, 3);
                    g2.fillOval(6, 17, 3, 3);
                    g2.drawLine(13, 6, 18, 6);
                    g2.drawLine(13, 17, 18, 17);
                    break;
                }
                case NEWS: {
                    // 报纸：左页一条大标题 + 右侧两行小字
                    g2.drawRoundRect(3, 5, 18, 14, 3, 3);
                    g2.drawLine(6, 9, 12, 9);
                    g2.drawLine(6, 12, 12, 12);
                    g2.drawLine(6, 15, 10, 15);
                    g2.drawLine(14, 9, 18, 9);
                    g2.drawLine(14, 12, 18, 12);
                    g2.drawLine(14, 15, 18, 15);
                    break;
                }
                default: break;
            }
        }
    }

    private void refreshLauncherBackground() {
        String selection = config.getProperty("launcherBackground", "none");
        backgroundImage = null;
        if (!"none".equalsIgnoreCase(selection)) {
            File imageDir = LauncherAPI.getLauncherImageDirectory();
            boolean custom = selection.startsWith("abs:");
            File selected = custom ? new File(selection.substring(4))
                : ("random".equalsIgnoreCase(selection) ? chooseRandomBackground(imageDir) : new File(imageDir, selection));
            if (selected != null && selected.isFile() && (custom || selected.getParentFile().equals(imageDir))) {
                try { backgroundImage = ImageIO.read(selected); }
                catch (IOException ex) { logError("无法读取启动器背景图片: " + ex.getMessage()); }
            }
        }
        baseBackdrop = null;
        bannerGrass = null;
        if (rootPanel != null) rootPanel.repaint();
    }

    private File chooseRandomBackground(File imageDir) {
        File[] images = imageDir.listFiles((dir, name) -> name.matches("(?i).+\\.(png|jpg|jpeg|gif|bmp)"));
        if (images == null || images.length == 0) return null;
        return images[java.util.concurrent.ThreadLocalRandom.current().nextInt(images.length)];
    }

    public void scanVersions() {
        String cur = (String) versionCombo.getSelectedItem(); versionCombo.removeAllItems();
        File d = new File(LauncherAPI.getMinecraftDir(config), "versions");
        if (d.exists() && d.isDirectory()) {
            File[] fs = d.listFiles();
            if (fs != null) { Arrays.sort(fs, MinimalLauncher::compareVersionIds); for (File f : fs) if (f.isDirectory() && new File(f, f.getName()+".json").exists()) versionCombo.addItem(f.getName()); }
        }
        if (versionCombo.getItemCount() == 0) versionCombo.addItem("1.21.1"); 
        else if (cur != null) for (int i=0; i<versionCombo.getItemCount(); i++) if (versionCombo.getItemAt(i).equals(cur)) { versionCombo.setSelectedIndex(i); break; }
        updateFooter();
        updateVersionRail();
    }

    public boolean isEnglish() { return "en".equalsIgnoreCase(config.getProperty("language", "zh")); }

    /** 左下角小字：本地版本数量与当前 Java。 */
    private void updateFooter() {
        if (footerLabel == null) return;
        int count = versionCombo.getItemCount();
        String javaPath = LauncherAPI.getGameJava(config);
        // 在非 Windows 上跑 Windows 版配置时，路径里的反斜杠不是分隔符，先统一再做截取
        if (javaPath.indexOf('/') < 0 && javaPath.indexOf('\\') >= 0) javaPath = javaPath.replace('\\', '/');
        File javaFile = new File(javaPath);
        String javaName = javaFile.getName();
        File parent = javaFile.getParentFile();
        String lower = javaName.toLowerCase(Locale.ROOT);
        if (parent != null && ("java".equals(lower) || "javaw".equals(lower) || "java.exe".equals(lower) || "javaw.exe".equals(lower))) {
            File home = parent.getParentFile();
            if (home != null) javaName = home.getName();
        }
        footerLabel.setText(isEnglish()
            ? count + " versions · Java " + javaName
            : "本地 " + count + " 个版本 · Java " + javaName);
        footerLabel.setToolTipText(javaPath);
    }

    /** 按版本号语义排序：新的在前，避免 1.9 被字典序排到 1.21 之后。 */
    private static int compareVersionIds(File left, File right) {
        int byNumbers = compareVersionText(right.getName(), left.getName());
        return byNumbers != 0 ? byNumbers : left.getName().compareToIgnoreCase(right.getName());
    }

    private static int compareVersionText(String left, String right) {
        List<Integer> a = versionNumbers(left), b = versionNumbers(right);
        for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
            int av = i < a.size() ? a.get(i) : 0;
            int bv = i < b.size() ? b.get(i) : 0;
            if (av != bv) return Integer.compare(av, bv);
        }
        return 0;
    }

    private static List<Integer> versionNumbers(String text) {
        List<Integer> numbers = new ArrayList<>();
        Matcher matcher = Pattern.compile("\\d+").matcher(text == null ? "" : text);
        while (matcher.find()) {
            try { numbers.add(Integer.parseInt(matcher.group())); } catch (NumberFormatException ex) { break; }
        }
        return numbers;
    }

    private void openGameSettings() {
        showView("tools");
        if (toolTabs != null) {
            for (int i = 0; i < toolTabs.getTabCount(); i++) {
                if (toolTabs.getTitleAt(i).contains("Game Settings") || toolTabs.getTitleAt(i).contains("游戏内设置")) {
                    toolTabs.setSelectedIndex(i); break;
                }
            }
        }
    }

    private void openVersionSettings() {
        showView("tools");
        if (toolTabs != null) {
            for (int i = 0; i < toolTabs.getTabCount(); i++) {
                if (toolTabs.getTitleAt(i).contains("Version Settings") || toolTabs.getTitleAt(i).contains("版本设置")) {
                    toolTabs.setSelectedIndex(i); break;
                }
            }
        }
    }

    private void openGameFolderPanel() {
        showView("tools");
        if (toolTabs != null) {
            for (int i = 0; i < toolTabs.getTabCount(); i++) {
                if (toolTabs.getTitleAt(i).contains("Game Folder") || toolTabs.getTitleAt(i).contains("游戏目录")) {
                    toolTabs.setSelectedIndex(i); break;
                }
            }
        }
    }

    private void onServerClicked() {
        String v = (String) versionCombo.getSelectedItem();
        if (v == null) return;
        boolean english = isEnglish();
        int choice = JOptionPane.showConfirmDialog(this,
            english ? "Start a server for Minecraft " + v + "?" : "确定启动 Minecraft " + v + " 的服务器吗？",
            english ? "Start Server" : "启动服务器", JOptionPane.YES_NO_OPTION);
        if (choice != JOptionPane.YES_OPTION) return;
        // 首次启动服务器时 eula.txt 由启动器写成 eula=false，服务端会立刻退出；
        // 这里先询问用户是否同意 EULA，避免"点了就闪退"的误会。
        try {
            File serverDir = new File(LauncherAPI.getMinecraftDir(config), "servers/" + LauncherAPI.getBaseMinecraftVersionId(v, config));
            File eula = new File(serverDir, "eula.txt");
            if (eula.isFile() && Files.readString(eula.toPath(), StandardCharsets.UTF_8).toLowerCase(Locale.ROOT).contains("eula=false")) {
                int agree = JOptionPane.showConfirmDialog(this,
                    english ? "Starting the server requires accepting the Minecraft EULA (https://aka.ms/MinecraftEULA).\nAgree and continue?"
                        : "启动服务器需要同意 Minecraft EULA（https://aka.ms/MinecraftEULA）。\n是否同意并继续？",
                    "Minecraft EULA", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                if (agree != JOptionPane.YES_OPTION) return;
                Files.createDirectories(serverDir.toPath());
                Files.writeString(eula.toPath(), "eula=true\n", StandardCharsets.UTF_8);
            }
        } catch (Exception ex) {
            logError("[Server] 读取 EULA 状态失败: " + ex.getMessage());
        }
        launchButton.setEnabled(false);
        DownloadProgressDialog progress = new DownloadProgressDialog(this, english ? "Starting Minecraft Server" : "启动 Minecraft 服务器");
        progress.show();
        new Thread(() -> {
            try {
                Properties versionConfig = LauncherAPI.getVersionConfig(v, config);
                Process p = LauncherAPI.launchServer(v, versionConfig, new LauncherAPI.Logger() {
                    @Override
                    public void log(String msg) { logInfo(msg); }
                    @Override
                    public void logError(String msg) { MinimalLauncher.this.logError(msg); }
                }, progress.listener());
                progress.complete(english ? "Server process started." : "服务器进程已启动。");
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line; while ((line = r.readLine()) != null) logGame("[Server] " + line);
                }
            } catch (Exception ex) {
                progress.fail((english ? "Server start failed: " : "服务器启动失败: ") + ex.getMessage());
                logError("[Server] " + ex.getMessage());
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, ex.getMessage(),
                    english ? "Server start failed" : "服务器启动失败", JOptionPane.ERROR_MESSAGE));
            }
            finally { SwingUtilities.invokeLater(() -> launchButton.setEnabled(true)); }
        }).start();
    }

    /** 启动按钮的“启动中”状态：转圈 + 文案切换，结束/失败时复位。 */
    private void setLaunching(boolean launching, boolean english) {
        if (launchSpinner != null) { launchSpinner.stop(); launchSpinner = null; }
        launchButton.setIcon(null);
        if (launching) {
            launchSpinner = new UiKit.SpinnerIcon(launchButton, 16, Color.WHITE);
            launchButton.setIcon(launchSpinner);
            launchButton.setIconTextGap(8);
            launchButton.setHorizontalTextPosition(SwingConstants.RIGHT);
            launchButton.setText(english ? "Launching..." : "启动中...");
        } else {
            launchButton.setText(english ? "Launch game" : "启动游戏");
        }
    }

    private void applyConfigToUI() {
        usernameField.setText(config.getProperty("username", "Xiaolizi6767")); memoryField.setText(config.getProperty("maxMemory", "2G"));
        String v = config.getProperty("versionId", "1.21.1"); 
        for (int i=0; i<versionCombo.getItemCount(); i++) if (versionCombo.getItemAt(i).equals(v)) { versionCombo.setSelectedIndex(i); break; }
        clearLog(); logInfo("=========================================================="); logInfo("                 Xiaolizi's Launcher (API)                "); logInfo("==========================================================");
        logInfo("  操作系统 : " + System.getProperty("os.name")); logInfo("  游戏目录 : " + LauncherAPI.getMinecraftDir(config).getAbsolutePath()); logInfo("==========================================================");
        logNormal("  提示: 左侧图标切换主页 / 版本 / 模组，右上角卡片可直接启动。"); logNormal("");
        updateBanner();
        updateFooter();
        updateVersionRail();
        updateAccountButton(null);
    }

    /** 启动前确认本机有满足版本要求的 Java；缺失时引导一键下载。 */
    /** 社区页「进入」：把服务器地址带进本次启动，回到主页直接启动。 */
    private void quickJoinServer(String address) {
        config.setProperty("launch.quickServer", address);
        showView("home");
        setActiveNav(homeNavBtn);
        logInfo("[社区] 一键进入 " + address + "，启动后会自动连接。");
        onLaunchClicked();
    }

    private void openScreenshotsFolder() {
        File dir = new File(LauncherAPI.getMinecraftDir(config), "screenshots");
        if (!dir.isDirectory()) dir.mkdirs();
        try {
            if (Desktop.isDesktopSupported()) Desktop.getDesktop().open(dir);
        } catch (Exception ex) {
            logError("无法打开截图目录: " + ex.getMessage());
        }
    }

    private boolean ensureJavaForLaunch(String versionId) {
        int required = requiredJava(versionId);
        String configured = config.getProperty("javaPath", "").trim();
        String compatible = JavaRuntime.findCompatible(required, configured);
        if (compatible != null) {
            if (configured.isEmpty()) config.setProperty("javaPath", compatible);
            return true;
        }
        boolean english = isEnglish();
        String current = configured.isEmpty()
            ? (english ? "none found" : "未检测到")
            : (english ? "Java " + JavaRuntime.majorVersion(configured) + " at " + configured : "当前 " + configured + " (Java " + JavaRuntime.majorVersion(configured) + ")");
        int choice = JOptionPane.showConfirmDialog(this,
            english
                ? "This version needs Java " + required + " or newer (" + current + ").\nDownload official OpenJDK " + required + " from the Huawei Cloud mirror now? (~20-30s)"
                : "这个版本需要 Java " + required + " 或更高（现在：" + current + "）。\n要现在用华为云镜像下载官方 OpenJDK " + required + " 吗？（约 20~30 秒）",
            english ? "Java required" : "缺少 Java 运行环境",
            JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            statusLabel.setText(english ? "Java " + required + " is required to launch" : "需要 Java " + required + " 才能启动");
            return false;
        }
        DownloadManager.submit((english ? "Install Java " : "安装 Java ") + required,
            "OpenJDK " + required + " · 华为云镜像", JavaRuntime.managedRoot(), "java", task -> {
                String exe = JavaRuntime.install(required, new JavaRuntime.Sink() {
                    public void progress(long done, long total, String detail) { task.progress(done, total, detail); }
                    public boolean cancelled() { return task.isCancelRequested(); }
                });
                config.setProperty("javaPath", exe);
                LauncherAPI.saveConfig(config);
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText((english ? "Java ready, launching..." : "Java 已就绪，正在启动…"));
                    onLaunchClicked();
                });
            });
        statusLabel.setText(english
            ? "Downloading Java " + required + ", it will launch automatically"
            : "正在下载 Java " + required + "，完成后自动启动");
        return false;
    }

    private int requiredJava(String versionId) {
        File mcDir = LauncherAPI.getMinecraftDir(config);
        Properties versionConfig = LauncherAPI.getVersionConfig(versionId, config);
        String base = versionId;
        try { base = LauncherAPI.getBaseMinecraftVersionId(versionId, versionConfig); } catch (Exception ignored) {}
        File own = new File(mcDir, "versions/" + versionId + "/" + versionId + ".json");
        File baseJson = new File(mcDir, "versions/" + base + "/" + base + ".json");
        for (File file : new File[]{own, baseJson}) {
            if (file.isFile()) {
                int required = JavaRuntime.requiredForFile(file);
                if (required > 8) return required;
            }
        }
        return 17;
    }

    private void onLaunchClicked() {
        AuthlibAccountManager.Session session = accountSession;
        String v = (String) versionCombo.getSelectedItem();
        String u = session == null ? usernameField.getText().trim() : session.username;
        String m = memoryField.getText().trim();
        if (v == null || v.isEmpty() || u.isEmpty() || m.isEmpty()) return;
        if (!ensureJavaForLaunch(v)) return;
        config.setProperty("versionId", v); config.setProperty("username", u); config.setProperty("maxMemory", m); LauncherAPI.saveConfig(config);
        Properties versionConfig = LauncherAPI.getVersionConfig(v, config);
        String effectiveMemory = versionConfig.getProperty("maxMemory", m);
        boolean english = isEnglish();
        launchButton.setEnabled(false); statusLabel.setText(english ? "Preparing..." : "准备启动..."); clearLog();
        setLaunching(true, english);
        SwingUtilities.invokeLater(() -> { progressBar.setIndeterminate(true); progressBar.setString(english ? "Preparing" : "准备中"); progressBar.setVisible(true); });

        // 启动前的依赖补齐也接到界面进度上，避免"点了没反应"的假死观感
        LauncherAPI.ProgressListener prepareProgress = (percent, detail) -> SwingUtilities.invokeLater(() -> {
            progressBar.setIndeterminate(percent < 0);
            if (percent >= 0) progressBar.setValue(Math.max(0, Math.min(100, percent)));
            String text = detail == null || detail.isEmpty() ? (english ? "Preparing" : "准备中") : detail;
            progressBar.setString(text);
            statusLabel.setText(text);
        });

        new Thread(() -> {
            StringBuilder processOutput = new StringBuilder();
            AuthlibAccountManager.Session launchSession = session;
            try {
                if (launchSession == null) {
                    String skinPath = config.getProperty("offlineSkin.path", "").trim();
                    String capePath = config.getProperty("offlineCape.path", "").trim();
                    if (skinPath.isEmpty() && !config.getProperty("offlineSkin.default", "").isBlank()) {
                        File defaultSkin = OfflineSkinManager.exportDefaultSkin(LauncherAPI.getMinecraftDir(config),
                            v, config.getProperty("offlineSkin.default", "Steve"),
                            "slim".equalsIgnoreCase(config.getProperty("offlineSkin.model", "classic")));
                        skinPath = defaultSkin.getAbsolutePath();
                    }
                    if (!skinPath.isEmpty() || !capePath.isEmpty()) {
                        launchSession = AuthlibAccountManager.createOfflineSession(u,
                            skinPath.isEmpty() ? null : new File(skinPath),
                            capePath.isEmpty() ? null : new File(capePath),
                            config.getProperty("offlineSkin.model", "classic"));
                        LauncherActivityLog.info("[账户] 已为离线玩家启动本地皮肤/披风认证服务。");
                    }
                }
                long launchStartedAt = System.currentTimeMillis();
                String loader = LauncherAPI.getLoaderForVersion(v, versionConfig);
                String baseVersion = LauncherAPI.getBaseMinecraftVersionId(v, versionConfig);
                logInfo("[启动器] 准备启动 Minecraft " + v + "，加载器：" + loader
                    + "，基础版本：" + baseVersion + "，Java：" + LauncherAPI.getGameJava(versionConfig));
                Process p = LauncherAPI.launchGame(v, u, effectiveMemory, versionConfig, new LauncherAPI.Logger() {
                    @Override
                    public void log(String msg) { logInfo(msg); }
                    @Override
                    public void logError(String msg) { MinimalLauncher.this.logError(msg); }
                }, launchSession);
                runningGameProcess = p;
                PlayStats.recordLaunch();
                long playStartedAt = System.currentTimeMillis();
                boolean runningEnglish = isEnglish();
                SwingUtilities.invokeLater(() -> {
                    progressBar.setIndeterminate(false); progressBar.setValue(100); progressBar.setVisible(false);
                    statusLabel.setText(runningEnglish ? "Game running" : "游戏运行中");
                    if (launchSpinner != null) { launchSpinner.stop(); launchSpinner = null; }
                    launchButton.setIcon(null);
                    launchButton.setText(runningEnglish ? "Game running" : "游戏运行中");
                });
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line; while ((line = r.readLine()) != null) {
                        appendBounded(processOutput, line + System.lineSeparator(), 750_000);
                        if (line.contains("ERROR") || line.contains("Exception")) logError("[游戏] " + line); else logGame("[游戏] " + line);
                    }
                }
                int ex = p.waitFor();
                PlayStats.recordSession(v, System.currentTimeMillis() - playStartedAt);
                File gameDir = LauncherAPI.getGameDirectory(config, v);
                String logBundle = buildGameLogBundle(gameDir, processOutput.toString(), launchStartedAt);
                File exportedLog = null;
                if (Boolean.parseBoolean(config.getProperty("exportGameLogs", "false"))) {
                    try {
                        exportedLog = exportGameLogs(v, ex, logBundle, gameDir);
                        logInfo("[启动器] 游戏日志已导出: " + exportedLog.getAbsolutePath());
                    } catch (IOException ioException) {
                        logError("[启动器] 游戏日志导出失败: " + ioException.getMessage());
                    }
                }
                if (ex == 0) {
                    logInfo("[启动器] 游戏正常退出。");
                } else {
                    String diagnosis = analyzeGameCrash(ex, logBundle);
                    logError("[启动器] 游戏异常退出，代码: " + ex);
                    logError(diagnosis.replace('\n', ' '));
                    File finalExportedLog = exportedLog;
                    SwingUtilities.invokeLater(() -> showCrashDiagnosis(diagnosis, finalExportedLog));
                }
                SwingUtilities.invokeLater(() -> statusLabel.setText("游戏已结束"));
            } catch (Exception ex) {
                logError("[启动器] 启动失败: " + ex.getMessage());
                for (StackTraceElement frame : ex.getStackTrace()) logError("    at " + frame);
                if (launchSession != null && launchSession.localProfileServer != null) launchSession.localProfileServer.close();
                SwingUtilities.invokeLater(() -> { statusLabel.setText("启动失败"); JOptionPane.showMessageDialog(this, "启动失败:\n" + ex.getMessage(), "错误", JOptionPane.ERROR_MESSAGE); });
            } finally {
                runningGameProcess = null;
                SwingUtilities.invokeLater(() -> {
                    progressBar.setVisible(false);
                    launchButton.setEnabled(true);
                    setLaunching(false, isEnglish());
                });
                if (exitWhenGameEnds) System.exit(0);
            }
        }).start();
    }

    private void onWindowClosing() {
        Process running = runningGameProcess;
        if (running != null && running.isAlive()) {
            boolean english = isEnglish();
            int choice = JOptionPane.showConfirmDialog(this,
                english ? "Minecraft is still running. Closing the launcher only hides this window: the game keeps running, but its log will no longer be shown here.\n\nClose anyway?"
                    : "游戏仍在运行。关闭启动器只是隐藏窗口：游戏会继续运行，但这里不再显示游戏日志。\n\n仍要关闭吗？",
                english ? "Game still running" : "游戏仍在运行", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (choice != JOptionPane.YES_OPTION) return;
            exitWhenGameEnds = true;
            setVisible(false);
            return;
        }
        dispose();
        System.exit(0);
    }

    private void appendBounded(StringBuilder target, String text, int limit) {
        target.append(text);
        if (target.length() > limit) target.delete(0, target.length() - limit);
    }

    private String buildGameLogBundle(File gameDir, String processOutput, long launchStartedAt) {
        StringBuilder bundle = new StringBuilder("=== Launcher-captured game output ===\n").append(processOutput);
        File latestLog = new File(gameDir, "logs/latest.log");
        if (latestLog.lastModified() >= launchStartedAt) appendLogFile(bundle, latestLog, "Minecraft latest.log", 1_000_000);
        File crashDir = new File(gameDir, "crash-reports");
        File[] reports = crashDir.listFiles((dir, name) -> name.endsWith(".txt"));
        if (reports != null && reports.length > 0) {
            Arrays.sort(reports, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            if (reports[0].lastModified() >= launchStartedAt) {
                appendLogFile(bundle, reports[0], "Newest crash report: " + reports[0].getName(), 1_000_000);
            }
        }
        return bundle.toString();
    }

    private void appendLogFile(StringBuilder bundle, File file, String title, int maxBytes) {
        if (!file.isFile()) return;
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            long start = Math.max(0, input.length() - maxBytes);
            input.seek(start);
            byte[] content = new byte[(int) (input.length() - start)];
            input.readFully(content);
            bundle.append("\n=== ").append(title);
            if (start > 0) bundle.append(" (tail)");
            bundle.append(" ===\n").append(new String(content, StandardCharsets.UTF_8)).append('\n');
        } catch (IOException ex) {
            logError("[启动器] 无法读取日志文件 " + file.getAbsolutePath() + ": " + ex.getMessage());
        }
    }

    private File exportGameLogs(String version, int exitCode, String logBundle, File gameDir) throws IOException {
        File exportDir = new File(gameDir, "launcher-logs");
        Files.createDirectories(exportDir.toPath());
        String timestamp = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        File output = new File(exportDir, "game-" + version.replaceAll("[^A-Za-z0-9._-]", "_") + "-" + timestamp + ".log");
        String header = "Version: " + version + System.lineSeparator()
            + "Exit code: " + exitCode + System.lineSeparator()
            + "Time: " + java.time.LocalDateTime.now() + System.lineSeparator() + System.lineSeparator();
        Files.writeString(output.toPath(), header + logBundle, StandardCharsets.UTF_8);
        return output;
    }

    private String analyzeGameCrash(int exitCode, String logs) {
        String text = logs.toLowerCase(java.util.Locale.ROOT);
        String cause;
        String advice;
        if (text.contains("outofmemoryerror") || text.contains("java heap space") || text.contains("could not reserve enough space")) {
            cause = "可能原因：Java 内存不足。";
            advice = "建议：在启动器中适当增加最大内存，并确保电脑仍有足够可用内存；不要分配超过物理内存的容量。";
        } else if (text.contains("unsupportedclassversionerror")) {
            cause = "可能原因：当前 Java 版本与 Minecraft 或模组不兼容。";
            advice = "建议：根据游戏版本选择兼容的 Java；较新的 Minecraft 通常需要较新的 Java。";
        } else if (text.contains("modloadingexception") || text.contains("mod loading has failed")
                || text.contains("mixin apply failed") || text.contains("nosuchmethoderror")
                || text.contains("noclassdeffounderror") || text.contains("classnotfoundexception")) {
            cause = "可能原因：模组、模组加载器或其依赖版本不兼容。";
            advice = "建议：确认模组适配当前 Minecraft 版本和加载器，检查缺少的依赖，并尝试移除最近添加或更新的模组。";
        } else if (text.contains("exception_access_violation") || text.contains("hs_err_pid")
                || text.contains("sigsegv") || text.contains("opengl") || text.contains("glfw error")) {
            cause = "可能原因：显卡驱动、图形环境或本地库异常。";
            advice = "建议：更新显卡驱动，移除可能冲突的图形优化模组；若使用独立显卡，确认 Java 使用了正确的显卡。";
        } else if (text.contains("could not find or load main class") || text.contains("no such file")
                || text.contains("file not found") || text.contains("failed to download")) {
            cause = "可能原因：游戏文件、依赖库或启动配置缺失。";
            advice = "建议：检查网络连接，并在工具面板重新下载对应版本或修复加载器安装。";
        } else {
            cause = "暂时无法从日志中确定具体原因（退出代码 " + exitCode + "）。";
            advice = "建议：检查下方日志线索，确认 Java、游戏版本和模组兼容；也可将导出的日志提供给他人协助排查。";
        }
        String evidence = findCrashEvidence(logs);
        return cause + "\n" + advice + (evidence.isEmpty() ? "" : "\n\n日志线索：\n" + evidence);
    }

    private String findCrashEvidence(String logs) {
        StringBuilder evidence = new StringBuilder();
        for (String line : logs.split("\\R")) {
            String lower = line.toLowerCase(java.util.Locale.ROOT);
            if (lower.contains("caused by:") || lower.contains("exception") || lower.contains("error")
                    || lower.contains("failed") || lower.contains("crash")) {
                if (evidence.length() > 0) evidence.append('\n');
            String trimmed = line.trim();
            evidence.append(trimmed.length() > 300 ? trimmed.substring(0, 300) + "..." : trimmed);
            if (evidence.length() >= 700) break;
            }
        }
        return evidence.toString();
    }

    private void showCrashDiagnosis(String diagnosis, File exportedLog) {
        String message = diagnosis;
        if (exportedLog != null) message += "\n\n日志已导出到：\n" + exportedLog.getAbsolutePath();
        JOptionPane.showMessageDialog(this, message, isEnglish() ? "Crash analysis" : "崩溃分析", JOptionPane.WARNING_MESSAGE);
    }

    public void logInfo(String m) { ap(m, styleInfo); }
    public void logError(String m) { ap(m, styleError); }
    public void logNormal(String m) { ap(m, styleNormal); }
    public void logGame(String m) { ap(m, styleGame); }

    // === LauncherPlugin compatibility API ===
    public String httpGet(String url) throws Exception { return LauncherAPI.httpGet(url); }
    public void downloadFileWithProgress(String url, File outFile) { LauncherAPI.downloadFileWithProgress(url, outFile, null); }
    public void log(String message) { logInfo(message); }
    public void setStatus(String status) { SwingUtilities.invokeLater(() -> statusLabel.setText(status)); }
    public String getSelectedVersion() { return (String) versionCombo.getSelectedItem(); }
    public File getMinecraftDir() { return LauncherAPI.getMinecraftDir(config); }
    public String getGameJava() { return LauncherAPI.getGameJava(config); }

    public void clearLog() {
        synchronized (pendingLog) { pendingLog.clear(); }
        SwingUtilities.invokeLater(() -> { try { logDoc.remove(0, logDoc.getLength()); } catch (Exception ignored) {} });
    }
    private static final int MAX_LOG_CHARS = 400_000;
    private final java.util.List<Object[]> pendingLog = new java.util.ArrayList<>();
    private javax.swing.Timer logFlushTimer;

    /**
     * 日志先攒进队列，再每 180ms 一次性插进文档。
     *
     * <p>以前每行都 {@code invokeLater} + {@code setCaretPosition}，而 setCaretPosition 会强制
     * 整篇文本重新排版（O(总字符数)），启动时几百行日志直接把 EDT 占满：启动动画 3 秒才走 3%、
     * 鼠标悬停要等好久才有反应，看起来就是"界面卡住、动画不播"。</p>
     */
    private void ap(String m, SimpleAttributeSet s) {
        synchronized (pendingLog) {
            pendingLog.add(new Object[]{m, s});
            if (pendingLog.size() > 4000) pendingLog.remove(0);
        }
        if (logFlushTimer == null) {
            logFlushTimer = new javax.swing.Timer(180, e -> flushLogQueue());
            logFlushTimer.setRepeats(true);
            logFlushTimer.start();
        }
    }

    private void flushLogQueue() {
        java.util.List<Object[]> batch;
        synchronized (pendingLog) {
            if (pendingLog.isEmpty()) return;
            batch = new java.util.ArrayList<>(pendingLog);
            pendingLog.clear();
        }
        try {
            if (logDoc.getLength() > MAX_LOG_CHARS) logDoc.remove(0, logDoc.getLength() - MAX_LOG_CHARS + 100_000);
            StringBuilder run = new StringBuilder();
            SimpleAttributeSet runStyle = null;
            for (Object[] entry : batch) {
                SimpleAttributeSet style = (SimpleAttributeSet) entry[1];
                if (runStyle != null && runStyle != style) {
                    logDoc.insertString(logDoc.getLength(), run.toString(), runStyle);
                    run.setLength(0);
                }
                runStyle = style;
                run.append((String) entry[0]).append('\n');
            }
            if (runStyle != null) logDoc.insertString(logDoc.getLength(), run.toString(), runStyle);
            // 只有日志页真的在显示时才同步光标，隐藏时不必排版
            if (logPane.isShowing()) logPane.setCaretPosition(logDoc.getLength());
        } catch (Exception ignored) {}
    }

    public interface LauncherPlugin {
        String getName();
        String getVersion();
        void init(MinimalLauncher launcher);
        JButton getButton();
        String httpGet(String url) throws Exception;
        void downloadFileWithProgress(String url, File outFile);
        void log(String message);
        void logError(String message);
        void setStatus(String status);
        String getSelectedVersion();
        File getMinecraftDir();
        String getGameJava();
    }
}







