package net.neoforged.neoforge.client.event;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

public abstract class ScreenEvent {
    private final Screen screen;
    private boolean canceled;

    protected ScreenEvent(Screen screen) {
        this.screen = screen;
    }

    public Screen getScreen() {
        return screen;
    }

    public boolean isCanceled() {
        return canceled;
    }

    public void setCanceled(boolean canceled) {
        this.canceled = canceled;
    }

    public static class Render extends ScreenEvent {
        private final GuiGraphicsExtractor graphics;
        private final int mouseX;
        private final int mouseY;
        private final float partialTick;

        public Render(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            super(screen);
            this.graphics = graphics;
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.partialTick = partialTick;
        }

        public GuiGraphicsExtractor getGuiGraphics() { return graphics; }
        public int getMouseX() { return mouseX; }
        public int getMouseY() { return mouseY; }
        public float getPartialTick() { return partialTick; }

        public static final class Pre extends Render {
            public Pre(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
                super(screen, graphics, mouseX, mouseY, partialTick);
            }
        }

        public static final class Post extends Render {
            public Post(Screen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
                super(screen, graphics, mouseX, mouseY, partialTick);
            }
        }
    }

    public static class KeyPressed extends ScreenEvent {
        private final KeyEvent keyEvent;

        public KeyPressed(Screen screen, KeyEvent keyEvent) {
            super(screen);
            this.keyEvent = keyEvent;
        }

        public KeyEvent getKeyEvent() { return keyEvent; }
        public int getKey() { return keyEvent.key(); }
        public int getModifiers() { return keyEvent.modifiers(); }

        public static final class Pre extends KeyPressed {
            public Pre(Screen screen, KeyEvent keyEvent) { super(screen, keyEvent); }
        }

        public static final class Post extends KeyPressed {
            public Post(Screen screen, KeyEvent keyEvent) { super(screen, keyEvent); }
        }
    }

    public static class MouseButtonPressed extends ScreenEvent {
        private final double mouseX;
        private final double mouseY;
        private final int button;

        public MouseButtonPressed(Screen screen, double mouseX, double mouseY, int button) {
            super(screen);
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.button = button;
        }

        public double getMouseX() { return mouseX; }
        public double getMouseY() { return mouseY; }
        public int getButton() { return button; }

        public static final class Pre extends MouseButtonPressed {
            public Pre(Screen screen, double mouseX, double mouseY, int button) {
                super(screen, mouseX, mouseY, button);
            }
        }

        public static final class Post extends MouseButtonPressed {
            public Post(Screen screen, double mouseX, double mouseY, int button) {
                super(screen, mouseX, mouseY, button);
            }
        }
    }

    public static class MouseButtonReleased extends ScreenEvent {
        private final double mouseX;
        private final double mouseY;
        private final int button;

        public MouseButtonReleased(Screen screen, double mouseX, double mouseY, int button) {
            super(screen);
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.button = button;
        }

        public double getMouseX() { return mouseX; }
        public double getMouseY() { return mouseY; }
        public int getButton() { return button; }

        public static final class Pre extends MouseButtonReleased {
            public Pre(Screen screen, double mouseX, double mouseY, int button) {
                super(screen, mouseX, mouseY, button);
            }
        }

        public static final class Post extends MouseButtonReleased {
            public Post(Screen screen, double mouseX, double mouseY, int button) {
                super(screen, mouseX, mouseY, button);
            }
        }
    }

    public static class MouseDragged extends ScreenEvent {
        private final double mouseX;
        private final double mouseY;
        private final int button;
        private final double dragX;
        private final double dragY;

        public MouseDragged(Screen screen, double mouseX, double mouseY, int button, double dragX, double dragY) {
            super(screen);
            this.mouseX = mouseX;
            this.mouseY = mouseY;
            this.button = button;
            this.dragX = dragX;
            this.dragY = dragY;
        }

        public double getMouseX() { return mouseX; }
        public double getMouseY() { return mouseY; }
        public int getButton() { return button; }
        public double getDragX() { return dragX; }
        public double getDragY() { return dragY; }

        public static final class Pre extends MouseDragged {
            public Pre(Screen screen, double mouseX, double mouseY, int button, double dragX, double dragY) {
                super(screen, mouseX, mouseY, button, dragX, dragY);
            }
        }
    }

    public static class Init extends ScreenEvent {
        public Init(Screen screen) { super(screen); }

        public static class Post extends Init {
            public Post(Screen screen) { super(screen); }

            public <T> void addListener(T listener) {
                // 26.3 的 addRenderableWidget 有交叉泛型约束，先不在这里强转。
            }
        }
    }
}

