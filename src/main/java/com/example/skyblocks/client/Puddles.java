package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Puddles under a rain cloud: patches of water gathering on the ground below it as it rains (quicker in a downpour,
 * slower in a drizzle), shining with the water's own picture, and slowly drying up once it stops - shrinking to
 * nothing. Only seen here (not kept, not sent): the ground's not changed.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class Puddles {
    private Puddles() {}

    private static final ResourceLocation WATER = ResourceLocation.withDefaultNamespace("block/water_still");
    /** How long the rain over a puddle lasts after it was last seen raining (rain particles come every few seconds). */
    private static final long KEEP_MS = 8000L;
    private static final float FILL_SECONDS = 30.0F, DRY_SECONDS = 150.0F;

    private static final class Puddle {
        float wet;
        long rainUntil;
        float rate;
        float top; // (the height of the ground's top: a slab's, farmland's)
    }

    private static final Long2ObjectOpenHashMap<Puddle> PUDDLES = new Long2ObjectOpenHashMap<>();
    /** (The render test: puddles full at once.) */
    public static boolean testFull;
    private static long lastNanos;
    private static ClientLevel lastLevel;

    /** It's raining from the cloud at cloud (strength 0 drizzle .. 2 downpour): the ground under it gets wet. */
    public static void rain(Level level, BlockPos cloud, int strength) {
        BlockPos.MutableBlockPos p = cloud.mutable();
        for (int i = 1; i <= 16; i++) {
            p.move(Direction.DOWN);
            if (level.isOutsideBuildHeight(p)) return;
            BlockState s = level.getBlockState(p);
            if (s.isAir()) continue;
            if (!s.getFluidState().isEmpty()) return; // (on water: no puddle)
            var shape = s.getCollisionShape(level, p);
            if (shape.isEmpty()) continue; // (through a crop or grass, to the ground under it)
            float top = (float) shape.max(Direction.Axis.Y);
            if (top < 0.5F || top > 1.0F) return;
            long key = p.asLong();
            Puddle d = PUDDLES.get(key);
            if (d == null) {
                if (PUDDLES.size() > 2048) return;
                d = new Puddle();
                PUDDLES.put(key, d);
            }
            d.top = top;
            d.rainUntil = System.currentTimeMillis() + KEEP_MS;
            d.rate = strength == 0 ? 0.45F : strength == 2 ? 2.2F : 1.0F;
            if (testFull) d.wet = 1.0F;
            return;
        }
    }

    // a smooth patchy noise across the ground (the same at a block's edge from both sides: puddles flow across blocks)
    private static float hash(int x, int z) {
        int h = x * 374761393 + z * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0F;
    }

    private static float noise(float x, float z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        float fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        float a = hash(ix, iz), b = hash(ix + 1, iz), c = hash(ix, iz + 1), d = hash(ix + 1, iz + 1);
        return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
    }

    private static float patch(float x, float z) {
        return 0.65F * noise(x * 1.3F, z * 1.3F) + 0.35F * noise(x * 3.1F + 17.0F, z * 3.1F - 9.0F);
    }

    /** Is the ground there wet too (a puddle at the same height)? */
    private static boolean wet(BlockPos p, float top) {
        Puddle d = PUDDLES.get(p.asLong());
        return d != null && d.wet > 0.15F && Math.abs(d.top - top) < 0.01F;
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level != lastLevel) {
            PUDDLES.clear();
            lastLevel = level;
        }
        long nanos = System.nanoTime();
        float dt = lastNanos == 0L ? 0.0F : Math.min((nanos - lastNanos) / 1.0e9F, 0.25F);
        lastNanos = nanos;
        if (level == null || PUDDLES.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = null;
        TextureAtlasSprite sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WATER);
        PoseStack pose = new PoseStack();
        pose.translate(-cam.x, -cam.y, -cam.z);
        PoseStack.Pose last = pose.last();
        var it = PUDDLES.long2ObjectEntrySet().fastIterator();
        while (it.hasNext()) {
            var e = it.next();
            Puddle d = e.getValue();
            d.wet = now < d.rainUntil ? Math.min(1.0F, d.wet + dt * d.rate / FILL_SECONDS) : d.wet - dt / DRY_SECONDS;
            if (d.wet <= 0.0F) {
                it.remove();
                continue;
            }
            BlockPos pos = BlockPos.of(e.getLongKey());
            if (cam.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5) > 48 * 48) {
                continue;
            }
            if (!level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()) {
                continue; // (something set down on it)
            }
            if (vc == null) {
                vc = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            }
            int light = LevelRenderer.getLightColor(level, pos.above());
            float y = pos.getY() + d.top + 0.002F;
            // (the patch shows where the ground's noise is under how wet it is: small pools first, joining up - never quite
            // all of it; and thinning out towards a side where the ground next to it is dry, so the wet patch has no
            // block-shaped edge)
            float cut = 1.0F - 0.62F * d.wet;
            boolean wn = wet(pos.west(), d.top), we = wet(pos.east(), d.top), wnn = wet(pos.north(), d.top), ws = wet(pos.south(), d.top);
            int n = 4;
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    for (int k = 0; k < 4; k++) {
                        int ci = i + (k == 1 || k == 2 ? 1 : 0), cj = j + (k >= 2 ? 1 : 0);
                        float x = pos.getX() + ci / (float) n, z = pos.getZ() + cj / (float) n;
                        float a = Math.max(0.0F, Math.min(1.0F, (patch(x, z) - cut) * 6.0F));
                        float u = ci / (float) n, w = cj / (float) n;
                        float edge = Math.min(Math.min(wn ? 1.0F : u * 2.5F, we ? 1.0F : (1.0F - u) * 2.5F), Math.min(wnn ? 1.0F : w * 2.5F, ws ? 1.0F : (1.0F - w) * 2.5F));
                        a *= Math.max(0.0F, Math.min(1.0F, edge));
                        vc.addVertex(last, x, y, z).setColor(0.56F, 0.67F, 0.84F, 0.78F * a)
                                .setUv(sprite.getU(ci / (float) n), sprite.getV(cj / (float) n))
                                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, 0.0F, 1.0F, 0.0F);
                    }
                }
            }
        }
        if (vc != null) {
            buffers.endBatch(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        }
    }
}
