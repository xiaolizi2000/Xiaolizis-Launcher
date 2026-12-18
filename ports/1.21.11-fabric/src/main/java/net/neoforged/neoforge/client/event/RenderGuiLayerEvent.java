package net.neoforged.neoforge.client.event;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

public abstract class RenderGuiLayerEvent {
    private final GuiGraphics graphics;
    private final Identifier name;

    protected RenderGuiLayerEvent(GuiGraphics graphics, Identifier name) {
        this.graphics = graphics;
        this.name = name;
    }

    public GuiGraphics getGuiGraphics() { return graphics; }
    public Identifier getName() { return name; }

    public static final class Pre extends RenderGuiLayerEvent {
        public Pre(GuiGraphics graphics, Identifier name) { super(graphics, name); }
    }

    public static final class Post extends RenderGuiLayerEvent {
        public Post(GuiGraphics graphics, Identifier name) { super(graphics, name); }
    }
}
