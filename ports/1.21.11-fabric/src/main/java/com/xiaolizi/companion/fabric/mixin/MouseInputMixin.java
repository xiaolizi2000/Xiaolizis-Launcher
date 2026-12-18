package com.xiaolizi.companion.fabric.mixin;

import net.minecraft.client.MouseHandler;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 同理，在 MouseHandler 的 GLFW 回调 lambda（method_22684）入口转发一次
 * InputEvent.MouseButton.Pre，保证游戏内（无界面）左/右键的点击涟漪和音效还在。
 * 用四参原始签名（window, button, action, modifiers）。
 */
@Mixin(MouseHandler.class)
public abstract class MouseInputMixin {

    @Inject(method = "method_22684", remap = false, at = @At("HEAD"))
    private void xiaolizi$postMouseButton(long window, int button, int action, int modifiers, CallbackInfo ci) {
        try {
            MouseHandler self = (MouseHandler) (Object) this;
            NeoForge.EVENT_BUS.post(new InputEvent.MouseButton.Pre(
                    button, action, modifiers, self.xpos(), self.ypos()));
        } catch (Throwable ignored) {
        }
    }
}
