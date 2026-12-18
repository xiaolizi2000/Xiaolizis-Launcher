package com.xiaolizi.bridge;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.SimpleEventBus;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

/**
 * 把 Fabric 的回调转成 NeoForge 版模组认识的事件。
 *
 * <p>覆盖顺序与 NeoForge 一致：主循环 → 界面 → HUD → 输入 → 命令 → 注册表。
 */
public final class BridgeEvents {

    private BridgeEvents() {
    }

    public static void register(SimpleEventBus bus) {
        ClientTickEvents.END_CLIENT_TICK.register(client -> bus.post(new ClientTickEvent.Post()));

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            bus.post(new ScreenEvent.Init.Post(screen));

            ScreenEvents.beforeExtract(screen).register((s, graphics, mouseX, mouseY, tick) ->
                    bus.post(new ScreenEvent.Render.Pre(s, graphics, mouseX, mouseY, tick)));
            ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, tick) ->
                    bus.post(new ScreenEvent.Render.Post(s, graphics, mouseX, mouseY, tick)));

            ScreenKeyboardEvents.beforeKeyPress(screen).register((s, keyEvent) ->
                    bus.post(new ScreenEvent.KeyPressed.Pre(s, keyEvent)));

            ScreenMouseEvents.beforeMouseClick(screen).register((s, mouse) ->
                    bus.post(new ScreenEvent.MouseButtonPressed.Pre(s, mouse.x(), mouse.y(), mouse.button())));
            ScreenMouseEvents.beforeMouseRelease(screen).register((s, mouse) ->
                    bus.post(new ScreenEvent.MouseButtonReleased.Pre(s, mouse.x(), mouse.y(), mouse.button())));
            ScreenMouseEvents.beforeMouseDrag(screen).register((s, mouse, dragX, dragY) ->
                    bus.post(new ScreenEvent.MouseDragged.Pre(s, mouse.x(), mouse.y(), mouse.button(), dragX, dragY)));
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> bus.post(new ClientStoppingEvent()));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                bus.post(new ClientPlayerNetworkEvent.LoggingIn(client.player, client.level)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                bus.post(new ClientPlayerNetworkEvent.LoggingOut(client.player, client.level)));

        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            ClientChatEvent event = new ClientChatEvent(message);
            bus.post(event);
            return !event.isCanceled();
        });

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("xiaolizi_neoforge_bridge", "hud"),
                (graphics, delta) -> bus.post(new RenderGuiEvent.Post(graphics)));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
            @SuppressWarnings("unchecked")
            CommandDispatcher<CommandSourceStack> cast = (CommandDispatcher<CommandSourceStack>) (CommandDispatcher<?>) dispatcher;
            bus.post(new RegisterClientCommandsEvent(cast));
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                bus.post(new RegisterCommandsEvent(dispatcher)));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            bus.post(new ServerTickEvent.Post(server));
            for (var player : server.getPlayerList().getPlayers()) {
                bus.post(new PlayerTickEvent.Post(player));
            }
        });

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(
                    player, level, hit.getBlockPos(), player.getItemInHand(hand));
            bus.post(event);
            return event.isCanceled() ? event.getCancellationResult() : InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) ->
                bus.post(new BreakBlockEvent(level, pos, state, player)));

        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
                bus.post(new PlayerEvent.PlayerRespawnEvent(newPlayer)));
        ServerPlayerEvents.LEAVE.register(player -> bus.post(new PlayerEvent.PlayerLoggedOutEvent(player)));

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) ->
                bus.post(new LivingDeathEvent(entity, source)));

        // 装备槽变化由 EquipmentChangeMixin 直接往总线上发，这里不用再挂钩子。

        bus.post(new RegisterKeyMappingsEvent());

        bus.post(new RegisterEvent(Registries.ITEM));
        bus.post(new RegisterEvent(Registries.MOB_EFFECT));
        bus.post(new RegisterEvent(Registries.ENTITY_TYPE));
        bus.post(new RegisterEvent(NeoForgeRegistries.Keys.ATTACHMENT_TYPES));

        ModifyDefaultComponentsEvent components = new ModifyDefaultComponentsEvent();
        bus.post(components);
        // 物品组件在客户端 init 阶段还没 bind，直接读 item.components() 会抛
        // "Components not bound yet"；推到第一个客户端 tick 再算。
        ComponentOverrides.deferBind(components, bus);

        EntityRenderersEvent.RegisterRenderers renderers = new EntityRenderersEvent.RegisterRenderers();
        bus.post(renderers);
        for (EntityRenderersEvent.RegisterRenderers.Entry<?> entry : renderers.entries()) {
            registerRenderer(entry);
        }
    }

    private static <T extends net.minecraft.world.entity.Entity> void registerRenderer(
            EntityRenderersEvent.RegisterRenderers.Entry<T> entry) {
        EntityRendererRegistry.register(entry.type(), entry.provider());
    }
}
