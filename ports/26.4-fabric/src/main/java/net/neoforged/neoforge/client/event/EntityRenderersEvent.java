package net.neoforged.neoforge.client.event;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.PlayerModelType;

import java.util.List;

/**
 * Fabric 侧的最小兼容层：把 NeoForge 的实体渲染器注册事件直接转发到
 * Fabric 的 EntityRenderers.register。
 */
public abstract class EntityRenderersEvent {

    protected EntityRenderersEvent() {
    }

    public static final class RegisterRenderers extends EntityRenderersEvent {
        public <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
            EntityRendererRegistry.register(type, provider);
        }
    }

    public static final class AddLayers extends EntityRenderersEvent {
        public List<PlayerModelType> getSkins() {
            return List.of(PlayerModelType.values());
        }

        public AvatarRenderer<AbstractClientPlayer> getPlayerRenderer(PlayerModelType type) {
            return null;
        }
    }
}
