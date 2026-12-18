package com.xiaolizi.companion;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * 遗体渲染（1.20.1 版）。
 *
 * <p>{@link CorpseEntity} 故意不是 LivingEntity，{@code PlayerModel<T>} 的泛型要
 * {@code T extends LivingEntity}，套不上去。这里直接烘一份玩家模型（{@link ModelLayers#PLAYER}），
 * 手工把 {@link ModelPart} 摆成平躺姿态再画：贴图走玩家默认皮肤，姿态不走任何动画系统，
 * 所以 Fresh Animations 这类资源包也不会来抢。</p>
 */
public class CorpseRenderer extends EntityRenderer<CorpseEntity> {

    private final ModelPart root;

    public CorpseRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.root = context.bakeLayer(ModelLayers.PLAYER);
        this.shadowRadius = 0.5F;
    }

    @Override
    public ResourceLocation getTextureLocation(CorpseEntity corpse) {
        return DefaultPlayerSkin.getDefaultSkin(corpse.displayUuid());
    }

    @Override
    public void render(CorpseEntity corpse, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        pose.pushPose();
        // 平躺：先绕 Y 转到朝向，再绕 X 放倒，然后整体压到地面
        pose.mulPose(Axis.YP.rotationDegrees(180F - entityYaw));
        pose.translate(0F, 1.45F, 0F);
        pose.mulPose(Axis.XP.rotationDegrees(-90F));
        // 模型默认以脚为原点竖着站，放倒后要往回收半身高
        pose.translate(0F, -0.9F, 0F);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(corpse)));
        for (ModelPart part : this.root.getAllParts().toList()) {
            part.render(pose, vc, packedLight, OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();

        super.render(corpse, entityYaw, partialTick, pose, buffers, packedLight);
    }
}
