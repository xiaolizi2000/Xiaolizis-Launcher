package net.neoforged.neoforge.client.gui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModContainer;

/**
 * 仅用于让原构造方法引用能编译；Fabric 侧的真实配置界面由 CompanionSettingsScreen 承担。
 */
public final class ConfigurationScreen extends Screen implements IConfigScreenFactory {
    public ConfigurationScreen(ModContainer container, Screen parent) {
        super(Component.literal("Xiaolizi's Practical Mod"));
    }

    @Override
    protected void init() {
        super.init();
    }

    @Override
    public Screen createScreen(ModContainer container, Screen parent) {
        return new ConfigurationScreen(container, parent);
    }
}
