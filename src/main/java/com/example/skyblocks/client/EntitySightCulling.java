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
 * walls or not. With Sodium: asked of Sodium's own search (it hides mobs itself, but not block entities drawn from afar,
 * like the wave pool). With a shader pack: always yes (its shadows are seen from the sun, not from you).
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
        // (a Sky Island's or a painting's copy is drawn at its own place, not the world's: never hidden by the world's walls)
        if (com.example.skyblocks.client.island.IslandRendering.inIsland || com.example.skyblocks.client.island.IslandRendering.inWindow
                || com.example.skyblocks.client.island.IslandRendering.collectCats || com.example.skyblocks.client.island.IslandRendering.directCats) {
            return true;
        }
        if (broken || mc.level == null || MirrorRenderer.isRenderingReflection() || com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse()) {
            return true;
        }
        if (SODIUM) {
            return sodiumShows(box);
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

    private static java.lang.invoke.MethodHandle sodiumInstance, sodiumBoxVisible;
    private static boolean sodiumLooked;

    /** Sodium's own answer (SodiumWorldRenderer.isBoxVisible: its search, walls considered); true when it can't be asked. */
    private static boolean sodiumShows(AABB box) {
        if (!sodiumLooked) {
            sodiumLooked = true;
            try {
                Class<?> c = Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
                var lookup = java.lang.invoke.MethodHandles.publicLookup();
                sodiumInstance = lookup.findStatic(c, "instanceNullable", java.lang.invoke.MethodType.methodType(c));
                sodiumBoxVisible = lookup.findVirtual(c, "isBoxVisible", java.lang.invoke.MethodType.methodType(boolean.class,
                        double.class, double.class, double.class, double.class, double.class, double.class));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                sodiumInstance = null;
            }
        }
        if (sodiumInstance == null) {
            return true;
        }
        try {
            Object renderer = sodiumInstance.invoke();
            return renderer == null || (boolean) sodiumBoxVisible.invoke(renderer, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        } catch (Throwable e) {
            sodiumInstance = null;
            return true;
        }
    }

    private EntitySightCulling() {}
}
