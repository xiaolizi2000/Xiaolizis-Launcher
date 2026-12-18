package com.xiaolizi.bridge;

import net.fabricmc.api.ClientModInitializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SimpleEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Fabric 侧的启动入口。
 *
 * <p>它不是模组本体的移植版，而是一层「运行库」：把 NeoForge 版 jar 里那句
 * {@code @Mod public XiaoliziCompanion(IEventBus, ModContainer)} 手工执行一遍，
 * 再用 {@link BridgeEvents} 把 Fabric 的每个回调喂成 NeoForge 事件。
 */
public final class NeoForgeBridge implements ClientModInitializer {

    /** 被桥接的 NeoForge 版主类。 */
    private static final String TARGET = "com.xiaolizi.companion.XiaoliziCompanion";

    /** 保住实例引用，避免被回收。 */
    private static Object target;

    @Override
    public void onInitializeClient() {
        SimpleEventBus bus = (SimpleEventBus) NeoForge.EVENT_BUS;
        startTarget(bus);
        BridgeEvents.register(bus);
    }

    private static void startTarget(SimpleEventBus bus) {
        try {
            Class<?> cls = Class.forName(TARGET);
            target = cls.getConstructor(IEventBus.class, ModContainer.class)
                    .newInstance(bus, new ModContainer());
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IllegalStateException(
                    "[xl-bridge] 没能启动 " + TARGET + "：NeoForge 版 jar 必须作为嵌套 jar 打进本模组，且类名不能变", e);
        }
    }
}
