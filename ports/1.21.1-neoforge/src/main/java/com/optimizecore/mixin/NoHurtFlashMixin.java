package com.optimizecore.mixin;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 受伤不再"闪一下"：掐掉实体受伤时的红白 overlay。
 *
 * <p>1.21.1 的 {@code LivingEntityRenderer.getOverlayCoords(LivingEntity, float)}
 * 直接按实体受伤状态返回 RED_OVERLAY_V，导致附魔光、护甲、手持物一起泛红。
 * 这里保留 whiteOverlayProgress（苦力怕膨胀时的白闪），只把红色维度固定成 false。</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class NoHurtFlashMixin {

    @Inject(method = "getOverlayCoords", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void optimizecore$noHurtOverlay(LivingEntity entity, float whiteOverlayProgress,
                                                  CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(OverlayTexture.pack(OverlayTexture.u(whiteOverlayProgress), false));
    }
}

