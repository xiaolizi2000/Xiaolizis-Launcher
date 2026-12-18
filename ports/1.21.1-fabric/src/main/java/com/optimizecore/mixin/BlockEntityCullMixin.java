package com.optimizecore.mixin;

import com.optimizecore.OptimizeConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方块实体距离剔除 —— 1.20.4 / 1.21.1 版。
 *
 * <p>这两个工程的 loom 重映射表里 {@code BlockEntityRenderDispatcher} 的成员映射缺失，
 * 用 mojmap 名 {@code "render"} 写 {@code @Inject} 会在编译期直接报
 * {@code Unable to locate obfuscation mapping}，所以这里改用 intermediary 名
 * {@code method_3555}（该方法在 1.20.4 与 1.21.1 的 intermediary 里编号一致），
 * 并设 {@code remap = false} 跳过重映射。产物在运行时是 intermediary 环境，
 * 因此注入点能对上；行为与 26.x 版本完全一致：超距直接取消，
 * {@code shouldRenderOffScreen()} 为真的（信标光柱等）放行。</p>
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityCullMixin {

    @Inject(method = "method_3555", at = @At("HEAD"), cancellable = true, remap = false)
    private void optimizecore$cullDistantBlockEntities(
            BlockEntity blockEntity,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            CallbackInfo ci) {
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
        @SuppressWarnings("rawtypes")
        BlockEntityRenderer renderer =
                ((BlockEntityRenderDispatcher) (Object) this).getRenderer(blockEntity);
        if (renderer != null && renderer.shouldRenderOffScreen(blockEntity)) {
            return;
        }
        ci.cancel();
    }
}
