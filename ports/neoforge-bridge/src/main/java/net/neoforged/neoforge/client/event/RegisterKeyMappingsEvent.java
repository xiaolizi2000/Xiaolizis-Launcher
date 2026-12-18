package net.neoforged.neoforge.client.event;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

public final class RegisterKeyMappingsEvent {
    public void registerCategory(KeyMapping.Category category) {
    }

    public void register(KeyMapping mapping) {
        KeyMappingHelper.registerKeyMapping(mapping);
    }
}
