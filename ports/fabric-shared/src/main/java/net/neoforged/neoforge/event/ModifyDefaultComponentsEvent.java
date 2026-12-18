package net.neoforged.neoforge.event;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;

/**
 * 兼容层：NeoForge 允许在注册阶段改写物品默认组件（例如把最大堆叠改到 99）。
 * Fabric 没有等价的注册期钩子，这里只保留签名，调用方逻辑原样保留但不会生效。
 */
public final class ModifyDefaultComponentsEvent {

    public interface Matcher {
        boolean matches(Item item, DataComponentMap components);
    }

    public interface Modifier {
        void modify(DataComponentPatch.Builder builder, HolderLookup.Provider registries, Item item);
    }

    public void modifyMatching(Matcher matcher, Modifier modifier) {
        // Fabric 侧无默认组件改写入口，留空（配置里开了堆叠上限也只在 NeoForge 生效）。
    }
}
