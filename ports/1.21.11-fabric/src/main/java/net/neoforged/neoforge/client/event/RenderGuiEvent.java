package net.neoforged.neoforge.client.event;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

public final class RenderGuiEvent {
    private RenderGuiEvent() {}

    public static class Post {
        private final GuiGraphics graphics;

        public Post(GuiGraphics graphics) {
            this.graphics = graphics;
        }

        public GuiGraphics getGuiGraphics() { return graphics; }
    }
}
