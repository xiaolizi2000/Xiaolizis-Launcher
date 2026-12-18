package com.xiaolizi.companion;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * 眨眼层（1.21.1 版）。
 *
 * <p>26.x 把模型提交挪进了 {@code SubmitNodeCollector}，1.21.1 还是一条
 * {@link VertexConsumer} 管到底。所以这里不用 submitModelPart，而是把
 * {@link PoseStack} 转到头部坐标系之后，在脸的正面直接画两片带 alpha 的四边形当眼睑：
 * 位置、大小、颜色、节奏全部来自 {@link BlinkStyle}，编辑器里调什么，脸上就是什么。</p>
 */
public class BlinkLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    /** 一次眨眼占周期的比例。 */
    private static final float BLINK_SPAN = 0.12F;

    public BlinkLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (!CompanionConfig.kidsBlink()) return;
        BlinkStyle.Entry style = BlinkStyle.get(player.getSkin());
        if (style == null) return;

        float close = closure(player, style, partialTick);
        if (close <= 0.01F) return;

        int base = style.argb();
        int alpha = (int) (((base >>> 24) & 0xFF) * close);
        if (alpha <= 2) return;
        int argb = (alpha << 24) | (base & 0xFFFFFF);

        ResourceLocation texture = player.getSkin().texture();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(texture));

        pose.pushPose();
        // 转到头部坐标系：之后所有坐标都按“脸正面 8×8 像素”来算
        getParentModel().head.translateAndRotate(pose);
        var matrix = pose.last().pose();

        float halfW = style.width / 2F;
        float h = Math.max(0.08F, style.height * close);
        float z = -4.02F - style.depth;
        drawEye(vc, matrix, argb, style.leftX - 4F, 8F - style.leftY, halfW, h, z);
        drawEye(vc, matrix, argb, style.rightX - 4F, 8F - style.rightY, halfW, h, z);
        pose.popPose();
    }

    /** 单只眼睑：以 (cx, cy) 为中心的矩形，贴在脸正面 z 处。 */
    private static void drawEye(VertexConsumer vc, org.joml.Matrix4f matrix, int argb,
                                float cx, float cy, float halfW, float halfH, float z) {
        float x0 = cx - halfW;
        float x1 = cx + halfW;
        float y0 = cy - halfH;
        float y1 = cy + halfH;
        vc.addVertex(matrix, x0, y0, z).setColor(argb).setUv(0F, 0F).setOverlay(0x0A).setLight(0xF000F0).setNormal(0F, 0F, -1F);
        vc.addVertex(matrix, x1, y0, z).setColor(argb).setUv(1F, 0F).setOverlay(0x0A).setLight(0xF000F0).setNormal(0F, 0F, -1F);
        vc.addVertex(matrix, x1, y1, z).setColor(argb).setUv(1F, 1F).setOverlay(0x0A).setLight(0xF000F0).setNormal(0F, 0F, -1F);
        vc.addVertex(matrix, x0, y1, z).setColor(argb).setUv(0F, 1F).setOverlay(0x0A).setLight(0xF000F0).setNormal(0F, 0F, -1F);
    }

    /**
     * 当前闭合程度 0..1。
     *
     * <p>周期取 {@link BlinkStyle.Entry#period}（毫秒），每次眨眼只在周期末尾占一小段，
     * 用正弦做对称开合，避免“啪”一下跳变。</p>
     */
    private static float closure(AbstractClientPlayer player, BlinkStyle.Entry style, float partialTick) {
        int period = Math.max(40, style.period);
        long time = (long) ((player.tickCount + partialTick) * 50L);
        float phase = (time % period) / (float) period;
        if (phase < 1F - BLINK_SPAN) return 0F;
        float local = (phase - (1F - BLINK_SPAN)) / BLINK_SPAN;
        return (float) Math.sin(local * Math.PI);
    }
}
