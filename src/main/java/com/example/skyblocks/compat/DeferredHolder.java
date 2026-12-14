package com.example.skyblocks.compat;

import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.RegistryObject;

/** 1.21's DeferredHolder, on a Forge RegistryObject (for the code ported from 1.21.1). */
public class DeferredHolder<R, T extends R> implements Supplier<T> {
    protected final RegistryObject<T> object;

    public DeferredHolder(RegistryObject<T> object) {
        this.object = object;
    }

    @Override
    public T get() {
        return object.get();
    }

    public T value() {
        return object.get();
    }

    public ResourceLocation getId() {
        return object.getId();
    }

    public ResourceKey<R> getKey() {
        @SuppressWarnings("unchecked")
        ResourceKey<R> k = (ResourceKey<R>) object.getKey();
        return k;
    }

    public boolean isBound() {
        return object.isPresent();
    }

    public boolean isPresent() {
        return object.isPresent();
    }

    public RegistryObject<T> registryObject() {
        return object;
    }
}
