package net.minecraft.client.input;

/** 26.x 的鼠标按键事件在旧版上的适配体。 */
public record MouseButtonEvent(double x, double y, int button, int modifiers) {
    public MouseButtonEvent(double x, double y, int button) {
        this(x, y, button, 0);
    }
}
