package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.mixin.LevelRendererInvoker;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Whether a heavy entity (the OIIA cat: tens of thousands of vertices) is somewhere you could see it this frame: in a
 * chunk section the game's own search found in view, walls considered. Behind walls, in another room: not drawn - its
 * room's blocks aren't either, so nothing you could see goes missing. The game draws every mob in front of the camera,
 * walls or not; Sodium checks this itself (so with Sodium: always yes here).
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class EntitySightCulling {
    private static final boolean SODIUM = net.neoforged.fml.ModList.get().isLoaded("sodium");
    private static final LongOpenHashSet SEEN = new LongOpenHashSet();
    private static boolean stale = true, broken;

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            stale = true; // (a new frame: this frame's sections, worked out when first asked)
        }
    }

    /** Whether this box (world coordinates) is in a section in view (true whenever it can't be told). */
    public static boolean inView(AABB box) {
        Minecraft mc = Minecraft.getInstance();
        if (SODIUM || broken || mc.level == null || MirrorRenderer.isRenderingReflection()) {
            return true;
        }
        if (box.minY < mc.level.getMinBuildHeight() || box.maxY > mc.level.getMaxBuildHeight()) {
            return true;
        }
        if (stale) {
            stale = false;
            SEEN.clear();
            try {
                for (var section : ((LevelRendererInvoker) mc.levelRenderer).skyblocks$visibleSections()) {
                    BlockPos o = section.getOrigin();
                    SEEN.add(SectionPos.asLong(o.getX() >> 4, o.getY() >> 4, o.getZ() >> 4));
                }
            } catch (RuntimeException | LinkageError e) {
                broken = true;
                SkyBlocksMod.LOGGER.info("Shadered+: the game's sections in view can't be read; heavy mobs drawn as ever");
                return true;
            }
            if (SEEN.isEmpty()) {
                stale = true; // (nothing yet - a world loading: everything drawn)
                return true;
            }
        }
        int x0 = SectionPos.blockToSectionCoord(box.minX), x1 = SectionPos.blockToSectionCoord(box.maxX);
        int y0 = SectionPos.blockToSectionCoord(box.minY), y1 = SectionPos.blockToSectionCoord(box.maxY);
        int z0 = SectionPos.blockToSectionCoord(box.minZ), z1 = SectionPos.blockToSectionCoord(box.maxZ);
        if ((long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1) > 27) {
            return true;
        }
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    if (SEEN.contains(SectionPos.asLong(x, y, z))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private EntitySightCulling() {}
}
