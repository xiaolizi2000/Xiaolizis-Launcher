package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import com.xiaolizi.companion.compat.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;

/**
 * 旧式（1.20/1.21.1 风格）Screen 入口与 1.21.11 事件式入口的适配基类。
 *
 * <p>子类既可以覆写 26.x 风格的事件方法（{@code mouseClicked(MouseButtonEvent, boolean)}），
 * 也可以覆写旧式方法（{@code mouseClicked(double, double, int)}），任一侧被覆写都能收到事件。</p>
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

    // ------------------------------------------------------------ 输入（事件式 → 旧式）

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (mouseClicked(event.x(), event.y(), event.button())) return true;
        return super.mouseClicked(event, doubleClick);
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (mouseDragged(event.x(), event.y(), event.button(), dragX, dragY)) return true;
        return super.mouseDragged(event, dragX, dragY);
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (mouseReleased(event.x(), event.y(), event.button())) return true;
        return super.mouseReleased(event);
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (keyPressed(event.key(), event.scancode(), event.modifiers())) return true;
        return super.keyPressed(event);
    }

    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (charTyped((char) event.codepoint(), event.modifiers())) return true;
        return super.charTyped(event);
    }

    public boolean charTyped(char codePoint, int modifiers) {
        return false;
    }

    @Override
    public void resize(int width, int height) {
        super.resize(width, height);
        resize(Minecraft.getInstance(), width, height);
    }

    public void resize(Minecraft minecraft, int width, int height) {
    }

    protected boolean superClick(double mouseX, double mouseY, int button) {
        return super.mouseClicked(new MouseButtonEvent(mouseX, mouseY, new MouseButtonInfo(button, 0)), false);
    }

    protected boolean superChar(char codePoint, int modifiers) {
        return super.charTyped(new CharacterEvent((int) codePoint, modifiers));
    }

    protected boolean superKey(int keyCode, int scanCode, int modifiers) {
        return super.keyPressed(new KeyEvent(keyCode, scanCode, modifiers));
    }

    /** 旧界面在 1.21.11 里要转成事件对象时用。 */
    public static MouseButtonEvent clickEvent(double x, double y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(button, 0));
    }

    public static KeyEvent keyEvent(int keyCode, int scanCode, int modifiers) {
        return new KeyEvent(keyCode, scanCode, modifiers);
    }

    public static CharacterEvent charEvent(char codePoint, int modifiers) {
        return new CharacterEvent((int) codePoint, modifiers);
    }
}
