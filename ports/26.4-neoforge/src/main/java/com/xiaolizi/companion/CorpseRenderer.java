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
import net.minecraft.client.renderer.state.level.CameraRenderState;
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
        this.wide = new CorpsePlayerModel(context.bakeLayer(ModelLayers.PLAYER), false);
        this.slim = new CorpsePlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        this.shadowRadius = 0.5F;
        this.shadowStrength = 0.6F;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        var renderers = net.neoforged.neoforge.client.registries.DependentDeferredRegister
                .createEntityRenderers(XiaoliziCompanion.MODID);
        net.minecraft.client.renderer.entity.EntityRendererProvider<CorpseEntity> provider = CorpseRenderer::new;
        // 构造阶段 CorpseSystem.CORPSE 还是 null（实体类型要等 RegisterEvent 才造出来），
        // 而 DependentDeferredRegister 只从 Holder 里取 id，所以这里直接按同一个 id 名注册。
        renderers.register("corpse", () -> provider);
        renderers.register(modBus);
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

        // 姿态由 CorpsePlayerModel.setupAnim 统一接管：submitModel 在真正绘制时会再调用一次
        // setupAnim，所以任何在 submit 里临时改的旋转都会被覆盖，必须写进模型子类里。
        model.setupAnim(this.pose);

        poseStack.pushPose();
        // 让遗体仰面平躺：头朝玩家死亡时的朝向，脸朝天。
        // XP +90 把模型 +Y（身高方向）转到 +Z、把脸（-Z）转到 +Y；
        // 再用 YP(-yRot) 把身长方向对齐死亡朝向（不是原版实体用的 180-yRot，那会头脚相反）。
        // translate 在旋转后的局部坐标里生效：-0.9 沿身长居中；
        // 局部 Z 是厚度方向，-0.13 才够把 0.25 厚的身体整个抬到地面上，
        // 之前只抬 0.05，手臂和腿有一截埋在地里，看着像被截断。
        poseStack.rotateDegrees(Axis.YP, -state.yRot);
        poseStack.rotateDegrees(Axis.XP, 90.0F);
        poseStack.translate(0.0F, -0.9F, -0.13F);
        collector.submitModel(model, this.pose, poseStack,
                RenderTypes.entityCutout(skin.body().texturePath()),
                state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        poseStack.popPose();
    }

    /**
     * 遗体专用人形模型。submitModel 每次绘制都会重新调用 setupAnim，
     * 所以把「四肢可见 + 摊平后向外摊开」的固定姿态写进这里，而不是提交前临时改。
     */
    private static final class CorpsePlayerModel extends PlayerModel {
        CorpsePlayerModel(net.minecraft.client.model.geom.ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(AvatarRenderState state) {
            super.setupAnim(state);
            this.head.setRotation(0.0F, 0.0F, 0.0F);
            this.body.setRotation(0.0F, 0.0F, 0.0F);
            // 自然躺姿：不再摆成僵硬的“大”字，而是双臂松垂在身侧、略微外张，
            // 两腿错开一点，头微微偏向一侧。四肢仍全部可见，但不会像标本一样对称。
            // 枢轴在 -X 的右肢用正 zRot 才会向外（负 zRot 会转进躯干里）；左肢相反。
            this.head.setRotation(0.0F, 0.40F, 0.05F);
            this.rightArm.setRotation(-0.05F, -0.10F, 0.52F);
            this.leftArm.setRotation(0.05F, 0.12F, -0.38F);
            this.rightLeg.setRotation(0.0F, 0.04F, 0.19F);
            this.leftLeg.setRotation(0.0F, -0.08F, -0.36F);
            // 旁观者模式下 26.3 会隐藏身体四肢，这里无条件放出来。
            this.head.visible = true;
            this.body.visible = true;
            this.rightArm.visible = true;
            this.leftArm.visible = true;
            this.rightLeg.visible = true;
            this.leftLeg.visible = true;
            this.hat.visible = true;
            this.jacket.visible = true;
            this.rightSleeve.visible = true;
            this.leftSleeve.visible = true;
            this.rightPants.visible = true;
            this.leftPants.visible = true;
        }
    }

    public static class CorpseRenderState extends EntityRenderState {
        public float yRot;
        public String ownerName = "";
        public java.util.UUID ownerUuid = new java.util.UUID(0L, 0L);
        public Supplier<PlayerSkin> skin;
    }
}
