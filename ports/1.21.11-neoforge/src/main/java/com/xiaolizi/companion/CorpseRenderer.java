package com.xiaolizi.companion;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.texture.OverlayTexture;import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import com.mojang.math.Axis;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 尸体渲染器：自己画 PlayerModel，不经过 AvatarRenderer。
 * 姿态在 setupAnim 之后被强制写死，任何行走/挥手数据都不会进入画面。
 */
public class CorpseRenderer extends EntityRenderer<CorpseEntity, CorpseRenderer.CorpseRenderState> {

    private final PlayerModel wide;
    private final PlayerModel slim;
    private final AvatarRenderState pose = new AvatarRenderState();
    private final Map<String, Supplier<PlayerSkin>> skins = new ConcurrentHashMap<>();

    public CorpseRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.wide = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false);
        this.slim = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        this.shadowRadius = 0.5F;
        this.shadowStrength = 0.6F;
    }

    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CorpseSystem.CORPSE, CorpseRenderer::new);
    }

    @Override
    public CorpseRenderState createRenderState() {
        return new CorpseRenderState();
    }

    @Override
    public void extractRenderState(CorpseEntity entity, CorpseRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.yRot = entity.getYRot();
        state.ownerName = entity.displayOwner();
        state.ownerUuid = entity.displayUuid();
        String key = entity.displayUuid() + "|" + state.ownerName;
        state.skin = skins.computeIfAbsent(key, k -> {
            GameProfile profile = new GameProfile(entity.displayUuid(), state.ownerName);
            try {
                return Minecraft.getInstance().getSkinManager().createLookup(profile, false);
            } catch (Throwable t) {
                return () -> DefaultPlayerSkin.get(entity.displayUuid());
            }
        });
    }

    @Override
    public void submit(CorpseRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
                       CameraRenderState camera) {
        PlayerSkin skin = state.skin == null ? DefaultPlayerSkin.get(state.ownerUuid) : state.skin.get();
        if (skin == null) skin = DefaultPlayerSkin.get(state.ownerUuid);
        PlayerModel model = skin.model() == PlayerModelType.SLIM ? this.slim : this.wide;

        // 1.21.11 不能子类化 PlayerModel，这里用全零状态拿到中立姿势：submitModel 绘制前会再调一次
        // setupAnim，所以躺姿只靠 setup 出来的中立四肢 + 这里的整体旋转。
        model.setupAnim(this.pose);

        poseStack.pushPose();
        // 让遗体仰面平躺：头朝玩家死亡时的朝向，脸朝天。
        // XP +90 把模型 +Y（身高方向）转到 +Z、把脸（-Z）转到 +Y；
        // 再用 YP(-yRot) 把身长方向对齐死亡朝向（不是原版实体用的 180-yRot，那会头脚相反）。
        // translate 在旋转后的局部坐标里生效：-0.9 沿身长居中；
        // 局部 Z 是厚度方向，-0.13 才够把 0.25 厚的身体整个抬到地面上，
        // 之前只抬 0.05，手臂和腿有一截埋在地里，看着像被截断。
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.yRot));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        poseStack.translate(0.0F, -0.9F, -0.13F);
        collector.submitModel(model, this.pose, poseStack,
                RenderTypes.entityCutout(skin.body().texturePath()),
                state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor, null);
        poseStack.popPose();
    }

    public static class CorpseRenderState extends EntityRenderState {
        public float yRot;
        public String ownerName = "";
        public java.util.UUID ownerUuid = new java.util.UUID(0L, 0L);
        public Supplier<PlayerSkin> skin;
    }
}
