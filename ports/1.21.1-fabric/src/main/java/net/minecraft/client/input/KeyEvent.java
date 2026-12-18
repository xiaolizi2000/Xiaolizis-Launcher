package net.minecraft.client.input;

/** 26.x 的键盘按键事件在旧版上的适配体。 */
public record KeyEvent(int key, int keycode, int scancode, int modifiers) {
    public KeyEvent(int key, int keycode) {
        this(key, keycode, keycode, 0);
    }

    public boolean isPress() {
        return true;
    }

    public boolean isRelease() {
        return false;
    }
}
