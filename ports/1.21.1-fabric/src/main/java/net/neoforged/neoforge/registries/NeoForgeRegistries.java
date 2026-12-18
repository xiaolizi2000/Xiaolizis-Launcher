package net.neoforged.neoforge.registries;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;

public final class NeoForgeRegistries {
    public static final class Keys {
        public static final ResourceKey<Registry<Object>> ATTACHMENT_TYPES =
                ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath("neoforge", "attachment_types"));

        private Keys() {}
    }

    private NeoForgeRegistries() {}
}
