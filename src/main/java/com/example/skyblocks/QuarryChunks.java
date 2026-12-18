package com.example.skyblocks;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;

/** The quarry's chunk loader upgrade: the chunk it's digging in (and its own) kept loaded. */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class QuarryChunks {
    public static final TicketController CONTROLLER = new TicketController(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "quarry"),
            (level, tickets) -> tickets.getBlockTickets().forEach((owner, chunks) -> {
                // (on loading the world: a quarry no longer there - or no longer loading - lets go)
                if (!(level.getBlockEntity(owner) instanceof QuarryBlockEntity q) || !q.running() || !q.has(QuarryUpgradeItem.Kind.CHUNK_LOADER)) {
                    tickets.removeAllTickets(owner);
                }
            }));

    private QuarryChunks() {}

    @SubscribeEvent
    public static void register(RegisterTicketControllersEvent event) {
        event.register(CONTROLLER);
    }
}
