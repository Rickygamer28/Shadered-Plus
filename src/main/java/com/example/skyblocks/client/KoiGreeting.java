package com.example.skyblocks.client;

import com.example.skyblocks.KoiPondBlockEntity;
import com.example.skyblocks.ModBlocks;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Koi that know you (you've fed that pond often lately - KoiPondBlockEntity.knows): walk up to its edge and they come
 * crowding over to you, up at the surface, mouths open - nothing thrown in. Once each time you come up to it.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class KoiGreeting {
    private KoiGreeting() {}

    /** The pond you were last by (its anchor; 0: none), and when each pond last greeted you (seconds). */
    private static long by;
    private static final java.util.Map<Long, Float> GREETED = new java.util.HashMap<>();

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.player.tickCount % 10 != 0) return;
        var player = mc.player;
        BlockPos me = player.blockPosition();
        // the nearest koi pond block round you (a few blocks, at your feet's level or just below)
        BlockPos near = null;
        double best = 3.2 * 3.2;
        for (BlockPos p : BlockPos.betweenClosed(me.offset(-3, -2, -3), me.offset(3, 1, 3))) {
            if (mc.level.getBlockState(p).getBlock() != ModBlocks.KOI_POND.get()) continue;
            double dx = Math.max(Math.abs(player.getX() - (p.getX() + 0.5)) - 0.5, 0), dz = Math.max(Math.abs(player.getZ() - (p.getZ() + 0.5)) - 0.5, 0);
            double d = dx * dx + dz * dz + Math.max(0, p.getY() - player.getY()) * 4;
            if (d < best) {
                best = d;
                near = p.immutable();
            }
        }
        if (near == null) {
            by = 0;
            return;
        }
        KoiPondRenderer.Pond pond = KoiPondRenderer.pond(mc.level, near, ModBlocks.KOI_POND.get());
        long anchor = pond.anchor();
        if (anchor == by) return; // (still by the same pond: greeted already as you came)
        float now = LavaLampRenderer.seconds();
        if (KoiPondRenderer.FOOD.busy(anchor) || !knowsMe(mc, pond)) return; // (busy with food, or they don't know you (yet): looked at again in a moment)
        by = anchor;
        Float last = GREETED.get(anchor);
        if (last != null && now - last < 30 && now >= last) return; // (only just came to you: not again so soon)
        // over to the edge nearest you: the nearest point inside any of its parts, a little in from the rim
        double bx = 0, bz = 0, bd = Double.MAX_VALUE;
        for (int[] part : pond.parts()) {
            double x = Math.max(part[0] + 0.45, Math.min(part[1] + 1 - 0.45, player.getX()));
            double z = Math.max(part[2] + 0.45, Math.min(part[3] + 1 - 0.45, player.getZ()));
            double d = (x - player.getX()) * (x - player.getX()) + (z - player.getZ()) * (z - player.getZ());
            if (d < bd) {
                bd = d;
                bx = x;
                bz = z;
            }
        }
        int fx = (int) Math.floor(bx), fz = (int) Math.floor(bz);
        KoiPondRenderer.FOOD.greet(anchor, Math.floorMod(fx, 512) + (float) (bx - fx), Math.floorMod(fz, 512) + (float) (bz - fz));
        if (GREETED.size() > 256) GREETED.clear();
        GREETED.put(anchor, now);
    }

    /** Any block of the pond whose koi know you (a pond of a few hundred blocks looked over at most). */
    private static boolean knowsMe(Minecraft mc, KoiPondRenderer.Pond pond) {
        java.util.UUID me = mc.player.getUUID();
        long now = mc.level.getGameTime();
        int looked = 0;
        int y = BlockPos.of(pond.anchor()).getY();
        for (int[] part : pond.parts()) {
            for (int x = part[0]; x <= part[1]; x++) {
                for (int z = part[2]; z <= part[3]; z++) {
                    if (++looked > 400) return false;
                    if (mc.level.getBlockEntity(new BlockPos(x, y, z)) instanceof KoiPondBlockEntity be && be.knows(me, now)) return true;
                }
            }
        }
        return false;
    }
}
