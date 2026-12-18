package com.optimizecore.mixin;

import com.optimizecore.server.ServerTicker;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 服务端 tick 入口。26.3 的 MinecraftServer#tickServer(BooleanSupplier) 在每 tick 末尾调用。
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

    @Inject(method = "tickServer", at = @At("TAIL"))
    private void optimizecore$serverTick(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        ServerTicker.tick((MinecraftServer) (Object) this);
    }
}
