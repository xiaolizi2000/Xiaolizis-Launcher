package net.neoforged.neoforge.event.entity.player;

import net.minecraft.world.entity.player.Player;

public class PlayerEvent {
    private final Player entity;

    protected PlayerEvent(Player entity) {
        this.entity = entity;
    }

    public Player getEntity() {
        return entity;
    }

    public static final class PlayerRespawnEvent extends PlayerEvent {
        public PlayerRespawnEvent(Player entity) { super(entity); }
    }

    public static final class PlayerLoggedOutEvent extends PlayerEvent {
        public PlayerLoggedOutEvent(Player entity) { super(entity); }
    }
}
