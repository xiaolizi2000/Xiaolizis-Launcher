package com.xiaolizi.companion.compat;

/**
 * 1.21.9+ 的键盘事件对象，在 1.21.1 上的替身。
 *
 * <p>字段顺序与 26.x 一致：{@code key()}、{@code scancode()}、{@code modifiers()}。</p>
 */
public record KeyEvent(int key, int scancode, int modifiers) {
}
