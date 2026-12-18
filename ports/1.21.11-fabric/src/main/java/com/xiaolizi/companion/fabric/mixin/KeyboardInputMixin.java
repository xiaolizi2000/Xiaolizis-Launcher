package com.xiaolizi.companion.fabric.mixin;

import net.minecraft.client.KeyboardHandler;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fabric 没有 InputEvent，这里在 KeyboardHandler 的 GLFW 回调 lambda（method_22676）入口
 * 补一次转发，让 InputFeedback（按键涟漪/音效）和 MusicKeys（小键盘切歌）在无界面时正常工作。
 * 用五参原始签名（window, key, scancode, action, modifiers），不碰 1.21.11 的 KeyEvent 类型映射。
 */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardInputMixin {

    @Inject(method = "method_22676", remap = false, at = @At("HEAD"))
    private void xiaolizi$postInputKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        try {
            NeoForge.EVENT_BUS.post(new InputEvent.Key(key, scancode, action, modifiers));
        } catch (Throwable ignored) {
        }
    }
}
