package net.neoforged.neoforge.client.event;

import net.minecraft.client.input.KeyEvent;

public final class InputEvent {
    private InputEvent() {}

    public static class Key {
        private final int key;
        private final int scancode;
        private final int action;
        private final int modifiers;
        private final KeyEvent keyEvent;

        public Key(int key, int scancode, int action, int modifiers, KeyEvent keyEvent) {
            this.key = key;
            this.scancode = scancode;
            this.action = action;
            this.modifiers = modifiers;
            this.keyEvent = keyEvent;
        }

        public int getKey() { return key; }
        public int getScanCode() { return scancode; }
        public int getAction() { return action; }
        public int getModifiers() { return modifiers; }
        public KeyEvent getKeyEvent() { return keyEvent; }
    }

    public static final class MouseButton {
        private MouseButton() {}

        public static class Pre {
            private final int button;
            private final int action;
            private final int modifiers;
            private final double mouseX;
            private final double mouseY;

            public Pre(int button, int action, int modifiers, double mouseX, double mouseY) {
                this.button = button;
                this.action = action;
                this.modifiers = modifiers;
                this.mouseX = mouseX;
                this.mouseY = mouseY;
            }

            public int getButton() { return button; }
            public int getAction() { return action; }
            public int getModifiers() { return modifiers; }
            public double getMouseX() { return mouseX; }
            public double getMouseY() { return mouseY; }
        }
    }

    public static final class InteractionKeyMappingTriggered {
        private final boolean attack;
        private final boolean useItem;

        public InteractionKeyMappingTriggered(boolean attack, boolean useItem) {
            this.attack = attack;
            this.useItem = useItem;
        }

        public boolean isAttack() { return attack; }
        public boolean isUseItem() { return useItem; }
    }
}
