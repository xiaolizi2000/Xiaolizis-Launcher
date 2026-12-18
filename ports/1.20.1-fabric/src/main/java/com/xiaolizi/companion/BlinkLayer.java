package com.xiaolizi.companion;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import org.joml.Matrix4f;

/**
 * 眨眼（1.20.1 版）：在皮肤脸部坐标上叠两片可自定义的眼睑。
 *
 * <p>1.20.1 的 {@link RenderLayer} 还是 {@code render(PoseStack, MultiBufferSource, ...)}
 * 这一套，没有 26.3 的 {@code submitModelPart}，所以这里直接用顶点画两片四边形：
 * 位置、宽高、厚度、样式、颜色、频率都按皮肤存进 {@code config/xiaolizi-blink.json}，
 * 用编辑器直接拖。渲染只叠一层，不改皮肤、不改动作。</p>
 *
 * <p>坐标换算：皮肤脸部 8×8 像素，脸平面在 z=-4，头顶在 y=-8，
 * 所以模型坐标 {@code x = 像素x - 4}、{@code y = 像素y - 8}。</p>
 */
public class BlinkLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static final ResourceLocation WHITE =
            new ResourceLocation(XiaoliziCompanion.MODID, "textures/entity/eyelid_white.png");

    public BlinkLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (player == null) return;
        if (player.isInvisible() || player.isSpectator()) return;
        if (!player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return;
        if (!CompanionConfig.kidsBlink()) return;

        BlinkStyle.Entry style = BlinkStyle.get(player.getSkinTextureLocation());
        int period = Math.max(40, style.period);
        // 每个玩家错开相位，免得一整个世界同时眨眼
        float phase = ((ageInTicks + partialTick + player.getId() * 13.0F) % period) / period;
        float window = 4.0F / period;
        if (phase > window) return;
        float blink = (float) Math.sin(phase / window * Math.PI);
        if (blink <= 0.05F) return;

        int rgb = style.argb();
        int alpha = rgb >>> 24;
        int color = (alpha << 24) | (rgb & 0xFFFFFF);

        pose.pushPose();
        this.getParentModel().head.translateAndRotate(pose);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        float height = Math.max(0.1F, style.height * (style.style == BlinkStyle.STYLE_LASH ? 1.6F : 1.0F)) * blink;
        quad(pose, vc, style.leftX - 4.0F, style.leftY - 8.0F, style.width, height, style.depth, color, light);
        quad(pose, vc, style.rightX - 4.0F, style.rightY - 8.0F, style.width, height, style.depth, color, light);
        pose.popPose();
    }

    /** 一片朝向正前方的四边形（法线 -Z），中心 (cx, cy)，脸平面 z=-4。 */
    private static void quad(PoseStack pose, VertexConsumer vc, float cx, float cy,
                             float width, float height, float depth, int color, int light) {
        float x0 = cx - width / 2.0F;
        float x1 = cx + width / 2.0F;
        float y0 = cy - height / 2.0F;
        float y1 = cy + height / 2.0F;
        float z = -4.0F - Math.max(0.0F, depth);
        Matrix4f m = pose.last().pose();

        vc.vertex(m, x0, y1, z).color(color).uv(0.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(m, x1, y1, z).color(color).uv(1.0F, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(m, x1, y0, z).color(color).uv(1.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(0.0F, 0.0F, -1.0F).endVertex();
        vc.vertex(m, x0, y0, z).color(color).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(0.0F, 0.0F, -1.0F).endVertex();
    }
}
