package com.optimizecore.mixin;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读粒子坐标用的访问器。
 *
 * <p>{@code Particle} 的 {@code x / y / z} 是 {@code protected}，同包才能直接读，
 * mixin 里用 {@code @Accessor} 生成一个接口拿到它们，避免写一堆反射。
 * 这三个字段在 1.20.x ~ 26.4 全系列都是同名 {@code protected double}，
 * 所以这一份访问器可以跨版本复用。</p>
 */
@Mixin(Particle.class)
public interface ParticleAccessMixin {

    @Accessor("x")
    double xiaolizi$x();

    @Accessor("y")
    double xiaolizi$y();

    @Accessor("z")
    double xiaolizi$z();
}
