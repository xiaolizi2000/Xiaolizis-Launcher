package net.neoforged.neoforge.event.entity.living;

import net.minecraft.world.entity.LivingEntity;

/** 26.x 死亡事件在 Fabric 侧的替身：由 bridge 用 ServerLivingEntityEvents 转发。 */
public class LivingDeathEvent {
    private final LivingEntity entity;

    public LivingDeathEvent(LivingEntity entity) {
        this.entity = entity;
    }

    public LivingEntity getEntity() {
        return entity;
    }
}
