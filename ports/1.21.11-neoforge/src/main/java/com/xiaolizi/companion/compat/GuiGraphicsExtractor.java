package com.xiaolizi.companion.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

import java.util.List;

/**
 * 26.x 的 GuiGraphicsExtractor 在 1.21.11 上的适配实现。
 *
 * <p>1.21.11 的 GuiGraphics 已经是「渲染管线 + 2D 矩阵」的新形态，只差方法名：
 * text→drawString、item→renderItem，blit 也已经是归一化 UV。这里做纯翻译层。</p>
 */
public class GuiGraphicsExtractor {

    private final GuiGraphics graphics;

    public GuiGraphicsExtractor(GuiGraphics graphics) {
        this.graphics = graphics;
    }

    public GuiGraphics raw() {
        return graphics;
    }

    public int guiWidth() {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    public int guiHeight() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    public Pose pose() {
        return new Pose(graphics.pose());
    }

    /** 1.21.11 没有渲染分层，空实现。 */
    public void nextStratum() {
    }

    public void blurBeforeThisStratum() {
    }

    public void enableScissor(int x1, int y1, int x2, int y2) {
        graphics.enableScissor(x1, y1, x2, y2);
    }

    public void disableScissor() {
        graphics.disableScissor();
    }

    public boolean containsPointInScissor(int x, int y) {
        return graphics.containsPointInScissor(x, y);
    }

    public void fill(int x1, int y1, int x2, int y2, int argb) {
        graphics.fill(x1, y1, x2, y2, argb);
    }

    public void fillGradient(int x1, int y1, int x2, int y2, int topArgb, int bottomArgb) {
        graphics.fillGradient(x1, y1, x2, y2, topArgb, bottomArgb);
    }

    public void horizontalLine(int x1, int x2, int y, int argb) {
        graphics.fill(x1, y, x2, y + 1, argb);
    }

    public void verticalLine(int x, int y1, int y2, int argb) {
        graphics.fill(x, y1, x + 1, y2, argb);
    }

    public void outline(int x, int y, int w, int h, int argb) {
        graphics.fill(x, y, x + w, y + 1, argb);
        graphics.fill(x, y + h - 1, x + w, y + h, argb);
        graphics.fill(x, y, x + 1, y + h, argb);
        graphics.fill(x + w - 1, y, x + w, y + h, argb);
    }

    // ---------------------------------------------------------------- 文本

    public void text(Font font, String text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    public void text(Font font, String text, int x, int y, int color, boolean shadow) {
        graphics.drawString(font, text, x, y, color, shadow);
    }

    public void text(Font font, Component text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
        graphics.drawString(font, text, x, y, color, shadow);
    }

    public void text(Font font, FormattedCharSequence text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    public void text(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        graphics.drawString(font, text, x, y, color, shadow);
    }

    public void centeredText(Font font, String text, int x, int y, int color) {
        graphics.drawString(font, text, x - font.width(text) / 2, y, color, false);
    }

    public void centeredText(Font font, Component text, int x, int y, int color) {
        graphics.drawString(font, text, x - font.width(text) / 2, y, color, false);
    }

    public void centeredText(Font font, FormattedCharSequence text, int x, int y, int color) {
        graphics.drawString(font, text, x - font.width(text) / 2, y, color, false);
    }

    // ---------------------------------------------------------------- 纹理

    /** 归一化 UV 的 blit：1.21.11 的 blit 正好收归一化 UV。 */
    public void blit(Identifier texture, int x1, int y1, int x2, int y2,
                     float u0, float u1, float v0, float v1) {
        graphics.blit(texture, x1, y1, x2 - x1, y2 - y1, u0, v0, u1, v1);
    }

    public void blitSprite(Identifier sprite, int x, int y, int w, int h) {
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
    }

    // ---------------------------------------------------------------- 物品

    public void item(ItemStack stack, int x, int y) {
        graphics.renderItem(stack, x, y);
    }

    public void item(ItemStack stack, int x, int y, int seed) {
        graphics.renderItem(stack, x, y, seed);
    }

    public void item(LivingEntity entity, ItemStack stack, int x, int y, int seed) {
        graphics.renderItem(entity, stack, x, y, seed);
    }

    public void itemDecorations(Font font, ItemStack stack, int x, int y) {
        graphics.renderItemDecorations(font, stack, x, y);
    }

    public void itemDecorations(Font font, ItemStack stack, int x, int y, String text) {
        graphics.renderItemDecorations(font, stack, x, y, text);
    }

    // ---------------------------------------------------------------- 提示框

    public void setTooltipForNextFrame(Font font, Component text, int x, int y) {
        graphics.setTooltipForNextFrame(font, text, x, y);
    }

    public void setTooltipForNextFrame(Font font, List<Component> lines, int x, int y) {
        graphics.setTooltipForNextFrame(font, lines, java.util.Optional.empty(), x, y);
    }

    /** 兼容 1.21.1 老界面直接拿 PoseStack 的写法：把 PoseStack 调用映射到 1.21.11 的 2D 矩阵栈。 */
    public static final class Pose {
        private final Matrix3x2fStack stack;

        Pose(Matrix3x2fStack stack) {
            this.stack = stack;
        }

        public void pushMatrix() {
            stack.pushMatrix();
        }

        public void popMatrix() {
            stack.popMatrix();
        }

        public void pushPose() {
            stack.pushMatrix();
        }

        public void popPose() {
            stack.popMatrix();
        }

        public void translate(float x, float y, float z) {
            stack.translate(x, y);
        }

        public void translate(float x, float y) {
            stack.translate(x, y);
        }

        public void scale(float sx, float sy, float sz) {
            stack.scale(sx, sy);
        }

        public void scale(float sx, float sy) {
            stack.scale(sx, sy);
        }

        public void mulPose(org.joml.Quaternionf rotation) {
            org.joml.Vector3f euler = rotation.getEulerAnglesZYX(new org.joml.Vector3f());
            stack.rotate(euler.z);
        }

        public void mulPose(com.mojang.math.Axis axis, float radians) {
            stack.rotate(radians);
        }

        public void rotate(float radians) {
            stack.rotate(radians);
        }

        public Matrix3x2fStack raw() {
            return stack;
        }
    }
}
