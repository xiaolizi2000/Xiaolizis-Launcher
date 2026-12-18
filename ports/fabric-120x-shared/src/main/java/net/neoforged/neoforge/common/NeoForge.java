package net.neoforged.neoforge.common;

import net.neoforged.bus.api.SimpleEventBus;

public final class NeoForge {
    public static final SimpleEventBus EVENT_BUS = new SimpleEventBus();

    private NeoForge() {}
}
