package net.neoforged.neoforge.common;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SimpleEventBus;

public final class NeoForge {
    /** 字段类型必须是 IEventBus：模组字节码按真实 NeoForge 的 Lnet/neoforged/bus/api/IEventBus; 取值。 */
    public static final IEventBus EVENT_BUS = new SimpleEventBus();

    private NeoForge() {}
}
