package com.xiaolizi.companion.fabric.mixin;

import com.xiaolizi.companion.CompanionConfig;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 自定义堆叠上限。
 *
 * <p>26.x 起 {@code getMaxStackSize()} 不再是 {@code ItemStack} 自己声明的方法，而是
 * {@code ItemInstance} 上的默认方法（读 {@code MAX_STACK_SIZE} 组件）。原来的
 * {@code @Inject(method = "getMaxStackSize")} 因此在 ItemStack 上找不到目标，
 * 直接把整个模组崩在 mixin apply 阶段。这里改成给 ItemStack 补一个同名具体方法盖住默认实现：
 * 先按组件取基线，大于 1 且不可损坏的堆叠再按配置放大。</p>
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMaxStackSizeMixin implements ItemInstance {

    public int getMaxStackSize() {
        int base = ItemInstance.super.getMaxStackSize();
        ItemStack stack = (ItemStack) (Object) this;
        if (base > 1 && !stack.isDamageableItem()) {
            return CompanionConfig.stackLimit();
        }
        return base;
    }
}
