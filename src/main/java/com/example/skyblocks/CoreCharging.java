package com.example.skyblocks;

import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Wireless charging: a player's gear that holds energy (tools, armour, anything in their inventory) charged from the power
 * core they've chosen on its screen (CoreNetworks), once a second, while they're in its range (PowerCoreBlockEntity
 * .chargeRange: 64 blocks alone, more in a chamber - anywhere, from the biggest) and it's loaded.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class CoreCharging {
    private CoreCharging() {}

    /** Most put into each thing a second (FE). */
    public static final int PER_ITEM = 100_000;

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || (p.tickCount + p.getId()) % 20 != 0 || p.isSpectator()) {
            return;
        }
        GlobalPos from = CoreNetworks.get(p.server).chargingFrom(p.getUUID());
        if (from == null) {
            return;
        }
        PowerCoreBlockEntity core = CoreNetworks.loaded(p.server, from);
        if (core == null || core.energy() <= 0) {
            return;
        }
        int range = core.chargeRange();
        if (range >= 0 && (!p.level().dimension().equals(from.dimension()) || from.pos().distToCenterSqr(p.position()) > (double) range * range)) {
            return;
        }
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && core.energy() > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            IEnergyStorage e = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            if (e == null || !e.canReceive() || e.getEnergyStored() >= e.getMaxEnergyStored()) {
                continue;
            }
            int offer = (int) Math.min(PER_ITEM, core.energy());
            int can = e.receiveEnergy(offer, true);
            if (can > 0) {
                int took = e.receiveEnergy((int) core.extract(can, false), false);
                if (took < can) {
                    core.insert(can - took, false); // (back, if it took less than it said)
                }
            }
        }
    }
}
