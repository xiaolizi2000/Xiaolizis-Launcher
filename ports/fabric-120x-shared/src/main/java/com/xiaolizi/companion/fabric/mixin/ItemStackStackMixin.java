package com.xiaolizi.companion.fabric.mixin;

import com.xiaolizi.companion.CompanionConfig;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.x 的堆叠上限。
 *
 * <p>1.20.5 之前 {@code Item.getMaxStackSize()} 是 final，也没有数据组件，
 * 想在运行时改堆叠只能拦 {@link ItemStack#getMaxStackSize()}：
 * 本来的可堆叠物品抬到配置值，耐久物品叠成配置的「装备堆」上限。</p>
 *
 * <p>这里只返回更大的数字，不改 NBT、不写物品，原版逻辑照旧。</p>
 */
@Mixin(ItemStack.class)
public abstract class ItemStackStackMixin {

    @Inject(method = "getMaxStackSize", at = @At("HEAD"), cancellable = true)
    private void xl$maxStackSize(CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.isEmpty()) return;
        try {
            if (self.isDamageableItem()) {
                int gear = CompanionConfig.gearStack();
                if (gear > 1) cir.setReturnValue(gear);
                return;
            }
            int base = self.getItem().getMaxStackSize();
            int limit = CompanionConfig.stackLimit();
            if (base > 1 && limit > base) cir.setReturnValue(limit);
        } catch (Throwable ignored) {
        }
    }
}
