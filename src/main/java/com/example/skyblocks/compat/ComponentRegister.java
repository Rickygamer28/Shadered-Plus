package com.example.skyblocks.compat;

import java.util.function.Supplier;

/** Names 1.21-style item data components (1.20.1 has no registry for them: they live in the stack's NBT). */
public final class ComponentRegister {
    public <T> Supplier<DataComponentType<T>> register(String name, Supplier<DataComponentType<T>> factory) {
        DataComponentType<T> type = factory.get();
        type.name = "skyblocks:" + name;
        return () -> type;
    }

    public void register(Object modEventBus) {
    }
}
