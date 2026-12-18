package com.optimizecore.server;

import com.optimizecore.OptimizeConfig;
import net.minecraft.server.MinecraftServer;

/**
 * 服务端 tick 分发器：由 MinecraftServerMixin 在 tickServer 末尾调用。
 */
public final class ServerTicker {

    private static long serverTick;

    private ServerTicker() {
    }

    public static void tick(MinecraftServer server) {
        serverTick++;
        OptimizeConfig.Values cfg = OptimizeConfig.get();

        if (cfg.itemMerge) {
            int interval = Math.max(1, cfg.itemMergeIntervalTicks);
            if (serverTick % interval == 0L) {
                ItemMergeTask.run(server);
            }
        }
    }
}
