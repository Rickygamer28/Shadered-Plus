package com.example.skyblocks.compat;

import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** 1.21's CustomData (a stack's custom NBT), on 1.20.1's stack tag. */
public final class CustomData {
    public static final CustomData EMPTY = new CustomData(new CompoundTag());
    private final CompoundTag tag;

    private CustomData(CompoundTag tag) {
        this.tag = tag;
    }

    public static CustomData of(CompoundTag tag) {
        return new CustomData(tag.copy());
    }

    public CompoundTag copyTag() {
        return tag.copy();
    }

    public CompoundTag getUnsafe() {
        return tag;
    }

    public boolean isEmpty() {
        return tag.isEmpty();
    }

    public boolean contains(String key) {
        return tag.contains(key);
    }

    /** Changes a stack's custom data (1.21: CustomData.update(DataComponents.CUSTOM_DATA, stack, f)). */
    public static void update(Object type, ItemStack stack, Consumer<CompoundTag> f) {
        f.accept(stack.getOrCreateTag());
    }
}
