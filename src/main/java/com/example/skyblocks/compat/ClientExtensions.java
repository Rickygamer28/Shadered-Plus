package com.example.skyblocks.compat;

import com.example.skyblocks.SkyBlocksMod;
import java.lang.reflect.Field;
import net.minecraft.world.item.Item;
import net.minecraftforge.fluids.FluidType;

/**
 * 1.21's RegisterClientExtensionsEvent on 1.20.1: an item's (or fluid type's) client extensions are what Forge keeps in
 * its renderProperties (set from initializeClient), so they're put there.
 */
public final class ClientExtensions {
    private ClientExtensions() {}

    public static void registerItem(Object extensions, Item... items) {
        for (Item item : items) {
            set(Item.class, item, extensions);
        }
    }

    public static void registerFluidType(Object extensions, FluidType... types) {
        for (FluidType type : types) {
            set(FluidType.class, type, extensions);
        }
    }

    private static void set(Class<?> owner, Object target, Object value) {
        try {
            Field f = owner.getDeclaredField("renderProperties");
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            SkyBlocksMod.LOGGER.error("Shadered+: couldn't give {} its client extensions", target, e);
        }
    }
}
