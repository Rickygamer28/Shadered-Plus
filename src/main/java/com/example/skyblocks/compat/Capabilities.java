package com.example.skyblocks.compat;

import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/** 1.21's block capabilities, on Forge's (for the code ported from 1.21.1; see {@link Caps}). */
public final class Capabilities {
    private Capabilities() {}

    public record BlockCap<T>(Capability<T> forge) {
    }

    public static final class ItemHandler {
        public static final BlockCap<net.minecraftforge.items.IItemHandler> BLOCK = new BlockCap<>(ForgeCapabilities.ITEM_HANDLER);
    }

    public static final class FluidHandler {
        public static final BlockCap<net.minecraftforge.fluids.capability.IFluidHandler> BLOCK = new BlockCap<>(ForgeCapabilities.FLUID_HANDLER);
    }

    public static final class EnergyStorage {
        public static final BlockCap<net.minecraftforge.energy.IEnergyStorage> BLOCK = new BlockCap<>(ForgeCapabilities.ENERGY);
    }
}
