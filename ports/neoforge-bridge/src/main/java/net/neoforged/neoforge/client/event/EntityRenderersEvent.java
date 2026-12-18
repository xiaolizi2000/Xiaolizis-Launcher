package net.neoforged.neoforge.client.event;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.PlayerModelType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 兼容层：对应 NeoForge 的两个客户端渲染器事件。
 *
 * <p>{@link RegisterRenderers} 收集实体渲染器注册，由桥接层统一交给 Fabric 的注册表；
 * {@link AddLayers} 由 {@code EntityRenderersMixin} 在原版创建玩家渲染器之后带回真实实例。
 */
public final class EntityRenderersEvent {

    private EntityRenderersEvent() {
    }

    /** 登记实体 → 渲染器。 */
    public static final class RegisterRenderers {
        private final List<Entry<?>> entries = new ArrayList<>();

        public <T extends Entity> void registerEntityRenderer(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
            entries.add(new Entry<>(type, provider));
        }

        public List<Entry<?>> entries() {
            return entries;
        }

        public record Entry<T extends Entity>(EntityType<? extends T> type, EntityRendererProvider<T> provider) {
        }
    }

    /** 给玩家渲染器加图层：携带原版刚创建好的两种手臂渲染器。 */
    public static final class AddLayers {
        private final Map<PlayerModelType, AvatarRenderer<?>> renderers;

        public AddLayers(Map<PlayerModelType, ? extends AvatarRenderer<?>> renderers) {
            this.renderers = new LinkedHashMap<>();
            if (renderers != null) {
                renderers.forEach(this.renderers::put);
            }
        }

        public Set<PlayerModelType> getSkins() {
            return this.renderers.keySet();
        }

        @SuppressWarnings("unchecked")
        public AvatarRenderer<AbstractClientPlayer> getPlayerRenderer(PlayerModelType type) {
            AvatarRenderer<?> renderer = this.renderers.get(type);
            return (AvatarRenderer<AbstractClientPlayer>) (AvatarRenderer<?>) renderer;
        }

        public boolean hasRenderers() {
            return !this.renderers.isEmpty();
        }
    }
}

