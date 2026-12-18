package net.neoforged.neoforge.event.entity.player;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class PlayerInteractEvent {
    private final Player entity;
    private final Level level;
    private final BlockPos pos;
    private final ItemStack itemStack;
    private boolean canceled;
    private InteractionResult cancellationResult = InteractionResult.PASS;

    protected PlayerInteractEvent(Player entity, Level level, BlockPos pos, ItemStack itemStack) {
        this.entity = entity;
        this.level = level;
        this.pos = pos;
        this.itemStack = itemStack;
    }

    public Player getEntity() { return entity; }
    public Level getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public ItemStack getItemStack() { return itemStack; }
    public boolean isCanceled() { return canceled; }
    public void setCanceled(boolean canceled) { this.canceled = canceled; }
    public InteractionResult getCancellationResult() { return cancellationResult; }
    public void setCancellationResult(InteractionResult result) { this.cancellationResult = result; }

    public static final class RightClickBlock extends PlayerInteractEvent {
        public RightClickBlock(Player entity, Level level, BlockPos pos, ItemStack itemStack) {
            super(entity, level, pos, itemStack);
        }
    }
}
