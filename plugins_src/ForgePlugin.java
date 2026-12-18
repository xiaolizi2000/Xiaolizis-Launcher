import javax.swing.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ForgePlugin implements MinimalLauncher.LauncherPlugin {
    private MinimalLauncher launcher;
    private JButton btn;

    @Override public String getName() { return "Forge 安装器"; }
    @Override public String getVersion() { return "1.0"; }

    @Override
    public void init(MinimalLauncher launcher) {
        this.launcher = launcher;
        btn = new JButton("装Forge");
        btn.putClientProperty("JButton.buttonType", "roundRect");
        btn.addActionListener(e -> installForge());
    }

    @Override public JButton getButton() { return btn; }

    @Override public String httpGet(String urlStr) throws Exception { return launcher.httpGet(urlStr); }
    @Override public void downloadFileWithProgress(String urlStr, File outFile) { launcher.downloadFileWithProgress(urlStr, outFile); }
    @Override public void log(String msg) { launcher.log(msg); }
    @Override public void logError(String msg) { launcher.logError(msg); }
    @Override public void setStatus(String msg) { launcher.setStatus(msg); }
    @Override public String getSelectedVersion() { return launcher.getSelectedVersion(); }
    @Override public File getMinecraftDir() { return launcher.getMinecraftDir(); }
    @Override public String getGameJava() { return launcher.getGameJava(); }

    private void installForge() {
        String mcVer = getSelectedVersion();
        if (mcVer == null || !mcVer.startsWith("1.")) {
            JOptionPane.showMessageDialog(null, "当前选中版本不适合安装 Forge。");
            return;
        }
        
        int choice = JOptionPane.showConfirmDialog(null, "确定要为 " + mcVer + " 安装 Forge 吗？", "安装 Forge", JOptionPane.YES_NO_OPTION);
        if (choice != JOptionPane.YES_OPTION) return;

        launcher.setStatus("获取 Forge 信息...");
        launcher.log("[Forge] 开始获取 Forge 版本: " + mcVer);
        
        new Thread(() -> {
            try {
                // 获取官方 Maven 元数据 XML
                String xml = httpGet("https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml");
                Pattern pattern = Pattern.compile("<version>" + mcVer + "-([0-9\\.]+)</version>");
                Matcher matcher = pattern.matcher(xml);
                
                List<String> matched = new ArrayList<>();
                while (matcher.find()) {
                    matched.add(matcher.group(1));
                }
                
                if (matched.isEmpty()) throw new Exception("找不到对应版本 " + mcVer + " 的 Forge！");
                Collections.sort(matched);
                String forgeVersion = matched.get(matched.size() - 1); // 取最新的
                String fullVer = mcVer + "-" + forgeVersion;
                
                launcher.log("[Forge] 找到最新版本: " + fullVer);
                
                String installerUrl = "https://maven.minecraftforge.net/net/minecraftforge/forge/" + fullVer + "/forge-" + fullVer + "-installer.jar";
                File installerJar = new File(getMinecraftDir(), "forge-installer.jar");
                
                launcher.log("[Forge] 下载 Installer 中...");
                downloadFileWithProgress(installerUrl, installerJar);
                
                launcher.log("[Forge] 开始执行 Installer，请耐心等待...");
                ProcessBuilder pb = new ProcessBuilder(getGameJava(), "-jar", installerJar.getAbsolutePath(), "--installClient", getMinecraftDir().getAbsolutePath());
                pb.directory(getMinecraftDir());
                pb.redirectErrorStream(true);
                Process p = pb.start();
                
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.contains("ERROR")) launcher.logError("[Forge] " + line);
                        else launcher.log("[Forge] " + line);
                    }
                }
                int exit = p.waitFor();
                
                if (exit == 0) {
                    launcher.log("[Forge] 安装成功！");
                    SwingUtilities.invokeLater(() -> {
                        launcher.setStatus("就绪");
                        JOptionPane.showMessageDialog(null, "Forge 安装成功！请重启启动器以扫描新版本。");
                    });
                } else {
                    launcher.logError("[Forge] 安装失败，代码: " + exit);
                    launcher.setStatus("就绪");
                }
                installerJar.delete();
                
            } catch (Exception ex) {
                launcher.logError("[Forge] 出错: " + ex.getMessage());
                launcher.setStatus("安装失败");
            }
        }).start();
    }
}