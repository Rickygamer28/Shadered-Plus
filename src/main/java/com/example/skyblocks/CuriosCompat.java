package com.example.skyblocks;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.items.IItemHandler;

/**
 * Curios, if it's there (not needed): the stacks in someone's curio slots - so a pocket player worn in its own slot
 * (data/skyblocks/curios) plays like one carried. Reached by reflection, so the mod needs nothing of Curios to build or run.
 */
public final class CuriosCompat {
    /** Where a curio slot's stack is said to be, in TabletPayload's numbering (10000 on: the curio slots, in order). */
    public static final int FIRST = 10000;
    private static Method inventory, equipped;
    private static boolean tried, broken;

    private CuriosCompat() {}

    private static boolean ready() {
        if (!tried) {
            tried = true;
            try {
                if (ModList.get() != null && ModList.get().isLoaded("curios")) {
                    inventory = Class.forName("top.theillusivec4.curios.api.CuriosApi").getMethod("getCuriosInventory", LivingEntity.class);
                    equipped = Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler").getMethod("getEquippedCurios");
                }
            } catch (Throwable t) {
                SkyBlocksMod.LOGGER.warn("Shadered+: Curios is here but couldn't be read ({}) - pocket players in curio slots won't play", t.toString());
                inventory = null;
            }
        }
        return inventory != null && !broken;
    }

    /** The stacks in someone's curio slots (the stacks themselves), in order; none without Curios. */
    public static List<ItemStack> stacks(LivingEntity e) {
        if (e == null || !ready()) return List.of();
        try {
            Object got = inventory.invoke(null, e);
            // (Curios 5 for 1.20.1 hands back a LazyOptional; newer ones an Optional)
            Optional<?> inv = got instanceof Optional<?> o ? o
                    : got instanceof net.minecraftforge.common.util.LazyOptional<?> lo ? lo.resolve() : Optional.empty();
            if (inv.isEmpty()) return List.of();
            Object items = equipped.invoke(inv.get());
            if (!(items instanceof IItemHandler h)) return List.of();
            List<ItemStack> out = new ArrayList<>(h.getSlots());
            for (int i = 0; i < h.getSlots(); i++) out.add(h.getStackInSlot(i));
            return out;
        } catch (Throwable t) {
            broken = true;
            SkyBlocksMod.LOGGER.warn("Shadered+: couldn't read Curios slots ({}) - pocket players in them won't play", t.toString());
            return List.of();
        }
    }
}
