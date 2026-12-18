package com.xiaolizi.companion.fabric;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import com.xiaolizi.companion.BlinkLayer;
import net.neoforged.bus.api.SimpleEventBus;
import net.neoforged.neoforge.client.event.ClientChatEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * 把 Fabric API 的回调转成原模组认识的 NeoForge 事件。
 * 先覆盖主循环、界面、HUD、按键、连接、方块交互；输入细节后续补。
 */
public final class FabricEventBridge {
    private FabricEventBridge() {}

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
                Identifier.fromNamespaceAndPath("xiaolizicompanion", "hud"),
                (graphics, delta) -> bus.post(new RenderGuiEvent.Post(graphics)));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
            @SuppressWarnings("unchecked")
            CommandDispatcher<CommandSourceStack> cast = (CommandDispatcher<CommandSourceStack>) (CommandDispatcher<?>) dispatcher;
            bus.post(new RegisterClientCommandsEvent(cast));
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> bus.post(new ServerTickEvent.Post(server)));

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
                bus.post(new net.neoforged.neoforge.event.entity.living.LivingDeathEvent(entity)));

        bus.post(new net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers());
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (!(renderer instanceof AvatarRenderer<?>)) return;
            @SuppressWarnings("unchecked")
            RenderLayerParent<AvatarRenderState, PlayerModel> parent =
                    (RenderLayerParent<AvatarRenderState, PlayerModel>) renderer;
            helper.register(new BlinkLayer(parent));
        });
        bus.post(new RegisterKeyMappingsEvent());

        bus.post(new RegisterEvent(Registries.ITEM));
        bus.post(new RegisterEvent(Registries.MOB_EFFECT));
        bus.post(new RegisterEvent(Registries.ENTITY_TYPE));
        bus.post(new RegisterEvent(NeoForgeRegistries.Keys.ATTACHMENT_TYPES));
    }
}
