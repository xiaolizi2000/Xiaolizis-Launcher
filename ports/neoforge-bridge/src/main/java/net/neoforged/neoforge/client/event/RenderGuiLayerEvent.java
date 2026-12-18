package net.neoforged.neoforge.client.event;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public abstract class RenderGuiLayerEvent {
    private final GuiGraphicsExtractor graphics;
    private final Identifier name;

    protected RenderGuiLayerEvent(GuiGraphicsExtractor graphics, Identifier name) {
        this.graphics = graphics;
        this.name = name;
    }

    public GuiGraphicsExtractor getGuiGraphics() { return graphics; }
    public Identifier getName() { return name; }

    public static final class Pre extends RenderGuiLayerEvent {
        public Pre(GuiGraphicsExtractor graphics, Identifier name) { super(graphics, name); }
    }

    public static final class Post extends RenderGuiLayerEvent {
        public Post(GuiGraphicsExtractor graphics, Identifier name) { super(graphics, name); }
    }
}
