package com.xiaolizi.companion;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;

/**
 * 尸体系统（Fabric 1.20.x）：静态注册实体，接管玩家死亡，把背包与经验塞进尸体。
 *
 * <p>接管点选在 {@code ServerLivingEntityEvents.ALLOW_DEATH}：它在原版 {@code die()}
 * 掉落装备之前触发，此时把背包搬空，原版掉落就自然是空的，不会出现「尸体一份、地上再掉一份」。
 * 26.3 用的是 NeoForge 的 {@code LivingDeathEvent}，语义相同。</p>
 */
public final class CorpseSystem {

    private static final ResourceLocation CORPSE_ID =
            new ResourceLocation(XiaoliziCompanion.MODID, "corpse");

    public static EntityType<CorpseEntity> CORPSE;

    private CorpseSystem() {
    }

    /** 由 Fabric 入口调用一次。重复调用不会重复注册。 */
    public static void register(net.neoforged.bus.api.IEventBus bus) {
        registerAll();
    }

    public static synchronized void registerAll() {
        if (CORPSE == null) {
            CORPSE = Registry.register(BuiltInRegistries.ENTITY_TYPE, CORPSE_ID,
                    EntityType.Builder.<CorpseEntity>of(CorpseEntity::new, MobCategory.MISC)
                            .sized(0.9F, 0.35F)
                            .clientTrackingRange(10)
                            .build(CORPSE_ID.toString()));
            ServerLivingEntityEvents.ALLOW_DEATH.register(CorpseSystem::onAllowDeath);
            System.out.println("[xl-corpse] 遗体实体已注册 " + CORPSE_ID);
        }
    }

    private static boolean onAllowDeath(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof ServerPlayer player)) return true;
        if (!CompanionConfig.corpseEnabled()) return true;
        if (!(player.level() instanceof ServerLevel level)) return true;
        // 开了 keepInventory 就没有「掉东西」这回事，别硬造尸体
        if (level.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) return true;

        CorpseEntity corpse = new CorpseEntity(CORPSE, level);
        corpse.setup(player.getGameProfile().getName(), player.getUUID(),
                level.getGameTime() + Math.max(1, CompanionConfig.corpseMinutes()) * 60L * 20L);
        corpse.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);

        int slot = 0;
        // 背包 36 格
        for (ItemStack stack : player.getInventory().items) {
            if (slot >= 36) break;
            if (stack.isEmpty()) continue;
            corpse.items.set(slot++, stack.copy());
        }
        // 护甲 + 主副手，依次放到 36 之后
        for (EquipmentSlot equipment : EquipmentSlot.values()) {
            if (slot >= CorpseEntity.SLOTS) break;
            ItemStack stack = player.getItemBySlot(equipment);
            if (stack.isEmpty()) continue;
            corpse.items.set(slot++, stack.copy());
            player.setItemSlot(equipment, ItemStack.EMPTY);
        }

        corpse.storedXp = player.totalExperience;
        // 清空原版掉落源：背包、装备、经验
        player.getInventory().clearContent();
        player.experienceLevel = 0;
        player.experienceProgress = 0.0F;
        player.totalExperience = 0;

        level.addFreshEntity(corpse);
        System.out.println("[xl-corpse] " + player.getGameProfile().getName()
                + " 的遗体已放在 " + corpse.blockPosition()
                + "，存放物品 " + corpse.items.stream().filter(s -> !s.isEmpty()).count()
                + " 件，经验 " + corpse.storedXp
                + "，存活 " + CompanionConfig.corpseMinutes() + " 分钟");
        return true;
    }
}
