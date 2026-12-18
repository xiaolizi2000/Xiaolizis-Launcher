package com.xiaolizi.bridge.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 转发原始的键盘输入。
 *
 * <p>NeoForge 只会在「没有界面」的时候发 {@link InputEvent.Key}，界面里的按键走
 * {@code ScreenEvent}；这里照同样的口径，免得模组的热键在输入框里被触发。
 */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void xiaolizi$keyPress(long window, int action, KeyEvent keyEvent, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.gui == null || minecraft.gui.screen() != null) {
            return;
        }
        NeoForge.EVENT_BUS.post(new InputEvent.Key(
                keyEvent.key(), keyEvent.keycode(), action, keyEvent.modifiers(), keyEvent));
    }
}
