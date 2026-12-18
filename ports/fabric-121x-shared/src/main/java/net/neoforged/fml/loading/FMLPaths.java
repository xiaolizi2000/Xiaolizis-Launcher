package net.neoforged.fml.loading;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;
import java.util.function.Supplier;

public final class FMLPaths {
    public static final Supplier<Path> GAMEDIR = () -> FabricLoader.getInstance().getGameDir();
    public static final Supplier<Path> CONFIGDIR = () -> FabricLoader.getInstance().getConfigDir();

    private FMLPaths() {}
}
