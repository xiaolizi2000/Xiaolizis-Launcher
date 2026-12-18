package com.xiaolizi.companion.compat;

/**
 * 1.21.9+ 的字符输入事件对象，在 1.21.1 上的替身。
 *
 * <p>{@code codepoint()} 就是输入的码点，{@code modifiers()} 是修饰键位掩码。</p>
 */
public record CharacterEvent(int codepoint, int modifiers) {
}
