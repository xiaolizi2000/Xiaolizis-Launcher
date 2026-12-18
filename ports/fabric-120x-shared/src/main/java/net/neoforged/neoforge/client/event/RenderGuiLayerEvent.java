package net.neoforged.neoforge.client.event;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public abstract class RenderGuiLayerEvent {
    private final GuiGraphics graphics;
    private final ResourceLocation name;

    protected RenderGuiLayerEvent(GuiGraphics graphics, ResourceLocation name) {
        this.graphics = graphics;
        this.name = name;
    }

    public GuiGraphics getGuiGraphics() { return graphics; }
    public ResourceLocation getName() { return name; }

    public static final class Pre extends RenderGuiLayerEvent {
        public Pre(GuiGraphics graphics, ResourceLocation name) { super(graphics, name); }
    }

    public static final class Post extends RenderGuiLayerEvent {
        public Post(GuiGraphics graphics, ResourceLocation name) { super(graphics, name); }
    }
}
