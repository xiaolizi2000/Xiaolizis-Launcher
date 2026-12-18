package com.xiaolizi.bridge.mixin;

import com.xiaolizi.bridge.ComponentOverrides;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 让 {@link ComponentOverrides} 里的叠加上限真正生效。 */
@Mixin(Item.class)
public abstract class ItemMaxStackMixin {

    @Inject(method = "getDefaultMaxStackSize", at = @At("HEAD"), cancellable = true)
    private void xiaolizi$overrideMaxStack(CallbackInfoReturnable<Integer> cir) {
        Integer override = ComponentOverrides.maxStack((Item) (Object) this);
        if (override != null) {
            cir.setReturnValue(override);
        }
    }
}
