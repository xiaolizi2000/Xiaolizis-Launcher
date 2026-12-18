package net.neoforged.neoforge.attachment;

import java.util.function.Supplier;

public final class AttachmentType<T> {
    private final Supplier<T> defaultSupplier;

    private AttachmentType(Supplier<T> defaultSupplier) {
        this.defaultSupplier = defaultSupplier;
    }

    public T getDefault() {
        return defaultSupplier.get();
    }

    public static <T> Builder<T> builder(Supplier<T> defaultSupplier) {
        return new Builder<>(defaultSupplier);
    }

    public static final class Builder<T> {
        private final Supplier<T> defaultSupplier;

        private Builder(Supplier<T> defaultSupplier) {
            this.defaultSupplier = defaultSupplier;
        }

        public Builder<T> serialize(com.mojang.serialization.MapCodec<T> codec) {
            return this;
        }

        public Builder<T> serialize(Object codec) {
            return this;
        }

        public Builder<T> sync(net.minecraft.network.codec.StreamCodec<? super net.minecraft.network.RegistryFriendlyByteBuf, T> codec) {
            return this;
        }

        public Builder<T> sync(Object codec) {
            return this;
        }

        public Builder<T> copyOnDeath() {
            return this;
        }

        public AttachmentType<T> build() {
            return new AttachmentType<>(defaultSupplier);
        }
    }
}
