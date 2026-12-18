package net.neoforged.fml;

import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

import java.util.function.Supplier;

/**
 * 兼容层：NeoForge 的模组容器。
 *
 * <p>真实类由加载器创建，这里只保留模组构造器会用到的几个方法，
 * 让「注册配置 / 注册配置界面」这两个调用不至于崩掉。
 */
public final class ModContainer {

    public void registerConfig(ModConfig.Type type, IConfigSpec spec) {
    }

    public void registerConfig(ModConfig.Type type, IConfigSpec spec, String fileName) {
    }

    public <T extends IExtensionPoint> void registerExtensionPoint(Class<T> type, T extension) {
    }

    public <T extends IExtensionPoint> void registerExtensionPoint(Class<T> type, Supplier<T> supplier) {
    }
}
