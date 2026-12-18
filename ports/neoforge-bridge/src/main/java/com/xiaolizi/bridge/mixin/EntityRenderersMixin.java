package com.xiaolizi.bridge.mixin;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.player.PlayerModelType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * 原版创建玩家渲染器（细手臂 / 粗手臂各一个）之后，把真实实例交给
 * {@link EntityRenderersEvent.AddLayers}，模组就能往上面挂眨眼之类的图层。
 *
 * <p>对应 NeoForge 的 {@code EntityRenderersEvent.AddLayers}。
 */
@Mixin(EntityRenderers.class)
public abstract class EntityRenderersMixin {

    @Inject(method = "createAvatarRenderers", at = @At("RETURN"))
    private static void xiaolizi$addLayers(
            EntityRendererProvider.Context context,
            CallbackInfoReturnable<Map<PlayerModelType, AvatarRenderer<?>>> cir) {
        Map<PlayerModelType, AvatarRenderer<?>> renderers = cir.getReturnValue();
        if (renderers == null || renderers.isEmpty()) {
            return;
        }
        EntityRenderersEvent.AddLayers event = new EntityRenderersEvent.AddLayers(renderers);
        NeoForge.EVENT_BUS.post(event);
    }
}
