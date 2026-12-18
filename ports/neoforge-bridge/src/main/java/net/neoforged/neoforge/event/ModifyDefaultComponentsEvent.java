package net.neoforged.neoforge.event;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.List;

/**
 * 兼容层：改默认数据组件。
 *
 * <p>NeoForge 在物品注册前跑这个事件，直接改 {@code Item.Properties}；
 * Fabric 这边物品已经建好了，所以只收集规则，由桥接层折算成
 * 「物品 → 默认堆叠上限」的覆盖表，交给 {@code Item#getDefaultMaxStackSize} 的 mixin 使用。
 *
 * <p>内部接口名按真实类 {@code Initializer.run} / {@code ItemWithComponentsPredicate.test} 对齐，
 * 这样用真 NeoForge 编译出的字节码才能链接。
 */
public final class ModifyDefaultComponentsEvent {

    public interface Initializer {
        void run(DataComponentMap.Builder builder, HolderLookup.Provider registries, Item item);

        default Initializer andThen(Initializer other) {
            return (builder, registries, item) -> {
                run(builder, registries, item);
                other.run(builder, registries, item);
            };
        }
    }

    public interface ItemWithComponentsPredicate {
        boolean test(Item item, DataComponentGetter components);
    }

    public record Rule(ItemWithComponentsPredicate filter, Initializer initializer) {
    }

    private final List<Rule> rules = new ArrayList<>();

    public void modify(ItemLike item, Initializer initializer) {
        rules.add(new Rule((candidate, components) -> candidate == item.asItem(), initializer));
    }

    public void modifyMatching(ItemWithComponentsPredicate filter, Initializer initializer) {
        rules.add(new Rule(filter, initializer));
    }

    public List<Rule> rules() {
        return rules;
    }
}
