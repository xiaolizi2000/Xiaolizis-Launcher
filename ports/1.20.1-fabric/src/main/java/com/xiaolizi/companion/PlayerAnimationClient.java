package com.xiaolizi.companion;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.world.entity.EntityType;

/**
 * 1.20.1 的渲染接线：给玩家模型挂眨眼层，给遗体实体注册渲染器。
 *
 * <p>用的是 Fabric 的老接口 {@code LivingEntityFeatureRendererRegistrationCallback}：
 * 它在原版给每个实体建渲染器的时候回调一次，正好能把自定义层塞进去，
 * 不用 mixin、不用反射。</p>
 */
public final class PlayerAnimationClient {

    private PlayerAnimationClient() {
    }

    public static void register() {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
            if (entityType != EntityType.PLAYER) return;
            if (!(renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer playerRenderer)) return;
            try {
                helper.register(new BlinkLayer(playerRenderer));
                System.out.println("[xl-blink] 眨眼层已挂载: " + playerRenderer.getModel().getClass().getSimpleName());
            } catch (Throwable t) {
                System.out.println("[xl-blink] 挂眨眼层失败: " + t);
            }
        });

        if (CorpseSystem.CORPSE != null) {
            EntityRendererRegistry.register(CorpseSystem.CORPSE, CorpseRenderer::new);
            System.out.println("[xl-corpse] 遗体渲染器已注册");
        }
    }

    private static boolean tintsDone;

    /** 物品注册发生在 init 之后，染色必须等第一帧，否则查不到物品。 */
    public static void tickTints() {
        if (tintsDone) return;
        tintsDone = true;
        registerItemTints();
    }

    /** 水瓶/补水药水都套原版药水瓶模型，液体颜色按各自配方上色。 */
    private static void registerItemTints() {
        try {
            tint("river_water_bottle", 0xA8A8A8);
            tint("boiled_water_bottle", 0xEEF5CC);
            tint("hydration_potion", 0x2FA8D8);
            tint("hydration_potion_short", 0x66D9EF);
            tint("hydration_potion_long", 0x0B6FA8);
            System.out.println("[xl-items] 水瓶染色已注册");
        } catch (Throwable t) {
            System.out.println("[xl-items] 水瓶染色注册失败: " + t);
        }
    }

    private static void tint(String path, int rgb) {
        var id = new net.minecraft.resources.ResourceLocation(XiaoliziCompanion.MODID, path);
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id);
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            System.out.println("[xl-items] 找不到物品: " + id);
            return;
        }
        net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry.ITEM.register(
                (stack, index) -> index == 0 ? rgb : -1, item);
    }
}
