package net.neoforged.neoforge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;

/** 兼容层：玩家/生物死亡事件，由 FabricEventBridge 在 Fabric 的死亡回调里投递。 */
public class LivingDeathEvent {

    private final LivingEntity entity;

    public LivingDeathEvent(LivingEntity entity) {
        this.entity = entity;
    }

    public LivingEntity getEntity() {
        return entity;
    }
}
