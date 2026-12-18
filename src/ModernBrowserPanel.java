import java.awt.BorderLayout;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.HierarchyEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.awt.SWT_AWT;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.browser.BrowserFunction;
import org.eclipse.swt.browser.LocationAdapter;
import org.eclipse.swt.browser.LocationEvent;
import org.eclipse.swt.browser.ProgressAdapter;
import org.eclipse.swt.browser.ProgressEvent;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;

public final class ModernBrowserPanel extends JPanel implements AutoCloseable {
    private final JTextField address = new JTextField("https://modrinth.com/mods");
    private final JLabel status = new JLabel(" ");
    private final Canvas browserCanvas = new Canvas();
    private final boolean english;
    private final java.io.File welcomePage;
    private final Timer layoutSyncTimer = new Timer(50, event -> syncBrowserLayout());
    private volatile Display display;
    private volatile Browser browser;
    private volatile BrowserFunction welcomeFunction;
    private volatile Shell shell;
    private volatile Thread browserThread;
    private volatile boolean closed;
    private volatile boolean initialized;
    private volatile boolean firstPageLoaded;
    private volatile String pendingUrl = "https://modrinth.com/mods";
    private final Runnable onWelcomeContinue;
    private Timer navigationTimeout;
    private boolean externalFallbackOpened;
    /** 页面跳转回调：登录流程用来捕获 OAuth 重定向里的 code。 */
    private volatile java.util.function.Consumer<String> locationHook;

    public void setLocationHook(java.util.function.Consumer<String> hook) { this.locationHook = hook; }

    public ModernBrowserPanel(boolean english) {
        this(english, null, null, true);
    }

    public ModernBrowserPanel(boolean english, java.io.File welcomePage, Runnable onWelcomeContinue) {
        this(english, welcomePage, onWelcomeContinue, true);
    }

    /** withChrome=false 时只留网页画布，用于把网页直接嵌进主页/欢迎层。 */
    public ModernBrowserPanel(boolean english, boolean withChrome) {
        this(english, null, null, withChrome);
    }

    public ModernBrowserPanel(boolean english, java.io.File welcomePage, Runnable onWelcomeContinue, boolean withChrome) {
        super(new BorderLayout(8, 8));
        this.english = english;
        this.welcomePage = welcomePage;
        this.onWelcomeContinue = onWelcomeContinue;
        
        // 核心修复 1：给 Canvas 设置纯白底色，防止透明穿透和黑屏闪烁
        browserCanvas.setBackground(Color.WHITE);
        browserCanvas.setPreferredSize(new java.awt.Dimension(720, 440));
        browserCanvas.setMinimumSize(new java.awt.Dimension(320, 220));
        
        layoutSyncTimer.setRepeats(false);
        
        // 监听尺寸变化，触发强制同步
        browserCanvas.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) { scheduleBrowserLayoutSync(); }
            @Override public void componentShown(ComponentEvent event) { scheduleBrowserLayoutSync(); }
            @Override public void componentMoved(ComponentEvent event) { scheduleBrowserLayoutSync(); }
        });
        
        if (welcomePage != null) {
            pendingUrl = welcomePage.toURI().toASCIIString() + "?lang=" + (english ? "en" : "zh");
        }
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));

        JButton back = new ModernButton(english ? "Back" : "后退");
        JButton forward = new ModernButton(english ? "Forward" : "前进");
        JButton refresh = new ModernButton(english ? "Refresh" : "刷新");
        JButton go = new ModernButton(english ? "Go" : "访问");
        JButton external = new ModernButton(english ? "Open externally" : "系统浏览器");
        
        JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        navigation.setOpaque(false);
        navigation.add(back);
        navigation.add(forward);
        navigation.add(refresh);
        
        JPanel toolbar = new FrostedToolbar();
        toolbar.setLayout(new BorderLayout(8, 0));
        toolbar.setBorder(BorderFactory.createEmptyBorder(7, 8, 7, 8));
        toolbar.add(navigation, BorderLayout.WEST);
        toolbar.add(address, BorderLayout.CENTER);
        
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        right.setOpaque(false);
        right.add(go);
        right.add(external);
        toolbar.add(right, BorderLayout.EAST);
        
        add(browserCanvas, BorderLayout.CENTER);
        if (withChrome) {
            add(toolbar, BorderLayout.NORTH);
            add(status, BorderLayout.SOUTH);
        } else {
            setBorder(BorderFactory.createEmptyBorder());
            status.setVisible(false);
        }

        back.addActionListener(event -> execute(browser -> browser.back()));
        forward.addActionListener(event -> execute(browser -> browser.forward()));
        refresh.addActionListener(event -> execute(Browser::refresh));
        go.addActionListener(event -> navigate(address.getText()));
        address.addActionListener(event -> navigate(address.getText()));
        external.addActionListener(event -> openExternal(address.getText()));
        
        if (welcomePage != null) {
            address.setText(english ? "Xiaolizi Launcher · Welcome" : "Xiaolizi Launcher · 欢迎");
        }
        
        // 核心修复 2：当面板重新显示时（例如切换 Tab），延时连发多次同步，确保彻底稳定
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) {
                SwingUtilities.invokeLater(() -> {
                    initializeBrowser();
                    for (int i = 0; i < 5; i++) {
                        new Timer(i * 150, e -> syncBrowserLayout()).start();
                    }
                });
            }
        });
        
        setStatus(english
            ? "Powered by the native system web engine. Linux may require WebKitGTK; Windows may require WebView2 Runtime."
            : "使用系统原生网页引擎。Linux 可能需要 WebKitGTK；Windows 可能需要 WebView2 Runtime。");
    }

    public JTextField getAddressField() { return address; }

    public void navigateCurrentAddress() { navigate(address.getText()); }

    /** 每次页面加载完成后要执行的脚本（用来点掉 cookie 弹层之类）。 */
    private volatile String injectedScript;

    public void setOnLoadScript(String script) { this.injectedScript = script; }

    private void runInjectedScript(Browser target) {
        String script = injectedScript;
        if (script == null || target == null || target.isDisposed()) return;
        // 站点弹层通常是加载完一两秒后才挂上来，隔几拍再点
        for (int delay : new int[]{900, 2200, 3600}) {
            Display current = display;
            if (current == null || current.isDisposed()) return;
            current.timerExec(delay, () -> {
                try {
                    if (!target.isDisposed()) target.evaluate(script);
                } catch (Throwable ignored) {
                }
            });
        }
    }

    public void navigate(String value) {
        String target;
        try {
            target = normalizeUrl(value);
        } catch (IllegalArgumentException ex) {
            setStatus(ex.getMessage());
            return;
        }
        pendingUrl = target;
        firstPageLoaded = false;
        externalFallbackOpened = false;
        startNavigationTimeout();
        address.setText(target);
        initializeBrowser();
        execute(browser -> {
            if (!browser.setUrl(target)) {
                showEngineError(new IllegalStateException("The browser engine rejected the requested URL."));
            }
        });
    }

    private String normalizeUrl(String value) {
        String input = value == null ? "" : value.trim();
        if (input.isEmpty()) throw new IllegalArgumentException("Enter a web address.");
        String candidate = input.contains("://") ? input
            : input.contains(".") && !input.contains(" ") ? "https://" + input
            : "https://www.bing.com/search?q=" + URLEncoder.encode(input, StandardCharsets.UTF_8);
        URI uri;
        try {
            uri = URI.create(candidate);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid web address.");
        }
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("Only HTTP and HTTPS addresses are supported.");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalArgumentException("The web address must include a valid host.");
        }
        return uri.toString();
    }

    private void initializeBrowser() {
        if (closed || initialized || !isShowing() || !browserCanvas.isDisplayable()) return;
        initialized = true;
        browserThread = new Thread(this::runSwtBrowser, "launcher-modern-browser");
        browserThread.setDaemon(true);
        browserThread.start();
    }

    private void scheduleBrowserLayoutSync() {
        if (closed) return;
        if (SwingUtilities.isEventDispatchThread()) {
            layoutSyncTimer.restart();
        } else {
            SwingUtilities.invokeLater(() -> {
                if (!closed) layoutSyncTimer.restart();
            });
        }
    }

    private void syncBrowserLayout() {
        Display currentDisplay = display;
        if (closed || !browserCanvas.isShowing() || currentDisplay == null || currentDisplay.isDisposed()) return;

        int width = browserCanvas.getWidth();
        int height = browserCanvas.getHeight();
        if (width <= 0 || height <= 0) return;

        currentDisplay.asyncExec(() -> {
            Shell currentShell = shell;
            Browser currentBrowser = browser;
            if (closed || currentShell == null || currentShell.isDisposed()
                    || currentBrowser == null || currentBrowser.isDisposed()
                    || !currentShell.isVisible()) return;

            org.eclipse.swt.graphics.Point shellSize = currentShell.getSize();
            org.eclipse.swt.graphics.Point shellLocation = currentShell.getLocation();
            if (shellSize.x != width || shellSize.y != height
                    || shellLocation.x != 0 || shellLocation.y != 0) {
                currentShell.setBounds(0, 0, width, height);
            }
            currentShell.layout(true, true);
            Rectangle clientArea = currentShell.getClientArea();
            if (clientArea.width > 0 && clientArea.height > 0) {
                Rectangle browserBounds = currentBrowser.getBounds();
                if (browserBounds.x != clientArea.x || browserBounds.y != clientArea.y
                        || browserBounds.width != clientArea.width || browserBounds.height != clientArea.height) {
                    currentBrowser.setBounds(clientArea);
                }
            }
        });
    }

    private void runSwtBrowser() {
        Display currentDisplay = null;
        try {
            currentDisplay = new Display();
            display = currentDisplay;
            if (closed) return;
            
            Shell currentShell = SWT_AWT.new_Shell(currentDisplay, browserCanvas);
            shell = currentShell;
            currentShell.setLayout(new FillLayout());
            Browser currentBrowser = new Browser(currentShell, SWT.NONE);
            browser = currentBrowser;
            
            String browserType = currentBrowser.getBrowserType();
            if (System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")
                    && !"edge".equalsIgnoreCase(browserType)) {
                throw new IllegalStateException("SWT selected '" + browserType
                    + "' instead of Edge WebView2. Install Microsoft Edge WebView2 Runtime and restart the launcher.");
            }
            setStatus((english ? "Embedded browser engine: " : "内嵌浏览器内核：") + browserType);
            
            currentBrowser.addLocationListener(new LocationAdapter() {
                @Override public void changed(LocationEvent event) {
                    if (event.top) {
                        SwingUtilities.invokeLater(() -> address.setText(event.location));
                        java.util.function.Consumer<String> hook = locationHook;
                        if (hook != null) hook.accept(event.location);
                    }
                }
            });
            
            currentBrowser.addProgressListener(new ProgressAdapter() {
                @Override public void changed(ProgressEvent event) {
                    if (event.total > 0) setStatus(Math.min(100, event.current * 100 / event.total) + "%");
                }
                @Override public void completed(ProgressEvent event) {
                    firstPageLoaded = true;
                    SwingUtilities.invokeLater(() -> {
                        if (navigationTimeout != null) navigationTimeout.stop();
                    });
                    setStatus(" ");
                    runInjectedScript(currentBrowser);
                }
            });
            
            if (onWelcomeContinue != null) {
                welcomeFunction = new BrowserFunction(currentBrowser, "launcherEnter") {
                    @Override public Object function(Object[] arguments) {
                        SwingUtilities.invokeLater(onWelcomeContinue);
                        return Boolean.TRUE;
                    }
                };
            }
            
            currentShell.open();
            int initialWidth = Math.max(1, browserCanvas.getWidth());
            int initialHeight = Math.max(1, browserCanvas.getHeight());
            currentShell.setBounds(0, 0, initialWidth, initialHeight);
            currentShell.layout(true, true);
            Rectangle initialClientArea = currentShell.getClientArea();
            if (initialClientArea.width > 0 && initialClientArea.height > 0) {
                currentBrowser.setBounds(initialClientArea);
            }
            scheduleBrowserLayoutSync();
            
            if (!currentBrowser.setUrl(pendingUrl)) {
                throw new IllegalStateException("The browser engine rejected the initial URL: " + pendingUrl);
            }
            startNavigationTimeout();
            
            while (!closed && !currentShell.isDisposed()) {
                if (!currentDisplay.readAndDispatch()) currentDisplay.sleep();
            }
            if (!currentShell.isDisposed()) currentShell.dispose();
        } catch (Throwable ex) {
            showEngineError(ex);
        } finally {
            browser = null;
            shell = null;
            display = null;
            if (currentDisplay != null && !currentDisplay.isDisposed()) currentDisplay.dispose();
        }
    }

    private void execute(BrowserAction action) {
        Display currentDisplay = display;
        if (currentDisplay == null || currentDisplay.isDisposed()) {
            setStatus("Browser engine is starting...");
            return;
        }
        currentDisplay.asyncExec(() -> {
            Browser currentBrowser = browser;
            if (!closed && currentBrowser != null && !currentBrowser.isDisposed()) {
                try {
                    action.run(currentBrowser);
                } catch (RuntimeException ex) {
                    setStatus("Navigation failed: " + ex.getMessage());
                }
            }
        });
    }

    private void showEngineError(Throwable error) {
        String detail = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        String operatingSystem = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        LauncherActivityLog.error("[网页] 原生浏览器不可用，操作系统=" + System.getProperty("os.name")
            + "，Java 架构=" + System.getProperty("os.arch") + "，SWT 平台=" + SWT.getPlatform()
            + "，原因=" + detail);
        String runtimeHint = operatingSystem.contains("win")
            ? (english ? "Windows requires the WebView2 Evergreen Runtime and matching Java/SWT architecture. If it is installed, check its installation scope and launcher logs."
                : "Windows 需要 WebView2 Evergreen Runtime，且 Java 与 SWT 架构必须匹配。若已安装，请检查安装范围和启动器日志中的具体错误。")
            : operatingSystem.contains("linux")
                ? (english ? "Linux requires GTK 3 and WebKitGTK development/runtime libraries."
                    : "Linux 需要安装 GTK 3 和 WebKitGTK 运行库。")
                : (english ? "The browser uses the operating system's WebKit engine."
                    : "浏览器使用操作系统自带的 WebKit 内核。");
        setStatus("Unable to start the native browser engine: " + detail);
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            JPanel fallback = new JPanel(new BorderLayout(8, 8));
            fallback.setOpaque(false);
            JLabel message = new JLabel("<html><b>"
                + (english ? "Native browser engine unavailable" : "原生浏览器内核不可用")
                + "</b><br>" + escapeHtml(detail) + "<br>"
                + escapeHtml("Java " + System.getProperty("java.version") + " / "
                    + System.getProperty("os.arch") + " / SWT " + SWT.getPlatform()) + "<br>"
                + escapeHtml(runtimeHint) + "<br>"
                + (english ? "After installing the runtime, restart the launcher."
                    : "安装运行库后请重新启动启动器。") + "</html>");
            JButton open = new ModernButton(english ? "Open in system browser" : "用系统浏览器打开");
            open.addActionListener(event -> openExternal(address.getText()));
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
            actions.setOpaque(false);
            actions.add(open);
            if (operatingSystem.contains("win")) {
                JButton runtime = new ModernButton(english ? "Get WebView2 Runtime" : "获取 WebView2 运行时");
                runtime.addActionListener(event -> {
                    try {
                        if (!java.awt.Desktop.isDesktopSupported()) throw new IllegalStateException("System browser integration is unavailable.");
                        java.awt.Desktop.getDesktop().browse(URI.create("https://developer.microsoft.com/microsoft-edge/webview2/"));
                    } catch (Exception ex) {
                        setStatus("Unable to open WebView2 download page: " + ex.getMessage());
                    }
                });
                actions.add(runtime);
            }
            fallback.add(message, BorderLayout.CENTER);
            fallback.add(actions, BorderLayout.SOUTH);
            remove(browserCanvas);
            add(fallback, BorderLayout.CENTER);
            revalidate();
            repaint();
            if (navigationTimeout != null) navigationTimeout.stop();
            if (welcomePage == null && !externalFallbackOpened) {
                externalFallbackOpened = true;
                openExternal(address.getText());
            }
        });
    }

    private void startNavigationTimeout() {
        SwingUtilities.invokeLater(() -> {
            if (navigationTimeout != null) navigationTimeout.stop();
            navigationTimeout = new Timer(12000, event -> {
                navigationTimeout.stop();
                if (closed || firstPageLoaded) return;
                showEngineError(new IllegalStateException(
                    english ? "The embedded browser did not finish its first page load."
                        : "内嵌浏览器在限定时间内未能完成首次页面加载。"));
            });
            navigationTimeout.setRepeats(false);
            navigationTimeout.start();
        });
    }

    private void openExternal(String value) {
        try {
            if (isWelcomePageAddress(value)) {
                if (!java.awt.Desktop.isDesktopSupported()) throw new IllegalStateException("System browser integration is unavailable.");
                String addressValue = value.trim();
                URI welcomeUri = addressValue.startsWith("file:")
                    ? URI.create(addressValue) : URI.create(pendingUrl);
                java.awt.Desktop.getDesktop().browse(welcomeUri);
                return;
            }
            String target = normalizeUrl(value);
            if (!java.awt.Desktop.isDesktopSupported()) throw new IllegalStateException("System browser integration is unavailable.");
            java.awt.Desktop.getDesktop().browse(URI.create(target));
        } catch (Exception ex) {
            setStatus("Unable to open the system browser: " + ex.getMessage());
        }
    }

    private boolean isWelcomePageAddress(String value) {
        if (welcomePage == null || value == null) return false;
        if (value.equals(english ? "Xiaolizi Launcher · Welcome" : "Xiaolizi Launcher · 欢迎")) return true;
        try {
            URI candidate = URI.create(value.trim());
            return "file".equalsIgnoreCase(candidate.getScheme())
                && candidate.getPath() != null
                && candidate.getPath().equals(welcomePage.toURI().getPath());
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private void setStatus(String message) {
        SwingUtilities.invokeLater(() -> status.setText(message == null || message.isBlank() ? " " : message));
    }

    private String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    @Override public void close() {
        closed = true;
        SwingUtilities.invokeLater(() -> layoutSyncTimer.stop());
        Display currentDisplay = display;
        if (currentDisplay != null && !currentDisplay.isDisposed()) {
            currentDisplay.asyncExec(() -> {
                Shell currentShell = shell;
                if (currentShell != null && !currentShell.isDisposed()) currentShell.dispose();
            });
        }
    }

    private interface BrowserAction {
        void run(Browser browser);
    }

    private static final class FrostedToolbar extends JPanel {
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g2 = (Graphics2D) graphics.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(245, 249, 255, 190));
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
            g2.setColor(new Color(255, 255, 255, 220));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            g2.dispose();
            super.paintComponent(graphics);
        }
    }
}