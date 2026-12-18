package com.optimizecore.mixin;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 受伤不再"闪一下"：掐掉实体受伤时的红白 overlay。
 *
 * <p>1.21.11 的 {@code getOverlayCoords} 改成按渲染状态（LivingEntityRenderState）取值，
 * 这里同样只保留白闪维度，把红色维度固定成 false。</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class NoHurtFlashMixin {

    @Inject(method = "method_23622", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void optimizecore$noHurtOverlay(LivingEntityRenderState state, float whiteOverlayProgress,
                                                  CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(OverlayTexture.pack(OverlayTexture.u(whiteOverlayProgress), false));
    }
}
