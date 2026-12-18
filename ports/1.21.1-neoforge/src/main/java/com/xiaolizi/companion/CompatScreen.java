package com.xiaolizi.companion;

import com.xiaolizi.companion.compat.CharacterEvent;
import com.xiaolizi.companion.compat.GuiGraphicsExtractor;
import com.xiaolizi.companion.compat.KeyEvent;
import com.xiaolizi.companion.compat.MouseButtonEvent;
import com.xiaolizi.companion.compat.MouseButtonInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 26.x 风格 Screen 在 1.21.1 上的反向适配基类。
 *
 * <p>26.x、1.21.11 的界面都写成
 * {@code extractRenderState(GuiGraphicsExtractor, …)} / {@code mouseClicked(MouseButtonEvent, boolean)} /
 * {@code keyPressed(KeyEvent)}。1.21.1 的 Screen 还是老的一套，这个类做翻译：
 * 老方法收到参数后包装成事件对象，再交给子类的新方法；子类只覆写新方法，两边都能收到事件。</p>
 */
public class CompatScreen extends Screen {

    protected CompatScreen(Component title) {
        super(title);
    }

    // ------------------------------------------------------------ 渲染

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        extractRenderState(new GuiGraphicsExtractor(g), mouseX, mouseY, partialTick);
    }

    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
    }

    // ------------------------------------------------------------ 鼠标

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return mouseDragged(new MouseButtonEvent(mouseX, mouseY, button), dragX, dragY);
    }

    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return super.mouseDragged(event.x(), event.y(), event.button(), dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return mouseReleased(new MouseButtonEvent(mouseX, mouseY, button));
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    // ------------------------------------------------------------ 键盘

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return keyPressed(new KeyEvent(keyCode, scanCode, modifiers));
    }

    public boolean keyPressed(KeyEvent event) {
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return keyReleased(new KeyEvent(keyCode, scanCode, modifiers));
    }

    public boolean keyReleased(KeyEvent event) {
        return super.keyReleased(event.key(), event.scancode(), event.modifiers());
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return charTyped(new CharacterEvent(codePoint, modifiers));
    }

    public boolean charTyped(CharacterEvent event) {
        return super.charTyped((char) event.codepoint(), event.modifiers());
    }

    // ------------------------------------------------------------ 尺寸

    @Override
    public void resize(Minecraft minecraft, int width, int height) {
        super.resize(minecraft, width, height);
        resize(width, height);
    }

    /** 26.x 的尺寸回调：老版 Screen 没有这一层，由上面的覆写转发进来。 */
    public void resize(int width, int height) {
    }

    // ------------------------------------------------------------ 给子类用的构造器

    public static MouseButtonEvent clickEvent(double x, double y, int button) {
        return new MouseButtonEvent(x, y, button);
    }

    public static MouseButtonEvent clickEvent(double x, double y, int button, int modifiers) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, modifiers));
    }

    public static KeyEvent keyEvent(int keyCode, int scanCode, int modifiers) {
        return new KeyEvent(keyCode, scanCode, modifiers);
    }

    public static CharacterEvent charEvent(char codePoint, int modifiers) {
        return new CharacterEvent(codePoint, modifiers);
    }
}
