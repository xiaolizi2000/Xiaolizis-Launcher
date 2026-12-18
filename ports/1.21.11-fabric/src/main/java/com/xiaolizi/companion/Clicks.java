package com.xiaolizi.companion;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/** Mouse button and modifier-state helpers for 1.21.11. */
public final class Clicks {

    public static final int LEFT = 0;
    public static final int MIDDLE = 2;
    public static final int RIGHT = 1;

    private Clicks() {}

    public static boolean isLeft(int button) { return button == LEFT; }

    public static boolean isRight(int button) { return button == RIGHT; }

    public static boolean isLeft(net.minecraft.client.input.MouseButtonEvent event) {
        return event != null && event.button() == LEFT;
    }

    public static boolean ctrlHeld() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.getWindow() != null
                && (InputConstants.isKeyDown(mc.getWindow(), 341)
                || InputConstants.isKeyDown(mc.getWindow(), 345));
    }

    public static boolean shiftHeld() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.getWindow() != null
                && (InputConstants.isKeyDown(mc.getWindow(), 340)
                || InputConstants.isKeyDown(mc.getWindow(), 344));
    }

    public static boolean shiftHeldEv(net.minecraft.client.input.MouseButtonEvent event) {
        return event != null && (event.modifiers() & 1) != 0;
    }
}