package com.optimizecore;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OptimizeCore 主入口（Fabric）。
 *
 * 只依赖 Fabric Loader，不强制依赖 Fabric API：
 * 服务端与客户端 tick 由 Mixin 注入，避免不同 Fabric API 版本的兼容问题。
 */
public final class OptimizeCore implements ModInitializer {

    public static final String MOD_ID = "optimizecore";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        OptimizeConfig.load();
        LOGGER.info("OptimizeCore 初始化完成（MC 26.3 / Fabric）");
    }
}
