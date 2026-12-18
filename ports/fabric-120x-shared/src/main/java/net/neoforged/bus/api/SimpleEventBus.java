package net.neoforged.bus.api;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class SimpleEventBus implements IEventBus {
    private record Listener(Class<?> type, Consumer<Object> consumer) {}

    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    @Override
    @SuppressWarnings("unchecked")
    public <T> void addListener(Consumer<T> consumer) {
        listeners.add(new Listener(null, (Consumer<Object>) consumer));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> void addListener(Class<T> eventType, Consumer<T> consumer) {
        listeners.add(new Listener(eventType, (Consumer<Object>) consumer));
    }

    @Override
    public <T> void post(T event) {
        if (event == null) {
            return;
        }
        for (Listener listener : listeners) {
            if (listener.type() != null && !listener.type().isInstance(event)) {
                continue;
            }
            try {
                listener.consumer().accept(event);
            } catch (ClassCastException ignored) {
                // 无类型监听器收到别的事件时会在这里被跳过。
            }
        }
    }
}
