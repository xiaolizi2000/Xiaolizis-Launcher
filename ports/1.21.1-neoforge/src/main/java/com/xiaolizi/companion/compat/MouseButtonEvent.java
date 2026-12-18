package com.xiaolizi.companion.compat;

/**
 * 1.21.9+ 的鼠标事件对象，在 1.21.1 上的替身。
 *
 * <p>1.21.1 的 Screen 还是 {@code mouseClicked(double, double, int)}，
 * 这里用一个记录把坐标和按键打包，让 26.x 风格的界面代码原样编译。</p>
 */
public record MouseButtonEvent(double x, double y, MouseButtonInfo buttonInfo) {

    public MouseButtonEvent(double x, double y, int button) {
        this(x, y, new MouseButtonInfo(button, 0));
    }

    public int button() {
        return buttonInfo.button();
    }

    public int modifiers() {
        return buttonInfo.modifiers();
    }
}
