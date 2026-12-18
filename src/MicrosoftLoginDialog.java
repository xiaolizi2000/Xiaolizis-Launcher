import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Properties;
import java.util.function.Consumer;

/**
 * 正版登录窗口：内嵌 WebView2 打开微软官方授权页，捕获重定向里的 code，
 * 再走 Xbox Live → XSTS → Minecraft Services 换取正版会话。
 */
final class MicrosoftLoginDialog extends JDialog {

    private final Properties config;
    private final boolean english;
    private final Consumer<MicrosoftAuth.Result> onSuccess;
    private final JLabel status = new JLabel(" ");
    private final ModernBrowserPanel browser;
    private volatile boolean codeHandled;

    MicrosoftLoginDialog(Window owner, boolean english, Properties config, Consumer<MicrosoftAuth.Result> onSuccess) {
        super(owner, english ? "Sign in with Microsoft" : "正版登录（Microsoft）", ModalityType.APPLICATION_MODAL);
        this.config = config;
        this.english = english;
        this.onSuccess = onSuccess;

        JPanel header = new JPanel(new BorderLayout(12, 0));
        header.setBorder(BorderFactory.createEmptyBorder(14, 18, 10, 14));
        header.setBackground(Color.WHITE);
        JLabel title = new JLabel(english ? "Sign in with your Microsoft account" : "使用微软账号登录（正版）");
        title.setFont(UiKit.font(Font.BOLD, 16));
        title.setForeground(UiKit.TEXT);
        header.add(title, BorderLayout.WEST);

        JButton close = new JButton(english ? "Cancel" : "取消");
        close.putClientProperty("glass.skip", Boolean.TRUE);
        close.addActionListener(e -> dispose());
        header.add(close, BorderLayout.EAST);

        browser = new ModernBrowserPanel(english);
        browser.setLocationHook(this::onLocation);

        status.setFont(UiKit.font(Font.PLAIN, 12));
        status.setForeground(UiKit.MUTED);
        status.setBorder(BorderFactory.createEmptyBorder(8, 18, 10, 18));
        status.setText(english ? "Loading Microsoft sign-in page..." : "正在加载微软登录页…");

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Color.WHITE);
        root.add(header, BorderLayout.NORTH);
        root.add(browser, BorderLayout.CENTER);
        root.add(status, BorderLayout.SOUTH);

        setContentPane(root);
        setSize(980, 740);
        setMinimumSize(new Dimension(760, 560));
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent event) { browser.close(); }
        });
    }

    void start() {
        String clientId = clientId();
        SwingUtilities.invokeLater(() -> browser.navigate(MicrosoftAuth.authorizeUrl(clientId)));
        setVisible(true);
    }

    private String clientId() {
        String clientId = config.getProperty("msa.clientId", MicrosoftAuth.DEFAULT_CLIENT_ID).trim();
        return clientId.isEmpty() ? MicrosoftAuth.DEFAULT_CLIENT_ID : clientId;
    }

    private void onLocation(String location) {
        if (codeHandled || location == null) return;
        if (location.contains("oauth20_desktop.srf")) {
            String code = MicrosoftAuth.extractCode(location);
            if (code == null) {
                if (location.contains("error=")) {
                    status.setText((english ? "Authorization failed: " : "授权失败：") + location);
                }
                return;
            }
            codeHandled = true;
            status.setText(english ? "Exchanging token..." : "正在换取正版令牌…");
            new Thread(() -> {
                try {
                    MicrosoftAuth.Result result = MicrosoftAuth.loginWithCode(code, clientId(), text ->
                        SwingUtilities.invokeLater(() -> status.setText(text)));
                    saveRefreshToken(result);
                    SwingUtilities.invokeLater(() -> {
                        status.setText((english ? "Signed in as " : "登录成功：") + result.username);
                        if (onSuccess != null) onSuccess.accept(result);
                        dispose();
                    });
                } catch (Exception ex) {
                    codeHandled = false;
                    SwingUtilities.invokeLater(() ->
                        status.setText((english ? "Login failed: " : "登录失败：") + ex.getMessage()));
                }
            }, "msa-login").start();
        } else if (location.contains("oauth20_desktop") || location.startsWith("https://login.live.com/oauth20_desktop.srf")) {
            status.setText(english ? "Waiting for authorization..." : "等待授权结果…");
        }
    }

    private void saveRefreshToken(MicrosoftAuth.Result result) {
        try {
            if (result.refreshToken != null) config.setProperty("msa.refreshToken", result.refreshToken);
            config.setProperty("msa.username", result.username);
            config.setProperty("msa.uuid", result.uuid);
            LauncherAPI.saveConfig(config);
        } catch (Exception ignored) {}
    }

    /** 下载正版皮肤并裁出头部贴图，作为头像。 */
    static ImageIcon fetchHead(String skinUrl, int size) {
        if (skinUrl == null || skinUrl.isEmpty()) return null;
        try {
            java.net.HttpURLConnection connection =
                (java.net.HttpURLConnection) new java.net.URL(
                    skinUrl + (skinUrl.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis()).openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(10000);
            BufferedImage skin = javax.imageio.ImageIO.read(connection.getInputStream());
            if (skin == null || skin.getWidth() < 16) return null;
            BufferedImage head = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = head.createGraphics();
            g.drawImage(skin.getSubimage(8, 8, 8, 8), 0, 0, null);
            g.dispose();
            BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = scaled.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.drawImage(head, 0, 0, size, size, null);
            g2.dispose();
            return new ImageIcon(scaled);
        } catch (Exception ex) {
            return null;
        }
    }
}
