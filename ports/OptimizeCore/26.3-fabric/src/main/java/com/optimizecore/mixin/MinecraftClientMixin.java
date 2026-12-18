package com.optimizecore.mixin;

import com.optimizecore.client.ParticleBudget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端 tick 入口：每个客户端 tick 重置粒子预算。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void optimizecore$clientTick(CallbackInfo ci) {
        ParticleBudget.resetForTick();
    }
}
