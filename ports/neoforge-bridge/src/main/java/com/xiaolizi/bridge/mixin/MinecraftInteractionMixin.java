package com.xiaolizi.bridge.mixin;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 攻击 / 使用物品被按键触发时，发 {@code InputEvent.InteractionKeyMappingTriggered}。
 * 模组靠它判断「这一下真的打了准心上的怪」，再决定要不要出命中标记。
 */
@Mixin(Minecraft.class)
public abstract class MinecraftInteractionMixin {

    @Inject(method = "startAttack", at = @At("HEAD"))
    private void xiaolizi$startAttack(CallbackInfoReturnable<Boolean> cir) {
        NeoForge.EVENT_BUS.post(new InputEvent.InteractionKeyMappingTriggered(true, false));
    }

    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void xiaolizi$startUseItem(CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new InputEvent.InteractionKeyMappingTriggered(false, true));
    }
}
