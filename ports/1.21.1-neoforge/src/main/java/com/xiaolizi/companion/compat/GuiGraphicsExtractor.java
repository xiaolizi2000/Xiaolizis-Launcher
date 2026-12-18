package com.xiaolizi.companion.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * 26.x 的 GuiGraphicsExtractor 在 1.20/1.21 上的适配实现。
 *
 * <p>26.x 把 GUI 绘制改成了「渲染状态提取器」，方法名也从 drawString 变成 text、
 * blit 的 UV 改成 0~1 归一化。这里把同一套调用翻译回旧版的 GuiGraphics，
 * 让 26.x 的界面代码可以原样在旧版本编译、运行。</p>
 */
public class GuiGraphicsExtractor {

    private final GuiGraphics graphics;

    public GuiGraphicsExtractor(GuiGraphics graphics) {
        this.graphics = graphics;
    }

    /** 底层的旧版绘制对象，给还没迁移的旧界面用。 */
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
        graphics.drawCenteredString(font, text, x, y, color);
    }

    public void centeredText(Font font, Component text, int x, int y, int color) {
        graphics.drawCenteredString(font, text, x, y, color);
    }

    public void centeredText(Font font, FormattedCharSequence text, int x, int y, int color) {
        graphics.drawCenteredString(font, text, x, y, color);
    }

    // ---------------------------------------------------------------- 纹理

    /** 归一化 UV 的 blit：26.x 用 0~1 的比例，旧版要像素，这里按贴图尺寸换算。 */
    public void blit(ResourceLocation texture, int x1, int y1, int x2, int y2,
                     float u0, float u1, float v0, float v1) {
        int tw = 256;
        int th = 256;
        try {
            AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
            if (tex instanceof net.minecraft.client.renderer.texture.DynamicTexture dynamic) {
                tw = Math.max(1, dynamic.getPixels().getWidth());
                th = Math.max(1, dynamic.getPixels().getHeight());
            }
        } catch (Throwable ignored) {
            // 拿不到尺寸就按 256 处理：我们自己的整图 UV 都是 0~1，结果一致。
        }
        graphics.blit(texture, x1, y1, x2 - x1, y2 - y1,
                (int) (u0 * tw), (int) (v0 * th),
                Math.max(1, (int) ((u1 - u0) * tw)), Math.max(1, (int) ((v1 - v0) * th)),
                tw, th);
    }

    public void blitSprite(ResourceLocation sprite, int x, int y, int w, int h) {
        graphics.blitSprite(sprite, x, y, w, h);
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
        graphics.renderTooltip(font, text, x, y);
    }

    public void setTooltipForNextFrame(Font font, List<Component> lines, int x, int y) {
        graphics.renderTooltip(font, lines, java.util.Optional.empty(), x, y);
    }

    /** 2D 变换栈：把 26.x 的 Matrix3x2fStack 语义映射到旧版 PoseStack。 */
    public static final class Pose {
        private final PoseStack stack;

        Pose(PoseStack stack) {
            this.stack = stack;
        }

        public void pushMatrix() {
            stack.pushPose();
        }

        public void pushPose() {
            stack.pushPose();
        }

        public void popPose() {
            stack.popPose();
        }

        public void popMatrix() {
            stack.popPose();
        }

        public void translate(float x, float y) {
            stack.translate(x, y, 0f);
        }

        public void translate(float x, float y, float z) {
            stack.translate(x, y, z);
        }

        public void scale(float sx, float sy) {
            stack.scale(sx, sy, 1f);
        }

        public void scale(float sx, float sy, float sz) {
            stack.scale(sx, sy, sz);
        }

        public void rotate(float radians) {
            stack.mulPose(Axis.ZP.rotation(radians));
        }

        public void mulPose(Axis axis, float radians) {
            stack.mulPose(axis.rotation(radians));
        }

        public void mulPose(org.joml.Quaternionf rotation) {
            stack.mulPose(rotation);
        }

        public PoseStack raw() {
            return stack;
        }
    }
}
