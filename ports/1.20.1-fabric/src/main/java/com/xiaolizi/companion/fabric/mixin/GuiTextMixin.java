package com.xiaolizi.companion.fabric.mixin;

import com.xiaolizi.companion.I18n;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(GuiGraphics.class)
public class GuiTextMixin {
    @ModifyVariable(method = "method_25303(Lnet/minecraft/class_327;Ljava/lang/String;III)I", at = @At("HEAD"), argsOnly = true, index = 2, remap = false)
    private String xl$drawString(String text) { return I18n.tr(text); }

    @ModifyVariable(method = "method_51433(Lnet/minecraft/class_327;Ljava/lang/String;IIIZ)I", at = @At("HEAD"), argsOnly = true, index = 2, remap = false)
    private String xl$drawStringShadow(String text) { return I18n.tr(text); }

    @ModifyVariable(method = "method_27535(Lnet/minecraft/class_327;Lnet/minecraft/class_2561;III)I", at = @At("HEAD"), argsOnly = true, index = 2, remap = false)
    private Component xl$component(Component text) { return I18n.component(text); }

    @ModifyVariable(method = "method_51439(Lnet/minecraft/class_327;Lnet/minecraft/class_2561;IIIZ)I", at = @At("HEAD"), argsOnly = true, index = 2, remap = false)
    private Component xl$componentShadow(Component text) { return I18n.component(text); }
}
