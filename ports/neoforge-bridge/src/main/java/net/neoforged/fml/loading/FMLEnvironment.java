package net.neoforged.fml.loading;

import net.neoforged.api.distmarker.Dist;

public final class FMLEnvironment {
    public static Dist getDist() {
        return Dist.CLIENT;
    }

    private FMLEnvironment() {}
}
