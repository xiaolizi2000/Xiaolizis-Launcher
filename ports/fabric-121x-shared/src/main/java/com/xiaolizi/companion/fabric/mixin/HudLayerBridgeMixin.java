package com.xiaolizi.companion.fabric.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.21.1 的 HUD 没有 NeoForge 的图层表，这里用「快捷栏 + 经验条」这一整块的
 * 渲染前后，模拟 RenderGuiLayerEvent.Pre/Post（图层名固定为 experience_level），
 * 这样 MusicPlayer 播放时把这一块整体上抬 3 像素、避免压住彩虹进度条的逻辑仍然成立。
 */
@Mixin(Gui.class)
public abstract class HudLayerBridgeMixin {

    @Inject(method = "method_55805", remap = false, at = @At("HEAD"))
    private void xiaolizi$hudLayerPre(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        try {
            NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Pre(graphics, VanillaGuiLayers.EXPERIENCE_LEVEL));
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "method_55805", remap = false, at = @At("RETURN"))
    private void xiaolizi$hudLayerPost(GuiGraphics graphics, DeltaTracker delta, CallbackInfo ci) {
        try {
            NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Post(graphics, VanillaGuiLayers.EXPERIENCE_LEVEL));
        } catch (Throwable ignored) {
        }
    }
}
