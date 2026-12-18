package com.xiaolizi.companion.fabric;

import com.xiaolizi.companion.XiaoliziCompanion;
import net.fabricmc.api.ClientModInitializer;
import net.neoforged.bus.api.SimpleEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Fabric 26.3 入口。
 * 先复用原模组的构造逻辑，再逐步把事件接到 Fabric API。
 */
public final class XiaoliziCompanionFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SimpleEventBus bus = NeoForge.EVENT_BUS;
        ModContainer container = new ModContainer();
        new XiaoliziCompanion(bus, container);
        FabricEventBridge.register(bus);
    }
}
