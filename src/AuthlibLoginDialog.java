import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public final class AuthlibLoginDialog extends JDialog {
    private final JTextField serverField = new JTextField(30);
    private final JTextField usernameField = new JTextField(20);
    private final JPasswordField passwordField = new JPasswordField(20);
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton loginButton;

    public AuthlibLoginDialog(Component owner, boolean english, String savedServer, String savedUsername,
                              BiConsumer<AuthlibAccountManager.Session, javax.swing.ImageIcon> onLogin) {
        super(javax.swing.SwingUtilities.getWindowAncestor(owner),
            english ? "Authlib-injector account" : "Authlib-injector 账户", ModalityType.APPLICATION_MODAL);
        serverField.setText(savedServer == null || savedServer.isBlank()
            ? "https://littleskin.cn/api/yggdrasil" : savedServer);
        usernameField.setText(savedUsername == null ? "" : savedUsername);

        JPanel fields = new JPanel(new GridBagLayout());
        fields.setBorder(BorderFactory.createEmptyBorder(16, 18, 8, 18));
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(5, 5, 5, 5);
        constraints.anchor = GridBagConstraints.LINE_START;
        constraints.gridx = 0;
        constraints.gridy = 0;
        fields.add(new JLabel(english ? "Auth server:" : "认证服务器:"), constraints);
        constraints.gridx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1;
        fields.add(serverField, constraints);
        constraints.gridx = 0;
        constraints.gridy++;
        constraints.fill = GridBagConstraints.NONE;
        constraints.weightx = 0;
        fields.add(new JLabel(english ? "Username / email:" : "用户名 / 邮箱:"), constraints);
        constraints.gridx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1;
        fields.add(usernameField, constraints);
        constraints.gridx = 0;
        constraints.gridy++;
        constraints.fill = GridBagConstraints.NONE;
        constraints.weightx = 0;
        fields.add(new JLabel(english ? "Password:" : "密码:"), constraints);
        constraints.gridx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1;
        fields.add(passwordField, constraints);

        JLabel hint = new JLabel(english
            ? "<html>Use the HTTPS address of a Yggdrasil-compatible auth server.<br>Password and access token are not saved.</html>"
            : "<html>请输入兼容 Yggdrasil 的 HTTPS 认证服务器地址。<br>密码和访问令牌不会保存到配置文件。</html>");
        hint.setBorder(BorderFactory.createEmptyBorder(4, 5, 4, 5));
        JPanel footer = new JPanel(new BorderLayout(8, 8));
        footer.setBorder(BorderFactory.createEmptyBorder(0, 18, 14, 18));
        footer.add(hint, BorderLayout.NORTH);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 5));
        footer.add(statusLabel, BorderLayout.CENTER);

        JButton cancelButton = new ModernButton(english ? "Cancel" : "取消");
        JButton littleskinButton = new ModernButton(english ? "LittleSkin" : "LittleSkin");
        loginButton = new ModernButton(english ? "Sign in" : "登录");
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.add(cancelButton);
        actions.add(littleskinButton);
        actions.add(loginButton);
        footer.add(actions, BorderLayout.SOUTH);

        setLayout(new BorderLayout());
        add(fields, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(loginButton);
        setPreferredSize(new Dimension(560, 250));
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(owner);

        cancelButton.addActionListener(event -> dispose());
        littleskinButton.addActionListener(event -> {
            serverField.setText("https://littleskin.cn/api/yggdrasil");
            statusLabel.setText(english
                ? "LittleSkin auth server selected. Use your LittleSkin account credentials."
                : "已选择 LittleSkin 认证服务器，请使用 LittleSkin 账户名和密码。");
        });
        loginButton.addActionListener(event -> {
            char[] password = passwordField.getPassword();
            if (password.length == 0) {
                statusLabel.setText(english ? "Enter the password." : "请输入密码。");
                return;
            }
            String server = serverField.getText().trim();
            String username = usernameField.getText().trim();
            passwordField.setText("");
            loginButton.setEnabled(false);
            statusLabel.setText(english ? "Connecting to authentication server..." : "正在连接认证服务器...");
            Thread worker = new Thread(() -> {
                try {
                    AuthlibAccountManager.Session session =
                        AuthlibAccountManager.authenticate(server, username, password);
                    javax.swing.ImageIcon avatar = null;
                    try {
                        avatar = AuthlibAccountManager.loadAvatar(session, 24);
                    } catch (Exception avatarError) {
                        System.err.println("Unable to load authenticated player skin: " + avatarError.getMessage());
                    }
                    javax.swing.ImageIcon resultAvatar = avatar;
                    SwingUtilities.invokeLater(() -> {
                        onLogin.accept(session, resultAvatar);
                        dispose();
                    });
                } catch (Exception ex) {
                    LauncherActivityLog.error("[账户] authlib-injector 登录失败：" + ex.getMessage());
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText((english ? "Sign-in failed: " : "登录失败：") + ex.getMessage());
                        loginButton.setEnabled(true);
                    });
                } finally {
                    java.util.Arrays.fill(password, '\0');
                }
            }, "launcher-authlib-login");
            worker.setDaemon(true);
            worker.start();
        });
    }

    public String getServerUrl() {
        return serverField.getText().trim();
    }

    public String getUsername() {
        return usernameField.getText().trim();
    }
}
