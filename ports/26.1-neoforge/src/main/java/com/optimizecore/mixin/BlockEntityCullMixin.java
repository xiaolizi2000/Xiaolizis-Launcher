package com.optimizecore.mixin;

import com.optimizecore.OptimizeConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 方块实体（箱子、熔炉、告示牌、刷怪笼……）的距离剔除 —— 26.1 版。
 *
 * <p>26.1 的 {@code tryExtractRenderState} 只有三个参数（没有 26.2+ 的
 * {@code offScreenAllowed}），其余逻辑与 26.3 版完全一致：
 * 该方法在拿不到渲染器 / 类型不匹配 / 可见性判定失败时本来就返回 {@code null}，
 * 调用方对 {@code null} 有完整处理，所以提前返回是安全的。</p>
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityCullMixin {

    @Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
    private void optimizecore$cullDistantBlockEntities(
            BlockEntity blockEntity,
            float partialTick,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            CallbackInfoReturnable<BlockEntityRenderState> cir) {
        OptimizeConfig.Values cfg = OptimizeConfig.get();
        if (!cfg.blockEntityCull) {
            return;
        }
        double max = cfg.blockEntityCullDistance;
        if (max <= 0.0D) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        Vec3 camera = mc.player.getEyePosition();
        double maxSq = max * max;
        if (blockEntity.getBlockPos().distToCenterSqr(camera.x, camera.y, camera.z) <= maxSq) {
            return;
        }
        BlockEntityRenderer<?, ?> renderer =
                ((BlockEntityRenderDispatcher) (Object) this).getRenderer(blockEntity);
        if (renderer != null && renderer.shouldRenderOffScreen()) {
            return;
        }
        cir.setReturnValue(null);
    }
}
