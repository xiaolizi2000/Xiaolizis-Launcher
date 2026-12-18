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
 * 方块实体（箱子、熔炉、告示牌、刷怪笼……）的距离剔除。
 *
 * <p>原版对每个加载区块里的方块实体都会走一遍
 * {@code getRenderer → isValid → shouldRender → createRenderState → extractRenderState}，
 * 拿到渲染状态后再提交绘制。26.3 把这条链路拆成了「抽取 / 提交」两段，
 * 抽取点在 {@code BlockEntityRenderDispatcher#tryExtractRenderState}——
 * 它本来就会在拿不到渲染器、类型不匹配、可见性判定失败时返回 {@code null}，
 * 调用方对 {@code null} 有完整处理，所以在这里提前返回 {@code null} 是安全的，
 * 省掉的是每帧每方块实体的状态对象和整段抽取逻辑。</p>
 *
 * <p>只对「不在屏幕上也要画」的渲染器（信标光柱、末地传送门这类
 * {@code shouldRenderOffScreen()} 为真）放行，避免把远处的光柱剔掉。</p>
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityCullMixin {

    @Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
    private void optimizecore$cullDistantBlockEntities(
            BlockEntity blockEntity,
            float partialTick,
            ModelFeatureRenderer.CrumblingOverlay crumblingOverlay,
            boolean offScreenAllowed,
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
        // 远处也要画的（信标光柱等）保留，其余直接判为不可见
        BlockEntityRenderer<?, ?> renderer =
                ((BlockEntityRenderDispatcher) (Object) this).getRenderer(blockEntity);
        if (renderer != null && renderer.shouldRenderOffScreen()) {
            return;
        }
        cir.setReturnValue(null);
    }
}
