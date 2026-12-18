package net.neoforged.fml.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableCommentedConfig;

/**
 * 兼容层：NeoForge 的配置规格接口。
 *
 * <p>签名与真实类保持一致，这样用真 NeoForge 编译出来的 jar 才能链接上；
 * Fabric 这边配置由 {@code CompanionClientConfig} 自己持久化，所以这些方法都只做最小实现。
 */
public interface IConfigSpec {

    boolean isEmpty();

    void validateSpec(ModConfig config);

    default boolean isCorrect(UnmodifiableCommentedConfig config) {
        return true;
    }

    default void correct(CommentedConfig config) {
    }

    /** 真实类里还有一层 ILoadedConfig，这里用 Object 兜住，避免多造一个不可用的类型。 */
    default void acceptConfig(Object loaded) {
    }
}
