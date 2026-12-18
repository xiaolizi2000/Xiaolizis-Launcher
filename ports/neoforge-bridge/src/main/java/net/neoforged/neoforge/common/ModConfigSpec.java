package net.neoforged.neoforge.common;

import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 兼容层：保留原 NeoForge 配置写法。
 * 值保存在内存中；持久化由 CompanionConfig 负责。
 * 这里的签名刻意对齐真实 NeoForge 26.3 的擦除签名（define(String,Object) 等），
 * 否则模组 jar 是编译在真 API 上的，运行时 invokevirtual 会 NoSuchMethodError。
 */
public final class ModConfigSpec implements IConfigSpec {
    private final List<ConfigValue<?>> values;

    public ModConfigSpec() { this(new ArrayList<>()); }
    ModConfigSpec(List<ConfigValue<?>> values) { this.values = values; }

    @Override
    public boolean isEmpty() { return values.isEmpty(); }

    @Override
    public void validateSpec(ModConfig config) { }

    public boolean isLoaded() { return true; }
    public void save() { }
    public void afterReload() { }
    public void resetCaches(RestartType type) { }
    public String getLevelComment(List<String> path) { return null; }
    public String getLevelTranslationKey(List<String> path) { return null; }

    public static class ConfigValue<T> implements Supplier<T> {
        private final T defaultValue;
        private volatile T value;
        private final List<String> path;

        ConfigValue(List<String> path, T value) {
            this.path = path;
            this.defaultValue = value;
            this.value = value;
        }

        public T get() { return value; }
        public T getDefault() { return defaultValue; }
        public T getRaw() { return value; }
        public void set(T value) { this.value = value; }
        public void clearCache() { }
        public void save() { }
        public List<String> getPath() { return path; }
        public ValueSpec getSpec() { return new ValueSpec(); }
        public Builder next() { return new Builder(); }
    }

    public static class BooleanValue extends ConfigValue<Boolean> {
        BooleanValue(List<String> path, boolean value) { super(path, value); }
    }

    public static class IntValue extends ConfigValue<Integer> {
        IntValue(List<String> path, int value) { super(path, value); }
    }

    public static class LongValue extends ConfigValue<Long> {
        LongValue(List<String> path, long value) { super(path, value); }
    }

    public static class DoubleValue extends ConfigValue<Double> {
        DoubleValue(List<String> path, double value) { super(path, value); }
    }

    public static class EnumValue<V extends Enum<V>> extends ConfigValue<V> {
        EnumValue(List<String> path, V value) { super(path, value); }
    }

    public static class ValueSpec {
        public String getComment() { return null; }
        public String getTranslationKey() { return null; }
        public RestartType restartType() { return RestartType.NONE; }
        public Class<?> getClazz() { return Object.class; }
        public boolean test(Object value) { return true; }
        public Object correct(Object value) { return value; }
        public Object getDefault() { return null; }
    }

    public static class Range<V extends Comparable<? super V>> {
        public Range(V min, V max) { }
    }

    public enum RestartType { NONE, WORLD, GAME }

    public static class Builder {
        private final List<ConfigValue<?>> values = new ArrayList<>();
        private final List<String> path = new ArrayList<>();
        private String comment = "";

        public Builder comment(String comment) { this.comment = comment; return this; }
        public Builder comment(String... comments) { this.comment = String.join("\n", comments); return this; }
        public Builder translation(String key) { return this; }
        public Builder worldRestart() { return this; }
        public Builder gameRestart() { return this; }
        public Builder push(String key) { path.add(key); return this; }
        public Builder push(List<String> keys) { path.addAll(keys); return this; }
        public Builder pop() { if (!path.isEmpty()) path.remove(path.size() - 1); return this; }
        public Builder pop(int count) { for (int i = 0; i < count && !path.isEmpty(); i++) pop(); return this; }

        private List<String> full(String key) {
            List<String> result = new ArrayList<>(path);
            result.add(key);
            return result;
        }

        private <V extends ConfigValue<?>> V add(V value) {
            values.add(value);
            return value;
        }

        // ---- 泛型主入口（擦除后是 define(String, Object)）----
        public <T> ConfigValue<T> define(String key, T defaultValue) {
            return add(new ConfigValue<>(full(key), defaultValue));
        }

        public <T> ConfigValue<T> define(List<String> key, T defaultValue) {
            return add(new ConfigValue<>(key, defaultValue));
        }

        public <T> ConfigValue<T> define(String key, T defaultValue, Predicate<Object> validator) {
            return define(key, defaultValue);
        }

        public <T> ConfigValue<T> define(String key, Supplier<T> defaultValue, Predicate<Object> validator) {
            return define(key, defaultValue.get());
        }

        // ---- 特化入口 ----
        public BooleanValue define(String key, boolean defaultValue) {
            return add(new BooleanValue(full(key), defaultValue));
        }

        public BooleanValue define(List<String> key, boolean defaultValue) {
            return add(new BooleanValue(key, defaultValue));
        }

        public BooleanValue define(String key, Supplier<Boolean> defaultValue) {
            return define(key, defaultValue.get().booleanValue());
        }

        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(String key, V defaultValue, V min, V max, Class<V> clazz) {
            return define(key, defaultValue);
        }

        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(List<String> key, V defaultValue, V min, V max, Class<V> clazz) {
            return define(key, defaultValue);
        }

        public <V extends Comparable<? super V>> ConfigValue<V> defineInRange(String key, Supplier<V> defaultValue, V min, V max, Class<V> clazz) {
            return define(key, defaultValue.get());
        }

        public IntValue defineInRange(String key, int defaultValue, int min, int max) {
            return add(new IntValue(full(key), defaultValue));
        }

        public IntValue defineInRange(List<String> key, int defaultValue, int min, int max) {
            return add(new IntValue(key, defaultValue));
        }

        public IntValue defineInRange(String key, Supplier<Integer> defaultValue, int min, int max) {
            return defineInRange(key, defaultValue.get().intValue(), min, max);
        }

        public DoubleValue defineInRange(String key, double defaultValue, double min, double max) {
            return add(new DoubleValue(full(key), defaultValue));
        }

        public DoubleValue defineInRange(List<String> key, double defaultValue, double min, double max) {
            return add(new DoubleValue(key, defaultValue));
        }

        public DoubleValue defineInRange(String key, Supplier<Double> defaultValue, double min, double max) {
            return defineInRange(key, defaultValue.get().doubleValue(), min, max);
        }

        public LongValue defineInRange(String key, long defaultValue, long min, long max) {
            return add(new LongValue(full(key), defaultValue));
        }

        public LongValue defineInRange(List<String> key, long defaultValue, long min, long max) {
            return add(new LongValue(key, defaultValue));
        }

        public <T> ConfigValue<T> defineInList(String key, T defaultValue, Collection<? extends T> acceptable) {
            return define(key, defaultValue);
        }

        public <T> ConfigValue<List<? extends T>> defineList(String key, List<? extends T> defaultValue, Predicate<Object> elementValidator) {
            return add(new ConfigValue<List<? extends T>>(full(key), defaultValue));
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String key, List<? extends T> defaultValue, Predicate<Object> elementValidator) {
            return add(new ConfigValue<List<? extends T>>(full(key), defaultValue));
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue) {
            return add(new EnumValue<>(full(key), defaultValue));
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, V... acceptable) {
            return defineEnum(key, defaultValue);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, V defaultValue, Collection<V> acceptable) {
            return defineEnum(key, defaultValue);
        }

        public <V extends Enum<V>> EnumValue<V> defineEnum(String key, Supplier<V> defaultValue, Class<V> clazz) {
            return defineEnum(key, defaultValue.get());
        }

        public ModConfigSpec build() {
            return new ModConfigSpec(values);
        }
    }
}
