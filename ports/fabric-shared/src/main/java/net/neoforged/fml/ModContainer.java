package net.neoforged.fml;

public final class ModContainer {
    public void registerConfig(Object type, Object spec) {
        // 配置由 CompanionClientConfig 的内存实现接管。
    }

    public <T> void registerExtensionPoint(Class<T> type, T extension) {
        // Fabric 侧不使用 NeoForge 的配置界面扩展点。
    }
}
