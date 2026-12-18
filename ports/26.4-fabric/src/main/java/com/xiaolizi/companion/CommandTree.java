package com.xiaolizi.companion;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;

import java.lang.reflect.Field;

/**
 * 26.4 把客户端指令树收进了 SuggestionBox，不再有 getCommands()。
 * 这里反射把内部的 dispatcher 取出来，拿不到就退回单机服务端的完整树。
 */
public final class CommandTree {

    private CommandTree() {
    }

    @SuppressWarnings("unchecked")
    public static CommandDispatcher<CommandSourceStack> dispatcher(Minecraft mc) {
        if (mc == null || mc.getConnection() == null) return null;
        try {
            Object box = mc.getConnection().commandSuggestions();
            if (box != null) {
                Class<?> type = box.getClass();
                while (type != null) {
                    try {
                        Field field = type.getDeclaredField("dispatcher");
                        field.setAccessible(true);
                        Object value = field.get(box);
                        if (value instanceof CommandDispatcher<?> dispatcher) {
                            return (CommandDispatcher<CommandSourceStack>) dispatcher;
                        }
                    } catch (NoSuchFieldException ignored) {
                    }
                    type = type.getSuperclass();
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            var server = mc.getSingleplayerServer();
            if (server != null) {
                Object box = server.getCommands().suggestionBox();
                if (box != null) {
                    Class<?> type = box.getClass();
                    while (type != null) {
                        try {
                            Field field = type.getDeclaredField("dispatcher");
                            field.setAccessible(true);
                            Object value = field.get(box);
                            if (value instanceof CommandDispatcher<?> dispatcher) {
                                return (CommandDispatcher<CommandSourceStack>) dispatcher;
                            }
                        } catch (NoSuchFieldException ignored) {
                        }
                        type = type.getSuperclass();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static CommandNode<CommandSourceStack> root(Minecraft mc) {
        CommandDispatcher<CommandSourceStack> dispatcher = dispatcher(mc);
        return dispatcher == null ? null : dispatcher.getRoot();
    }
}
