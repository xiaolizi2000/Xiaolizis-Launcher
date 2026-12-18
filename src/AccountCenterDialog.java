import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.ImageIcon;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.JButton;
import javax.swing.filechooser.FileNameExtensionFilter;

public final class AccountCenterDialog extends JDialog {
    private final Properties config;
    private final File minecraftDirectory;
    private final String version;
    private final boolean english;
    private final Consumer<String> offlineSelected;
    private final BiConsumer<AuthlibAccountManager.Session, javax.swing.ImageIcon> externalSelected;
    private final JComboBox<String> defaultSkins = new JComboBox<>();
    private final JComboBox<String> model = new JComboBox<>();
    private final JTextField offlineName = new JTextField(22);
    private final JTextField skinPath = new JTextField();
    private final JTextField capePath = new JTextField();
    private final JLabel accountStatus = new JLabel(" ");
    private final JLabel skinStatus = new JLabel(" ");
    private final SkinModelPreview preview = new SkinModelPreview();
    private final Map<String, OfflineSkinManager.DefaultSkin> availableSkins = new LinkedHashMap<>();
    private BufferedImage customSkin;
    private BufferedImage customCape;

    public AccountCenterDialog(Window owner, boolean english, Properties config, File minecraftDirectory,
                               String version, String currentUsername,
                               Consumer<String> offlineSelected,
                               BiConsumer<AuthlibAccountManager.Session, javax.swing.ImageIcon> externalSelected) {
        super(owner, english ? "Player profile" : "玩家资料", ModalityType.MODELESS);
        this.english = english;
        this.config = config;
        this.minecraftDirectory = minecraftDirectory;
        this.version = version;
        this.offlineSelected = offlineSelected;
        this.externalSelected = externalSelected;

        javax.swing.JTabbedPane tabs = new javax.swing.JTabbedPane();
        tabs.addTab(english ? "Account" : "账户", createAccountPanel(currentUsername));
        tabs.addTab(english ? "Offline skin & cape" : "离线皮肤与披风", createAppearancePanel());
        setLayout(new BorderLayout());
        add(tabs, BorderLayout.CENTER);
        setPreferredSize(new Dimension(690, 500));
        pack();
        setMinimumSize(new Dimension(650, 450));
        setLocationRelativeTo(owner);
    }

    private JPanel createAccountPanel(String currentUsername) {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.gridwidth = 2;
        c.anchor = GridBagConstraints.LINE_START;
        c.insets = new Insets(6, 6, 14, 6);
        JLabel title = new JLabel(english ? "Choose how to play" : "选择玩家账户类型");
        title.setFont(title.getFont().deriveFont(java.awt.Font.BOLD, 18f));
        panel.add(title, c);

        c.gridy++;
        JButton msaLogin = new ModernButton(english ? "Sign in with Microsoft (official account)" : "正版登录（微软账号）");
        msaLogin.addActionListener(e -> {
            MicrosoftLoginDialog dialog = new MicrosoftLoginDialog(this, english, config, result -> {
                AuthlibAccountManager.Session session =
                    AuthlibAccountManager.createMicrosoftSession(result.username, result.uuid, result.accessToken);
                ImageIcon avatar = MicrosoftLoginDialog.fetchHead(result.skinUrl, 64);
                externalSelected.accept(session, avatar);
                accountStatus.setText((english ? "Signed in as " : "已登录正版账号：") + result.username);
            });
            dialog.start();
        });
        panel.add(msaLogin, c);

        c.gridy++;
        JButton externalLogin = new ModernButton(english ? "Sign in with custom auth server" : "登录自定义外置认证服务器");
        panel.add(externalLogin, c);
        c.gridy++;
        c.insets = new Insets(2, 8, 12, 8);
        c.fill = GridBagConstraints.HORIZONTAL;
        accountStatus.setText(english
            ? "External account sessions are kept in memory and are not saved as passwords or tokens."
            : "外置登录使用兼容 Yggdrasil 的认证服务器；密码和令牌不会保存到配置文件。");
        panel.add(accountStatus, c);

        c.gridy++;
        c.insets = new Insets(12, 6, 6, 6);
        c.fill = GridBagConstraints.NONE;
        JLabel offlineTitle = new JLabel(english ? "Offline user" : "离线用户");
        offlineTitle.setFont(offlineTitle.getFont().deriveFont(java.awt.Font.BOLD, 15f));
        panel.add(offlineTitle, c);
        c.gridy++;
        c.gridwidth = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(4, 6, 6, 6);
        offlineName.setText(currentUsername == null || currentUsername.isBlank() ? "Xiaolizi6767" : currentUsername);
        panel.add(offlineName, c);
        c.gridx = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        JButton useOffline = new ModernButton(english ? "Use offline user" : "使用离线用户");
        panel.add(useOffline, c);
        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 2;
        c.fill = GridBagConstraints.HORIZONTAL;
        accountStatus.setText(english
            ? "The offline name is stored locally. Configure an offline skin or cape in the next tab."
            : "离线用户名保存在本机；可在“离线皮肤与披风”页设置皮肤和披风。");
        panel.add(accountStatus, c);

        externalLogin.addActionListener(event -> {
            AuthlibLoginDialog login = new AuthlibLoginDialog(this, english,
                config.getProperty("authlib.server", ""), config.getProperty("authlib.username", offlineName.getText().trim()),
                (session, avatar) -> {
                    config.setProperty("authlib.server", session.serverUrl);
                    config.setProperty("authlib.username", session.username);
                    LauncherAPI.saveConfig(config);
                    accountStatus.setText((english ? "Signed in as " : "已登录：") + session.username);
                    externalSelected.accept(session, avatar);
                });
            login.setVisible(true);
        });
        useOffline.addActionListener(event -> {
            String username = offlineName.getText().trim();
            if (username.isEmpty()) {
                accountStatus.setText(english ? "Enter an offline player name." : "请输入离线玩家名。");
                return;
            }
            config.setProperty("username", username);
            LauncherAPI.saveConfig(config);
            offlineSelected.accept(username);
            accountStatus.setText((english ? "Selected offline user: " : "已选择离线用户：") + username);
        });
        return panel;
    }

    private JPanel createAppearancePanel() {
        JPanel panel = new JPanel(new BorderLayout(12, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        JPanel controls = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 5, 5, 5);
        c.anchor = GridBagConstraints.LINE_START;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0;
        c.gridy = 0;
        controls.add(new JLabel(english ? "Default Minecraft skin:" : "Minecraft 默认皮肤："), c);
        c.gridx = 1;
        c.weightx = 1;
        defaultSkins.setModel(new DefaultComboBoxModel<>(new String[]{
            "Steve", "Alex", "Noor", "Sunny", "Ari", "Zuri", "Makena", "Kai", "Efe"
        }));
        controls.add(defaultSkins, c);

        c.gridx = 0;
        c.gridy++;
        c.weightx = 0;
        controls.add(new JLabel(english ? "Player model:" : "人物模型："), c);
        c.gridx = 1;
        model.setModel(new DefaultComboBoxModel<>(english
            ? new String[]{"Classic / wide arms", "Slim / narrow arms"}
            : new String[]{"Classic / 粗手臂", "Slim / 细手臂"}));
        controls.add(model, c);

        skinPath.setEditable(false);
        capePath.setEditable(false);
        addFileRow(controls, c, english ? "Custom skin PNG:" : "自定义皮肤 PNG：", skinPath,
            english ? "Choose skin..." : "选择皮肤...", false);
        addFileRow(controls, c, english ? "Cape PNG:" : "披风 PNG：", capePath,
            english ? "Choose cape..." : "选择披风...", true);

        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 3;
        JButton editSkin = new ModernButton(english ? "Edit skin texture and preview in 3D..." : "编辑皮肤展开图并实时预览 3D...");
        controls.add(editSkin, c);
        editSkin.addActionListener(event -> openSkinEditor());

        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 3;
        JLabel help = new JLabel(english
            ? "<html>Offline skin/cape are supplied through a local auth profile when launching. No vanilla client JAR is modified.<br>Drag the preview to rotate. PNG skin: 64x64 or 64x32; cape: 64x32 or 22x17.</html>"
            : "<html>离线皮肤和披风通过启动时的本地认证会话提供，不修改原版 JAR。可拖动预览旋转。<br>皮肤 PNG：64x64 或 64x32；披风 PNG：64x32 或 22x17。</html>");
        controls.add(help, c);
        panel.add(controls, BorderLayout.NORTH);
        preview.setPreferredSize(new Dimension(260, 310));
        panel.add(preview, BorderLayout.CENTER);
        skinStatus.setText(english ? "Loading Minecraft default skins..." : "正在读取 Minecraft 默认皮肤...");
        panel.add(skinStatus, BorderLayout.SOUTH);

        skinPath.setText(config.getProperty("offlineSkin.path", ""));
        capePath.setText(config.getProperty("offlineCape.path", ""));
        model.setSelectedIndex("slim".equalsIgnoreCase(config.getProperty("offlineSkin.model", "classic")) ? 1 : 0);
        String savedDefault = config.getProperty("offlineSkin.default", "Steve");
        defaultSkins.setSelectedItem(savedDefault);
        loadConfiguredTextures();
        defaultSkins.addActionListener(event -> updatePreviewFromSelection());
        model.addActionListener(event -> updatePreviewFromSelection());

        JButton save = new ModernButton(english ? "Save appearance" : "保存皮肤与披风");
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        footer.add(save);
        panel.add(footer, BorderLayout.EAST);
        save.addActionListener(event -> saveAppearance());
        loadDefaultSkinCatalog();
        updatePreviewFromSelection();
        return panel;
    }

    private void openSkinEditor() {
        BufferedImage source = customSkin;
        if (source == null) {
            String name = (String) defaultSkins.getSelectedItem();
            OfflineSkinManager.DefaultSkin selected = name == null ? null
                : availableSkins.get(name.toLowerCase(java.util.Locale.ROOT));
            if (selected != null) source = selected.getTexture(model.getSelectedIndex() == 1);
        }
        if (source == null) {
            source = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
            skinStatus.setText(english
                ? "No skin texture is loaded; editing a blank 64x64 texture."
                : "目前没有可编辑皮肤，将使用空白 64x64 画布。");
        }
        SkinEditorDialog editor = new SkinEditorDialog(this, english, source, customCape,
            model.getSelectedIndex() == 1, savedFile -> {
                try {
                    customSkin = OfflineSkinManager.readSkinImage(savedFile);
                    skinPath.setText(savedFile.getAbsolutePath());
                    updatePreviewFromSelection();
                    skinStatus.setText(english ? "Edited skin loaded and ready to save." : "已载入编辑后的皮肤，保存外观后生效。");
                } catch (IOException ex) {
                    skinStatus.setText((english ? "Could not load edited skin: " : "无法载入编辑后的皮肤：") + ex.getMessage());
                }
            });
        editor.setVisible(true);
    }

    private void addFileRow(JPanel controls, GridBagConstraints constraints, String label,
                            JTextField path, String buttonText, boolean capeFile) {
        constraints.gridx = 0;
        constraints.gridy++;
        constraints.weightx = 0;
        constraints.gridwidth = 1;
        controls.add(new JLabel(label), constraints);
        constraints.gridx = 1;
        constraints.weightx = 1;
        controls.add(path, constraints);
        JButton choose = new ModernButton(buttonText);
        constraints.gridx = 2;
        constraints.weightx = 0;
        controls.add(choose, constraints);
        choose.addActionListener(event -> chooseImage(capeFile));
    }

    private void chooseImage(boolean capeFile) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("PNG image", "png"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File selected = chooser.getSelectedFile();
        try {
            BufferedImage image;
            if (capeFile) {
                image = OfflineSkinManager.readCapeImage(selected);
                capePath.setText(selected.getAbsolutePath());
                customCape = image;
            } else {
                image = OfflineSkinManager.readSkinImage(selected);
                skinPath.setText(selected.getAbsolutePath());
                customSkin = image;
            }
            skinStatus.setText(english ? "Image validated." : "图片格式正确。");
            updatePreviewFromSelection();
        } catch (IOException ex) {
            skinStatus.setText((english ? "Invalid image: " : "图片无效：") + ex.getMessage());
        }
    }

    private void loadConfiguredTextures() {
        try {
            File skinFile = skinPath.getText().isBlank() ? null : new File(skinPath.getText());
            if (skinFile != null && skinFile.isFile()) customSkin = OfflineSkinManager.readSkinImage(skinFile);
            File capeFile = capePath.getText().isBlank() ? null : new File(capePath.getText());
            if (capeFile != null && capeFile.isFile()) customCape = OfflineSkinManager.readCapeImage(capeFile);
        } catch (IOException ex) {
            skinStatus.setText((english ? "Saved appearance could not be loaded: " : "无法读取已保存的皮肤配置：") + ex.getMessage());
        }
    }

    private void loadDefaultSkinCatalog() {
        Thread worker = new Thread(() -> {
            try {
                Map<String, OfflineSkinManager.DefaultSkin> skins =
                    OfflineSkinManager.findDefaultSkins(minecraftDirectory, version);
                javax.swing.SwingUtilities.invokeLater(() -> {
                    availableSkins.clear();
                    availableSkins.putAll(skins);
                    if (skins.isEmpty()) {
                        skinStatus.setText(english
                            ? "No local Minecraft skin textures found. Download the selected game version first."
                            : "未找到本地 Minecraft 默认皮肤纹理，请先下载所选游戏版本。");
                    } else {
                        skinStatus.setText((english ? "Loaded default skins: " : "已载入默认皮肤：")
                            + String.join(", ", skins.keySet()));
                    }
                    updatePreviewFromSelection();
                });
            } catch (IOException ex) {
                javax.swing.SwingUtilities.invokeLater(() ->
                    skinStatus.setText((english ? "Unable to load default skins: " : "读取默认皮肤失败：") + ex.getMessage()));
            }
        }, "launcher-default-skins");
        worker.setDaemon(true);
        worker.start();
    }

    private void updatePreviewFromSelection() {
        String name = ((String) defaultSkins.getSelectedItem());
        OfflineSkinManager.DefaultSkin selectedDefault = name == null ? null : availableSkins.get(name.toLowerCase(java.util.Locale.ROOT));
        BufferedImage selectedSkin = customSkin;
        if (selectedSkin == null && selectedDefault != null) {
            selectedSkin = selectedDefault.getTexture(model.getSelectedIndex() == 1);
        }
        preview.setPreview(selectedSkin, customCape, model.getSelectedIndex() == 1);
    }

    private void saveAppearance() {
        try {
            String skin = skinPath.getText().trim();
            String cape = capePath.getText().trim();
            if (!skin.isEmpty()) OfflineSkinManager.readSkinImage(new File(skin));
            if (!cape.isEmpty()) OfflineSkinManager.readCapeImage(new File(cape));
            config.setProperty("offlineSkin.path", skin);
            config.setProperty("offlineCape.path", cape);
            config.setProperty("offlineSkin.model", model.getSelectedIndex() == 1 ? "slim" : "classic");
            config.setProperty("offlineSkin.default", (String) defaultSkins.getSelectedItem());
            LauncherAPI.saveConfig(config);
            skinStatus.setText(english
                ? "Appearance saved. It will be applied to the selected offline user at next launch."
                : "皮肤与披风已保存；下次启动所选离线用户时应用。");
        } catch (IOException ex) {
            skinStatus.setText((english ? "Unable to save appearance: " : "保存皮肤配置失败：") + ex.getMessage());
        }
    }
}
