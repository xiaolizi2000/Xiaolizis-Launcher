package com.xiaolizi.companion;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** 1.21.11 去掉了 Player#sendSystemMessage，这里统一转成 displayClientMessage。 */
public final class ChatOut {
    private ChatOut() {
    }

    public static void send(Player player, Component message) {
        if (player != null && message != null) player.displayClientMessage(message, false);
    }
}
