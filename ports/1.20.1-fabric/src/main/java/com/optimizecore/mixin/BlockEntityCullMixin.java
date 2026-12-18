package com.optimizecore.mixin;

import com.optimizecore.OptimizeConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方块实体距离剔除 —— 1.20.x / 1.21.x 版。
 *
 * <p>旧版没有 26.x 的「抽取 / 提交」两段式，方块实体是直接在
 * {@code BlockEntityRenderDispatcher#render} 里画掉的，所以剔除点就放在这里：
 * 超过设定距离直接 cancel，连 {@code shouldRender} 之外的模型准备和
 * {@code MultiBufferSource} 取 buffer 都省掉。</p>
 *
 * <p>{@code shouldRenderOffScreen()} 为真的渲染器（信标光柱等）放行。</p>
 */
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityCullMixin {

    @Inject(method = "method_3555(Lnet/minecraft/class_2586;FLnet/minecraft/class_4587;Lnet/minecraft/class_4597;)V", at = @At("HEAD"), cancellable = true, remap = false)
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
        BlockEntityRendererRef renderer = BlockEntityRendererRef.of((BlockEntityRenderDispatcher) (Object) this, blockEntity);
        if (renderer != null && renderer.offScreen()) {
            return;
        }
        ci.cancel();
    }

    /** 用反射拿渲染器，避开新旧版本泛型签名差异（拿不到就按普通方块实体剔除）。 */
    private static final class BlockEntityRendererRef {
        private final Object renderer;

        private BlockEntityRendererRef(Object renderer) {
            this.renderer = renderer;
        }

        static BlockEntityRendererRef of(BlockEntityRenderDispatcher dispatcher, BlockEntity be) {
            try {
                Object r = dispatcher.getClass()
                        .getMethod("getRenderer", BlockEntity.class)
                        .invoke(dispatcher, be);
                return r == null ? null : new BlockEntityRendererRef(r);
            } catch (Throwable ignored) {
                return null;
            }
        }

        boolean offScreen() {
            try {
                Object v = renderer.getClass().getMethod("shouldRenderOffScreen").invoke(renderer);
                return v instanceof Boolean b && b;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }
}
