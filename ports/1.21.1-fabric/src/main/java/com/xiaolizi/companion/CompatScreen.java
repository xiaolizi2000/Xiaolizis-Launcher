package com.xiaolizi.companion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 给 26.x 界面用的 Screen 基类：同时接受旧版（int / char / double 参数）和
 * 26.x（事件对象 + 渲染提取器）两套入口，互相转发一次，谁覆盖哪套都能收到事件。
 */
public class CompatScreen extends Screen {

    protected CompatScreen(Component title) {
        super(title);
    }

    // ---------------------------------------------------------------- 26.x 入口

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        extractRenderState(new GuiGraphicsExtractor(graphics), mouseX, mouseY, partialTick);
    }

    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.render(g.raw(), mouseX, mouseY, partialTick);
    }

    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        return super.mouseDragged(event.x(), event.y(), event.button(), dragX, dragY);
    }

    public boolean mouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    public boolean keyPressed(KeyEvent event) {
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    public boolean charTyped(CharacterEvent event) {
        return super.charTyped(event.codepoint(), event.modifiers());
    }

    public void resize(int width, int height) {
        super.resize(Minecraft.getInstance(), width, height);
    }

    // ---------------------------------------------------------------- 旧版入口

    /**
     * 正在从旧入口往事件式入口转发。
     *
     * <p>子类里常常写 {@code super.mouseDragged(event.x(), event.y(), ...)}，
     * 又会绕回这里的旧入口，再转发一次就成了死循环（1.21.1 上拖动鼠标直接
     * StackOverflowError）。转发期间再进来的一律交给原版实现，只转一次。</p>
     */
    private static final ThreadLocal<Boolean> FORWARDING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static boolean forwarding() {
        return Boolean.TRUE.equals(FORWARDING.get());
    }

    private static void enter() {
        FORWARDING.set(Boolean.TRUE);
    }

    private static void leave() {
        FORWARDING.set(Boolean.FALSE);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (forwarding()) return super.mouseClicked(mouseX, mouseY, button);
        enter();
        try {
            return mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
        } finally {
            leave();
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (forwarding()) return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        enter();
        try {
            return mouseDragged(new MouseButtonEvent(mouseX, mouseY, button), dragX, dragY);
        } finally {
            leave();
        }
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (forwarding()) return super.mouseReleased(mouseX, mouseY, button);
        enter();
        try {
            return mouseReleased(new MouseButtonEvent(mouseX, mouseY, button));
        } finally {
            leave();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (forwarding()) return super.keyPressed(keyCode, scanCode, modifiers);
        enter();
        try {
            return keyPressed(new KeyEvent(keyCode, keyCode, scanCode, modifiers));
        } finally {
            leave();
        }
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (forwarding()) return super.charTyped(codePoint, modifiers);
        enter();
        try {
            return charTyped(new CharacterEvent(codePoint, modifiers));
        } finally {
            leave();
        }
    }
}
