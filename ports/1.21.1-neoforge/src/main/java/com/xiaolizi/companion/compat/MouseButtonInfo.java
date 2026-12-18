package com.xiaolizi.companion.compat;

/**
 * 1.21.9+ 的鼠标按键描述，在 1.21.1 上的替身。
 *
 * <p>26.x 的 {@code MouseButtonEvent} 第二个字段就是它，26.x 界面里会取
 * {@code button()} / {@code modifiers()}，所以这里照抄字段语义。</p>
 */
public record MouseButtonInfo(int button, int modifiers) {
}
