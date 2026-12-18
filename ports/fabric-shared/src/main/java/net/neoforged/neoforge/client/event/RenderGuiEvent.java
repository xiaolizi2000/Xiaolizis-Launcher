package net.neoforged.neoforge.client.event;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public final class RenderGuiEvent {
    private RenderGuiEvent() {}

    public static class Post {
        private final GuiGraphicsExtractor graphics;

        public Post(GuiGraphicsExtractor graphics) {
            this.graphics = graphics;
        }

        public GuiGraphicsExtractor getGuiGraphics() { return graphics; }
    }
}
