package net.neoforged.fml.loading;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

/**
 * 兼容层：真实 NeoForge 里 FMLPaths 是枚举，成员是 FMLPaths 常量，用 get() 取 Path。
 * 这里照抄枚举形状，否则模组字节码里的 GAMEDIR/CONFIGDIR 字段描述符对不上。
 */
public enum FMLPaths {
    GAMEDIR,
    JIJ_CACHEDIR,
    MODSDIR,
    CONFIGDIR,
    FMLCONFIG;

    public Path get() {
        FabricLoader loader = FabricLoader.getInstance();
        Path game = loader.getGameDir();
        return switch (this) {
            case GAMEDIR -> game;
            case JIJ_CACHEDIR -> game.resolve("jij-cache");
            case MODSDIR -> game.resolve("mods");
            case CONFIGDIR -> loader.getConfigDir();
            case FMLCONFIG -> loader.getConfigDir().resolve("fml.toml");
        };
    }

    public static void loadAbsolutePaths(Path gameDir) {
        // 兼容层不需要做绝对路径预置。
    }
}
