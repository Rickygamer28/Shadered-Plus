package com.example.skyblocks.client;

import com.example.skyblocks.ModFluids;
import com.example.skyblocks.ModSkyShapes;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noodlegamer76.shadered.client.util.ModRenderTypes;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import com.noodlegamer76.shadered.client.util.skyblock.SkyblockPass;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Draws the Sky Liquids (ModFluids): their surface (smooth slopes like water: corner heights averaged between blocks)
 * and their sides where they are open, with Shadered's render type for their sky, which shows that sky's picture
 * (drawn by Shadered every frame) at each screen pixel: the liquid is a window into its sky, like a sky block. The
 * liquid blocks near the camera are looked up again every few ticks (only chunk sections whose palette can hold one),
 * and their faces worked out then; each frame only places those faces.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class SkyLiquidRenderer {
    /** How far around the camera, in chunks (at most the render distance). */
    private static final int RADIUS = 6;
    /** At most this many liquid blocks are drawn (the nearest chunks are searched first). */
    private static final int MAX_BLOCKS = 20000;
    private static final int RESCAN_TICKS = 200; // (a full look round now and then, to be sure: changes near them - blocks, chunks - at once, see blockChanged, chunkChanged)

    private static final Map<SkyblockType, List<BlockPos>> FOUND = new LinkedHashMap<>();
    private static int foundCount;
    private static long lastScan = Long.MIN_VALUE;
    private static ClientLevel lastLevel;
    private static int lastChunkX, lastChunkZ;
    private static ByteBufferBuilder memory;
    /** What the last search found (the liquids' places and levels, hashed), what the faces were made from, and blocks changed. */
    private static long foundHash, builtHash = 1L, changes, builtChanges = -1L;

    /** A block changed on the client (MirrorBlockChangeMixin): the faces next to it may change. */
    /**
     * A block changed on the client: worked out again only if it's a sky liquid or shape, or next to one (its faces) -
     * not for every block changing anywhere (flowing water, a redstone clock, growing crops: every frame, before).
     */
    public static void blockChanged(BlockPos pos, net.minecraft.world.level.block.state.BlockState oldState, net.minecraft.world.level.block.state.BlockState newState) {
        if (sky(oldState) || sky(newState)) {
            FOUND_IN.forgetAt(pos.getX(), pos.getY(), pos.getZ()); // (that section looked through again)
            changes++;
            return;
        }
        if (NEAR.isEmpty()) {
            return;
        }
        if (NEAR.contains(pos.asLong())) {
            changes++;
            return;
        }
        for (Direction d : Direction.values()) {
            if (NEAR.contains(BlockPos.offset(pos.asLong(), d))) {
                changes++;
                return;
            }
        }
    }

    private static boolean sky(net.minecraft.world.level.block.state.BlockState state) {
        return state.getBlock() instanceof ModSkyShapes.Shape || liquid(state.getFluidState()) != null;
    }

    /** A chunk came or went (SectionFinds.Chunks): what was found in it forgotten, and a look round. */
    static void chunkChanged(int chunkX, int chunkZ) {
        FOUND_IN.forgetChunk(chunkX, chunkZ);
        if (Math.abs(chunkX - lastChunkX) <= RADIUS && Math.abs(chunkZ - lastChunkZ) <= RADIUS) {
            chunksChanged = true;
        }
    }

    /** Each chunk section's sky liquids and shapes: position, sky, and what tells a change (its amount, its shape). */
    private record Find(long pos, SkyblockType sky, long mark) {}
    private static final SectionFinds<Find> FOUND_IN = new SectionFinds<>();
    private static boolean chunksChanged;
    private static long fullScanAt = -1L;
    private static ClientLevel foundLevel;

    /** Where the sky liquids, shapes and painted blocks found are (for telling which block changes matter). */
    private static long scannedPaint = -1;
    private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet NEAR = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        // after the solid world (so it is hidden behind blocks) and before see-through things like water and glass
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        int chunkX = SectionPos.blockToSectionCoord(camera.x), chunkZ = SectionPos.blockToSectionCoord(camera.z);
        long time = level.getGameTime();
        if (level != lastLevel || time - lastScan >= RESCAN_TICKS || time < lastScan || changes != builtChanges // (a block placed or broken: at once)
                || chunksChanged // (a chunk come or gone near: at once)
                || com.example.skyblocks.SkyPaintStore.version != scannedPaint // (a block painted: at once too)
                || chunkX != lastChunkX || chunkZ != lastChunkZ) {
            chunksChanged = false;
            if (fullScanAt < 0 || time - fullScanAt >= RESCAN_TICKS || time < fullScanAt || level != foundLevel) {
                FOUND_IN.clear(); // (now and then, and in a new level: every section looked through again, to be sure)
                fullScanAt = time;
                foundLevel = level;
            }
            scan(level, chunkX, chunkZ, Math.min(RADIUS, mc.options.getEffectiveRenderDistance()));
            // (the faces worked out again only if the liquids or a block changed, or a new chunk is the middle)
            if (level != lastLevel || chunkX != lastChunkX || chunkZ != lastChunkZ || foundHash != builtHash || changes != builtChanges) {
                buildGeometry(level, chunkX, chunkZ, camera.y);
                builtHash = foundHash;
                builtChanges = changes;
            }
            lastLevel = level;
            lastScan = time;
            scannedPaint = com.example.skyblocks.SkyPaintStore.version;
            lastChunkX = chunkX;
            lastChunkZ = chunkZ;
        }
        if (GEOMETRY.isEmpty()) {
            return;
        }
        if (memory == null) {
            memory = new ByteBufferBuilder(1 << 18);
        }
        // the faces were worked out when the blocks were looked up (every few ticks): just place them
        float ox = (float) (originX - camera.x), oy = (float) (originY - camera.y), oz = (float) (originZ - camera.z);
        // With a shader pack the pack's final pass would paint over anything drawn into the world now: kept and drawn
        // at the end of the frame instead (client/iris/IrisIslandTarget), depth-tested against the final depth.
        boolean defer = com.example.skyblocks.client.iris.IrisIslandTarget.deferSky();
        // a liquid's sky gets its picture brought up to date first (see SkyUsage): only where the liquid is on screen
        // (a liquid out of view: neither its sky's picture nor the liquid drawn)
        java.util.Set<SkyblockType> inView = new java.util.HashSet<>();
        for (SkyblockType liquid : GEOMETRY.keySet()) {
            com.noodlegamer76.shadered.client.util.skyblock.SkyblockBatchData data = com.noodlegamer76.shadered.client.renderer.SkyblockRenderer.getData(liquid);
            // (with a shader pack too: off the screen, its sky's picture isn't drawn - on it, the whole picture, as before)
            int[] rect = SkyUsage.OFF;
            List<float[]> cells = BOXES.get(liquid);
            if (cells == null) {
                rect = null;
            }
            for (int c = 0; rect != null && c < cells.size(); c++) { // (each bit of it: those in view, together)
                float[] b = cells.get(c);
                int[] r = SkyUsage.rectOfBox(b[0] + ox, b[1] + oy, b[2] + oz, b[3] + ox, b[4] + oy, b[5] + oz);
                if (r == null) {
                    rect = null;
                } else if (r != SkyUsage.OFF) {
                    rect = rect == SkyUsage.OFF ? r : new int[] {Math.min(rect[0], r[0]), Math.min(rect[1], r[1]), Math.max(rect[2], r[2]), Math.max(rect[3], r[3])};
                }
            }
            if (rect == SkyUsage.OFF) {
                continue;
            }
            inView.add(liquid);
            if (defer) {
                SkyUsage.ensureFresh(data);
            } else {
                SkyUsage.ensurePart(data, rect);
            }
        }
        MultiBufferSource.BufferSource buffers = defer ? null : MultiBufferSource.immediate(memory);
        SkyUsage.placeKnown = !defer;
        try {
        for (Map.Entry<SkyblockType, float[]> entry : GEOMETRY.entrySet()) {
            RenderType sky = skyType(entry.getKey());
            if (sky == null || !inView.contains(entry.getKey())) {
                continue;
            }
            float[] d = entry.getValue();
            if (defer) {
                com.example.skyblocks.client.iris.IrisIslandTarget.deferSky(sky, c -> emit(c, d, ox, oy, oz));
            } else {
                emit(buffers.getBuffer(sky), d, ox, oy, oz);
            }
        }
        if (buffers != null) {
            buffers.endBatch();
        }
        } finally {
            SkyUsage.placeKnown = false;
        }
    }

    private static void emit(VertexConsumer c, float[] d, float ox, float oy, float oz) {
        for (int i = 0; i < d.length; i += 5) {
            vertex(c, d[i] + ox, d[i + 1] + oy, d[i + 2] + oz, d[i + 3], d[i + 4]);
        }
    }

    /** The liquid faces found by the last search, per liquid (x, y, z relative to the origin, u, v per vertex). */
    private static final Map<SkyblockType, float[]> GEOMETRY = new LinkedHashMap<>();
    /**
     * Each liquid's faces' bounds, by 8-block cells (x0, y0, z0, x1, y1, z1, relative to the origin): where on screen
     * its sky is needed.
     */
    private static final Map<SkyblockType, List<float[]>> BOXES = new LinkedHashMap<>();
    private static int originX, originY, originZ;

    /** Works out the faces of the blocks just found, relative to the camera's chunk. */
    private static void buildGeometry(ClientLevel level, int chunkX, int chunkZ, double cameraY) {
        GEOMETRY.clear();
        BOXES.clear();
        originX = chunkX << 4;
        originZ = chunkZ << 4;
        originY = (int) Math.floor(cameraY);
        FloatCollector collector = new FloatCollector();
        java.util.Set<SkyblockType> skies = new java.util.LinkedHashSet<>(FOUND.keySet());
        skies.addAll(PAINTED.keySet());
        for (SkyblockType skyOf : skies) {
            collector.size = 0;
            for (BlockPos pos : FOUND.getOrDefault(skyOf, List.of())) {
                drawAny(level, pos, pos.getX() - originX, pos.getY() - originY, pos.getZ() - originZ, collector);
            }
            for (long[] painted : PAINTED.getOrDefault(skyOf, List.of())) {
                BlockPos pos = BlockPos.of(painted[0]);
                drawPaint(level, pos, Direction.from3DDataValue((int) painted[1]), pos.getX() - originX, pos.getY() - originY, pos.getZ() - originZ, collector);
            }
            if (collector.size > 0) {
                float[] d = java.util.Arrays.copyOf(collector.data, collector.size);
                GEOMETRY.put(skyOf, d);
                Map<Long, float[]> cells = new java.util.HashMap<>();
                for (int i = 0; i < d.length; i += 5) {
                    int f = i - (i / 5 % 4) * 5; // (a face's four corners all in its first corner's cell)
                    long key = (((long) Math.floorDiv((int) Math.floor(d[f]), 8)) & 0xFFFFF) << 40
                            | (((long) Math.floorDiv((int) Math.floor(d[f + 1]), 8)) & 0xFFFFF) << 20
                            | (((long) Math.floorDiv((int) Math.floor(d[f + 2]), 8)) & 0xFFFFF);
                    float[] b = cells.computeIfAbsent(key, k -> new float[] {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE,
                            -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE});
                    for (int a = 0; a < 3; a++) {
                        b[a] = Math.min(b[a], d[i + a]);
                        b[a + 3] = Math.max(b[a + 3], d[i + a]);
                    }
                }
                BOXES.put(skyOf, new ArrayList<>(cells.values()));
            }
        }
    }

    /** Keeps only position and texture of the vertices drawBlock makes. */
    private static final class FloatCollector implements VertexConsumer {
        float[] data = new float[5 * 1024];
        int size;
        private int current = -1;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (size + 5 > data.length) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            current = size;
            data[size++] = x;
            data[size++] = y;
            data[size++] = z;
            data[size++] = 0;
            data[size++] = 0;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (current >= 0) {
                data[current + 3] = u;
                data[current + 4] = v;
            }
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    /** Shadered's render type for a sky (null if Shadered doesn't have one for it). */
    @Nullable
    public static RenderType skyType(SkyblockType sky) {
        try {
            return ModRenderTypes.getSkyblockRenderType(sky, SkyblockPass.NORMAL);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The Sky Liquid in this fluid state, or null. */
    @Nullable
    public static ModFluids.SkyLiquid liquid(FluidState fluid) {
        return fluid.isEmpty() ? null : ModFluids.of(fluid.getFluidType());
    }

    /** A Sky Liquid's or a Sky Shape's faces at (x, y, z) (see drawBlock, drawShape). */
    public static void drawAny(BlockGetter level, BlockPos pos, float x, float y, float z, VertexConsumer c) {
        if (level.getBlockState(pos).getBlock() instanceof ModSkyShapes.Shape) {
            drawShape(level, pos, x, y, z, c);
        } else {
            drawBlock(level, pos, x, y, z, c);
        }
    }

    /**
     * One Sky Shape's faces at (x, y, z) (ModSkyShapes: stairs, slabs, walls...): every side of each box of its shape,
     * but those flat against a solid block next to it. (Each face shows its sky's picture at its pixels, so the boxes'
     * faces inside the shape, hidden behind the outer ones, are no matter.)
     */
    public static void drawShape(BlockGetter level, BlockPos pos, float x, float y, float z, VertexConsumer c) {
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        boolean[] solid = new boolean[6];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Direction d : Direction.values()) {
            p.setWithOffset(pos, d);
            solid[d.ordinal()] = level.getBlockState(p).isSolidRender(level, p);
        }
        shapeFaces(state.getShape(level, pos), x, y, z, solid, c);
    }

    /** The faces of a shape's boxes, placed at (x, y, z); sides flat on the block's edge where solid[direction] left out. */
    public static void shapeFaces(net.minecraft.world.phys.shapes.VoxelShape shape, float x, float y, float z, boolean[] solid, VertexConsumer c) {
        final float e = 1.0E-4F;
        shape.forAllBoxes((ax, ay, az, bx, by, bz) -> {
            float x0 = x + (float) ax, y0 = y + (float) ay, z0 = z + (float) az, x1 = x + (float) bx, y1 = y + (float) by, z1 = z + (float) bz;
            if (!(by >= 1.0 - e && solid != null && solid[Direction.UP.ordinal()])) {
                face(c, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
            }
            if (!(ay <= e && solid != null && solid[Direction.DOWN.ordinal()])) {
                face(c, x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0);
            }
            if (!(az <= e && solid != null && solid[Direction.NORTH.ordinal()])) {
                face(c, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
            }
            if (!(bz >= 1.0 - e && solid != null && solid[Direction.SOUTH.ordinal()])) {
                face(c, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
            }
            if (!(ax <= e && solid != null && solid[Direction.WEST.ordinal()])) {
                face(c, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
            }
            if (!(bx >= 1.0 - e && solid != null && solid[Direction.EAST.ordinal()])) {
                face(c, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
            }
        });
    }

    /**
     * One Sky Liquid block's faces at (x, y, z): the sloped top (unless more of the same liquid is on top) and the
     * sides and bottom that aren't against more of it or a solid block. Also used for Sky Islands (IslandMesh).
     */
    public static void drawBlock(BlockGetter level, BlockPos pos, float x, float y, float z, VertexConsumer c) {
        ModFluids.SkyLiquid self = liquid(level.getFluidState(pos));
        if (self == null) {
            return;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean covered = liquid(level.getFluidState(p.setWithOffset(pos, Direction.UP))) == self;
        // the surface's height at each corner, worked out like Minecraft's water (smooth slopes between blocks)
        float hNW = covered ? 1 : corner(level, pos, self, -1, -1);
        float hNE = covered ? 1 : corner(level, pos, self, 1, -1);
        float hSE = covered ? 1 : corner(level, pos, self, 1, 1);
        float hSW = covered ? 1 : corner(level, pos, self, -1, 1);
        if (!covered) {
            face(c, x, y + hNW, z, x + 1, y + hNE, z, x + 1, y + hSE, z + 1, x, y + hSW, z + 1);
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            p.setWithOffset(pos, d);
            if (liquid(level.getFluidState(p)) == self || level.getBlockState(p).isSolidRender(level, p)) {
                continue;
            }
            switch (d) {
                case NORTH -> face(c, x, y, z, x + 1, y, z, x + 1, y + hNE, z, x, y + hNW, z);
                case SOUTH -> face(c, x + 1, y, z + 1, x, y, z + 1, x, y + hSW, z + 1, x + 1, y + hSE, z + 1);
                case WEST -> face(c, x, y, z + 1, x, y, z, x, y + hNW, z, x, y + hSW, z + 1);
                default -> face(c, x + 1, y, z, x + 1, y, z + 1, x + 1, y + hSE, z + 1, x + 1, y + hNE, z);
            }
        }
        p.setWithOffset(pos, Direction.DOWN);
        if (liquid(level.getFluidState(p)) != self && !level.getBlockState(p).isSolidRender(level, p)) {
            face(c, x, y, z, x, y, z + 1, x + 1, y, z + 1, x + 1, y, z);
        }
    }

    /**
     * The surface height at one corner of a liquid block (dx, dz = which corner, -1 or 1): the average of the (up to)
     * four blocks around that corner, like Minecraft's water: full sources weigh more, open air next to it pulls the
     * corner down, the same liquid on top of any of them makes it full height.
     */
    private static float corner(BlockGetter level, BlockPos pos, ModFluids.SkyLiquid self, int dx, int dz) {
        float total = 0;
        int weight = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 4; i++) {
            p.set(pos.getX() + ((i & 1) != 0 ? dx : 0), pos.getY(), pos.getZ() + ((i & 2) != 0 ? dz : 0));
            if (liquid(level.getFluidState(p.above())) == self) {
                return 1.0F;
            }
            FluidState fluid = level.getFluidState(p);
            if (liquid(fluid) == self) {
                float h = fluid.getHeight(level, p);
                if (h >= 0.8F) {
                    total += h * 10.0F;
                    weight += 10;
                } else {
                    total += h;
                    weight++;
                }
            } else if (!level.getBlockState(p).isSolid()) {
                weight++; // air or the like next to it: the corner dips
            }
        }
        return weight == 0 ? 0.0F : total / weight;
    }

    /** One face, drawn from both sides (so it shows from inside the liquid too). */
    private static void face(VertexConsumer c, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3) {
        vertex(c, x0, y0, z0, 0, 0);
        vertex(c, x1, y1, z1, 1, 0);
        vertex(c, x2, y2, z2, 1, 1);
        vertex(c, x3, y3, z3, 0, 1);
        vertex(c, x3, y3, z3, 0, 1);
        vertex(c, x2, y2, z2, 1, 1);
        vertex(c, x1, y1, z1, 1, 0);
        vertex(c, x0, y0, z0, 0, 0);
    }

    private static void vertex(VertexConsumer c, float x, float y, float z, float u, float v) {
        c.addVertex(x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0.0F, 1.0F, 0.0F);
    }

    /** Sky paint (SkyPaint, the brush) on the faces near the camera: per sky, {block, face} pairs. */
    private static final Map<SkyblockType, List<long[]>> PAINTED = new LinkedHashMap<>();

    private static void scanPaint(int chunkX, int chunkZ) {
        Map<Long, Long> chunk = com.example.skyblocks.SkyPaintStore.of(chunkX, chunkZ);
        if (chunk == null) {
            return;
        }
        for (Map.Entry<Long, Long> e : chunk.entrySet()) {
            for (Direction d : Direction.values()) {
                SkyblockType sky = com.example.skyblocks.SkyPaint.skyOf(e.getValue(), d);
                if (sky != null) {
                    PAINTED.computeIfAbsent(sky, k -> new ArrayList<>()).add(new long[] {e.getKey(), d.get3DDataValue()});
                    NEAR.add(e.getKey());
                }
            }
        }
    }

    /**
     * A face painted with a sky (SkyPaint): that side of each box of the block's shape, a hair out from it, unless it's
     * flat against a solid block.
     */
    private static void drawPaint(BlockGetter level, BlockPos pos, Direction d, float x, float y, float z, VertexConsumer c) {
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        BlockPos next = pos.relative(d);
        boolean solid = level.getBlockState(next).isSolidRender(level, next);
        net.minecraft.world.phys.shapes.VoxelShape shape = state.getShape(level, pos);
        if (shape.isEmpty()) {
            shape = net.minecraft.world.phys.shapes.Shapes.block();
        }
        final float o = 0.003F, e = 1.0E-4F;
        shape.forAllBoxes((ax, ay, az, bx, by, bz) -> {
            float x0 = x + (float) ax, y0 = y + (float) ay, z0 = z + (float) az, x1 = x + (float) bx, y1 = y + (float) by, z1 = z + (float) bz;
            switch (d) {
                case UP -> { if (!(solid && by >= 1 - e)) face(c, x0, y1 + o, z0, x1, y1 + o, z0, x1, y1 + o, z1, x0, y1 + o, z1); }
                case DOWN -> { if (!(solid && ay <= e)) face(c, x0, y0 - o, z0, x0, y0 - o, z1, x1, y0 - o, z1, x1, y0 - o, z0); }
                case NORTH -> { if (!(solid && az <= e)) face(c, x0, y0, z0 - o, x1, y0, z0 - o, x1, y1, z0 - o, x0, y1, z0 - o); }
                case SOUTH -> { if (!(solid && bz >= 1 - e)) face(c, x1, y0, z1 + o, x0, y0, z1 + o, x0, y1, z1 + o, x1, y1, z1 + o); }
                case WEST -> { if (!(solid && ax <= e)) face(c, x0 - o, y0, z1, x0 - o, y0, z0, x0 - o, y1, z0, x0 - o, y1, z1); }
                case EAST -> { if (!(solid && bx >= 1 - e)) face(c, x1 + o, y0, z0, x1 + o, y0, z1, x1 + o, y1, z1, x1 + o, y1, z0); }
            }
        });
    }

    @SubscribeEvent
    public static void onChunkUnload(net.neoforged.neoforge.event.level.ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            com.example.skyblocks.SkyPaintStore.forget(event.getChunk().getPos().toLong());
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            com.example.skyblocks.SkyPaintStore.clear();
        }
    }

    private static void scan(ClientLevel level, int centerX, int centerZ, int radius) {
        FOUND.clear();
        PAINTED.clear();
        NEAR.clear();
        foundCount = 0;
        foundHash = 17L + com.example.skyblocks.SkyPaintStore.version * 1000003L;
        // nearest rings first, so the cap drops the far ones
        for (int ring = 0; ring <= radius && foundCount < MAX_BLOCKS; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    LevelChunk chunk = level.getChunkSource().getChunk(centerX + dx, centerZ + dz, false);
                    if (chunk != null) {
                        scanChunk(chunk);
                        scanPaint(centerX + dx, centerZ + dz);
                    }
                }
            }
        }
    }

    private static void scanChunk(LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            int sectionY = chunk.getSectionYFromSectionIndex(i);
            long key = SectionPos.asLong(chunk.getPos().x, sectionY, chunk.getPos().z);
            // (what's there as found before, if nothing's changed there since; else looked for)
            List<Find> found = FOUND_IN.get(key, section);
            if (found == null) {
                found = List.of();
                if (section != null && !section.hasOnlyAir()
                        && section.maybeHas(state -> liquid(state.getFluidState()) != null || state.getBlock() instanceof ModSkyShapes.Shape)) {
                    found = new ArrayList<>();
                    int baseY = SectionPos.sectionToBlockCoord(sectionY);
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                net.minecraft.world.level.block.state.BlockState state = section.getBlockState(x, y, z);
                                SkyblockType sky = null;
                                long mark = 0L;
                                if (state.getBlock() instanceof ModSkyShapes.Shape shape) {
                                    sky = shape.sky();
                                    mark = (long) net.minecraft.world.level.block.Block.getId(state) << 32;
                                } else {
                                    net.minecraft.world.level.material.FluidState fluid = state.getFluidState();
                                    ModFluids.SkyLiquid liquid = liquid(fluid);
                                    if (liquid != null) {
                                        sky = liquid.sky;
                                        mark = ((long) fluid.getAmount() << 58) ^ (fluid.isSource() ? 1L << 63 : 0L);
                                    }
                                }
                                if (sky != null) {
                                    found.add(new Find(BlockPos.asLong(baseX + x, baseY + y, baseZ + z), sky, mark));
                                }
                            }
                        }
                    }
                }
                FOUND_IN.put(key, section, found);
            }
            for (Find f : found) {
                foundHash = foundHash * 31L + (f.pos() ^ f.mark() ^ ((long) f.sky().ordinal() << 20));
                FOUND.computeIfAbsent(f.sky(), l -> new ArrayList<>()).add(BlockPos.of(f.pos()));
                NEAR.add(f.pos());
                if (++foundCount >= MAX_BLOCKS) {
                    return;
                }
            }
        }
    }

    private SkyLiquidRenderer() {}
}
