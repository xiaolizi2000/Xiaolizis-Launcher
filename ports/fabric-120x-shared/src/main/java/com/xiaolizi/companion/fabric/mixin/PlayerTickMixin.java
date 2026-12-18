package com.xiaolizi.companion.fabric.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class PlayerTickMixin {
    @Inject(method = "method_5773", at = @At("TAIL"), require = 0, remap = false)
    private void xiaolizi$afterTick(CallbackInfo ci) {
        if (!((Object) this instanceof Player player)) return;
        if (!player.level().isClientSide()) {
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(player));
        }
    }
}
