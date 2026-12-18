package com.xiaolizi.companion;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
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
 * 遗体渲染（1.21.1 版）。
 *
 * <p>{@link CorpseEntity} 故意不是 LivingEntity，所以拿不到 {@code PlayerModel<T>}
 * 那套泛型渲染器。这里改成直接烘一份玩家模型（{@link ModelLayers#PLAYER}），
 * 手工把 {@link ModelPart} 摆成平躺姿态再画：贴图走玩家皮肤，姿态不走任何动画系统，
 * 所以 Fresh Animations 这类资源包也不会来抢。</p>
 */
public class CorpseRenderer extends EntityRenderer<CorpseEntity> {

    private final ModelPart root;
    private final ModelPart head;

    public CorpseRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.root = context.bakeLayer(ModelLayers.PLAYER);
        this.head = this.root.getChild("head");
        this.shadowRadius = 0.5F;
    }

    @Override
    public ResourceLocation getTextureLocation(CorpseEntity corpse) {
        return DefaultPlayerSkin.get(corpse.ownerId()).texture();
    }

    @Override
    public void render(CorpseEntity corpse, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        pose.pushPose();
        // 平躺：先绕 Y 转到朝向，再绕 X 放倒，然后整体压到地面
        pose.mulPose(Axis.YP.rotationDegrees(180F - entityYaw));
        pose.translate(0F, 1.45F, 0F);
        pose.mulPose(Axis.XP.rotationDegrees(-90F));
        pose.scale(1F, 1F, 1F);
        // 模型默认以脚为原点竖着站，放倒后要往回收半身高
        pose.translate(0F, -0.9F, 0F);

        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(corpse)));
        Matrix4f matrix = pose.last().pose();
        for (ModelPart part : root.getAllParts().toList()) {
            part.render(pose, vc, packedLight, OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();

        super.render(corpse, entityYaw, partialTick, pose, buffers, packedLight);
    }
}
