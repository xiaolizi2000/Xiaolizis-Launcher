package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/** Utilities for reporting the currently playing vanilla music track on 1.21.1. */
public final class VanillaMusic {

    private VanillaMusic() {}

    public static String title() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.getMusicManager() == null) return null;

            java.lang.reflect.Field field = mc.getMusicManager().getClass().getDeclaredField("currentMusic");
            field.setAccessible(true);
            Object current = field.get(mc.getMusicManager());
            if (!(current instanceof net.minecraft.client.resources.sounds.SoundInstance)) return null;

            java.lang.reflect.Method locationMethod = current.getClass().getMethod("getLocation");
            Object location = locationMethod.invoke(current);
            if (location == null) return null;

            String key = null;
            try {
                java.lang.reflect.Method languageKey = location.getClass().getMethod("toLanguageKey");
                Object value = languageKey.invoke(location);
                if (value instanceof String s) key = s;
            } catch (ReflectiveOperationException ignored) {
                key = location.toString();
            }
            if (key == null || key.isBlank()) key = location.toString();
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