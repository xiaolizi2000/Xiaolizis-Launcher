package com.optimizecore.client;

/**
 * 客户端 tick 由 MinecraftClientMixin 直接调用 ParticleBudget.resetForTick()。
 * 保留此空类是为了让 26.3 Fabric 源码目录与 NeoForge 目录结构一致。
 */
public final class ClientHooks {

    private ClientHooks() {
    }
}
