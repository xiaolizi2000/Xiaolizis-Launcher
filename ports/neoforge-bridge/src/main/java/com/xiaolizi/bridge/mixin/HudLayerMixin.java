package com.xiaolizi.bridge.mixin;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 转发 HUD 图层事件。原版在 {@code extractHotbarAndDecorations} 里直接画经验等级数字，
 * 这里在这一次绘制前后发 {@code RenderGuiLayerEvent.Pre/Post}，图层名用
 * {@code minecraft:experience_level}，与 NeoForge 的 {@code VanillaGuiLayers} 对齐。
 *
 * <p>目前只转发经验等级这一层——模组只对它有反应；其余图层原版没有按名字分发的入口。
 */
@Mixin(Hud.class)
public abstract class HudLayerMixin {

    @Unique
    private static final String EXPERIENCE_LEVEL_CALL =
            "Lnet/minecraft/client/gui/contextualbar/ContextualBar;extractExperienceLevel"
                    + "(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;I)V";

    @Inject(method = "extractHotbarAndDecorations",
            at = @At(value = "INVOKE", shift = At.Shift.BEFORE, target = EXPERIENCE_LEVEL_CALL))
    private void xiaolizi$layerPre(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Pre(graphics, VanillaGuiLayers.EXPERIENCE_LEVEL));
    }

    @Inject(method = "extractHotbarAndDecorations",
            at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = EXPERIENCE_LEVEL_CALL))
    private void xiaolizi$layerPost(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        NeoForge.EVENT_BUS.post(new RenderGuiLayerEvent.Post(graphics, VanillaGuiLayers.EXPERIENCE_LEVEL));
    }
}
