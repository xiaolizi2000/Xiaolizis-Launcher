import javax.swing.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class FabricPlugin implements MinimalLauncher.LauncherPlugin {
    private MinimalLauncher launcher;
    private JButton btn;

    @Override public String getName() { return "Fabric 安装器"; }
    @Override public String getVersion() { return "1.0"; }

    @Override
    public void init(MinimalLauncher launcher) {
        this.launcher = launcher;
        btn = new JButton("装Fabric");
        btn.putClientProperty("JButton.buttonType", "roundRect");
        btn.addActionListener(e -> installFabric());
    }

    @Override public JButton getButton() { return btn; }

    // 接口代理
    @Override public String httpGet(String urlStr) throws Exception { return launcher.httpGet(urlStr); }
    @Override public void downloadFileWithProgress(String urlStr, File outFile) { launcher.downloadFileWithProgress(urlStr, outFile); }
    @Override public void log(String msg) { launcher.log(msg); }
    @Override public void logError(String msg) { launcher.logError(msg); }
    @Override public void setStatus(String msg) { launcher.setStatus(msg); }
    @Override public String getSelectedVersion() { return launcher.getSelectedVersion(); }
    @Override public File getMinecraftDir() { return launcher.getMinecraftDir(); }
    @Override public String getGameJava() { return launcher.getGameJava(); }

    private void installFabric() {
        String mcVer = getSelectedVersion();
        if (mcVer == null) return;
        
        launcher.setStatus("获取 Fabric 信息...");
        launcher.log("[Fabric] 开始获取 Fabric 信息: " + mcVer);
        
        new Thread(() -> {
            try {
                String url = "https://meta.fabricmc.net/v2/versions/loader/" + mcVer;
                String jsonStr = httpGet(url);
                com.google.gson.JsonArray arr = com.google.gson.JsonParser.parseString(jsonStr).getAsJsonArray();
                
                if (arr.size() == 0) throw new Exception("该版本暂不支持 Fabric");
                String loaderVersion = arr.get(0).getAsJsonObject().get("loader").getAsJsonObject().get("version").getAsString();
                
                launcher.log("[Fabric] 找到最新 Loader: " + loaderVersion);
                String profileUrl = "https://meta.fabricmc.net/v2/versions/loader/" + mcVer + "/" + loaderVersion + "/profile/json";
                String profileJson = httpGet(profileUrl);
                
                String fabricId = mcVer + "-fabric";
                File fabricDir = new File(getMinecraftDir(), "versions/" + fabricId);
                fabricDir.mkdirs();
                Files.write(new File(fabricDir, fabricId + ".json").toPath(), profileJson.getBytes(StandardCharsets.UTF_8));
                
                launcher.log("[Fabric] 安装成功！");
                SwingUtilities.invokeLater(() -> {
                    launcher.setStatus("就绪");
                    JOptionPane.showMessageDialog(null, "Fabric 安装成功！请重启启动器以刷新版本列表。");
                });
            } catch (Exception ex) {
                launcher.logError("[Fabric] 安装失败: " + ex.getMessage());
                launcher.setStatus("安装失败");
            }
        }).start();
    }
}