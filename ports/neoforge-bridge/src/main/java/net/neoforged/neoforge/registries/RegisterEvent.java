package net.neoforged.neoforge.registries;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

public final class RegisterEvent {
    /** 附件类型没有真实注册表，这里只是把实例留下来，避免被回收。 */
    private static final List<Object> ATTACHMENTS = new CopyOnWriteArrayList<>();

    private final ResourceKey<?> registryKey;

    public RegisterEvent(ResourceKey<?> registryKey) {
        this.registryKey = registryKey;
    }

    public ResourceKey<?> getRegistryKey() {
        return registryKey;
    }

    @SuppressWarnings("unchecked")
    public <T> void register(ResourceKey<? extends Registry<T>> key, Identifier id, Supplier<? extends T> supplier) {
        T value = supplier.get();
        if (key.equals(Registries.ITEM)) {
            Registry.register(BuiltInRegistries.ITEM, id, (Item) value);
        } else if (key.equals(Registries.MOB_EFFECT)) {
            Registry.register(BuiltInRegistries.MOB_EFFECT, id, (MobEffect) value);
        } else if (key.equals(Registries.ENTITY_TYPE)) {
            Registry.register(BuiltInRegistries.ENTITY_TYPE, id, (EntityType<?>) value);
        } else if (key.equals(NeoForgeRegistries.Keys.ATTACHMENT_TYPES) && value != null) {
            ATTACHMENTS.add(value);
        }
    }
}
