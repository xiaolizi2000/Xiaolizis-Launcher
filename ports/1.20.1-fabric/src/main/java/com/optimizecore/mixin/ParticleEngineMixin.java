package com.optimizecore.mixin;

import com.optimizecore.OptimizeConfig;
import com.optimizecore.client.ParticleBudget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 客户端粒子闸门：距离剔除 + 每 tick 预算。
 *
 * <p>爆炸、岩浆、药水云、雪球雨这类高频粒子是低端显卡的主要卡顿源。
 * 原来只有「每 tick 总量上限」，这里在粒子创建入口补一层距离判断：
 * 超过 {@code particleDistanceCullDistance} 的粒子直接不创建——
 * 它们本来也基本看不见，省下的是创建、tick、上传顶点整条成本。</p>
 *
 * <p>注入用显式描述符 {@code add(Particle)V}：旧写法只写方法名不带参数，
 * mixin 对不上描述符会静默跳过（require = 0），等于这条优化从没生效过。</p>
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {

    @Inject(
            method = "method_3058(Lnet/minecraft/class_703;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false,
            require = 0)
    private void optimizecore$gateParticles(Particle particle, CallbackInfo ci) {
        if (com.optimizecore.Compat.sodium()) return;
        OptimizeConfig.Values cfg = OptimizeConfig.get();
        if (cfg.particleDistanceCull) {
            double max = cfg.particleDistanceCullDistance;
            Minecraft mc = Minecraft.getInstance();
            if (max > 0.0D && mc.player != null) {
                Vec3 eye = mc.player.getEyePosition();
                ParticleAccessMixin p = (ParticleAccessMixin) (Object) particle;
                double dx = p.xiaolizi$x() - eye.x;
                double dy = p.xiaolizi$y() - eye.y;
                double dz = p.xiaolizi$z() - eye.z;
                if (dx * dx + dy * dy + dz * dz > max * max) {
                    ci.cancel();
                    return;
                }
            }
        }
        if (ParticleBudget.reject()) {
            ci.cancel();
        }
    }
}
