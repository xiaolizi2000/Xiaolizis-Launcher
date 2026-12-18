import com.google.gson.*;
import javax.swing.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class NeoForgePlugin implements MinimalLauncher.LauncherPlugin {

    private MinimalLauncher launcher;
    private JButton btn;

    @Override public String getName() { return "NeoForge 安装器"; }
    @Override public String getVersion() { return "1.0"; }

    @Override
    public void init(MinimalLauncher launcher) {
        this.launcher = launcher;
        btn = new JButton("装NeoForge");
        btn.putClientProperty("JButton.buttonType", "roundRect");
        btn.addActionListener(e -> showDialog());
    }

    @Override
    public JButton getButton() {
        return btn;
    }

    // === 补全接口要求的 API 代理方法 ===
    @Override public String httpGet(String urlStr) throws Exception { return launcher.httpGet(urlStr); }
    @Override public void downloadFileWithProgress(String urlStr, File outFile) { launcher.downloadFileWithProgress(urlStr, outFile); }
    @Override public void log(String msg) { launcher.log(msg); }
    @Override public void logError(String msg) { launcher.logError(msg); }
    @Override public void setStatus(String msg) { launcher.setStatus(msg); }
    @Override public String getSelectedVersion() { return launcher.getSelectedVersion(); }
    @Override public File getMinecraftDir() { return launcher.getMinecraftDir(); }
    @Override public String getGameJava() { return launcher.getGameJava(); }

    private void showDialog() {
        String mcVer = launcher.getSelectedVersion();
        if (mcVer == null || !mcVer.startsWith("1.")) {
            JOptionPane.showMessageDialog(null, "当前选中版本不适合安装 NeoForge。");
            return;
        }
        int choice = JOptionPane.showConfirmDialog(null,
                "确定要为 " + mcVer + " 安装 NeoForge 吗？\n启动器会自动下载并静默运行官方 Installer。",
                "安装 NeoForge", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION) {
            installNeoForge(mcVer);
        }
    }

    private void installNeoForge(String mcVer) {
        launcher.setStatus("获取 NeoForge 信息...");
        launcher.log("[NeoForge] 开始获取 NeoForge 版本: " + mcVer);
        
        new Thread(() -> {
            try {
                // 获取 NeoForge 官方 Maven 版本列表
                String json = launcher.httpGet("https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge");
                JsonArray versions = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("versions");
                
                // NeoForge 1.20.4 版本号类似 20.4.xxx, 1.21.1 类似 21.1.xxx
                String matchPrefix = mcVer.substring(2); 
                
                List<String> matched = new ArrayList<>();
                for (JsonElement e : versions) {
                    String v = e.getAsString();
                    if (v.startsWith(matchPrefix + ".")) {
                        matched.add(v);
                    }
                }
                
                if (matched.isEmpty()) throw new Exception("找不到对应版本 " + mcVer + " 的 NeoForge！");
                Collections.sort(matched);
                String targetVersion = matched.get(matched.size() - 1); // 取最新
                
                launcher.log("[NeoForge] 找到最新版本: " + targetVersion);
                
                // 下载 Installer
                String installerUrl = "https://maven.neoforged.net/releases/net/neoforged/neoforge/" + targetVersion + "/neoforge-" + targetVersion + "-installer.jar";
                File installerJar = new File(launcher.getMinecraftDir(), "neoforge-installer.jar");
                
                launcher.log("[NeoForge] 下载 Installer 中...");
                launcher.downloadFileWithProgress(installerUrl, installerJar);
                
                // 运行 Installer
                launcher.log("[NeoForge] 开始执行 Installer，请耐心等待...");
                ProcessBuilder pb = new ProcessBuilder(launcher.getGameJava(), "-jar", installerJar.getAbsolutePath(), "--installClient", launcher.getMinecraftDir().getAbsolutePath());
                pb.directory(launcher.getMinecraftDir());
                pb.redirectErrorStream(true);
                Process p = pb.start();
                
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        if (line.contains("ERROR")) launcher.logError("[NeoForge] " + line);
                        else launcher.log("[NeoForge] " + line);
                    }
                }
                int exit = p.waitFor();
                
                if (exit == 0) {
                    launcher.log("[NeoForge] 安装成功！");
                    SwingUtilities.invokeLater(() -> {
                        launcher.setStatus("就绪");
                        JOptionPane.showMessageDialog(null, "NeoForge 安装成功！请重新启动启动器以扫描新版本。");
                    });
                } else {
                    launcher.logError("[NeoForge] 安装失败，代码: " + exit);
                    launcher.setStatus("就绪");
                }
                
                // 清理 installer
                installerJar.delete();
                
            } catch (Exception ex) {
                launcher.logError("[NeoForge] 出错: " + ex.getMessage());
                launcher.setStatus("安装失败");
            }
        }).start();
    }
}