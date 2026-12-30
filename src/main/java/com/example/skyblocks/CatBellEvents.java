package com.example.skyblocks;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** A bell rung (right-clicked): the ringer's cats within 48 blocks come trotting over (OiiaCatEntity.bellRung). */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class CatBellEvents {
    private CatBellEvents() {}

    @SubscribeEvent
    public static void onUseOnBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide || event.getEntity().isShiftKeyDown()
                || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof net.minecraft.world.level.block.BellBlock)) {
            return;
        }
        OiiaCatEntity.bellRung(event.getLevel(), event.getPos(), event.getEntity());
    }
}
