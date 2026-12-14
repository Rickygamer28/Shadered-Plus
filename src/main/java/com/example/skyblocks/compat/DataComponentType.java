package com.example.skyblocks.compat;

import com.google.common.collect.MapMaker;
import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 1.21's item data components on 1.20.1: a value kept in the stack's NBT (under the component's name, written with its
 * codec), read back through a small cache so reading it every frame stays cheap. For the code ported from 1.21.1
 * ({@code stack.get(TYPE)} becomes {@code TYPE.get(stack)}).
 */
public class DataComponentType<T> {
    @Nullable
    private final Codec<T> codec;
    String name = "unnamed";
    private final Map<Tag, Object> decoded = new MapMaker().weakKeys().concurrencyLevel(2).makeMap();

    protected DataComponentType(@Nullable Codec<T> codec) {
        this.codec = codec;
    }

    public static <T> Builder<T> builder() {
        return new Builder<>();
    }

    public static final class Builder<T> {
        private Codec<T> codec;

        public Builder<T> persistent(Codec<T> codec) {
            this.codec = codec;
            return this;
        }

        public Builder<T> networkSynchronized(Object streamCodec) {
            return this;
        }

        public Builder<T> cacheEncoding() {
            return this;
        }

        public DataComponentType<T> build() {
            return new DataComponentType<>(codec);
        }
    }

    public String name() {
        return name;
    }

    @SuppressWarnings("unchecked")
    @Nullable
    public T get(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || codec == null || !tag.contains(name)) {
            return null;
        }
        Tag t = tag.get(name);
        Object v = decoded.get(t);
        if (v == null) {
            v = codec.parse(NbtOps.INSTANCE, t).resultOrPartial(e -> {
            }).orElse(null);
            if (v == null) {
                return null;
            }
            decoded.put(t, v);
        }
        return (T) v;
    }

    public T getOrDefault(ItemStack stack, T fallback) {
        T v = get(stack);
        return v != null ? v : fallback;
    }

    public boolean has(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(name);
    }

    @Nullable
    public T set(ItemStack stack, @Nullable T value) {
        T old = get(stack);
        if (value == null) {
            remove(stack);
            return old;
        }
        if (codec == null) {
            return old;
        }
        Tag t = codec.encodeStart(NbtOps.INSTANCE, value).resultOrPartial(e -> {
        }).orElse(null);
        if (t != null) {
            stack.getOrCreateTag().put(name, t);
            decoded.put(t, value);
        }
        return old;
    }

    @Nullable
    public T remove(ItemStack stack) {
        T old = get(stack);
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            tag.remove(name);
            if (tag.isEmpty()) {
                stack.setTag(null);
            }
        }
        return old;
    }

    public T update(ItemStack stack, T fallback, UnaryOperator<T> f) {
        T v = f.apply(getOrDefault(stack, fallback));
        set(stack, v);
        return v;
    }

    /** Copies it from one stack to another (1.21's copying a component). */
    public void copy(ItemStack from, ItemStack to) {
        T v = get(from);
        if (v == null) {
            remove(to);
        } else {
            set(to, v);
        }
    }
}
