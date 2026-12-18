package com.xiaolizi.companion;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 装备堆叠与自动替换（1.20.1 版）。
 *
 * <p>堆叠上限由 {@code ItemStackStackMixin} 在 {@code ItemStack.getMaxStackSize} 里改，
 * 这里管两件运行时的事：</p>
 * <ul>
 *   <li>耐久物品叠起来以后整叠共用一个耐久条：底了就把这一格修满，
 *       表现就是「爆一把，自动换成叠里下一把新的」。</li>
 *   <li>装备槽真正空了（通常是叠里最后一件用光），从背包找同款补上。</li>
 * </ul>
 *
 * <p>1.20.1 的 Fabric 没有装备变更事件，所以这里用「上一 tick 的快照」对比，
 * 靠 {@code ServerTickEvents} 每 4 tick 扫一次，代价可忽略。</p>
 */
public final class GearStackSystem {

    private static final EquipmentSlot[] GEAR_SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND,
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final Map<UUID, ItemStack[]> LAST_GEAR = new HashMap<>();
    private static int tickCounter;

    private GearStackSystem() {
    }

    public static void register(net.neoforged.bus.api.IEventBus bus) {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++tickCounter % 4 != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                try {
                    tick(player);
                } catch (Throwable ignored) {
                }
            }
            if (LAST_GEAR.size() > 64) {
                LAST_GEAR.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
            }
        });
    }

    private static void tick(ServerPlayer player) {
        if (player.isCreative()) return;
        Inventory inventory = player.getInventory();

        boolean changed = false;
        for (int i = 0; i < inventory.items.size(); i++) {
            changed |= refreshStack(inventory.items.get(i));
        }
        for (EquipmentSlot slot : GEAR_SLOTS) {
            changed |= refreshStack(player.getItemBySlot(slot));
        }
        changed |= replaceBrokenEquipment(player);
        if (changed) inventory.setChanged();
    }

    /** 叠里的一件爆掉后，把这一格耐久修满，等于换了一把新的。 */
    private static boolean refreshStack(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() < 1) return false;
        if (!stack.isDamageableItem()) return false;
        if (stack.getDamageValue() < stack.getMaxDamage()) return false;
        stack.setDamageValue(0);
        return true;
    }

    private static boolean replaceBrokenEquipment(ServerPlayer player) {
        ItemStack[] current = new ItemStack[GEAR_SLOTS.length];
        for (int i = 0; i < GEAR_SLOTS.length; i++) {
            current[i] = player.getItemBySlot(GEAR_SLOTS[i]).copy();
        }
        ItemStack[] previous = LAST_GEAR.put(player.getUUID(), current);
        if (previous == null) return false;
        if (!CompanionConfig.gearAutoReplace()) return false;

        boolean replaced = false;
        for (int i = 0; i < GEAR_SLOTS.length; i++) {
            ItemStack broken = previous[i];
            if (!current[i].isEmpty() || broken.isEmpty() || !broken.isDamageableItem()) continue;
            if (broken.getDamageValue() < broken.getMaxDamage()) continue;
            ItemStack replacement = takeOne(player, broken.getItem());
            if (replacement.isEmpty()) continue;
            player.setItemSlot(GEAR_SLOTS[i], replacement);
            current[i] = replacement.copy();
            replaced = true;
        }
        return replaced;
    }

    private static ItemStack takeOne(ServerPlayer player, Item wanted) {
        Inventory inventory = player.getInventory();
        // 先找满耐久的同款，找不到再拿任意一件同款
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < inventory.items.size(); i++) {
                ItemStack stack = inventory.items.get(i);
                if (stack.isEmpty() || stack.getItem() != wanted) continue;
                if (pass == 0 && stack.isDamaged()) continue;
                ItemStack one = stack.split(1);
                if (stack.isEmpty()) inventory.setItem(i, ItemStack.EMPTY);
                return one;
            }
        }
        return ItemStack.EMPTY;
    }

    /** 玩家退出时清掉快照，免得 UUID 越攒越多。 */
    public static void forget(UUID uuid) {
        LAST_GEAR.remove(uuid);
    }
}
