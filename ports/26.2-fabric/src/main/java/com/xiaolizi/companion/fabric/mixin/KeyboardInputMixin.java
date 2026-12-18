package com.xiaolizi.companion.fabric.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardInputMixin {
    @Inject(method = "keyPress", at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;click(Lcom/mojang/blaze3d/platform/InputConstants$Key;)V",
            shift = At.Shift.AFTER))
    private void xiaolizi$dispatchWorldKey(long window, int action, KeyEvent keyEvent, CallbackInfo callback) {
        if (Minecraft.getInstance().gui != null && Minecraft.getInstance().gui.screen() != null) return;
        NeoForge.EVENT_BUS.post(new InputEvent.Key(
                keyEvent.key(), keyEvent.scancode(), action, keyEvent.modifiers(), keyEvent));
    }
}
