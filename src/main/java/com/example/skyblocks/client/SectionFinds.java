package com.example.skyblocks.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.List;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * What a scan found in each chunk section (mirrors, sky liquids...), remembered: a section is looked through again only
 * when it's changed - a block of what's looked for placed or taken there (forget), its chunk (re)loaded or unloaded
 * (onChunk), or the section itself replaced - instead of every section near you every few ticks. And all of it forgotten
 * now and then (clear), to be sure.
 */
final class SectionFinds<E> {
    private record Found<E>(LevelChunkSection section, List<E> found) {}

    private final Long2ObjectOpenHashMap<Found<E>> map = new Long2ObjectOpenHashMap<>();

    /** What was found in this section, if it's the same section and nothing's changed in it since; else null. */
    List<E> get(long sectionKey, LevelChunkSection section) {
        Found<E> f = map.get(sectionKey);
        return f != null && f.section() == section ? f.found() : null;
    }

    void put(long sectionKey, LevelChunkSection section, List<E> found) {
        map.put(sectionKey, new Found<>(section, found));
    }

    /** A block of what's looked for changed in the section with this block in it. */
    void forgetAt(int x, int y, int z) {
        map.remove(SectionPos.asLong(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(y), SectionPos.blockToSectionCoord(z)));
    }

    void forgetChunk(int chunkX, int chunkZ) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        int lo = level == null ? -64 : level.getMinSection(), hi = level == null ? 64 : level.getMaxSection();
        for (int y = lo; y < hi; y++) {
            map.remove(SectionPos.asLong(chunkX, y, chunkZ));
        }
    }

    void clear() {
        map.clear();
    }

    /** Chunks arriving (their blocks read into them anew) or going: what was found in them forgotten, a scan asked for. */
    @EventBusSubscriber(modid = com.example.skyblocks.SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
    public static final class Chunks {
        private Chunks() {}

        @SubscribeEvent
        public static void onLoad(ChunkEvent.Load event) {
            if (event.getLevel().isClientSide()) {
                changed(event.getChunk().getPos().x, event.getChunk().getPos().z);
            }
        }

        @SubscribeEvent
        public static void onUnload(ChunkEvent.Unload event) {
            if (event.getLevel().isClientSide()) {
                changed(event.getChunk().getPos().x, event.getChunk().getPos().z);
            }
        }

        private static void changed(int x, int z) {
            MirrorRenderer.chunkChanged(x, z);
            SkyLiquidRenderer.chunkChanged(x, z);
        }
    }
}
