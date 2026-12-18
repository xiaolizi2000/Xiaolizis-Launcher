package net.neoforged.neoforge.client.event;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;

public abstract class ClientPlayerNetworkEvent {
    private final LocalPlayer player;
    private final ClientLevel level;

    protected ClientPlayerNetworkEvent(LocalPlayer player, ClientLevel level) {
        this.player = player;
        this.level = level;
    }

    public LocalPlayer getPlayer() { return player; }
    public ClientLevel getLevel() { return level; }

    public static final class LoggingIn extends ClientPlayerNetworkEvent {
        public LoggingIn(LocalPlayer player, ClientLevel level) { super(player, level); }
    }

    public static final class LoggingOut extends ClientPlayerNetworkEvent {
        public LoggingOut(LocalPlayer player, ClientLevel level) { super(player, level); }
    }
}
