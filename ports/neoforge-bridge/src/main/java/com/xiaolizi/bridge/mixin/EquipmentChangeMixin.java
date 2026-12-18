package com.xiaolizi.bridge.mixin;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric API 没有「装备槽变化」回调，这里挂在原版 {@code setItemSlot} 上，
 * 在写入前记下旧物品，写入后按 NeoForge 的形状把事件发出去。
 */
@Mixin(LivingEntity.class)
public abstract class EquipmentChangeMixin {

    @Unique
    private static final ThreadLocal<ItemStack> xiaolizi$previous = new ThreadLocal<>();

    @Inject(method = "setItemSlot", at = @At("HEAD"))
    private void xiaolizi$capture(EquipmentSlot slot, ItemStack stack, CallbackInfo ci) {
        xiaolizi$previous.set(((LivingEntity) (Object) this).getItemBySlot(slot));
    }

    @Inject(method = "setItemSlot", at = @At("RETURN"))
    private void xiaolizi$post(EquipmentSlot slot, ItemStack stack, CallbackInfo ci) {
        ItemStack previous = xiaolizi$previous.get();
        xiaolizi$previous.remove();
        if (previous == null || previous.isEmpty()) {
            return;
        }
        LivingEntity entity = (LivingEntity) (Object) this;
        if (entity.level() == null || entity.level().isClientSide()) {
            return;
        }
        NeoForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(entity, slot, previous, entity.getItemBySlot(slot)));
    }
}
