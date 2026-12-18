package com.xiaolizi.companion;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 1.21.1 的渲染接线：给玩家模型挂眨眼层，给遗体实体注册渲染器。
 *
 * <p>1.21.1 的皮肤模型还是 {@link PlayerSkin.Model} 枚举（宽/细两个），
 * 每个模型一个 PlayerRenderer，所以两个都要挂。</p>
 */
public final class PlayerAnimationClient {

    private PlayerAnimationClient() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(PlayerAnimationClient::onAddLayers);
        modBus.addListener(PlayerAnimationClient::onRegisterRenderers);
    }

    private static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model model : event.getSkins()) {
            EntityRenderer<? extends AbstractClientPlayer> renderer = event.getSkin(model);
            if (renderer instanceof PlayerRenderer playerRenderer) {
                addBlinkLayer(playerRenderer);
            } else if (renderer instanceof LivingEntityRenderer<?, ?> living) {
                // 理论上走不到；留个兜底，避免某个版本把 PlayerRenderer 换成别的实现时静默失效
                System.out.println("[xl-blink] 未知的玩家渲染器: " + living.getClass().getName());
            }
        }
    }

    /**
     * 1.21.1 的 {@code LivingEntityRenderer#addLayer} 是 protected，这里用反射挂层。
     * 一次性反射，失败只打印不炸游戏。
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addBlinkLayer(PlayerRenderer renderer) {
        try {
            java.lang.reflect.Method addLayer = LivingEntityRenderer.class
                    .getDeclaredMethod("addLayer", net.minecraft.client.renderer.entity.layers.RenderLayer.class);
            addLayer.setAccessible(true);
            addLayer.invoke(renderer, new BlinkLayer(renderer));
            System.out.println("[xl-blink] 眨眼层已挂载: " + renderer.getModel().getClass().getSimpleName());
        } catch (Throwable t) {
            System.out.println("[xl-blink] 挂眨眼层失败: " + t);
        }
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (CorpseSystem.CORPSE != null) {
            event.registerEntityRenderer(CorpseSystem.CORPSE, CorpseRenderer::new);
            System.out.println("[xl-corpse] 遗体渲染器已注册");
        }
    }

    /** 泛型辅助：把任意玩家渲染器当成 PlayerModel 用。 */
    @SuppressWarnings("unused")
    private static boolean isPlayerModel(LivingEntityRenderer<?, ?> renderer) {
        return renderer.getModel() instanceof PlayerModel<?>;
    }
}
