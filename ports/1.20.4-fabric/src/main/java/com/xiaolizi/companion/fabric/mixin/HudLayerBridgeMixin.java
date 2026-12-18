package com.xiaolizi.companion.fabric.mixin;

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
 * 1.20.4 的 HUD 没有 NeoForge 的图层表，也没有 1.20.5+ 的 renderHotbarAndDecorations，
 * 这里取经验条自身的绘制（Gui.renderExperienceBar，intermediary method_1754）前后
 * 模拟 RenderGuiLayerEvent.Pre/Post（图层名固定为 experience_level），
 * 这样 MusicPlayer 播放时把经验条上抬 3 像素、避免压住彩虹进度条的逻辑仍然成立。
 */
@Mixin(Gui.class)
public abstract class HudLayerBridgeMixin {

    @Inject(method = "method_1754", remap = false, at = @At("HEAD"))
    private void xiaolizi$hudLayerPre(GuiGraphics graphics, int x, CallbackInfo ci) {
        try {
            NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Pre(graphics, VanillaGuiLayers.EXPERIENCE_LEVEL));
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "method_1754", remap = false, at = @At("RETURN"))
    private void xiaolizi$hudLayerPost(GuiGraphics graphics, int x, CallbackInfo ci) {
        try {
            NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Post(graphics, VanillaGuiLayers.EXPERIENCE_LEVEL));
        } catch (Throwable ignored) {
        }
    }
}
