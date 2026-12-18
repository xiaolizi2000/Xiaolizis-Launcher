package com.xiaolizi.companion.fabric.mixin;

import com.xiaolizi.companion.I18n;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Font.class)
public class FontMixin {
    @ModifyVariable(method = "method_1727(Ljava/lang/String;)I", at = @At("HEAD"), argsOnly = true, index = 1, remap = false)
    private String xl$width(String text) { return I18n.tr(text); }
}
