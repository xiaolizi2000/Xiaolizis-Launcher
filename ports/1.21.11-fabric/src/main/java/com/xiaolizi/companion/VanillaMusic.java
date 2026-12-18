package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** Utilities for reporting the currently playing vanilla music track. */
public final class VanillaMusic {

    private VanillaMusic() {}

    public static String title() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getMusicManager() == null) return null;
            String key = mc.getMusicManager().getCurrentMusicTranslationKey();
            if (key == null || key.isBlank()) return null;
            String name = I18n.get(key);
            if (name == null || name.isBlank() || name.equals(key) || name.indexOf('/') >= 0) {
                int cut = Math.max(key.lastIndexOf('.'), key.lastIndexOf('/'));
                String tail = cut >= 0 ? key.substring(cut + 1) : key;
                tail = tail.replace('_', ' ').trim();
                name = tail.isEmpty() ? key : Character.toUpperCase(tail.charAt(0)) + tail.substring(1);
            }
            return name;
        } catch (Throwable ignored) {
            return null;
        }
    }
}