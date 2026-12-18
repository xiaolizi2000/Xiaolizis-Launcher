package com.xiaolizi.bridge.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 转发鼠标按键，对应 NeoForge 的 {@code InputEvent.MouseButton.Pre}。
 *
 * <p>坐标按窗口缩放换算后一起带上，模组里画点击涟漪直接用。
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {

    @Inject(method = "onButton", at = @At("HEAD"))
    private void xiaolizi$onButton(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.getWindow() == null) {
            return;
        }
        MouseHandler self = (MouseHandler) (Object) this;
        double mouseX = self.getScaledXPos(minecraft.getWindow());
        double mouseY = self.getScaledYPos(minecraft.getWindow());
        NeoForge.EVENT_BUS.post(new InputEvent.MouseButton.Pre(
                info.button(), action, info.modifiers(), mouseX, mouseY));
    }
}
