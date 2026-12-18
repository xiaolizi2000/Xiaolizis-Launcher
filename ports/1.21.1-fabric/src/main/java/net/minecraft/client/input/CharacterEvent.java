package net.minecraft.client.input;

/** 26.x 的字符输入事件在旧版上的适配体。 */
public record CharacterEvent(char codepoint, int modifiers) {
    public CharacterEvent(char codepoint) {
        this(codepoint, 0);
    }
}
