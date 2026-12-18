package com.xiaolizi.bridge;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 把 NeoForge 的「改默认数据组件」规则折算成堆叠上限覆盖表。
 *
 * <p>Fabric 上物品已经建好，改不了 {@code Item.Properties}；
 * 真正生效靠 {@link com.xiaolizi.bridge.mixin.ItemMaxStackMixin} 在
 * {@code Item#getDefaultMaxStackSize} 出口替换返回值。
 */
public final class ComponentOverrides {

    private static final Map<Item, Integer> MAX_STACK = new ConcurrentHashMap<>();
    private static boolean bound;

    private ComponentOverrides() {
    }

    /**
     * 客户端 init 阶段物品组件还没 bind（Item.components() 会抛 "Components not bound yet"），
     * 所以挂到第一个客户端 tick 上再算，算成功一次就停。
     */
    public static void deferBind(ModifyDefaultComponentsEvent event, net.neoforged.bus.api.IEventBus bus) {
        if (event.rules().isEmpty()) {
            return;
        }
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (bound) {
                return;
            }
            try {
                bind(event);
                bound = true;
            } catch (IllegalStateException | NullPointerException e) {
                // 组件还没准备好，下一 tick 再试。
            }
        });
    }

    /** 遍历已注册物品，按规则算出每件物品的叠加上限。 */
    public static void bind(ModifyDefaultComponentsEvent event) {
        if (event.rules().isEmpty()) {
            return;
        }
        for (Item item : BuiltInRegistries.ITEM) {
            DataComponentMap components = item.components();
            for (ModifyDefaultComponentsEvent.Rule rule : event.rules()) {
                if (!rule.filter().test(item, components)) {
                    continue;
                }
                DataComponentMap.Builder builder = DataComponentMap.builder();
                rule.initializer().run(builder, null, item);
                Integer limit = builder.build().get(DataComponents.MAX_STACK_SIZE);
                if (limit != null) {
                    MAX_STACK.put(item, limit);
                }
            }
        }
        System.out.println("[xl-bridge] 叠加上限覆盖 " + MAX_STACK.size() + " 件物品");
    }

    /** 没有覆盖时返回 {@code null}，让原版逻辑继续。 */
    public static Integer maxStack(Item item) {
        return MAX_STACK.get(item);
    }
}
