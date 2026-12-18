package net.neoforged.neoforge.common;

import java.util.ArrayList;
import java.util.List;

/**
 * 兼容层：保留原 NeoForge 配置写法。
 * 目前值保存在内存中；配置持久化由 CompanionConfig 负责。
 */
public final class ModConfigSpec {
    private final List<ConfigValue<?>> values;
    private ModConfigSpec(List<ConfigValue<?>> values) { this.values = values; }

    public void save() {
    }

    public static class ConfigValue<T> {
        private volatile T value;
        ConfigValue(T value) { this.value = value; }
        public T get() { return value; }
        public void set(T value) { this.value = value; }
    }

    public static final class IntValue extends ConfigValue<Integer> {
        IntValue(int value) { super(value); }
    }

    public static final class BooleanValue extends ConfigValue<Boolean> {
        BooleanValue(boolean value) { super(value); }
    }

    public static final class DoubleValue extends ConfigValue<Double> {
        DoubleValue(double value) { super(value); }
    }

    public static final class Builder {
        private final List<ConfigValue<?>> values = new ArrayList<>();

        public Builder comment(String comment) { return this; }
        public Builder push(String path) { return this; }
        public Builder pop() { return this; }

        public ConfigValue<String> define(String key, String defaultValue) {
            ConfigValue<String> value = new ConfigValue<>(defaultValue);
            values.add(value);
            return value;
        }

        public BooleanValue define(String key, boolean defaultValue) {
            BooleanValue value = new BooleanValue(defaultValue);
            values.add(value);
            return value;
        }

        public IntValue defineInRange(String key, int defaultValue, int min, int max) {
            IntValue value = new IntValue(defaultValue);
            values.add(value);
            return value;
        }

        public DoubleValue defineInRange(String key, double defaultValue, double min, double max) {
            DoubleValue value = new DoubleValue(defaultValue);
            values.add(value);
            return value;
        }

        public ModConfigSpec build() {
            return new ModConfigSpec(values);
        }
    }
}
