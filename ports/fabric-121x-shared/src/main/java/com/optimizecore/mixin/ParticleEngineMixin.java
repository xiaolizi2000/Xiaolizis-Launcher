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
 * 注入目标写 intermediary 名 method_3058 / class_703 并 remap = false：
 * 这几个工程的 mixin AP 在解析 add 的映射时会报 Unable to locate obfuscation mapping，
 * 而 tiny 表里方法映射本身是齐的（method_3058），所以绕过 AP 直接对运行时名生效。
 * 代价：只在生产环境（intermediary 运行时）触发，dev 环境不生效。
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {

    @Inject(
            method = "method_3058(Lnet/minecraft/class_703;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 0,
            remap = false)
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