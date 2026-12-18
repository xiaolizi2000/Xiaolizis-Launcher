package net.neoforged.bus.api;

import java.util.function.Consumer;

/**
 * 兼容层：保留 NeoForge 的监听器注册写法。
 * 真实的事件转发由 FabricEventBridge 负责。
 */
public interface IEventBus {
    <T> void addListener(Consumer<T> consumer);

    <T> void addListener(Class<T> eventType, Consumer<T> consumer);

    <T> void post(T event);
}
