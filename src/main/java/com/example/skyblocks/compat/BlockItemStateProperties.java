package com.example.skyblocks.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

/** 1.21's BlockItemStateProperties, on 1.20.1's BlockStateTag. */
public record BlockItemStateProperties(CompoundTag tag) {
    public static final BlockItemStateProperties EMPTY = new BlockItemStateProperties(new CompoundTag());

    @Nullable
    public <T extends Comparable<T>> T get(Property<T> property) {
        if (!tag.contains(property.getName())) {
            return null;
        }
        return property.getValue(tag.getString(property.getName())).orElse(null);
    }

    public <T extends Comparable<T>> BlockItemStateProperties with(Property<T> property, T value) {
        CompoundTag t = tag.copy();
        t.putString(property.getName(), property.getName(value));
        return new BlockItemStateProperties(t);
    }

    public BlockItemStateProperties with(Property<Boolean> property, boolean value) {
        return with(property, Boolean.valueOf(value));
    }

    public boolean isEmpty() {
        return tag.isEmpty();
    }
}
