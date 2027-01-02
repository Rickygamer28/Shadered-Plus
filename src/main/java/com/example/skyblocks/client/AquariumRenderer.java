package com.example.skyblocks.client;

import com.example.skyblocks.AquariumBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.client.iris.IrisCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * Draws the aquariums: every set of touching aquarium blocks is one tank; each of its outer faces shows the inside of
 * the tank, traced in shaders/core/aquarium.fsh (fish, bubbles, sand, seaweed, light from the surface).
 */
public final class AquariumRenderer {
    private static final int SCAN_RADIUS = 4; // chunks
    private static final int RESCAN_TICKS = 20;
    private static final double RANGE = 128.0;
    private static final long FADE_NANOS = 1_500_000_000L;

    private record Face(BlockPos pos, Direction side) {}

    /** One tank: its blocks' outer faces, its corner and size. */
    private static final class Floor {
        final List<Face> faces = new ArrayList<>();
        final Set<BlockPos> blocks = new HashSet<>();
        /** Per face, worked out once (the tank's blocks don't change while it's this floor): faceData. */
        final Map<Face, int[]> faceData = new HashMap<>();
        /** Its outside faces' corners, once worked out (faceCorners). */
        float[] corners;
        BlockPos min;
        int sizeX, sizeY, sizeZ;
        /** Which spots of the box round the tank are water (1 bit each, 24 to a number, 4 numbers to a vec4); or the whole box. */
        final float[] occupancy = new float[OCC_VECS * 4];
        boolean full;
        /** Per fish: the middle of the stretch of water it swims in (x, y, z) and how far it reaches each way (x, y, z). */
        final float[] fish = new float[MAX_FISH * 8];
        int fishCount;
        /** Per fish: its species, and its own random numbers (size, speed, 3 path phases, depth, jellyfish beat, 3 school offsets). */
        final int[] kinds = new int[MAX_FISH];
        final float[] rnd = new float[MAX_FISH * 10];
        boolean ocean;
        /** The deep sea aquarium: always dark, its own creatures. */
        boolean deep;
        /** 0 plain, 1 a coral reef, 2 a jungle river. */
        int theme;
        /** The light a lid on it has set (0 daylight .. 3 reef), or -1: as the aquarium's menu has it. */
        int lidLight = -1;
        /** A light source above the tank (for the beams): how strong (0 none .. 1) and where, in the tank. */
        float beamLight;
        final float[] beamPos = new float[3];
        /** A vanilla aquarium: only the water, light, sand and frame here (client/VanillaAquariumRenderer puts the game's own fish in it). */
        boolean vanilla;
        /** Its fish as last worked out (FISH_DATA), and for which moment and how many: worked out once a frame, however often drawn. */
        float[] fishCache;
        double fishCacheT = -1.0;
        int fishCacheCount = -1;
        /** Per decoration: its base (x, y, z, tank coordinates) and type + 8 * (turn + 16 * size * 10). */
        final float[] decor = new float[MAX_DECOR * 4];
        int decorCount;
        /** A piece of driftwood on the bottom (x, y, z, 16 * (turn + 16 * size * 10)), or all 0: none. */
        final float[] drift = new float[4];
    }

    /** The ground's height (gentle hills when that look is on, else the flat sand at 0.12): as the shader's groundH. */
    static double groundH(Floor floor, double x, double z) {
        if (!hills(floor)) return 0.12;
        double amp = Math.max(0.04, Math.min(0.28, 0.05 * Math.min(floor.sizeX, floor.sizeZ))) * Math.min(1.0, floor.sizeY * 0.3);
        double seed = (floor.min.hashCode() & 1023) / 64.0;
        double ux = x / floor.sizeX * Math.PI * 2.0, uz = z / floor.sizeZ * Math.PI * 2.0;
        double kx = Math.max(1.0, Math.floor(floor.sizeX / 3.0 + 0.5)), kz = Math.max(1.0, Math.floor(floor.sizeZ / 3.0 + 0.5));
        double p1 = frac(seed * 0.123) * Math.PI * 2.0, p2 = frac(seed * 0.271) * Math.PI * 2.0, p3 = frac(seed * 0.419) * Math.PI * 2.0, p4 = frac(seed * 0.587) * Math.PI * 2.0;
        double h = 0.5 + 0.24 * Math.sin(ux * kx + p1) * Math.sin(uz * kz + p2) + 0.16 * Math.sin(ux * (kx + 1.0) + uz * kz + p3) + 0.1 * Math.sin(ux * kx - uz * (kz + 1.0) + p4);
        double edge = Math.min(Math.min(x, floor.sizeX - x), Math.min(z, floor.sizeZ - z));
        h += 0.12 * (1.0 - smooth(0.0, 0.9, edge));
        return 0.12 + amp * clampD(h, 0.0, 1.2);
    }

    static boolean hills(Floor floor) {
        return AquariumSettings.look(10);
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    private static final int OCC_VECS = 16;
    private static final int MAX_BITS = OCC_VECS * 4 * 24;
    private static final int MAX_FISH = 48;
    private static final int MAX_DECOR = 24;

    static ShaderInstance shader;
    private static final List<Floor> FLOORS = new ArrayList<>();

    /**
     * A vanilla tank seen this frame (client/VanillaAquariumRenderer draws its fish and decorations as Minecraft-style
     * models): its corner, whether it's the ocean one, its fish as the aquariums work them out (16 numbers each:
     * middle, size, forward, kind, up, swim wave, tail beat, turn bend, jellyfish squeeze, steps walked; in the tank,
     * from its corner), its decorations (4 each, as the shader has them) and its outside faces (4 corners each, in the
     * world).
     */
    public record VanillaJob(BlockPos min, boolean ocean, float[] fish, int fishCount, float[] decor, int decorCount, float[] faces,
                             float[] frames, Set<BlockPos> blocks, Vec3 centre, Runnable picture, int light) {}

    /**
     * Draws a vanilla tank's water (its picture: as an aquarium's, without its own fish or decorations, nor its depth)
     * now - each tank in turn, the farthest first, then its fish and its depth (so a nearer tank covers a farther
     * one's fish).
     */
    static void drawPicture(VanillaJob job, Matrix4f view) {
        if (shader == null || job.picture() == null) {
            return;
        }
        Matrix4fStackScope scope = new Matrix4fStackScope(view);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-2.0F, -20.0F);
        try {
            RenderSystem.setShader(() -> shader);
            job.picture().run();
        } finally {
            RenderSystem.polygonOffset(0.0F, 0.0F);
            RenderSystem.disablePolygonOffset();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            scope.close();
        }
    }

    /** The model-view set to view while open. */
    private static final class Matrix4fStackScope implements AutoCloseable {
        Matrix4fStackScope(Matrix4f view) {
            RenderSystem.getModelViewStack().pushMatrix();
            RenderSystem.getModelViewStack().set(view);
            RenderSystem.applyModelViewMatrix();
        }

        @Override
        public void close() {
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    static final List<VanillaJob> VANILLA_JOBS = new ArrayList<>();
    private static boolean dirty = true;
    private static ClientLevel lastLevel;
    private static long lastScan;
    private static int lastChunkX, lastChunkZ;

    private AquariumRenderer() {}

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws java.io.IOException {
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "aquarium"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> shader = s);
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "aquarium_bake"), DefaultVertexFormat.POSITION, s -> {
                bakeShader = s;
                BAKED.values().forEach(Baked::free); // (shaders reloaded: bake again)
                BAKED.clear();
            });
        }
    }

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
    public static final class Events {
        private Events() {}

        @SubscribeEvent
        public static void onStage(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                if (MirrorRenderer.isRenderingReflection()) {
                    return;
                }
                if (IrisCompat.renderingShadowPass() || Minecraft.getInstance().level == null) {
                    ISLANDS.clear();
                    return;
                }
                drawIslands(new Matrix4f(event.getModelViewMatrix()), new Matrix4f(event.getProjectionMatrix()));
                return;
            }
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS || MirrorRenderer.isRenderingReflection()
                    || IrisCompat.renderingShadowPass()) {
                return;
            }
            VANILLA_JOBS.clear();
            VanillaAquariumRenderer.PACK_JOBS.clear();
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null || shader == null) {
                return;
            }
            Vec3 cam = event.getCamera().getPosition();
            int chunkX = SectionPos.blockToSectionCoord(cam.x), chunkZ = SectionPos.blockToSectionCoord(cam.z);
            long time = level.getGameTime();
            if (dirty || level != lastLevel || time - lastScan >= RESCAN_TICKS || time < lastScan || chunkX != lastChunkX || chunkZ != lastChunkZ) {
                scan(level, chunkX, chunkZ);
                dirty = false;
                lastLevel = level;
                lastScan = time;
                lastChunkX = chunkX;
                lastChunkZ = chunkZ;
            }
            if (FLOORS.isEmpty()) {
                return;
            }
            Matrix4f view = new Matrix4f(event.getModelViewMatrix());
            Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
            int timing = WorldTiming.start(WorldTiming.AQUARIUMS);
            for (Floor floor : FLOORS) bake(floor); // (once each: before anything's bound)
            HalfRes.mainView = true;
            try {
                InfinityMirrorRenderer.scoped(view, projection, overlay -> {
                    List<Runnable> shapes = new ArrayList<>();
                    irisOverlay = overlay;
                    try {
                        draw(FLOORS, cam, view, projection, !overlay, shapes, RANGE);
                    } finally {
                        irisOverlay = false;
                    }
                    InfinityMirrorRenderer.recordShapes(overlay, shapes, 0.0F);
                });
            } finally {
                HalfRes.mainView = false;
            }
            if (AquariumSettings.look(5)) {
                AquariumGlow.draw(glows(level, cam), cam, view, projection, (float) nowSeconds());
            }
            WorldTiming.stop(timing);
        }
    }

    // ---- the fish answering what's done: taps on the glass, food sprinkled in ----

    /** Per tank (by its corner): taps (x, y, z in the tank, when) and food flakes (x, y, z, when dropped, eaten?, its drift). */
    static final class TankLife {
        final List<double[]> taps = new ArrayList<>();
        final List<double[]> flakes = new ArrayList<>(); // x, y, z, born, eatenAt (or -1), driftX, driftZ, sinkSpeed
        /** When the eye first came near and looked (for the curious ones), or -1. */
        double watchedSince = -1;
    }

    private static final Map<Long, TankLife> LIFE = new HashMap<>();
    static final int MAX_FLAKES = 12;
    private static final float[] FLAKES = new float[MAX_FLAKES * 4];

    private static TankLife life(Floor floor) {
        return LIFE.computeIfAbsent(floor.min.asLong(), k -> new TankLife());
    }

    /** (The render test: what the tank at a block has been given - its flakes, how many eaten, and taps.) */
    static String testLife(BlockPos pos) {
        for (Floor floor : FLOORS) {
            if (floor.blocks.contains(pos)) {
                TankLife l = life(floor);
                long eaten = l.flakes.stream().filter(f -> f[4] >= 0).count();
                return "flakes=" + l.flakes.size() + " eaten=" + eaten + " taps=" + l.taps.size() + " vanilla=" + floor.vanilla;
            }
        }
        return "no tank";
    }

    private static double nowSeconds() {
        Minecraft mc = Minecraft.getInstance();
        long gameTime = mc.level == null ? 0L : mc.level.getGameTime();
        return ((gameTime % 1_728_000L) + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20.0;
    }

    /** A tap (kind 0) or food (kind 1) at a block of some tank, x y z on that block. */
    static void event(BlockPos pos, int kind, float x, float y, float z, int seed) {
        for (Floor floor : FLOORS) {
            if (!floor.blocks.contains(pos)) {
                continue;
            }
            TankLife l = life(floor);
            double t = nowSeconds();
            double tx = pos.getX() - floor.min.getX() + x, ty = pos.getY() - floor.min.getY() + y, tz = pos.getZ() - floor.min.getZ() + z;
            if (kind == 0) {
                l.taps.removeIf(tp -> t - tp[3] > 3.0 || tp[3] > t);
                if (l.taps.size() < 4) l.taps.add(new double[] {tx, ty, tz, t});
            } else {
                java.util.Random r = new java.util.Random(seed);
                double top = floor.sizeY - 0.1; // (sprinkled on the surface, round where it went in)
                l.flakes.removeIf(f -> f[4] >= 0 && t - f[4] > 1.0 || t - f[3] > 40.0 || f[3] > t);
                for (int i = 0; i < 8 && l.flakes.size() < MAX_FLAKES; i++) {
                    double fx = clampD(tx + (r.nextDouble() - 0.5) * 0.7, 0.1, floor.sizeX - 0.1), fz = clampD(tz + (r.nextDouble() - 0.5) * 0.7, 0.1, floor.sizeZ - 0.1);
                    l.flakes.add(new double[] {fx, top, fz, t + r.nextDouble() * 0.4, -1, (r.nextDouble() - 0.5) * 0.08, (r.nextDouble() - 0.5) * 0.08,
                            0.10 + r.nextDouble() * 0.08});
                }
            }
            return;
        }
    }

    /** Where a flake is at time t (it settles on the sand), or null if gone. */
    static double[] flakeAt(Floor floor, double[] f, double t) {
        double age = t - f[3];
        if (age < 0 || f[4] >= 0 && t > f[4]) {
            return null;
        }
        double floatFor = 1.2; // (a moment on the surface first)
        double sink = Math.max(0.0, age - floatFor) * f[7];
        double wob = Math.sin(age * 2.1 + f[0] * 7.0) * 0.04;
        double x = clampD(f[0] + f[5] * Math.min(age, 8.0) + wob, 0.05, floor.sizeX - 0.05), z = clampD(f[2] + f[6] * Math.min(age, 8.0), 0.05, floor.sizeZ - 0.05);
        double y = Math.max(groundH(floor, x, z) + 0.02, f[1] - sink);
        return new double[] {x, y, z};
    }

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
    public static final class Taps {
        private Taps() {}

        private static long lastTap;

        /** A knock on the glass (starting to hit an aquarium block): the fish here dart away, and the others near hear of it. */
        @SubscribeEvent
        public static void onLeftClick(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock event) {
            if (!event.getLevel().isClientSide || event.getAction() != net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.LeftClickBlock.Action.START) {
                return;
            }
            BlockPos pos = event.getPos();
            net.minecraft.world.level.block.Block block = event.getLevel().getBlockState(pos).getBlock();
            if (!(block instanceof AquariumBlock) && !(block instanceof com.example.skyblocks.JellyfishTankBlock) && !(block instanceof com.example.skyblocks.SmallTankBlock)) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastTap < 350L) {
                return;
            }
            lastTap = now;
            net.minecraft.world.phys.HitResult hit = Minecraft.getInstance().hitResult;
            Vec3 at = hit != null ? hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ()) : new Vec3(0.5, 0.5, 0.5);
            int x = Math.round((float) at.x * 100), y = Math.round((float) at.y * 100), z = Math.round((float) at.z * 100);
            event(pos, 0, x / 100.0F, y / 100.0F, z / 100.0F, 0);
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.example.skyblocks.AquariumEventPayload(pos, 0, x, y, z, 0));
        }
    }

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
    public static final class Outline {
        private Outline() {}

        /** No black outline round the one block you look at: the tank is one piece of glass. */
        @SubscribeEvent
        public static void onHighlight(net.neoforged.neoforge.client.event.RenderHighlightEvent.Block event) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null && level.getBlockState(event.getTarget().getBlockPos()).getBlock() instanceof AquariumBlock) {
                event.setCanceled(true);
            }
        }
    }

    /** The tanks near enough to light up the room round them: their light's colour, stronger the darker it is there. */
    private static List<AquariumGlow.Glow> glows(ClientLevel level, Vec3 cam) {
        List<AquariumGlow.Glow> out = new ArrayList<>();
        double night = night();
        for (Floor floor : FLOORS) {
            double cx = floor.min.getX() + floor.sizeX * 0.5, cy = floor.min.getY() + floor.sizeY * 0.5, cz = floor.min.getZ() + floor.sizeZ * 0.5;
            double reach = 32.0 + Math.max(floor.sizeX, floor.sizeZ);
            if ((cx - cam.x) * (cx - cam.x) + (cy - cam.y) * (cy - cam.y) + (cz - cam.z) * (cz - cam.z) > reach * reach || out.size() >= 8) {
                continue;
            }
            BlockPos at = BlockPos.containing(cx, floor.min.getY() + floor.sizeY + 0.5, cz);
            double bright = level.getRawBrightness(at, level.getSkyDarken()) / 15.0;
            double dark = 1.0 - bright;
            int light = lightOf(floor);
            float[] c = floor.deep ? GLOW_DEEP : floor.theme == 2 ? GLOW_THEME2 : light >= 1 && light <= 4 ? GLOW_LIGHTS[light] : GLOW_LIGHTS[0];
            double strength = (0.25 + 2.4 * dark * dark) * (floor.deep ? 0.35 : light == 4 ? 1.0 : 1.0 - 0.35 * night) * Math.min(1.5, 0.6 + 0.1 * floor.sizeY * Math.max(floor.sizeX, floor.sizeZ));
            out.add(new AquariumGlow.Glow(floor.min.getX(), floor.min.getY(), floor.min.getZ(), floor.sizeX, floor.sizeY, floor.sizeZ, c[0], c[1], c[2], (float) strength));
        }
        return out;
    }

    private static final float[] GLOW_DEEP = {0.15F, 0.4F, 0.9F}, GLOW_THEME2 = {0.85F, 0.7F, 0.35F};
    private static final float[][] GLOW_LIGHTS = {{0.55F, 0.85F, 1.0F}, {0.35F, 0.5F, 1.0F}, {1.0F, 0.62F, 0.38F}, {0.42F, 0.6F, 1.0F}, {0.7F, 0.55F, 1.0F}};

    /** A tank's light: its lid's, else the aquarium menu's for its type (the deep sea: always its own dark). */
    static int lightOf(Floor floor) {
        return floor.deep ? 0 : floor.lidLight >= 0 ? floor.lidLight : AquariumSettings.light(floor.ocean);
    }

    /** A block changed on the client: rescan if an aquarium block came or went (or a lid). */
    static void blockChanged(BlockState oldState, BlockState newState) {
        if (oldState.getBlock() instanceof AquariumBlock || newState.getBlock() instanceof AquariumBlock
                || oldState.getBlock() instanceof com.example.skyblocks.AquariumLidBlock || newState.getBlock() instanceof com.example.skyblocks.AquariumLidBlock) {
            dirty = true;
        }
    }

    /** Inside a mirror's picture: the tanks seen from the mirrored eye. */
    /** Whether any are near (a mirror's picture with them in it changes every frame). */
    static boolean any() {
        return !FLOORS.isEmpty();
    }

    static void drawInMirror(double ex, double ey, double ez, Matrix4f modelView, Matrix4f projection) {
        if (FLOORS.isEmpty() || shader == null || Minecraft.getInstance().level == null) {
            return;
        }
        lite = true; // (in a mirror: the cheaper look)
        try {
            draw(FLOORS, new Vec3(ex, ey, ez), modelView, projection, true, new ArrayList<>(), RANGE);
        } finally {
            lite = false;
        }
    }

    /** Drawing into a mirror's picture: coarser tracing, simpler light patterns. */
    private static boolean lite;
    private static final FrustumIntersection SEEN_MAIN = new FrustumIntersection(), SEEN_LITE = new FrustumIntersection();
    private static final Matrix4f SEEN_MAIN_M = new Matrix4f(), SEEN_LITE_M = new Matrix4f();

    /** Drawing the main view into the shader pack's overlay target now (AquariumRenderer.Events). */
    private static boolean irisOverlay;

    private static void draw(List<Floor> floors, Vec3 cam, Matrix4f modelView, Matrix4f projection, boolean writeDepth, List<Runnable> shapes,
                             double range) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = cam.add(new Vec3(InfinityMirrorRenderer.eyeOf(projection, modelView)));
        FrustumIntersection seen = (lite ? SEEN_LITE : SEEN_MAIN).set((lite ? SEEN_LITE_M : SEEN_MAIN_M).set(projection).mul(modelView));
        long gameTime = mc.level.getGameTime();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        float seconds = (float) ((gameTime % 1_728_000L) + partial) / 20.0F;
        Vector3f eyeOffset = InfinityMirrorRenderer.eyeOf(projection, modelView);

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(writeDepth);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-2.0F, -20.0F); // over the blocks' own faces
        // (in the normal view: worked out at half size, then put on screen - see HalfRes)
        boolean half = false;
        List<Runnable> drawnShapes = shapes;
        try {
            shader.safeGetUniform("Time").set(seconds);
            shader.safeGetUniform("Lite").set(lite ? 1.0F : 0.0F);
            shader.safeGetUniform("Night").set((float) night());
            shader.safeGetUniform("Eye").set(eyeOffset.x, eyeOffset.y, eyeOffset.z);
            RenderSystem.setShader(() -> shader);
            for (Floor floor : floors) {
                List<Face> shown = new ArrayList<>();
                for (Face f : floor.faces) {
                    Direction d = f.side();
                    double plane = f.pos().get(d.getAxis()) + (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
                    if ((d.getAxis().choose(eye.x, eye.y, eye.z) - plane) * d.getAxisDirection().getStep() <= 0.0
                            || f.pos().distToCenterSqr(eye) > range * range
                            || !seen.testAab((float) (f.pos().getX() - cam.x), (float) (f.pos().getY() - cam.y), (float) (f.pos().getZ() - cam.z),
                            (float) (f.pos().getX() + 1 - cam.x), (float) (f.pos().getY() + 1 - cam.y), (float) (f.pos().getZ() + 1 - cam.z))) {
                        continue;
                    }
                    shown.add(f);
                }
                if (shown.isEmpty()) {
                    continue;
                }
                float mx = (float) (floor.min.getX() - cam.x), my = (float) (floor.min.getY() - cam.y), mz = (float) (floor.min.getZ() - cam.z);
                float seed = (floor.min.hashCode() & 1023) / 64.0F;
                shader.safeGetUniform("BoxMin").set(mx, my, mz);
                shader.safeGetUniform("BoxSize").set((float) floor.sizeX, (float) floor.sizeY, (float) floor.sizeZ);
                shader.safeGetUniform("Seed").set(seed);
                setShape(floor);
                if (floor.vanilla && writeDepth) { // (its fish as worked out just now, for the models; its water drawn with them)
                    // (hidden the last frames, behind a wall: only its outline, unseen, to find out when it comes back - not
                    // its water, nor its fish and decoration models)
                    Occlusion vocc = HalfRes.mainView && !lite ? occlusion(floor) : null;
                    if (vocc != null) {
                        vocc.poll();
                        double ex = clampD(eye.x, floor.min.getX(), floor.min.getX() + floor.sizeX) - eye.x;
                        double ey = clampD(eye.y, floor.min.getY(), floor.min.getY() + floor.sizeY) - eye.y;
                        double ez = clampD(eye.z, floor.min.getZ(), floor.min.getZ() + floor.sizeZ) - eye.z;
                        if (vocc.hidden >= 2 && ex * ex + ey * ey + ez * ez > 9.0) {
                            MeshData outline = mesh(floor, shown, cam, false);
                            if (outline != null) {
                                RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionShader);
                                RenderSystem.colorMask(false, false, false, false);
                                RenderSystem.depthMask(false);
                                vocc.begin();
                                BufferUploader.drawWithShader(outline);
                                vocc.end();
                                RenderSystem.colorMask(true, true, true, true);
                                RenderSystem.depthMask(writeDepth);
                                RenderSystem.setShader(() -> shader);
                            }
                            continue;
                        }
                    }
                    int vShadow = vanillaShadow(floor, VANILLA_JOBS.size());
                    Runnable picture = () -> {
                        shader.safeGetUniform("BoxMin").set(mx, my, mz);
                        shader.safeGetUniform("BoxSize").set((float) floor.sizeX, (float) floor.sizeY, (float) floor.sizeZ);
                        shader.safeGetUniform("Seed").set(seed);
                        setShapeOnly(floor, vShadow);
                        MeshData later = mesh(floor, shown, cam, false); // (built when drawn: the builder is shared)
                        if (later != null) {
                            if (vocc != null) vocc.begin();
                            BufferUploader.drawWithShader(later);
                            if (vocc != null) vocc.end();
                        }
                        // seen from under the tank: its bottom into the depth, so its fish and decoration models (drawn
                        // next) stay behind the sand, not over it
                        if (eye.y < floor.min.getY()) {
                            List<Face> bottoms = new ArrayList<>();
                            for (Face f : shown) if (f.side() == Direction.DOWN) bottoms.add(f);
                            MeshData under = bottoms.isEmpty() ? null : mesh(floor, bottoms, cam, false);
                            if (under != null) {
                                boolean wrote = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
                                RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionShader);
                                RenderSystem.colorMask(false, false, false, false);
                                RenderSystem.depthMask(true);
                                BufferUploader.drawWithShader(under);
                                RenderSystem.colorMask(true, true, true, true);
                                RenderSystem.depthMask(wrote);
                                RenderSystem.setShader(() -> shader);
                            }
                        }
                    };
                    VANILLA_JOBS.add(new VanillaJob(floor.min, floor.ocean, java.util.Arrays.copyOf(FISH_DATA, floor.fishCount * 16), floor.fishCount,
                            java.util.Arrays.copyOf(floor.decor, floor.decorCount * 4), floor.decorCount, faceCorners(floor), frameStrips(floor, shown), floor.blocks,
                            new Vec3(floor.min.getX() + floor.sizeX * 0.5, floor.min.getY() + floor.sizeY * 0.5, floor.min.getZ() + floor.sizeZ * 0.5),
                            picture, lightOf(floor)));
                    continue;
                }
                // a tank that the last frames showed is wholly hidden (behind a wall): only its outline is drawn, unseen,
                // to find out when it comes back into view - none of the tracing
                Occlusion occ = HalfRes.mainView && !lite && writeDepth ? occlusion(floor) : null;
                if (occ != null) {
                    occ.poll();
                    double ex = clampD(eye.x, floor.min.getX(), floor.min.getX() + floor.sizeX) - eye.x;
                    double ey = clampD(eye.y, floor.min.getY(), floor.min.getY() + floor.sizeY) - eye.y;
                    double ez = clampD(eye.z, floor.min.getZ(), floor.min.getZ() + floor.sizeZ) - eye.z;
                    if (occ.hidden >= 2 && ex * ex + ey * ey + ez * ez > 9.0) {
                        MeshData outline = mesh(floor, shown, cam, false);
                        if (outline != null) {
                            // (the plain position shader: position_tex_color would throw away every pixel - the outline's colour
                            // is all 0 - so the query never saw it again and a tank once hidden stayed hidden)
                            RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionShader);
                            RenderSystem.colorMask(false, false, false, false);
                            RenderSystem.depthMask(false);
                            occ.begin();
                            BufferUploader.drawWithShader(outline);
                            occ.end();
                            RenderSystem.colorMask(true, true, true, true);
                            RenderSystem.depthMask(writeDepth);
                            RenderSystem.setShader(() -> shader);
                        }
                        continue;
                    }
                }
                if (!half && drawnShapes == shapes && HalfRes.begin()) { // (only once there's a tank to draw)
                    half = true;
                    drawnShapes = new ArrayList<>();
                }
                float[] scratch = faceMasks(floor, shown, eye);
                uploadMasks(scratch, shown.size() * 4, shown.size());
                float[] masks = java.util.Arrays.copyOf(scratch, shown.size() * 4); // (its own: its shape's drawn again later, the kept one by then another tank's)
                MeshData mesh = mesh(floor, shown, cam);
                RenderSystem.depthMask(writeDepth && !floor.vanilla); // (a vanilla tank: its own fish go into the picture next, then its depth)
                if (mesh != null) {
                    if (occ != null) occ.begin();
                    BufferUploader.drawWithShader(mesh);
                    if (occ != null) occ.end();
                }
                RenderSystem.depthMask(writeDepth);
                if (floor.vanilla && irisOverlay && mesh != null) {
                    // (with a shader pack: its water drawn just now, as the aquariums'; its fish and decorations noted, drawn
                    // over the pack once the block entities are done - drawn into the pack's buffers they never showed)
                    VanillaAquariumRenderer.PACK_JOBS.add(new VanillaJob(floor.min, floor.ocean, java.util.Arrays.copyOf(FISH_DATA, floor.fishCount * 16), floor.fishCount,
                            java.util.Arrays.copyOf(floor.decor, floor.decorCount * 4), floor.decorCount, faceCorners(floor), frameStrips(floor, shown), floor.blocks,
                            new Vec3(floor.min.getX() + floor.sizeX * 0.5, floor.min.getY() + floor.sizeY * 0.5, floor.min.getZ() + floor.sizeZ * 0.5),
                            null, lightOf(floor)));
                }
                drawnShapes.add(() -> {
                    shader.safeGetUniform("BoxMin").set(mx, my, mz);
                    shader.safeGetUniform("BoxSize").set((float) floor.sizeX, (float) floor.sizeY, (float) floor.sizeZ);
                    shader.safeGetUniform("Seed").set(seed);
                    setShape(floor);
                    uploadMasks(masks, masks.length, shown.size());
                    MeshData shape = mesh(floor, shown, cam);
                    if (shape != null) {
                        BufferUploader.drawWithShader(shape);
                    }
                });
            }
        } finally {
            RenderSystem.polygonOffset(0.0F, 0.0F);
            RenderSystem.disablePolygonOffset();
            RenderSystem.enableCull();
            if (half) {
                HalfRes.finish(drawnShapes, writeDepth);
                shapes.addAll(drawnShapes);
            }
        }
    }


    // ---- the fish's movement: worked out here once a frame (not again for every pixel), handed to the shader as a
    // small float texture: per fish 4 texels: (middle x, y, z, size), (forward x, y, z, species), (up x, y, z, swim
    // wave), (tail beat, turn bend, jellyfish squeeze, 0) ----

    /** Each species (as in the shader): body radii, tail radii, fin radii, speed, belly fin size. */
    private static final float[][] SPECIES = {
            {0.16F, 0.075F, 0.035F, 0.06F, 0.065F, 0.01F, 0.07F, 0.03F, 0.008F, 1.0F, 0.6F},
            {0.16F, 0.09F, 0.03F, 0.06F, 0.07F, 0.01F, 0.12F, 0.03F, 0.008F, 1.0F, 0.8F},
            {0.13F, 0.11F, 0.03F, 0.05F, 0.06F, 0.01F, 0.11F, 0.08F, 0.008F, 0.9F, 1.8F},
            {0.11F, 0.04F, 0.025F, 0.04F, 0.04F, 0.008F, 0.0F, 0.0F, 0.0F, 1.4F, 0.7F},
            {0.11F, 0.13F, 0.025F, 0.05F, 0.08F, 0.008F, 0.06F, 0.15F, 0.008F, 0.6F, 2.6F},
            {0.13F, 0.09F, 0.065F, 0.09F, 0.09F, 0.012F, 0.06F, 0.04F, 0.008F, 0.7F, 0.6F},
            {0.12F, 0.05F, 0.03F, 0.13F, 0.17F, 0.008F, 0.11F, 0.11F, 0.008F, 0.6F, 3.5F},
            {0.14F, 0.085F, 0.08F, 0.045F, 0.05F, 0.006F, 0.0F, 0.0F, 0.0F, 0.5F, 0.0F},
            {0.08F, 0.03F, 0.02F, 0.085F, 0.075F, 0.006F, 0.04F, 0.035F, 0.005F, 1.3F, 0.4F},
            {0.12F, 0.13F, 0.025F, 0.04F, 0.05F, 0.008F, 0.11F, 0.035F, 0.008F, 0.6F, 0.8F},
            {0.9F, 0.18F, 0.16F, 0.25F, 0.3F, 0.03F, 0.18F, 0.22F, 0.03F, 0.8F, 0.35F},
            {0.45F, 0.13F, 0.11F, 0.12F, 0.18F, 0.02F, 0.08F, 0.1F, 0.02F, 1.3F, 0.5F},
            {0.35F, 0.05F, 0.75F, 0.35F, 0.015F, 0.015F, 0.0F, 0.0F, 0.0F, 0.6F, 0.5F},
            {0.4F, 0.16F, 0.33F, 0.12F, 0.08F, 0.09F, 0.18F, 0.03F, 0.55F, 0.5F, 0.5F},
            {0.55F, 0.25F, 0.2F, 0.15F, 0.2F, 0.03F, 0.3F, 0.08F, 0.02F, 0.5F, 0.7F},
            {0.25F, 0.18F, 0.25F, 0.06F, 0.4F, 0.06F, 0.0F, 0.0F, 0.0F, 0.25F, 0.5F},
            {0.8F, 0.17F, 0.17F, 0.12F, 0.04F, 0.28F, 0.15F, 0.18F, 0.03F, 1.1F, 0.0F},
            {0.12F, 0.035F, 0.025F, 0.04F, 0.035F, 0.006F, 0.0F, 0.0F, 0.0F, 1.5F, 0.5F},
            {0.5F, 0.42F, 0.12F, 0.05F, 0.4F, 0.02F, 0.14F, 0.6F, 0.03F, 0.35F, 1.7F},
            {1.25F, 0.3F, 0.27F, 0.22F, 0.4F, 0.04F, 0.2F, 0.38F, 0.045F, 0.45F, 0.35F},
            // the bottom creatures: how far they reach (forward/back, up, sideways), speed
            {0.15F, 0.13F, 0.11F, 0, 0, 0, 0, 0, 0, 0.22F, 0},
            {0.16F, 0.09F, 0.17F, 0, 0, 0, 0, 0, 0, 0.45F, 0},
            {0.63F, 0.08F, 0.31F, 0, 0, 0, 0, 0, 0, 0.4F, 0},
            {0.17F, 0.13F, 0.17F, 0, 0, 0, 0, 0, 0, 0.22F, 0},
            {0.38F, 0.1F, 0.17F, 0, 0, 0, 0, 0, 0, 0.18F, 0},
            {0.13F, 0.08F, 0.06F, 0, 0, 0, 0, 0, 0, 0.35F, 0},
            // the game's own water mobs: cod, salmon, tropical fish, tadpole; squid and glow squid (mantle, arms);
            // the axolotl (on the bottom: how far it reaches)
            {0.26F, 0.07F, 0.05F, 0.07F, 0.08F, 0.008F, 0.15F, 0.05F, 0.008F, 0.8F, 0.6F},
            {0.25F, 0.075F, 0.05F, 0.08F, 0.1F, 0.009F, 0.08F, 0.07F, 0.008F, 1.1F, 0.5F},
            {0.12F, 0.085F, 0.03F, 0.05F, 0.065F, 0.008F, 0.1F, 0.06F, 0.008F, 0.9F, 0.9F},
            {0.05F, 0.04F, 0.036F, 0.095F, 0.036F, 0.004F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F},
            {0.3F, 0.07F, 0.07F, 0.13F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7F, 0.0F},
            {0.3F, 0.07F, 0.07F, 0.13F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.7F, 0.0F},
            {0.25F, 0.1F, 0.1F, 0, 0, 0, 0, 0, 0, 0.3F, 0},
            // the deep sea's: anglerfish, lanternfish
            {0.13F, 0.1F, 0.09F, 0.045F, 0.05F, 0.006F, 0.04F, 0.03F, 0.006F, 0.3F, 0.3F},
            {0.09F, 0.03F, 0.02F, 0.035F, 0.035F, 0.005F, 0.04F, 0.02F, 0.005F, 1.3F, 0.5F},
            // the cleaner shrimp (on the bottom, climbing the glass, cleaning the fish that come to it)
            {0.16F, 0.1F, 0.07F, 0, 0, 0, 0, 0, 0, 0.35F, 0},
            // the jungle river's piranha
            {0.14F, 0.1F, 0.04F, 0.05F, 0.06F, 0.01F, 0.07F, 0.045F, 0.008F, 1.1F, 0.9F},
    };

    /** The creatures that walk on the bottom (not swimming): 20-25, the axolotl, the cleaner shrimp. */
    static boolean crawler(int kind) {
        return kind >= 20 && kind <= 25 || kind == AXOLOTL || kind == CLEANER;
    }

    static final int AXOLOTL = 32;
    static final int CLEANER = 35;
    /** The cleaner shrimp's round (seconds): walking 0-24, a cleaning stop 24-36, a climb up the glass 36-48, walking 48-60. */
    private static final double CLEAN_CYCLE = 60.0;

    /** The cleaner shrimp's own clock along its walking path: standing still while it cleans and climbs. */
    private static double cleanerClock(double t, double offset) {
        double u = t + offset * CLEAN_CYCLE;
        double cyc = Math.floor(u / CLEAN_CYCLE), c = u - cyc * CLEAN_CYCLE;
        return cyc * 36.0 + (c < 24.0 ? c : c < 48.0 ? 24.0 : c - 24.0);
    }

    /** The squid and glow squid: jetting along mantle first, their arms trailing. */
    static boolean squid(int kind) {
        return kind == 30 || kind == 31;
    }

    private static final float[] FISH_DATA = new float[MAX_FISH * 16];
    private static final java.nio.FloatBuffer FISH_BUF = org.lwjgl.BufferUtils.createFloatBuffer(MAX_FISH * 16);
    private static int fishTex = -1;

    private static double clampD(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double smooth(double a, double b, double x) {
        double k = clampD((x - a) / (b - a), 0.0, 1.0);
        return k * k * (3.0 - 2.0 * k);
    }

    /**
     * How much it is night (0..1) for the tanks: the hours after sunset to sunrise, in a world with a day; 0 when night
     * mode is off in the aquarium menu.
     */
    static double night() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !AquariumSettings.nightMode() || mc.level.dimensionType().hasFixedTime()) {
            return 0.0;
        }
        double d = (mc.level.getDayTime() % 24000L) + mc.getTimer().getGameTimeDeltaPartialTick(false);
        return smooth(12000.0, 13000.0, d) * (1.0 - smooth(22800.0, 23700.0, d)); // (dark by 13000, light again by sunrise)
    }

    /** Per tank: its own clock for the fish (running slower at night, when they rest), and when last moved on. */
    private static final Map<Long, double[]> FISH_CLOCK = new HashMap<>();

    /** Per tank (by its corner): the fish's dodging offsets and how fast they're changing, and when last moved. */
    private static final Map<Long, double[]> DODGE = new HashMap<>();

    /**
     * Where every fish of this tank is this moment, which way it faces, how it swims: wandering loops round its water
     * (bursts and glides, rising and sinking), schools following their leader, leaning and bending into turns, and
     * easing out of each other's way (the smaller one moving more) instead of swimming through each other.
     */
    private static void fishFrame(Floor floor, double tReal) {
        java.util.Arrays.fill(FISH_DATA, 0.0F);
        // the fish's clock: slower at night (they rest, low in the tank)
        double night = night();
        long ck = floor.min.asLong() * 13L + floor.fishCount;
        double[] clock = FISH_CLOCK.get(ck);
        if (clock == null) {
            if (FISH_CLOCK.size() > 256) {
                FISH_CLOCK.clear();
            }
            clock = new double[] {tReal, tReal};
            FISH_CLOCK.put(ck, clock);
        }
        double step = tReal - clock[0];
        if (step < 0.0 || step > 1.0) {
            step = 0.0; // (a jump: carry on from here)
        }
        clock[0] = tReal;
        clock[1] += step * (1.0 - 0.6 * night);
        double t = clock[1];
        float[] r = floor.rnd;
        int n = floor.fishCount;
        double[] px = new double[n], py = new double[n], pz = new double[n], vxs = new double[n], vys = new double[n], vzs = new double[n];
        double[] axs = new double[n], azs = new double[n], sizes = new double[n], rad = new double[n], waves = new double[n], beats = new double[n];
        double[] walks = new double[n];
        double[] squeezes = new double[n], lo = new double[n * 3], hi = new double[n * 3];
        boolean[] follower = new boolean[n];
        for (int i = 0; i < n; i++) {
            int kind = floor.kinds[i];
            float[] sp = SPECIES[kind];
            double bx = sp[0], by = sp[1], bz = sp[2], tx = sp[3], ty = sp[4], fy = sp[7], fz = sp[8];
            boolean school = kind == 3 || kind == 17 || kind == 26 || kind == 29 || kind == 34;
            int lead = i;
            if (school) {
                for (int j = 0; j < i; j++) {
                    if (floor.kinds[j] == kind) {
                        lead = j;
                        break;
                    }
                }
            }
            double mx = floor.fish[lead * 8], my = floor.fish[lead * 8 + 1], mz = floor.fish[lead * 8 + 2];
            double qx = floor.fish[lead * 8 + 4], qy = floor.fish[lead * 8 + 5], qz = floor.fish[lead * 8 + 6];
            double ox = 0.0, oy = 0.0, oz = 0.0;
            if (lead < i) {
                double k = clampD(Math.min(qx, qz) * 0.3, 0.06, 0.55);
                ox = r[i * 10 + 7] * k;
                oy = r[i * 10 + 8] * 0.45 * k;
                oz = r[i * 10 + 9] * k;
            }
            boolean crawler = crawler(kind);
            double extent = crawler ? Math.max(bx, bz) : Math.max(bx + tx * 1.6, Math.max(bz, fz));
            // size: mostly middling, now and then a small young one or a big old one (schools more even, the big
            // animals varying most); always made to fit the water it has
            double u = r[i * 10] * 2.0 - 1.0;
            double spread = school ? (AquariumSettings.look(21) ? 0.6 : 0.35) : kind == 10 || kind == 12 || kind == 13 || kind == 14 || kind == 18 || kind == 19 ? 1.0 : 0.9;
            double size = (floor.ocean ? 1.0 : 0.9) * (1.0 + spread * 0.5 * u * Math.abs(u));
            if (kind == 18) {
                size *= 1.9;
            }
            if (squid(kind) && !floor.vanilla) {
                size *= 1.4; // (the squid a little bigger in the aquariums)
            }
            if (crawler && floor.ocean) {
                size *= kind == 21 ? 1.8 : kind == 23 ? 1.5 : kind == 25 ? 1.4 : 1.0; // (the ocean's are bigger)
            }
            size = Math.min(size, Math.max(Math.min(qx - Math.abs(ox), qz - Math.abs(oz)) - 0.08, 0.1) / extent);
            double tallH = by + (kind == 15 ? ty * 2.0 : 0.0) + (kind == 18 ? 0.8 : 0.7) * Math.max(fy, by * 0.42 * sp[10]) + (kind == 4 ? by * 0.8 : 0.0);
            if (crawler) {
                tallH = by;
            }
            size = Math.min(size, Math.max(crawler ? qy * 2.0 - 0.2 : qy - Math.abs(oy) - 0.05, 0.1) / Math.max(tallH, 0.05));
            double speed = (0.25 + 0.35 * r[lead * 10 + 1]) * sp[9];
            double rx = Math.max(qx - Math.abs(ox) - (extent * size + 0.06), 0.02);
            double ry = Math.max(qy - Math.abs(oy) - (tallH * size + 0.04), 0.02);
            double rz = Math.max(qz - Math.abs(oz) - (extent * size + 0.06), 0.02);
            double p0 = r[lead * 10 + 2] * Math.PI * 2.0, p1 = r[lead * 10 + 3] * Math.PI * 2.0, p2 = r[lead * 10 + 4] * Math.PI * 2.0;
            double level = my + (r[lead * 10 + 5] * 2.0 - 1.0) * ry * 0.6;
            // the path, and how fast and which way it's going along it (exactly, not from differences)
            double tt = kind == CLEANER ? cleanerClock(t, r[i * 10 + 6]) : t; // (the cleaner shrimp stops now and then)
            if (lead < i) { // a school: each one a little behind its leader along the same way, so turns ripple back through it
                follower[i] = true;
                tt -= 0.15 + 0.45 * Math.abs(r[i * 10 + 7]);
            }
            double sn = Math.sin(0.7 * tt + p2), cs = Math.cos(0.7 * tt + p2);
            double halt = crawler ? 0.93 : squid(kind) ? 0.85 : 0.45; // (how much it slows between bursts: the bottom creatures stop and go)
            double a = speed * (tt + halt * sn / 0.7), da = speed * (1.0 + halt * cs), dda = -speed * halt * 0.7 * sn;
            double x = 0.78 * Math.sin(a + p0) + 0.22 * Math.sin(2.3 * a + p1);
            double x1 = 0.78 * Math.cos(a + p0) + 0.506 * Math.cos(2.3 * a + p1);
            double x2 = -0.78 * Math.sin(a + p0) - 1.1638 * Math.sin(2.3 * a + p1);
            double z = 0.78 * Math.sin(0.73 * a + p1) + 0.22 * Math.sin(1.9 * a + p0 + 1.0);
            double z1 = 0.5694 * Math.cos(0.73 * a + p1) + 0.418 * Math.cos(1.9 * a + p0 + 1.0);
            double z2 = -0.415662 * Math.sin(0.73 * a + p1) - 0.7942 * Math.sin(1.9 * a + p0 + 1.0);
            double ky = kind == 15 || crawler ? 0.0 : ry * 0.4;
            double y = level + ky * Math.sin(0.31 * a + p2);
            double y1 = ky * 0.31 * Math.cos(0.31 * a + p2);
            vxs[i] = rx * x1 * da;
            vys[i] = y1 * da;
            vzs[i] = rz * z1 * da;
            axs[i] = rx * (x2 * da * da + x1 * dda);
            azs[i] = rz * (z2 * da * da + z1 * dda);
            double cx = mx + rx * x, cy = clampD(y, my - ry, my + ry), cz = mz + rz * z;
            // jellyfish: squeeze (quickly) and relax (slowly), rising a little with each squeeze
            double jph = t * 0.4 + r[i * 10 + 6];
            jph -= Math.floor(jph);
            double squeeze = smooth(0.0, 0.12, jph) * (1.0 - smooth(0.12, 0.9, jph));
            if (squid(kind)) { // a squid: its mantle squeezed hard just as it surges forward, filling again as it glides
                squeeze = Math.pow(0.5 + 0.5 * Math.cos(0.7 * t + p2 + 0.5), 3.0);
            }
            double fi = i;
            double bob = kind == 15 ? 0.25 * Math.sin(t * 0.6 + fi) + 0.05 * squeeze : 0.03 * Math.sin(t * 0.7 + fi);
            if (school) {
                cx += 0.03 * Math.sin(t * 1.7 + fi * 2.1);
                cy += 0.015 * Math.sin(t * 1.3 + fi);
                cz += 0.03 * Math.cos(t * 1.5 + fi * 1.3);
            }
            if (night > 0.0 && (kind < 10 || kind == 11 || kind == 14 || kind == 17 || kind >= 26 && kind <= 29)) {
                cy += (my - ry - cy) * 0.65 * night; // (resting low at night)
            }
            if (lead < i) { // (its place in the school turns with the school)
                double hl0 = Math.hypot(vxs[i], vzs[i]);
                if (hl0 > 1.0e-6) {
                    double hx0 = vxs[i] / hl0, hz0 = vzs[i] / hl0, nox = hx0 * ox - hz0 * oz, noz = hz0 * ox + hx0 * oz;
                    ox = nox;
                    oz = noz;
                }
            }
            double yRoom = Math.max(qy - tallH * size - 0.04, 0.02);
            px[i] = cx + ox;
            py[i] = clampD(cy + oy + bob, my - yRoom, my + yRoom);
            pz[i] = cz + oz;
            boolean onBottom = my - qy < 0.5;
            if (crawler) { // on the sand (the stingray gliding just over it, now and then rising; the shrimp hopping)
                double sand = my - qy + (onBottom ? groundH(floor, px[i], pz[i]) : 0.12);
                py[i] = sand + (kind == 22 ? 0.03 + 0.18 * Math.max(Math.sin(t * 0.23 + fi * 1.7), 0.0) * Math.min(qy * 2.0 - 0.5, 1.0)
                        : kind == 25 ? 0.03 * Math.pow(Math.max(Math.sin(a * 3.0 + fi), 0.0), 6.0) : 0.002);
                yRoom = 0.0;
                my = py[i];
            }
            double minY = -1.0e9;
            if (!crawler && onBottom && hills(floor)) { // (above the ground's hills)
                minY = Math.min(groundH(floor, px[i], pz[i]) + tallH * size + 0.03, my + yRoom);
                py[i] = Math.max(py[i], minY);
            }
            // where it may go (dodging included): inside its water
            double xRoom = Math.max(qx - extent * size - 0.04, 0.02), zRoom = Math.max(qz - extent * size - 0.04, 0.02);
            lo[i * 3] = mx - xRoom; hi[i * 3] = mx + xRoom;
            lo[i * 3 + 1] = Math.max(my - yRoom, minY); hi[i * 3 + 1] = Math.max(my + yRoom, lo[i * 3 + 1]);
            lo[i * 3 + 2] = mz - zRoom; hi[i * 3 + 2] = mz + zRoom;
            sizes[i] = size;
            rad[i] = crawler ? size * Math.max(bx, bz) * 0.6 : size * Math.max(0.55 * (bx + tx * 1.6), Math.max(0.6 * tallH, bz));
            double burst = 1.0 + halt * cs;
            walks[i] = a * (kind == 21 ? 9.0 : 6.0) / Math.max(size, 0.3); // (steps taken: as far as it has gone)
            double beatK = (7.0 + 4.0 * speed) / Math.max(size * extent * 4.0, 1.0);
            double wave = beatK * (0.35 * t + 0.65 * (t + 0.45 * sn / 0.7)) + fi * 2.0;
            waves[i] = wave % (Math.PI * 2.0 * 1000.0); // (kept small: whole turns don't change anything)
            beats[i] = 0.55 + 0.45 * burst / 1.45;
            squeezes[i] = kind == CLEANER ? 0.0 : squeeze;
        }
        // ---- the cleaner shrimp: now and then it stops and a fish comes down to it to be cleaned; now and then it
        // climbs a little way up the glass, grazes there and comes back down ----
        double[] ovF = new double[n * 3], ovU = new double[n * 3];
        boolean[] ov = new boolean[n];
        for (int i = 0; i < n; i++) {
            if (floor.kinds[i] == CLEANER) {
                cleaner(floor, i, t, px, py, pz, vxs, vys, vzs, axs, azs, sizes, beats, walks, squeezes, lo, hi, ovF, ovU, ov);
            }
        }
        // ---- a music box playing near the tank: every fish hops with each note, swaying one way then the other ----
        Minecraft mcm = Minecraft.getInstance();
        if (mcm.level != null) {
            double cxw = floor.min.getX() + floor.sizeX * 0.5, cyw = floor.min.getY() + floor.sizeY * 0.5, czw = floor.min.getZ() + floor.sizeZ * 0.5;
            float[] beat = com.example.skyblocks.MusicBoxBlockEntity.beat(mcm.level, cxw, cyw, czw, 10.0 + Math.max(floor.sizeX, floor.sizeZ) * 0.5,
                    mcm.getTimer().getGameTimeDeltaPartialTick(false));
            if (beat[0] > 0.002) {
                for (int i = 0; i < n; i++) {
                    boolean low = crawler(floor.kinds[i]);
                    double side = ((int) beat[1] + i) % 2 == 0 ? 1.0 : -1.0;
                    double hop = beat[0] * (low ? 0.025 : 0.05) * Math.max(sizes[i], 0.4);
                    py[i] += hop;
                    if (!low) {
                        px[i] += side * beat[0] * 0.02 * vzs[i] / Math.max(Math.hypot(vxs[i], vzs[i]), 1.0e-4);
                        pz[i] -= side * beat[0] * 0.02 * vxs[i] / Math.max(Math.hypot(vxs[i], vzs[i]), 1.0e-4);
                        beats[i] = Math.max(beats[i], 0.6 + 0.4 * beat[0]);
                    } else {
                        walks[i] += beat[0] * 0.15; // (tapping its feet)
                    }
                }
            }
        }
        // ---- keeping out of each other's way: each fish eases away from any it's too close to (the smaller one
        // moving more), and drifts back to its own path once clear ----
        long key = floor.min.asLong() * 31L + n * 7L + (floor.ocean ? 1L : 0L);
        double[] st = DODGE.get(key);
        if (st == null || st.length != n * 6 + 1) {
            if (DODGE.size() > 256) {
                DODGE.clear();
            }
            st = new double[n * 6 + 1];
            st[n * 6] = tReal;
            DODGE.put(key, st);
        }
        double dt = clampD(tReal - st[n * 6], 0.0, 0.1);
        double[] faceDir = new double[n * 3], faceW = new double[n], fright = new double[n];
        if (tReal < st[n * 6] - 1.0) {
            java.util.Arrays.fill(st, 0.0); // (time went backwards: start over)
        }
        st[n * 6] = tReal;
        double[] dodgeV = new double[n * 3];
        System.arraycopy(st, n * 3, dodgeV, 0, n * 3); // (drawn again this frame: as it was)
        if (dt > 0.0) {
            double[] push = new double[n * 3];
            boolean[] near = new boolean[n];
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    double dx = px[i] + st[i * 3] - px[j] - st[j * 3];
                    double dy = py[i] + st[i * 3 + 1] - py[j] - st[j * 3 + 1];
                    double dz = pz[i] + st[i * 3 + 2] - pz[j] - st[j * 3 + 2];
                    double m = (rad[i] + rad[j]) * 1.1;
                    double d2 = dx * dx + dy * dy + dz * dz;
                    if (d2 >= m * m) {
                        continue;
                    }
                    double d = Math.sqrt(d2);
                    if (d < 1.0e-5) {
                        dx = 0.0; dy = i < j ? 1.0 : -1.0; dz = 0.0; d = 1.0;
                    } else {
                        dx /= d; dy /= d; dz /= d;
                    }
                    double over = m - Math.min(d, m);
                    double ri = rad[i] * rad[i], rj = rad[j] * rad[j];
                    double wi = rj / (ri + rj), wj = ri / (ri + rj); // (the smaller one moves more)
                    push[i * 3] += dx * over * wi; push[i * 3 + 1] += dy * over * wi * 0.8; push[i * 3 + 2] += dz * over * wi;
                    push[j * 3] -= dx * over * wj; push[j * 3 + 1] -= dy * over * wj * 0.8; push[j * 3 + 2] -= dz * over * wj;
                    if (crawler(floor.kinds[i])) push[i * 3 + 1] = 0.0; // (the bottom creatures stay on the sand)
                    if (crawler(floor.kinds[j])) push[j * 3 + 1] = 0.0;
                    near[i] = true;
                    near[j] = true;
                }
            }
            // the bottom creatures walk round the decorations (rocks, castle, chest...), not through them
            for (int i = 0; i < n; i++) {
                boolean low = crawler(floor.kinds[i]);
                if (!low && !follower[i]) {
                    continue;
                }
                for (int d = 0; d < floor.decorCount; d++) {
                    if (!low) { // (a school fish: round what stands up in its way, so the school parts and joins again)
                        int pk0 = Math.round(floor.decor[d * 4 + 3]);
                        double top = floor.decor[d * 4 + 1] + (pk0 / 256) / 10.0 * 0.9;
                        if (py[i] + st[i * 3 + 1] > top + rad[i]) continue;
                    }
                    int pk = Math.round(floor.decor[d * 4 + 3]);
                    double sz = (pk / 256) / 10.0;
                    int type = pk % 16;
                    double dr = sz * decorFootprint(floor.theme, type) + 0.02;
                    double dx = px[i] + st[i * 3] - floor.decor[d * 4], dz = pz[i] + st[i * 3 + 2] - floor.decor[d * 4 + 2];
                    double m = rad[i] * 0.8 + dr;
                    double d2 = dx * dx + dz * dz;
                    if (d2 >= m * m) {
                        continue;
                    }
                    double dd = Math.sqrt(d2);
                    if (dd < 1.0e-5) { dx = 1.0; dz = 0.0; dd = 1.0; } else { dx /= dd; dz /= dd; }
                    double over = m - dd;
                    push[i * 3] += dx * over * 1.5;
                    push[i * 3 + 2] += dz * over * 1.5;
                    near[i] = true;
                }
                if (low && floor.drift[3] >= 16.0F) { // (and round the driftwood: along its length)
                    int pk = Math.round(floor.drift[3]);
                    double ang = ((pk / 16) % 16) * 0.3927, sz = (pk / 256) / 10.0, ca = Math.cos(ang), sa = Math.sin(ang);
                    double ax = floor.drift[0] + (ca * -0.5) * sz, az = floor.drift[2] + (sa * -0.5) * sz;
                    double bx = floor.drift[0] + (ca * 0.4 - sa * 0.2) * sz, bz = floor.drift[2] + (sa * 0.4 + ca * 0.2) * sz;
                    double qx = px[i] + st[i * 3], qz = pz[i] + st[i * 3 + 2];
                    double ex = bx - ax, ez = bz - az, k = clampD(((qx - ax) * ex + (qz - az) * ez) / (ex * ex + ez * ez), 0.0, 1.0);
                    double dx = qx - (ax + ex * k), dz = qz - (az + ez * k), dd = Math.sqrt(dx * dx + dz * dz);
                    double m = rad[i] * 0.8 + 0.06 * sz + 0.02;
                    if (dd < m) {
                        if (dd < 1.0e-5) { dx = -ez; dz = ex; dd = Math.sqrt(dx * dx + dz * dz); }
                        push[i * 3] += dx / dd * (m - dd) * 1.5;
                        push[i * 3 + 2] += dz / dd * (m - dd) * 1.5;
                        near[i] = true;
                    }
                }
            }
            behaviours(floor, tReal, n, px, py, pz, st, rad, follower, push, faceDir, faceW, fright);
            double ease = 1.0 - Math.exp(-dt * 2.5);
            for (int i = 0; i < n; i++) {
                for (int k = 0; k < 3; k++) {
                    // one smooth pull: out of the way while too close, back to its own path otherwise (no switching
                    // between the two, which made it jitter at the edge)
                    double before = st[i * 3 + k];
                    double now = before + (push[i * 3 + k] * 3.0 - before * 0.5) * dt;
                    double base = k == 0 ? px[i] : k == 1 ? py[i] : pz[i];
                    now = clampD(base + now, lo[i * 3 + k], hi[i * 3 + k]) - base; // (staying in its water)
                    st[i * 3 + k] = now;
                    double sv = st[n * 3 + i * 3 + k]; // (how fast it's dodging, smoothed: for which way it faces)
                    sv += ((now - before) / dt - sv) * ease;
                    st[n * 3 + i * 3 + k] = sv;
                    dodgeV[i * 3 + k] = sv;
                }
            }
        }
        // ---- heading (along its path plus any dodging: it turns away as it dodges), leaning into turns ----
        for (int i = 0; i < n; i++) {
            int kind = floor.kinds[i];
            // (the dodge only turns it partway: never more than about a third of the way round, so it doesn't spin)
            double pv = Math.sqrt(vxs[i] * vxs[i] + vys[i] * vys[i] + vzs[i] * vzs[i]);
            double dv = Math.sqrt(dodgeV[i * 3] * dodgeV[i * 3] + dodgeV[i * 3 + 1] * dodgeV[i * 3 + 1] + dodgeV[i * 3 + 2] * dodgeV[i * 3 + 2]);
            double dk = dv > 0.6 * pv ? 0.6 * pv / dv : 1.0;
            double vx = vxs[i] + dodgeV[i * 3] * dk, vy = vys[i] + dodgeV[i * 3 + 1] * dk, vz = vzs[i] + dodgeV[i * 3 + 2] * dk;
            if (faceW[i] > 0.0) { // (looking at you, at its food, or away from a knock)
                double vm = Math.max(Math.sqrt(vx * vx + vy * vy + vz * vz), 0.05), w = Math.min(faceW[i], 0.95);
                vx = vx * (1 - w) + faceDir[i * 3] * vm * w;
                vy = vy * (1 - w) + faceDir[i * 3 + 1] * vm * w * 0.5;
                vz = vz * (1 - w) + faceDir[i * 3 + 2] * vm * w;
            }
            double hl = Math.sqrt(vx * vx + vz * vz);
            double hx = hl > 1.0e-6 ? vx / hl : 1.0, hz = hl > 1.0e-6 ? vz / hl : 0.0;
            double fyv = clampD(vy / Math.max(hl, 1.0e-4), -0.45, 0.45);
            double fl = Math.sqrt(1.0 + fyv * fyv);
            double fx = hx / fl, fwy = fyv / fl, fwz = hz / fl;
            double sx = -hz, sz = hx; // (sideways, level)
            double curve = (axs[i] * sx + azs[i] * sz) / (hl * hl + 0.002);
            double bank = clampD(curve * 0.25, -0.4, 0.4) * (kind == 12 ? 2.0 : 1.0);
            double ux = -sz * fwy + sx * bank, uy = sz * fx - sx * fwz, uz = sx * fwy + sz * bank; // cross(side, fwd) + side * bank
            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ul;
            uy /= ul;
            uz /= ul;
            if (kind == 15) {
                fx = 1.0; fwy = 0.0; fwz = 0.0;
                ux = 0.0; uy = 1.0; uz = 0.0;
            }
            if (ov[i]) { // (the cleaner shrimp on the glass, turning onto it or off it)
                fx = ovF[i * 3]; fwy = ovF[i * 3 + 1]; fwz = ovF[i * 3 + 2];
                ux = ovU[i * 3]; uy = ovU[i * 3 + 1]; uz = ovU[i * 3 + 2];
            } else if (crawler(kind)) { // the bottom creatures stay level; a crab faces across the way it walks (sideways)
                fx = hx; fwy = 0.0; fwz = hz;
                if (kind == 21) {
                    double pa = t * 0.05 + floor.rnd[i * 10 + 4] * 6.0;
                    double sgn = (-hz * Math.cos(pa) + hx * Math.sin(pa)) >= 0.0 ? 1.0 : -1.0;
                    fx = -hz * sgn;
                    fwz = hx * sgn;
                }
                ux = 0.0; uy = 1.0; uz = 0.0;
            }
            double bx = SPECIES[kind][0];
            double bend = kind == 15 || crawler(kind) || squid(kind) ? 0.0 : clampD(curve * sizes[i], -0.6 / bx, 0.6 / bx);
            int o = i * 16;
            FISH_DATA[o] = (float) (px[i] + st[i * 3]); FISH_DATA[o + 1] = (float) (py[i] + st[i * 3 + 1]); FISH_DATA[o + 2] = (float) (pz[i] + st[i * 3 + 2]);
            FISH_DATA[o + 3] = (float) sizes[i];
            FISH_DATA[o + 4] = (float) fx; FISH_DATA[o + 5] = (float) fwy; FISH_DATA[o + 6] = (float) fwz; FISH_DATA[o + 7] = kind;
            FISH_DATA[o + 8] = (float) ux; FISH_DATA[o + 9] = (float) uy; FISH_DATA[o + 10] = (float) uz; FISH_DATA[o + 11] = (float) waves[i];
            FISH_DATA[o + 12] = (float) Math.min(1.0, fright[i] > 0.05 ? Math.max(beats[i], 0.7 + 0.3 * fright[i]) : beats[i]); FISH_DATA[o + 13] = (float) bend; FISH_DATA[o + 14] = (float) squeezes[i];
            FISH_DATA[o + 15] = (float) (walks[i] % 1000.0);
        }
    }

    /**
     * What the fish do about what's going on (pushes added to their dodging, which way they face, how scared):
     * darting away from a tap on the glass; rising to food and eating it; the curious ones coming to the glass to look
     * at you while you're near and looking.
     */
    private static void behaviours(Floor floor, double t, int n, double[] px, double[] py, double[] pz, double[] st, double[] rad, boolean[] follower,
                                   double[] push, double[] faceDir, double[] faceW, double[] fright) {
        TankLife l = LIFE.get(floor.min.asLong());
        Minecraft mc = Minecraft.getInstance();
        // ---- taps: everyone near darts away for a couple of seconds ----
        if (l != null) {
            l.taps.removeIf(tp -> t - tp[3] > 3.0 || tp[3] > t + 1.0);
            for (double[] tp : l.taps) {
                double age = t - tp[3];
                if (age < 0) continue;
                double k = 2.6 * Math.exp(-age * 1.6);
                for (int i = 0; i < n; i++) {
                    double x = px[i] + st[i * 3] - tp[0], y = py[i] + st[i * 3 + 1] - tp[1], z = pz[i] + st[i * 3 + 2] - tp[2];
                    double d = Math.sqrt(x * x + y * y + z * z) + 1.0e-4;
                    double reach = 1.6 + Math.max(floor.sizeX, floor.sizeZ) * 0.15;
                    double s = k * Math.max(0.0, 1.0 - d / reach);
                    if (s <= 0.0) continue;
                    boolean low = crawler(floor.kinds[i]);
                    push[i * 3] += x / d * s;
                    if (!low) push[i * 3 + 1] += y / d * s * 0.5;
                    push[i * 3 + 2] += z / d * s;
                    fright[i] = Math.max(fright[i], Math.min(1.0, s));
                    if (!low) {
                        faceDir[i * 3] = x / d;
                        faceDir[i * 3 + 1] = y / d;
                        faceDir[i * 3 + 2] = z / d;
                        faceW[i] = Math.max(faceW[i], Math.min(0.9, s * 1.5));
                    }
                }
            }
            // ---- food: each fish goes for the flake nearest it; close enough and it's eaten ----
            l.flakes.removeIf(f -> f[4] >= 0 && t - f[4] > 1.0 || t - f[3] > 40.0 || f[3] > t + 2.0);
            double[][] at = new double[l.flakes.size()][];
            for (int k = 0; k < at.length; k++) at[k] = flakeAt(floor, l.flakes.get(k), t);
            boolean[] taken = new boolean[at.length];
            for (int i = 0; i < n; i++) {
                if (fright[i] > 0.3) continue;
                boolean low = crawler(floor.kinds[i]);
                double x0 = px[i] + st[i * 3], y0 = py[i] + st[i * 3 + 1], z0 = pz[i] + st[i * 3 + 2];
                int best = -1;
                double bd = 1e9;
                for (int k = 0; k < at.length; k++) {
                    if (at[k] == null || taken[k] && !low) continue;
                    if (low && at[k][1] > groundH(floor, at[k][0], at[k][2]) + 0.08) continue; // (the bottom creatures only get what reaches the sand)
                    double x = at[k][0] - x0, y = at[k][1] - y0, z = at[k][2] - z0, d = x * x + y * y * (low ? 0 : 1) + z * z;
                    if (d < bd) { bd = d; best = k; }
                }
                if (best < 0) continue;
                taken[best] = true;
                double[] fp = at[best];
                double x = fp[0] - x0, y = fp[1] - y0, z = fp[2] - z0, d = Math.sqrt(x * x + (low ? 0 : y * y) + z * z) + 1.0e-4;
                double w = 2.2;
                push[i * 3] += x * w;
                if (!low) push[i * 3 + 1] += y * w;
                push[i * 3 + 2] += z * w;
                if (!low) {
                    faceDir[i * 3] = x / d;
                    faceDir[i * 3 + 1] = y / d;
                    faceDir[i * 3 + 2] = z / d;
                    faceW[i] = Math.max(faceW[i], 0.75);
                }
                if (d < rad[i] * 0.45 + 0.07) {
                    l.flakes.get(best)[4] = t; // (gulped)
                }
            }
        }
        // ---- habits: now and then a fish rests low near the bottom, pecks at the sand (nose down), or hides among the
        // tall plants a while; then swims on its way again ----
        if (AquariumSettings.look(15)) {
            int plants = 0;
            int[] plantAt = new int[8];
            for (int d = 0; d < floor.decorCount && plants < 8; d++) {
                int ty = Math.round(floor.decor[d * 4 + 3]) % 16;
                if (ty == 13 || ty == 12 || floor.theme == 2 && ty == 9) plantAt[plants++] = d;
            }
            for (int i = 0; i < n; i++) {
                int kind = floor.kinds[i];
                if (crawler(kind) || follower[i] || kind == 15 || squid(kind) || fright[i] > 0.05 || faceW[i] > 0.3 || rad[i] > 0.4) continue;
                double h = floor.rnd[i * 10 + 8] * 5.17 + i * 0.381;
                h -= Math.floor(h);
                double ph = t / 45.0 + h * 7.0;
                double in = ph - Math.floor(ph);
                int what = (int) Math.floor(h * 3.0 + Math.floor(ph)) % 3; // (a different one each time round)
                double want = smooth(0.0, 0.05, in) * (1.0 - smooth(0.25, 0.32, in)); // (a quarter of the time, now and then)
                if (want <= 0.0) continue;
                double x0 = px[i] + st[i * 3], y0 = py[i] + st[i * 3 + 1], z0 = pz[i] + st[i * 3 + 2];
                double g = groundH(floor, x0, z0);
                if (what == 2 && plants == 0) what = 0;
                if (what == 0) { // resting: low over the bottom, barely moving
                    push[i * 3 + 1] += (g + rad[i] + 0.12 - y0) * 1.2 * want;
                } else if (what == 1) { // pecking at the sand: down to it, nose first, now and then
                    double peck = 0.5 + 0.5 * Math.sin(t * 2.3 + i);
                    push[i * 3 + 1] += (g + rad[i] * 0.6 + 0.04 + 0.05 * peck - y0) * 1.6 * want;
                    double hl = Math.hypot(st[n * 3 + i * 3], st[n * 3 + i * 3 + 2]) + 1.0e-3; // (the way it's going)
                    double fx = st[n * 3 + i * 3] / hl, fz = st[n * 3 + i * 3 + 2] / hl;
                    if (hl < 0.02) { fx = Math.cos(h * 6.28); fz = Math.sin(h * 6.28); }
                    faceDir[i * 3] = fx * 0.6;
                    faceDir[i * 3 + 1] = -0.8;
                    faceDir[i * 3 + 2] = fz * 0.6;
                    faceW[i] = Math.max(faceW[i], 0.6 * want * (y0 - g < rad[i] + 0.2 ? 1.0 : 0.3));
                } else { // hiding among the tall plants
                    int d = plantAt[(int) (h * 97.0) % plants];
                    double sz = (Math.round(floor.decor[d * 4 + 3]) / 256) / 10.0;
                    double tx = floor.decor[d * 4] + 0.12 * Math.cos(t * 0.3 + i), tz = floor.decor[d * 4 + 2] + 0.12 * Math.sin(t * 0.3 + i);
                    double ty = floor.decor[d * 4 + 1] + Math.min(sz * 0.4, floor.sizeY * 0.4) + 0.1;
                    push[i * 3] += (tx - x0) * 0.9 * want;
                    push[i * 3 + 1] += (ty - y0) * 0.9 * want;
                    push[i * 3 + 2] += (tz - z0) * 0.9 * want;
                }
            }
        }
        // ---- the curious ones: while you're near and looking, now and then one comes to the glass to look back ----
        if (mc.gameRenderer == null || mc.gameRenderer.getMainCamera() == null) return;
        Vec3 eyeW = mc.gameRenderer.getMainCamera().getPosition();
        double ex = eyeW.x - floor.min.getX(), ey = eyeW.y - floor.min.getY(), ez = eyeW.z - floor.min.getZ();
        double nx = clampD(ex, 0, floor.sizeX), ny = clampD(ey, 0, floor.sizeY), nz = clampD(ez, 0, floor.sizeZ);
        double gap = Math.sqrt((ex - nx) * (ex - nx) + (ey - ny) * (ey - ny) + (ez - nz) * (ez - nz));
        org.joml.Vector3f look = mc.gameRenderer.getMainCamera().getLookVector();
        double cxT = floor.sizeX * 0.5 - ex, cyT = floor.sizeY * 0.5 - ey, czT = floor.sizeZ * 0.5 - ez, cl = Math.sqrt(cxT * cxT + cyT * cyT + czT * czT) + 1e-4;
        boolean watching = gap > 0.05 && gap < 6.0 && (look.x() * cxT + look.y() * cyT + look.z() * czT) / cl > 0.55;
        TankLife lf = life(floor);
        if (!watching) {
            lf.watchedSince = -1;
            return;
        }
        if (lf.watchedSince < 0 || lf.watchedSince > t) lf.watchedSince = t;
        double watched = t - lf.watchedSince;
        if (watched < 1.5) return;
        for (int i = 0; i < n; i++) {
            int kind = floor.kinds[i];
            if (crawler(kind) || follower[i] || kind == 15 || squid(kind) || fright[i] > 0.05 || faceW[i] > 0.5) continue;
            double h = floor.rnd[i * 10 + 5] * 7.31 + i * 0.618;
            h -= Math.floor(h);
            if (h > 0.5) continue; // (only some are curious)
            double phase = (watched - 1.5) / 16.0 + h * 3.0;
            double in = phase - Math.floor(phase);
            double want = smooth(0.0, 0.08, in) * (1.0 - smooth(0.45, 0.55, in)); // (comes, stays a while, swims off again)
            if (want <= 0.0) continue;
            // to the glass on your side, nearest you, a little apart from the others
            double side = (h - 0.25) * 2.4;
            double inset = rad[i] + 0.18;
            double tx = clampD(nx + (Math.abs(ex - nx) > Math.abs(ez - nz) ? 0 : side), inset, floor.sizeX - inset);
            double tz = clampD(nz + (Math.abs(ex - nx) > Math.abs(ez - nz) ? side : 0), inset, floor.sizeZ - inset);
            double ty = clampD(ey - 0.25 + (h - 0.25) * 0.6, 0.35 + rad[i], floor.sizeY - 0.25 - rad[i]);
            double x0 = px[i] + st[i * 3], y0 = py[i] + st[i * 3 + 1], z0 = pz[i] + st[i * 3 + 2];
            double w = 1.4 * want;
            push[i * 3] += (tx - x0) * w;
            push[i * 3 + 1] += (ty - y0) * w;
            push[i * 3 + 2] += (tz - z0) * w;
            double close = 1.0 - smooth(0.25, 0.9, Math.sqrt((tx - x0) * (tx - x0) + (ty - y0) * (ty - y0) + (tz - z0) * (tz - z0)));
            double lx = ex - x0, ly = ey - y0, lz = ez - z0, ll = Math.sqrt(lx * lx + ly * ly + lz * lz) + 1e-4;
            faceDir[i * 3] = lx / ll;
            faceDir[i * 3 + 1] = ly / ll;
            faceDir[i * 3 + 2] = lz / ll;
            faceW[i] = Math.max(faceW[i], 0.9 * close * want);
        }
    }

    /**
     * Cleaner shrimp i, this moment. Its walking path stands still while it stops (its own clock: cleanerClock), so
     * where it is then is where it stopped. Cleaning (24-36 in its round): a fish swimming in that part of the tank
     * comes down and hovers facing it, the shrimp rearing up, front legs and feelers picking at it; then the fish swims
     * back to its own way. Climbing (36-48): if the glass is close, it walks to it, turns up onto it, climbs a little,
     * grazes, turns round, comes back down and walks back to where it was.
     */
    private static void cleaner(Floor floor, int i, double t, double[] px, double[] py, double[] pz, double[] vxs, double[] vys, double[] vzs,
                                double[] axs, double[] azs, double[] sizes, double[] beats, double[] walks, double[] squeezes,
                                double[] lo, double[] hi, double[] ovF, double[] ovU, boolean[] ov) {
        int n = floor.fishCount;
        double u = t + floor.rnd[i * 10 + 6] * CLEAN_CYCLE;
        long cyc = (long) Math.floor(u / CLEAN_CYCLE);
        double c = u - cyc * CLEAN_CYCLE;
        double sx = px[i], sy = py[i], sz = pz[i], size = sizes[i];
        double hl = Math.hypot(vxs[i], vzs[i]);
        double hx = hl > 1.0e-6 ? vxs[i] / hl : 1.0, hz = hl > 1.0e-6 ? vzs[i] / hl : 0.0;
        if (c >= 24.0 && c < 36.0) {
            // which fish: one whose part of the tank this spot is in (picked anew each round)
            List<Integer> can = new ArrayList<>();
            for (int j = 0; j < n; j++) {
                int k = floor.kinds[j];
                if (crawler(k) || squid(k) || k == 15 || k == 12 || k == 13 || k == 3 || k == 17 || k == 29) continue;
                if (Math.abs(sx - floor.fish[j * 8]) <= floor.fish[j * 8 + 4] && Math.abs(sz - floor.fish[j * 8 + 2]) <= floor.fish[j * 8 + 6]) can.add(j);
            }
            if (can.isEmpty()) {
                return;
            }
            int j = can.get(new java.util.Random(cyc * 7919L + i * 31L + floor.min.asLong()).nextInt(can.size()));
            double w = smooth(24.0, 27.0, c) * (1.0 - smooth(33.0, 36.0, c));
            squeezes[i] = smooth(25.5, 27.0, c) * (1.0 - smooth(32.5, 34.0, c));
            float[] sp = SPECIES[floor.kinds[j]];
            double fs = sizes[j];
            double reach = 0.06 * size + 0.02 + sp[0] * fs; // (its mouth just over the shrimp's raised legs)
            double tx = sx + hx * reach, tz = sz + hz * reach;
            double ty = sy + 0.075 * size + sp[1] * fs * 0.55;
            px[j] += (tx - px[j]) * w;
            py[j] += (ty - py[j]) * w;
            pz[j] += (tz - pz[j]) * w;
            vxs[j] += (-hx * 0.03 - vxs[j]) * w;
            vys[j] *= 1.0 - w;
            vzs[j] += (-hz * 0.03 - vzs[j]) * w;
            axs[j] *= 1.0 - w;
            azs[j] *= 1.0 - w;
            beats[j] *= 1.0 - 0.6 * w;
            if (w > 0.001) {
                pin(lo, hi, j, px[j], py[j], pz[j]);
            }
            pin(lo, hi, i, sx, sy, sz);
            return;
        }
        if (c < 36.0 || c >= 51.0) {
            return;
        }
        // the nearest glass (a side of its part of the tank with no water past it), if close enough
        double best = 0.7, ax = 0.0, az = 0.0, dist = 0.0;
        for (int side = 0; side < 4; side++) {
            double nx = side == 0 ? 1.0 : side == 1 ? -1.0 : 0.0, nz = side == 2 ? 1.0 : side == 3 ? -1.0 : 0.0;
            double wall = nx != 0.0 ? floor.fish[i * 8] + nx * floor.fish[i * 8 + 4] : floor.fish[i * 8 + 2] + nz * floor.fish[i * 8 + 6];
            double d = nx != 0.0 ? (wall - sx) * nx : (wall - sz) * nz;
            BlockPos past = floor.min.offset((int) Math.floor(nx != 0.0 ? wall + nx * 0.01 : sx), (int) Math.floor(sy),
                    (int) Math.floor(nz != 0.0 ? wall + nz * 0.01 : sz));
            if (d < best && d > 0.0 && !floor.blocks.contains(past)) {
                best = d;
                ax = nx;
                az = nz;
                dist = d;
            }
        }
        if (ax == 0.0 && az == 0.0) {
            return;
        }
        double room = Math.max(floor.fish[i * 8 + 5] * 2.0 - 0.35, 0.12);
        double climb = Math.min(0.45, room) * (0.7 + 0.3 * floor.rnd[i * 10 + 5]);
        double body = 0.07 * size; // (how far its middle is from its feet's end: it turns round that onto the glass)
        double wx = sx + ax * dist, wz = sz + az * dist;           // (on the glass)
        double bx = wx - ax * body, bz = wz - az * body;           // (facing it, its front at the foot of it)
        double e = c - 36.0;
        double x, y, z;
        double fX = ax, fY = 0.0, fZ = az, uX = 0.0, uY = 1.0, uZ = 0.0;
        double moved; // (how far its legs have walked, for their stepping)
        if (c >= 48.0) { // walking back to where it was
            double k = smooth(48.0, 51.0, c);
            x = bx + (sx - bx) * k;
            z = bz + (sz - bz) * k;
            y = sy;
            fX = -ax;
            fZ = -az;
            if (k > 0.85) { // (turning back to its path's way)
                double m = (k - 0.85) / 0.15;
                fX = fX * (1.0 - m) + hx * m;
                fZ = fZ * (1.0 - m) + hz * m;
            }
            moved = 3.0 + 3.4 + 2.0 + 0.6 + 3.0 * k;
            pin(lo, hi, i, x, y, z);
        } else if (e < 3.0) { // walking to the glass
            double k = smooth(0.0, 3.0, e);
            x = sx + (bx - sx) * k;
            z = sz + (bz - sz) * k;
            y = sy;
            if (e < 0.6) { // (turning to face it)
                double m = e / 0.6;
                fX = hx * (1.0 - m) + ax * m;
                fZ = hz * (1.0 - m) + az * m;
            }
            moved = e;
        } else if (e < 3.6 || (e >= 11.4)) { // turning up onto the glass (or back down off it), round its feet's end
            double k = e < 3.6 ? (e - 3.0) / 0.6 : 1.0 - (e - 11.4) / 0.6;
            double th = k * Math.PI * 0.5;
            // (its feet's front end stays at the foot of the glass; its middle swings up onto it)
            x = wx - ax * body * Math.cos(th);
            z = wz - az * body * Math.cos(th);
            y = sy + body * Math.sin(th);
            boolean down = e >= 11.4;
            fX = ax * Math.cos(th);
            fZ = az * Math.cos(th);
            fY = Math.sin(th);
            if (down) { // (coming down head first: off the glass facing away from it)
                fX = -fX;
                fZ = -fZ;
                fY = -fY;
            }
            uX = -ax * Math.sin(th);
            uZ = -az * Math.sin(th);
            uY = Math.cos(th);
            moved = e < 3.6 ? 3.0 + (e - 3.0) : 3.0 + 0.6 + 3.4 + 2.0 + (e - 11.4);
        } else { // on the glass: up, a while grazing, turning round, down
            x = wx - ax * 0.004;
            z = wz - az * 0.004;
            uX = -ax;
            uZ = -az;
            uY = 0.0;
            double h0 = body, top = h0 + climb;
            double sideX = -az, sideZ = ax; // (along the glass, level)
            if (e < 7.0) {
                y = sy + h0 + (top - h0) * smooth(3.6, 7.0, e);
                fX = 0.0; fY = 1.0; fZ = 0.0;
                moved = 3.6 + (e - 3.6);
            } else if (e < 9.0) {
                y = sy + top;
                fX = 0.0; fY = 1.0; fZ = 0.0;
                squeezes[i] = 0.35 * Math.max(Math.sin((e - 7.0) * Math.PI / 2.0), 0.0); // (picking at the glass)
                moved = 7.0;
            } else if (e < 9.4) {
                y = sy + top;
                double ph = (e - 9.0) / 0.4 * Math.PI;
                fX = sideX * Math.sin(ph); fY = Math.cos(ph); fZ = sideZ * Math.sin(ph);
                moved = 7.0 + (e - 9.0);
            } else {
                y = sy + top + (h0 - top) * smooth(9.4, 11.4, e);
                fX = 0.0; fY = -1.0; fZ = 0.0;
                moved = 7.4 + (e - 9.4);
            }
        }
        px[i] = x;
        py[i] = y;
        pz[i] = z;
        walks[i] += moved * 1.6 / Math.max(size, 0.3);
        double fl = Math.sqrt(fX * fX + fY * fY + fZ * fZ), ul = Math.sqrt(uX * uX + uY * uY + uZ * uZ);
        ovF[i * 3] = fX / fl; ovF[i * 3 + 1] = fY / fl; ovF[i * 3 + 2] = fZ / fl;
        ovU[i * 3] = uX / ul; ovU[i * 3 + 1] = uY / ul; ovU[i * 3 + 2] = uZ / ul;
        ov[i] = true;
        pin(lo, hi, i, x, y, z);
    }

    /** Keep fish i exactly here this frame (no dodging out of the way). */
    private static void pin(double[] lo, double[] hi, int i, double x, double y, double z) {
        lo[i * 3] = hi[i * 3] = x;
        lo[i * 3 + 1] = hi[i * 3 + 1] = y;
        lo[i * 3 + 2] = hi[i * 3 + 2] = z;
    }

    /** Each treasure chest's time last frame (as the shader's: its lid pops open as its time comes round again). */
    private static final Map<Long, Double> CHEST_TIME = new HashMap<>();

    /** A treasure chest popping open: its lid's creak and the burst of bubbles (when you're near enough to hear). */
    private static void chestSounds(Floor floor, double t) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || floor.vanilla) {
            return;
        }
        double secs = t % 86400.0; // (the shader's Time)
        for (int d = 0; d < floor.decorCount; d++) {
            int pk = Math.round(floor.decor[d * 4 + 3]);
            if (pk % 16 != 5) {
                continue;
            }
            double bx = floor.decor[d * 4], bz = floor.decor[d * 4 + 2];
            double phase = ((bx * 3.7 + bz * 5.3) % 14.0 + 14.0) % 14.0;
            double c = ((secs + phase) % 14.0 + 14.0) % 14.0;
            long key = floor.min.asLong() * 37L + d;
            Double before = CHEST_TIME.put(key, c);
            if (CHEST_TIME.size() > 512) {
                CHEST_TIME.clear();
            }
            if (before == null || c >= before || before - c < 7.0) {
                continue; // (only as it comes round)
            }
            double x = floor.min.getX() + bx, y = floor.min.getY() + floor.decor[d * 4 + 1] + 0.2, z = floor.min.getZ() + bz;
            if (mc.player.distanceToSqr(x, y, z) > 16.0 * 16.0) {
                continue;
            }
            mc.level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.CHEST_OPEN, net.minecraft.sounds.SoundSource.AMBIENT, 0.25F, 1.5F, false);
            mc.level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.BUBBLE_COLUMN_UPWARDS_INSIDE, net.minecraft.sounds.SoundSource.AMBIENT, 0.5F, 1.3F, false);
        }
    }

    /**
     * Each tank's own fish texture, and the moment it holds (a tank drawn again - in mirrors, as an outline - binds its
     * texture as it is, instead of sending its fish to the graphics card again for every picture).
     */
    private static final class FishTex {
        int id = -1;
        double t = -1.0;
        int count = -1;
        // the tank's own fish-shadow picture, and what it was made from (the same: not made again - in a mirror, say)
        int shadowId = -1, shadowCount = -1;
        double shadowT = -1.0;
        final float[] shadowLight = new float[4];
    }

    private static final java.util.IdentityHashMap<Floor, FishTex> FISH_TEX = new java.util.IdentityHashMap<>();
    private static int fishUploads;

    private static FishTex fishTexOf(Floor floor, double t) {
        FishTex ft = FISH_TEX.get(floor);
        if (ft == null) {
            if (++fishUploads > 256) { // (now and then: textures of tanks not drawn for a while - gone, or rebuilt - freed)
                fishUploads = 0;
                java.util.Iterator<FishTex> it = FISH_TEX.values().iterator();
                while (it.hasNext()) {
                    FishTex old = it.next();
                    if (Math.abs(old.t - t) > 5.0) {
                        if (old.id >= 0) {
                            com.mojang.blaze3d.platform.TextureUtil.releaseTextureId(old.id);
                        }
                        if (old.shadowId >= 0) {
                            com.mojang.blaze3d.platform.TextureUtil.releaseTextureId(old.shadowId);
                        }
                        it.remove();
                    }
                }
            }
            ft = new FishTex();
            FISH_TEX.put(floor, ft);
        }
        return ft;
    }

    /** This tank's fish, this moment, into its fish texture ({@link #fishTex}: the one to bind). */
    /** The fish's clock (seconds, this frame). */
    private static double fishTime() {
        Minecraft mc = Minecraft.getInstance();
        long gameTime = mc.level == null ? 0L : mc.level.getGameTime();
        return ((gameTime % 1_728_000L) + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20.0;
    }

    private static void uploadFish(Floor floor) {
        double t = fishTime();
        FishTex ft = fishTexOf(floor, t);
        if (floor.fishCache != null && floor.fishCacheT == t && floor.fishCacheCount == floor.fishCount) {
            // (already worked out this frame - drawn again, in a mirror or as an outline: as it was)
            System.arraycopy(floor.fishCache, 0, FISH_DATA, 0, FISH_DATA.length);
            if (ft.id >= 0 && ft.t == t && ft.count == floor.fishCount) {
                fishTex = ft.id;
                return; // (and its texture already holds it)
            }
        } else {
            fishFrame(floor, t);
            chestSounds(floor, t);
            if (floor.fishCache == null) {
                floor.fishCache = new float[FISH_DATA.length];
            }
            System.arraycopy(FISH_DATA, 0, floor.fishCache, 0, FISH_DATA.length);
            floor.fishCacheT = t;
            floor.fishCacheCount = floor.fishCount;
        }
        ft.t = t;
        ft.count = floor.fishCount;
        if (ft.id < 0) {
            ft.id = com.mojang.blaze3d.platform.TextureUtil.generateTextureId();
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(ft.id);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        } else {
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(ft.id);
        }
        fishTex = ft.id;
        FISH_BUF.clear();
        FISH_BUF.put(FISH_DATA);
        FISH_BUF.flip();
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        // (made anew each time, not filled in place: the driver can then hand it fresh memory while the last frame's
        // drawing may still be reading the old - filling in place would make it wait)
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL30.GL_RGBA32F, 4, MAX_FISH, 0, GL11.GL_RGBA, GL11.GL_FLOAT, FISH_BUF);
    }

    /** As setShape, without working the fish out again (a vanilla tank's water, drawn after its fish were). */
    // ---- the decorations baked once per tank (idea: the tracing skips the empty water quickly): a field of
    // distances to the nearest decoration, R texels a block, its slices stacked down a picture ----

    static ShaderInstance bakeShader;
    private static boolean bakeBroken;

    private static final class Baked {
        int tex = -1, fbo = -1;
        float r;

        void free() {
            if (tex >= 0) com.mojang.blaze3d.platform.TextureUtil.releaseTextureId(tex);
            if (fbo >= 0) com.mojang.blaze3d.platform.GlStateManager._glDeleteFramebuffers(fbo);
            tex = fbo = -1;
        }
    }

    private static final Map<Long, Baked> BAKED = new HashMap<>();

    private static long bakeKey(Floor floor) {
        long h = floor.min.asLong() * 1_000_003L + floor.sizeX * 7919L + floor.sizeY * 104_729L + floor.sizeZ * 1_299_709L + floor.theme * 31L
                + (floor.ocean ? 17L : 0L);
        for (int i = 0; i < floor.decorCount * 4; i++) h = h * 31L + Float.floatToIntBits(floor.decor[i]);
        for (int i = 0; i < 4; i++) h = h * 31L + Float.floatToIntBits(floor.drift[i]);
        return h;
    }

    private static void bake(Floor floor) {
        if (bakeBroken || bakeShader == null || floor.vanilla || floor.decorCount == 0 && floor.drift[3] < 16.0F) {
            return;
        }
        long key = bakeKey(floor);
        if (BAKED.containsKey(key)) {
            return;
        }
        if (BAKED.size() > 48) { // (too many kept: start again)
            BAKED.values().forEach(Baked::free);
            BAKED.clear();
        }
        int r = 4;
        while (r > 1 && ((long) floor.sizeX * r > 8192 || (long) floor.sizeZ * r * floor.sizeY * r > 8192 || (long) floor.sizeX * floor.sizeY * floor.sizeZ * r * r * r > 600_000L)) {
            r /= 2;
        }
        int w = floor.sizeX * r, h = floor.sizeZ * r * floor.sizeY * r;
        Baked b = new Baked();
        b.r = r;
        int boundFbo = GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        try {
            for (int i = 0; i < 8 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
                // (earlier errors, not ours)
            }
            b.tex = com.mojang.blaze3d.platform.TextureUtil.generateTextureId();
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(b.tex);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL30.GL_R32F, w, h, 0, GL11.GL_RED, GL11.GL_FLOAT, (java.nio.FloatBuffer) null);
            b.fbo = com.mojang.blaze3d.platform.GlStateManager.glGenFramebuffers();
            com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, b.fbo);
            org.lwjgl.opengl.GL30.glFramebufferTexture2D(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, b.tex, 0);
            if (org.lwjgl.opengl.GL30.glCheckFramebufferStatus(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER) != org.lwjgl.opengl.GL30.GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("its framebuffer isn't complete");
            }
            RenderSystem.viewport(0, 0, w, h);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            bakeShader.safeGetUniform("BoxSize").set((float) floor.sizeX, (float) floor.sizeY, (float) floor.sizeZ);
            bakeShader.safeGetUniform("Theme").set((float) floor.theme);
            bakeShader.safeGetUniform("Ocean").set(floor.ocean ? 1.0F : 0.0F);
            bakeShader.safeGetUniform("Deep").set(floor.deep ? 1.0F : 0.0F);
            bakeShader.safeGetUniform("BakeR").set((float) r);
            bakeShader.safeGetUniform("DecoCount").set((float) floor.decorCount);
            bakeShader.safeGetUniform("Drift").set(floor.drift[0], floor.drift[1], floor.drift[2], floor.drift[3]);
            for (int v = 0; v < MAX_DECOR; v++) {
                com.mojang.blaze3d.shaders.Uniform u = bakeShader.getUniform("Deco" + v);
                if (u != null) u.set(floor.decor[v * 4], floor.decor[v * 4 + 1], floor.decor[v * 4 + 2], floor.decor[v * 4 + 3]);
            }
            RenderSystem.setShader(() -> bakeShader);
            BufferBuilder q = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            q.addVertex(-1F, -1F, 0F);
            q.addVertex(1F, -1F, 0F);
            q.addVertex(1F, 1F, 0F);
            q.addVertex(-1F, 1F, 0F);
            BufferUploader.drawWithShader(q.buildOrThrow());
            int error = GL11.glGetError();
            if (error != GL11.GL_NO_ERROR) {
                throw new IllegalStateException("GL error " + error);
            }
            BAKED.put(key, b);
        } catch (RuntimeException e) {
            bakeBroken = true;
            b.free();
            SkyBlocksMod.LOGGER.info("Shadered+: aquarium decorations not baked ({}): traced as before", e.getMessage());
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_FRAMEBUFFER, boundFbo); // (back to what was being drawn into)
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        }
    }

    // ---- the fish's shadows on the sand: worked out here (each fish a soft blot, under it along the light), a small
    // texture over the tank's floor ----

    private static int shadowTexId = -1, blankId = -1;
    private static java.nio.FloatBuffer shadowBuf = org.lwjgl.BufferUtils.createFloatBuffer(64 * 64);

    private static int newTex(boolean smooth) {
        int id = com.mojang.blaze3d.platform.TextureUtil.generateTextureId();
        com.mojang.blaze3d.platform.GlStateManager._bindTexture(id);
        int f = smooth ? GL11.GL_LINEAR : GL11.GL_NEAREST;
        com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, f);
        com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, f);
        com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        return id;
    }

    private static void upload(int id, int w, int h, java.nio.FloatBuffer data) {
        com.mojang.blaze3d.platform.GlStateManager._bindTexture(id);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        // (made anew, not filled in place: see uploadFish)
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL30.GL_R32F, w, h, 0, GL11.GL_RED, GL11.GL_FLOAT, data);
    }

    private static int blankShadow() {
        if (blankId < 0) {
            blankId = newTex(false);
            java.nio.FloatBuffer b = org.lwjgl.BufferUtils.createFloatBuffer(1);
            b.put(0F).flip();
            upload(blankId, 1, 1, b);
        }
        return blankId;
    }

    /**
     * This tank's shadow picture, from its fish as they are now (FISH_DATA): each tank its own, made once a frame (drawn
     * again - in a mirror, or after the half-size pass - the one made already).
     */
    private static int shadowTex(Floor floor) {
        double t = fishTime();
        FishTex ft = fishTexOf(floor, t);
        float[] light = {(float) floor.beamLight, (float) floor.beamPos[0], (float) floor.beamPos[1], (float) floor.beamPos[2]};
        if (ft.shadowId >= 0 && ft.shadowT == t && ft.shadowCount == floor.fishCount && java.util.Arrays.equals(light, ft.shadowLight)) {
            return ft.shadowId;
        }
        if (ft.shadowId < 0) ft.shadowId = newTex(true);
        shadowInto(floor, ft.shadowId);
        ft.shadowT = t;
        ft.shadowCount = floor.fishCount;
        System.arraycopy(light, 0, ft.shadowLight, 0, 4);
        return ft.shadowId;
    }

    /** Vanilla tanks' fish shadows: each its own texture (their water is drawn later, with their fish models). */
    private static final int[] VANILLA_SHADOWS = {-1, -1, -1, -1, -1, -1, -1, -1};

    private static int vanillaShadow(Floor floor, int job) {
        if (!AquariumSettings.look(4) || job >= VANILLA_SHADOWS.length) return blankShadow();
        return shadowTex(floor); // (each tank its own already: kept till its water is drawn)
    }

    private static float[] shadowMap = new float[0];

    private static int shadowInto(Floor floor, int texId) {
        int per = Math.max(2, Math.min(8, 96 / Math.max(floor.sizeX, floor.sizeZ))); // (texels a block)
        int w = floor.sizeX * per, h = floor.sizeZ * per;
        if (shadowBuf.capacity() < w * h) shadowBuf = org.lwjgl.BufferUtils.createFloatBuffer(w * h);
        if (shadowMap.length < w * h) shadowMap = new float[w * h];
        float[] map = shadowMap;
        java.util.Arrays.fill(map, 0, w * h, 0.0F);
        int n = Math.min(floor.fishCount, MAX_FISH);
        // the light's way down: from the light above if there is one, else nearly straight down
        for (int i = 0; i < n; i++) {
            int o = i * 16, kind = Math.round(FISH_DATA[o + 7]);
            if (crawler(kind)) continue;
            float[] sp = SPECIES[Math.max(0, Math.min(SPECIES.length - 1, kind))];
            double x = FISH_DATA[o], y = FISH_DATA[o + 1], z = FISH_DATA[o + 2], size = FISH_DATA[o + 3];
            double lx = 0.12, lz = 0.05;
            if (floor.beamLight > 0.01) {
                double dx = x - floor.beamPos[0], dy = Math.max(floor.beamPos[1] - y, 0.5), dz = z - floor.beamPos[2];
                lx = dx / dy;
                lz = dz / dy;
            }
            double height = Math.max(y - groundH(floor, x, z), 0.0);
            double sx = x + lx * height, sz = z + lz * height; // (where its shadow falls)
            double fx = FISH_DATA[o + 4], fz = FISH_DATA[o + 6], fl = Math.hypot(fx, fz);
            if (fl < 1e-4) { fx = 1; fz = 0; fl = 1; }
            fx /= fl;
            fz /= fl;
            double len = size * (sp[0] + sp[3] * 0.8), wid = size * Math.max(sp[2], sp[1] * 0.5) * 1.4;
            double blur = 0.03 + 0.07 * height;
            double strength = Math.min(1.0, 0.9 / (1.0 + height * 0.8)) * (squid(kind) ? 0.7 : 1.0);
            double reach = len + blur * 2.0;
            int x0 = (int) Math.floor((sx - reach) * per), x1 = (int) Math.ceil((sx + reach) * per);
            int z0 = (int) Math.floor((sz - reach) * per), z1 = (int) Math.ceil((sz + reach) * per);
            for (int tz = Math.max(0, z0); tz <= Math.min(h - 1, z1); tz++) {
                for (int tx = Math.max(0, x0); tx <= Math.min(w - 1, x1); tx++) {
                    double px = (tx + 0.5) / per - sx, pz = (tz + 0.5) / per - sz;
                    double a = (px * fx + pz * fz) / (len + blur), b = (-px * fz + pz * fx) / (wid + blur);
                    double d = a * a + b * b;
                    if (d >= 1.0) continue;
                    double v = strength * (1.0 - d) * (1.0 - d);
                    int k = tz * w + tx;
                    map[k] = (float) Math.min(1.0, map[k] + v);
                }
            }
        }
        shadowBuf.clear();
        shadowBuf.put(map, 0, w * h);
        shadowBuf.flip();
        upload(texId, w, h, shadowBuf);
        return texId;
    }

    // ---- hidden tanks: an occlusion query per tank (did any of its faces pass the depth test?) ----

    private static final class Occlusion {
        int id = -1;
        boolean pending;
        /** Frames in a row it was found wholly hidden. */
        int hidden;
        long lastUsed;

        void poll() {
            if (pending && org.lwjgl.opengl.GL15.glGetQueryObjecti(id, org.lwjgl.opengl.GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
                pending = false;
                hidden = org.lwjgl.opengl.GL15.glGetQueryObjecti(id, org.lwjgl.opengl.GL15.GL_QUERY_RESULT) != 0 ? 0 : hidden + 1;
            }
        }

        boolean asking;

        void begin() {
            asking = false;
            if (pending) {
                return; // (the last answer isn't in yet: no new question)
            }
            if (id < 0) {
                id = org.lwjgl.opengl.GL15.glGenQueries();
            }
            org.lwjgl.opengl.GL15.glBeginQuery(org.lwjgl.opengl.GL33.GL_ANY_SAMPLES_PASSED, id);
            asking = true;
        }

        void end() {
            if (asking) {
                org.lwjgl.opengl.GL15.glEndQuery(org.lwjgl.opengl.GL33.GL_ANY_SAMPLES_PASSED);
                pending = true;
                asking = false;
            }
        }
    }

    private static final Map<Long, Occlusion> OCCLUSION = new HashMap<>();

    private static Occlusion occlusion(Floor floor) {
        long key = floor.min.asLong() * 31L + floor.sizeX * 961L + floor.sizeY * 29791L + floor.sizeZ;
        Occlusion o = OCCLUSION.get(key);
        long now = Minecraft.getInstance().level == null ? 0L : Minecraft.getInstance().level.getGameTime();
        if (o == null) {
            if (OCCLUSION.size() > 128) { // (old ones: let go)
                OCCLUSION.entrySet().removeIf(e -> {
                    if (now - e.getValue().lastUsed > 200L) {
                        if (e.getValue().id >= 0) org.lwjgl.opengl.GL15.glDeleteQueries(e.getValue().id);
                        return true;
                    }
                    return false;
                });
            }
            o = new Occlusion();
            OCCLUSION.put(key, o);
        }
        o.lastUsed = now;
        return o;
    }

    // ---- which fish can be seen through each face (idea: a pixel only traces the fish its face could show) ----

    private static int maskTexId = -1;
    private static java.nio.FloatBuffer maskBuf = org.lwjgl.BufferUtils.createFloatBuffer(64 * 4);

    private static int maskTex() {
        if (maskTexId < 0) {
            maskTexId = com.mojang.blaze3d.platform.TextureUtil.generateTextureId();
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(maskTexId);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            com.mojang.blaze3d.platform.GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
            uploadMasks(new float[] {65535F, 65535F, 65535F, 0F}, 4, 1);
        }
        return maskTexId;
    }

    /** The faces' fish lists into their texture (one texel a face: the bits of 16 fish in each of x, y, z). */
    private static void uploadMasks(float[] masks, int used, int faces) {
        int rows = Math.max(1, faces);
        if (maskBuf.capacity() < rows * 4) {
            maskBuf = org.lwjgl.BufferUtils.createFloatBuffer(Math.max(rows * 4, maskBuf.capacity() * 2));
        }
        maskBuf.clear();
        maskBuf.put(masks, 0, Math.min(used, rows * 4));
        while (maskBuf.position() < rows * 4) maskBuf.put(65535F); // (anything missing: every fish)
        maskBuf.flip();
        com.mojang.blaze3d.platform.GlStateManager._bindTexture(maskTex());
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        // (made anew each time, not filled in place: it's changed for each tank while the last one's drawing may still
        // read it - see uploadFish)
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL30.GL_RGBA32F, 1, rows, 0, GL11.GL_RGBA, GL11.GL_FLOAT, maskBuf);
    }

    /**
     * For each face (in drawing order), which fish a ray from the eye through it could meet: a fish's sphere (all of it,
     * fins, tail, lure glow and all, with room to spare) is seen from the eye as a cone, and it's in the face's list if
     * that cone crosses the face's square. 16 fish to a number (x, y, z).
     */
    private static float[] MASKS = new float[64];
    private static final double[] MASK_CX = new double[MAX_FISH], MASK_CY = new double[MAX_FISH], MASK_CZ = new double[MAX_FISH], MASK_CR = new double[MAX_FISH];

    private static float[] faceMasks(Floor floor, List<Face> faces, Vec3 eye) {
        if (MASKS.length < faces.size() * 4) {
            MASKS = new float[Math.max(faces.size() * 4, MASKS.length * 2)];
        }
        float[] out = MASKS;
        java.util.Arrays.fill(out, 0, faces.size() * 4, 0.0F);
        int n = floor.vanilla ? 0 : Math.min(floor.fishCount, MAX_FISH);
        if (n == 0) {
            return out;
        }
        double[] cx = MASK_CX, cy = MASK_CY, cz = MASK_CZ, cr = MASK_CR;
        for (int i = 0; i < n; i++) {
            int o = i * 16, kind = Math.round(FISH_DATA[o + 7]);
            float[] sp = SPECIES[Math.max(0, Math.min(SPECIES.length - 1, kind))];
            double size = FISH_DATA[o + 3];
            double reach = crawler(kind) ? Math.sqrt(sp[0] * sp[0] + sp[1] * sp[1] + sp[2] * sp[2]) + 0.05
                    : 1.3 * sp[0] + 2.4 * sp[3] + Math.max(sp[2], sp[8]) + sp[4] + Math.max(sp[1], sp[7]) * 1.5 + 0.05;
            if (squid(kind)) reach = Math.max(reach, 1.0);
            if (kind == 15 || kind == 18 || kind == 4) reach += sp[1] * 2.0;
            double r = size * reach * 1.25 + 0.06 + (kind == 33 ? 0.35 * size + 0.15 : 0.0); // (the anglerfish's glow reaches further)
            cx[i] = floor.min.getX() + FISH_DATA[o];
            cy[i] = floor.min.getY() + FISH_DATA[o + 1];
            cz[i] = floor.min.getZ() + FISH_DATA[o + 2];
            cr[i] = r;
        }
        int k = 0;
        for (Face f : faces) {
            Direction d = f.side();
            Direction.Axis ax = d.getAxis();
            double plane = f.pos().get(ax) + (d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
            double out1 = d.getAxisDirection().getStep(); // (outward)
            double eA = ax.choose(eye.x, eye.y, eye.z);
            double dE = (eA - plane) * out1; // (the eye's height over the face, outside)
            // the face's own two directions
            Direction.Axis ua = ax == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X, va = ax == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
            double u0 = f.pos().get(ua), v0 = f.pos().get(va);
            double eu = ua.choose(eye.x, eye.y, eye.z), ev = va.choose(eye.x, eye.y, eye.z);
            int m0 = 0, m1 = 0, m2 = 0;
            for (int i = 0; i < n; i++) {
                boolean in;
                double cA = ax.choose(cx[i], cy[i], cz[i]);
                double dC = (plane - cA) * out1; // (how deep in, past the face)
                double dx = cx[i] - eye.x, dy = cy[i] - eye.y, dz = cz[i] - eye.z;
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (dE <= 0.02 || dist <= cr[i] + 0.05 || dE + dC - cr[i] <= 0.02) {
                    in = true; // (too close to say: keep it)
                } else {
                    double s = dE / (dE + dC); // (along the line to its middle: where it crosses the face)
                    double qu = eu + (ua.choose(cx[i], cy[i], cz[i]) - eu) * s, qv = ev + (va.choose(cx[i], cy[i], cz[i]) - ev) * s;
                    double rp = cr[i] * dE / (dE + dC - cr[i]) * dist / (dE + dC) + 0.02;
                    in = qu > u0 - rp && qu < u0 + 1 + rp && qv > v0 - rp && qv < v0 + 1 + rp;
                    if (!in && AquariumSettings.look(0)) { // (the glass bends the view toward straight in: the fish in between too)
                        double fu = ua.choose(cx[i], cy[i], cz[i]), fv = va.choose(cx[i], cy[i], cz[i]);
                        double r2 = cr[i] + 0.05;
                        double lu = Math.min(qu, fu) - r2, hu = Math.max(qu, fu) + r2, lv = Math.min(qv, fv) - r2, hv = Math.max(qv, fv) + r2;
                        in = hu > u0 && lu < u0 + 1 && hv > v0 && lv < v0 + 1;
                    }
                }
                if (in) {
                    if (i < 16) m0 |= 1 << i;
                    else if (i < 32) m1 |= 1 << (i - 16);
                    else m2 |= 1 << (i - 32);
                }
            }
            out[k * 4] = m0;
            out[k * 4 + 1] = m1;
            out[k * 4 + 2] = m2;
            k++;
        }
        return out;
    }

    private static void setShapeOnly(Floor floor, int shadows) {
        float[] o = floor.occupancy;
        for (int v = 0; v < OCC_VECS; v++) {
            occ(v).set(o[v * 4], o[v * 4 + 1], o[v * 4 + 2], o[v * 4 + 3]);
        }
        shader.safeGetUniform("Full").set(floor.full ? 1.0F : 0.0F);
        shader.setSampler("MaskTex", maskTex());
        shapeUniforms(floor, shadows); // (everything else of its own too: another tank's bake, driftwood or beams never left on it)
    }

    /** The shape and decoration uniforms, looked up once per shader (not by name, for every tank, in every picture). */
    private static ShaderInstance namesFor;
    private static com.mojang.blaze3d.shaders.AbstractUniform[] occNames, decoNames;

    private static void lookUpNames() {
        if (namesFor != shader) {
            namesFor = shader;
            occNames = new com.mojang.blaze3d.shaders.AbstractUniform[OCC_VECS];
            decoNames = new com.mojang.blaze3d.shaders.AbstractUniform[MAX_DECOR];
            for (int v = 0; v < OCC_VECS; v++) {
                occNames[v] = shader.safeGetUniform("Occ" + v);
            }
            for (int v = 0; v < MAX_DECOR; v++) {
                decoNames[v] = shader.safeGetUniform("Deco" + v);
            }
        }
    }

    private static com.mojang.blaze3d.shaders.AbstractUniform occ(int v) {
        lookUpNames();
        return occNames[v];
    }

    private static com.mojang.blaze3d.shaders.AbstractUniform deco(int v) {
        lookUpNames();
        return decoNames[v];
    }

    private static void setShape(Floor floor) {
        float[] o = floor.occupancy;
        for (int v = 0; v < OCC_VECS; v++) {
            occ(v).set(o[v * 4], o[v * 4 + 1], o[v * 4 + 2], o[v * 4 + 3]);
        }
        shader.safeGetUniform("Full").set(floor.full ? 1.0F : 0.0F);
        uploadFish(floor);
        shader.setSampler("FishTex", fishTex);
        shader.setSampler("MaskTex", maskTex());
        shapeUniforms(floor, AquariumSettings.look(4) ? shadowTex(floor) : blankShadow());
    }

    /** All of a tank's own uniforms but its fish texture (a vanilla tank's picture, drawn later, sets them again: shadows its own). */
    private static void shapeUniforms(Floor floor, int shadows) {
        shader.safeGetUniform("FishCount").set(floor.vanilla ? 0.0F : (float) floor.fishCount); // (a vanilla tank's: drawn as models)
        shader.safeGetUniform("Ocean").set(floor.ocean ? 1.0F : 0.0F);
        shader.safeGetUniform("Light").set((float) lightOf(floor));
        shader.safeGetUniform("Deep").set(floor.deep ? 1.0F : 0.0F);
        shader.safeGetUniform("Theme").set((float) floor.theme);
        shader.safeGetUniform("Night").set(floor.deep ? 1.0F : (float) night()); // (the deep sea: always night)
        float[] d = floor.decor;
        for (int v = 0; v < MAX_DECOR; v++) {
            deco(v).set(d[v * 4], d[v * 4 + 1], d[v * 4 + 2], d[v * 4 + 3]);
        }
        shader.safeGetUniform("DecoCount").set(floor.vanilla ? 0.0F : (float) floor.decorCount);
        shader.safeGetUniform("ModelDecos").set(floor.vanilla ? (float) floor.decorCount : 0.0F);
        // the extra looks, as set; the beams only under a light
        int looks = 0;
        for (int i = 0; i < 5; i++) if (AquariumSettings.look(i)) looks |= 1 << i;
        for (int i = 6; i < AquariumSettings.LOOKS.length; i++) if (AquariumSettings.look(i)) looks |= 1 << (i - 1); // (bit 5: the room's glow, not the shader's)
        if (!hills(floor)) looks &= ~512;
        shader.safeGetUniform("Drift").set(floor.drift[0], floor.drift[1], floor.drift[2], floor.drift[3]);
        shader.safeGetUniform("Looks").set((float) looks);
        Baked bk = floor.vanilla ? null : BAKED.get(bakeKey(floor));
        shader.setSampler("BakeTex", bk != null ? bk.tex : blankShadow());
        shader.safeGetUniform("BakeR").set(bk != null ? bk.r : 0.0F);
        shader.safeGetUniform("BeamLight").set(floor.deep ? 0.0F : floor.beamLight); // (the deep sea: no light comes down)
        shader.safeGetUniform("BeamPos").set(floor.beamPos[0], floor.beamPos[1], floor.beamPos[2]);
        shader.setSampler("ShadowTex", shadows);
        // the food flakes, where they are now
        float[] fl = FLAKES;
        java.util.Arrays.fill(fl, 0.0F);
        TankLife l = LIFE.get(floor.min.asLong());
        if (l != null) {
            double t = nowSeconds();
            int k = 0;
            for (double[] f : l.flakes) {
                double[] p = flakeAt(floor, f, t);
                if (p == null || k >= MAX_FLAKES) continue;
                fl[k * 4] = (float) p[0];
                fl[k * 4 + 1] = (float) p[1];
                fl[k * 4 + 2] = (float) p[2];
                fl[k * 4 + 3] = 1.0F;
                k++;
            }
        }
        shader.safeGetUniform("Flake").set(fl);
    }

    /**
     * Puts decorations on the tank's floor (the bottom of each column of water): rocks, shells, starfish, a castle,
     * coral, vases, anemones; in the ocean tank bigger, with coral and anemones more often and a treasure chest.
     */
    private static void placeDecor(Floor floor) {
        java.util.List<BlockPos> bottom = new ArrayList<>();
        for (BlockPos b : floor.blocks) {
            if (b.getY() == floor.min.getY()) { // (only on the real bottom, never on top of a corridor built through it)
                bottom.add(b);
            }
        }
        bottom.sort(java.util.Comparator.comparingLong(BlockPos::asLong));
        java.util.Random random = new java.util.Random(floor.min.asLong() * 17L + bottom.size() * 7L + 3L);
        int count = Math.max(3, Math.min(MAX_DECOR, (int) (bottom.size() * (floor.ocean ? 0.6F : floor.theme == 1 ? 1.4F : floor.theme == 2 ? 1.1F : 0.8F)))); // (more, with the seaweed; a reef packed with coral)
        boolean castle = false, chest = false, ship = false, anchor = false, helmet = false;
        floor.decorCount = 0;
        // an air stone (two in a big tank), its stream of bubbles rising to the surface
        int stones = floor.deep ? 0 : bottom.size() >= 12 ? 2 : 1; // (none in the deep sea)
        for (int i = 0; i < stones; i++) {
            BlockPos cell = bottom.get(random.nextInt(bottom.size()));
            int k = floor.decorCount++;
            floor.decor[k * 4] = cell.getX() - floor.min.getX() + 0.25F + random.nextFloat() * 0.5F;
            floor.decor[k * 4 + 1] = 0.12F;
            floor.decor[k * 4 + 2] = cell.getZ() - floor.min.getZ() + 0.25F + random.nextFloat() * 0.5F;
            floor.decor[k * 4 + 3] = 14 + 16 * (random.nextInt(16) + 16 * 10);
        }
        count = Math.min(count, MAX_DECOR - stones);
        // the reef: first a mound or two of live rock, for corals to grow on
        int mounds = floor.theme == 1 && !floor.deep ? (bottom.size() >= 6 ? 2 : 1) : 0;
        int firstMound = floor.decorCount;
        int[] onMound = new int[MAX_DECOR];
        java.util.Arrays.fill(onMound, -1);
        for (int i = 0; i < mounds && count > 0; i++) {
            BlockPos cell = bottom.get(random.nextInt(bottom.size()));
            float size = Math.min(1.3F + random.nextFloat() * 0.8F, 0.5F * Math.min(floor.sizeX, floor.sizeZ) + 0.4F);
            size = Math.min(size, floor.sizeY * 2.0F);
            int k = floor.decorCount++;
            floor.decor[k * 4] = cell.getX() - floor.min.getX() + 0.3F + random.nextFloat() * 0.4F;
            floor.decor[k * 4 + 1] = cell.getY() - floor.min.getY() + (cell.getY() == floor.min.getY() ? 0.1F : 0.0F);
            floor.decor[k * 4 + 2] = cell.getZ() - floor.min.getZ() + 0.3F + random.nextFloat() * 0.4F;
            floor.decor[k * 4 + 3] = 16 * (random.nextInt(16) + 16 * Math.max(1, Math.min(60, Math.round(size * 10.0F))));
            count--;
        }
        for (int i = 0; i < count; i++) {
            BlockPos cell = bottom.get(random.nextInt(bottom.size()));
            float r = random.nextFloat();
            int type;
            if (floor.ocean) {
                type = r < 0.3F ? 0 : r < 0.55F ? 4 : r < 0.7F ? 6 : r < 0.75F && !chest ? 5 : r < 0.85F ? 2 : r < 0.93F ? 1 : 7;
            } else {
                type = r < 0.3F ? 0 : r < 0.45F ? 1 : r < 0.57F ? 2 : r < 0.65F && !castle ? 3 : r < 0.8F ? 4 : r < 0.9F ? 7 : 6;
            }
            // seaweed: tufts of seagrass, and (in a tank two or more tall) kelp reaching up through the water
            float r3 = random.nextFloat();
            boolean kelp = false;
            if (floor.deep) { // the deep sea: bare rock, and what sank down here (no plants, no coral: no light)
                type = r < 0.55F ? 0 : r < 0.65F && !chest ? 5 : r < 0.8F ? 11 : 0;
                r3 = 1.0F;
            }
            if (floor.theme == 1) { // the reef: brain, table, staghorn and branching coral, sea fans, tube sponges, leather
                // coral, anemones (for the clownfish), live rock, starfish, clams (the shader draws the reef's own corals
                // for the numbers the other tanks use for their castle, vase, ship...)
                type = r < 0.13F ? 3 : r < 0.23F ? 7 : r < 0.33F ? 8 : r < 0.45F ? 9 : r < 0.55F ? 10 : r < 0.63F ? 15
                        : r < 0.71F ? 4 : r < 0.84F ? 6 : r < 0.9F ? 0 : r < 0.95F ? 2 : 11;
                r3 = r3 < 0.08F ? r3 : 1.0F; // (a little seagrass)
            }
            if (floor.theme == 2) { // the river: tree roots, Amazon swords, water lilies, mossy boulders with java fern,
                // anubias, driftwood, smooth stones, grass (nothing from the sea; the shader draws these for its numbers)
                type = r < 0.13F ? 8 : r < 0.33F ? 9 : r < 0.45F ? 7 : r < 0.58F ? 3 : r < 0.7F ? 10 : r < 0.8F ? 15 : r < 0.9F ? 0 : 12;
                r3 = r3 < 0.22F ? r3 : 1.0F;
            }
            if (r3 < 0.28F) {
                type = 12;
            } else if (r3 < 0.4F && floor.sizeY >= 2) {
                type = 13;
                kelp = true;
            }
            // now and then something special instead: a sunken ship (big tanks), an anchor, a diver's helmet, a clam
            float r2 = random.nextFloat();
            if (floor.theme > 0) r2 = 1.0F; // (no ships, anchors or helmets in a reef or a river)
            if (r2 < 0.07F && !ship && Math.min(floor.sizeX, floor.sizeZ) >= (floor.ocean ? 4 : 3)) type = 8;
            else if (r2 < 0.13F && !anchor) type = 9;
            else if (r2 < 0.19F && !helmet) type = 10;
            else if (r2 < 0.29F) type = 11;
            castle |= type == 3;
            chest |= type == 5;
            ship |= type == 8;
            anchor |= type == 9;
            helmet |= type == 10;
            // (the ocean tank's decorations big only in big tanks: in a small one, sized like the normal tank's)
            float roomy = Math.max(0.0F, Math.min(1.0F, (Math.min(floor.sizeX, floor.sizeZ) - 1.0F) / 5.0F));
            float rs = random.nextFloat();
            float size = floor.ocean ? (0.7F + rs * 0.6F) * (1.0F - roomy) + (1.3F + rs * 1.1F) * roomy : 0.7F + rs * 0.6F;
            size = Math.min(size, floor.sizeY * 2.0F); // (fits under the surface)
            size = Math.min(size, 0.5F * Math.min(floor.sizeX, floor.sizeZ) + 0.4F); // (and isn't wider than the tank)
            if (kelp && type == 13) { // (the kelp's size: its height, most of the way up the water)
                size = Math.min(6.0F, (floor.sizeY - 0.4F) * (0.55F + 0.4F * random.nextFloat()));
            }
            int sizeQ = Math.max(1, Math.min(60, Math.round(size * 10.0F)));
            int turn = random.nextInt(16);
            int k = floor.decorCount++;
            floor.decor[k * 4] = cell.getX() - floor.min.getX() + 0.2F + random.nextFloat() * 0.6F;
            floor.decor[k * 4 + 1] = cell.getY() - floor.min.getY() + (cell.getY() == floor.min.getY() ? 0.12F : 0.0F);
            floor.decor[k * 4 + 2] = cell.getZ() - floor.min.getZ() + 0.2F + random.nextFloat() * 0.6F;
            floor.decor[k * 4 + 3] = type + 16 * (turn + 16 * sizeQ);
            if (floor.theme == 1 && type != 0) { // (on a rock mound: up on top of it)
                for (int m = firstMound; m < firstMound + mounds; m++) {
                    float msz = (Math.round(floor.decor[m * 4 + 3]) / 256) / 10.0F;
                    float dx = floor.decor[k * 4] - floor.decor[m * 4], dz = floor.decor[k * 4 + 2] - floor.decor[m * 4 + 2];
                    float d = (float) Math.sqrt(dx * dx + dz * dz) / (0.16F * msz);
                    if (d < 0.85F && Math.abs(floor.decor[k * 4 + 1] - floor.decor[m * 4 + 1]) < 0.3F) {
                        floor.decor[k * 4 + 1] = floor.decor[m * 4 + 1] + msz * (0.07F + 0.13F * (float) Math.sqrt(1.0F - d * d)) - 0.02F;
                        size = Math.min(size, (floor.sizeY - 0.15F - floor.decor[k * 4 + 1]) / 0.65F);
                        sizeQ = Math.max(1, Math.min(60, Math.round(size * 10.0F)));
                        floor.decor[k * 4 + 3] = type + 16 * (turn + 16 * sizeQ);
                        onMound[k] = m;
                        break;
                    }
                }
            }
            if (floor.theme == 2 && type == 7) { // (a water lily: its size is its height, its pads at the surface)
                sizeQ = Math.max(1, Math.min(60, (int) Math.floor((floor.sizeY - 0.06F - floor.decor[k * 4 + 1] - (float) (groundH(floor, floor.decor[k * 4], floor.decor[k * 4 + 2]) - 0.12)) * 10.0F)));
                floor.decor[k * 4 + 3] = type + 16 * (turn + 16 * sizeQ);
            }
        }
        // on the ground's hills (when it has them): each one stood on the ground where it is, a little sunk in (what
        // sits on a rock mound goes up with its mound)
        float[] lift = new float[MAX_DECOR];
        for (int k = 0; k < floor.decorCount; k++) {
            if (floor.decor[k * 4 + 1] >= 0.5F) continue; // (not on the bottom)
            lift[k] = onMound[k] >= 0 ? lift[onMound[k]] : (float) (groundH(floor, floor.decor[k * 4], floor.decor[k * 4 + 2]) - 0.12) - (hills(floor) ? 0.02F : 0.0F);
            floor.decor[k * 4 + 1] += lift[k];
        }
        // a piece of driftwood lying on the bottom (not in the deep sea, nor a tank too small for it)
        java.util.Arrays.fill(floor.drift, 0.0F);
        if (AquariumSettings.look(12) && Math.min(floor.sizeX, floor.sizeZ) >= 2 && bottom.size() >= 4) { // (in the deep sea too: wood that sank)
            java.util.Random dr = new java.util.Random(floor.min.asLong() * 131L + 77L);
            float size = Math.min(0.8F + dr.nextFloat() * 0.5F, 0.45F * Math.min(floor.sizeX, floor.sizeZ));
            float best = -1.0F;
            for (int a = 0; a < 12; a++) { // (where it's most out of the way of the others)
                BlockPos cell = bottom.get(dr.nextInt(bottom.size()));
                float x = cell.getX() - floor.min.getX() + 0.3F + dr.nextFloat() * 0.4F, z = cell.getZ() - floor.min.getZ() + 0.3F + dr.nextFloat() * 0.4F;
                float room = Math.min(Math.min(x, floor.sizeX - x), Math.min(z, floor.sizeZ - z)) * 0.5F;
                for (int k = 0; k < floor.decorCount; k++) {
                    float dx = floor.decor[k * 4] - x, dz = floor.decor[k * 4 + 2] - z;
                    room = Math.min(room, (float) Math.sqrt(dx * dx + dz * dz));
                }
                if (room > best) {
                    best = room;
                    floor.drift[0] = x;
                    floor.drift[2] = z;
                }
            }
            // (never poking out through the glass: half its length at most as far as the nearest glass)
            float edge = Math.min(Math.min(floor.drift[0], floor.sizeX - floor.drift[0]), Math.min(floor.drift[2], floor.sizeZ - floor.drift[2]));
            size = Math.max(0.3F, Math.min(size, (edge - 0.06F) / 0.56F));
            floor.drift[1] = (float) groundH(floor, floor.drift[0], floor.drift[2]) - 0.03F;
            floor.drift[3] = 16 * (dr.nextInt(16) + 16 * Math.max(1, Math.min(60, Math.round(size * 10.0F))));
        }
    }

    /** How far round a decoration the bottom creatures keep (in its own size). */
    private static double decorFootprint(int theme, int type) {
        if (theme == 1) { // (the reef's corals: brain, table (its stalk), sea fan, staghorn, sponges, leather coral)
            switch (type) {
                case 3: return 0.22;
                case 7: return 0.08;
                case 8: return 0.06;
                case 9: return 0.16;
                case 10: return 0.12;
                case 15: return 0.08;
                default: break;
            }
        }
        if (theme == 2) { // (the river's: boulder, lily stems, roots, sword plant, anubias)
            switch (type) {
                case 3: return 0.24;
                case 7: return 0.03;
                case 8: return 0.38;
                case 9: return 0.08;
                case 10: return 0.1;
                default: break;
            }
        }
        return type == 8 ? 0.42 : type == 0 || type == 3 ? 0.24 : type == 5 || type == 10 ? 0.17 : 0.12;
    }

    /**
     * Gives each fish a stretch of the tank to swim in: from a random spot of water, a box grown as far as the water
     * goes (so in an L-shaped tank no fish swims into the corner that isn't there).
     */
    // ---- which fish a tank gets: a share of water for each by its size (more fish the bigger the tank, never
    // crowded), big animals only in tanks big enough for them, a limit on each kind (higher when fewer kinds are on) ----

    /** How much water (blocks) each kind needs. */
    private static final float[] COST = {0.8F, 1.0F, 1.0F, 0.45F, 1.2F, 1.0F, 0.9F, 1.2F, 0.5F, 1.2F,
            14.0F, 6.0F, 10.0F, 6.0F, 8.0F, 4.0F, 10.0F, 1.2F, 16.0F, 30.0F,
            0.6F, 0.7F, 6.0F, 1.0F, 3.0F, 0.3F,
            3.0F, 2.5F, 0.8F, 0.25F, 8.0F, 8.0F, 1.2F,
            1.5F, 0.35F, 0.4F, 1.0F};
    /** How often each kind is picked, against the others. */
    private static final float[] WEIGHT = {1, 1, 1, 1.3F, 1, 1, 1, 0.8F, 1.2F, 1,
            0.9F, 1.2F, 0.7F, 1.0F, 0.9F, 0.9F, 0.7F, 2.4F, 0.7F, 0.6F,
            0.8F, 0.8F, 0.7F, 0.7F, 0.6F, 1.0F,
            1.0F, 0.9F, 1.4F, 0.9F, 0.8F, 0.8F, 1.0F,
            1.0F, 1.5F, 1.0F, 1.2F};
    /** Most of each kind in one tank (with every kind on). */
    private static final int[] CAP = {8, 6, 6, 16, 4, 8, 4, 3, 12, 4,
            3, 6, 3, 4, 3, 5, 3, 16, 2, 2,
            3, 3, 2, 2, 2, 4,
            6, 4, 10, 12, 3, 3, 4,
            3, 16, 3, 6};

    /** What each aquarium can have: the normal one's fish and bottom creatures, and the ocean one's. */
    static final int[] NORMAL_KINDS = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 28, 27, 29, 32, 20, 21, 23, 25, 35};
    static final int[] OCEAN_KINDS = {10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 26, 27, 30, 31, 21, 22, 23, 24, 25, 35};
    static final int[] DEEP_KINDS = {33, 34, 15, 31};
    /** The coral reef's: clownfish, tangs, pufferfish, tropical fish, guppies; hermit crabs, crabs, shrimp, the cleaner. */
    static final int[] REEF_KINDS = {0, 1, 2, 7, 28, 8, 20, 21, 25, 35};
    /** The jungle river's: piranhas, neon tetras, angelfish, discus, guppies, bettas; tadpoles, the axolotl, shrimp. */
    static final int[] JUNGLE_KINDS = {36, 3, 4, 9, 8, 6, 29, 32, 25};

    private static int[] kindsFor(Floor floor) {
        return floor.theme == 1 ? REEF_KINDS : floor.theme == 2 ? JUNGLE_KINDS : floor.deep ? DEEP_KINDS : floor.ocean ? OCEAN_KINDS : NORMAL_KINDS;
    }

    /** The smallest tank a kind appears in: how wide (both ways) and how tall, in blocks. */
    static int[] tankNeeds(int kind) {
        return switch (kind) {
            case 19 -> new int[] {6, 3};
            case 18 -> new int[] {4, 3};
            case 10 -> new int[] {5, 2};
            case 12, 16 -> new int[] {4, 2};
            case 14 -> new int[] {3, 2};
            case 11, 13 -> new int[] {2, 1};
            case 15 -> new int[] {1, 2};
            case 22 -> new int[] {3, 1};
            case 30, 31 -> new int[] {3, 2};
            case 26, 27 -> new int[] {2, 1};
            case 24 -> new int[] {2, 1};
            default -> new int[] {1, 1};
        };
    }

    /** The settings changed: pick the tanks' fish again. */
    static void settingsChanged() {
        dirty = true;
    }

    private static List<Integer> chooseFish(Floor floor, int water, java.util.Random random) {
        int[] kinds = kindsFor(floor);
        List<Integer> allowed = new ArrayList<>();
        int enabled = 0;
        for (int k : kinds) {
            if (!AquariumSettings.enabled(k)) {
                continue;
            }
            enabled++;
            int[] need = tankNeeds(k);
            if (Math.min(floor.sizeX, floor.sizeZ) >= need[0] && floor.sizeY >= need[1]) {
                allowed.add(k);
            }
        }
        List<Integer> out = new ArrayList<>();
        if (allowed.isEmpty()) {
            return out;
        }
        float scale = (float) kinds.length / Math.max(enabled, 1); // (fewer kinds on: more of each allowed)
        float[] budget = {water * (floor.ocean ? 0.9F : 2.0F)};
        int maxSlots = floor.ocean ? 30 : 40; // (a school counts as one)
        int[] count = new int[SPECIES.length];
        int[] slots = {0};
        // first one of every kind that's on and fits this tank (in a random order, while there's room), so none go missing
        List<Integer> order = new ArrayList<>(allowed);
        java.util.Collections.shuffle(order, random);
        for (int k : order) {
            if (COST[k] <= budget[0] && out.size() < MAX_FISH && slots[0] < maxSlots) {
                addFish(out, count, budget, slots, k, scale, random);
            }
        }
        // then fill up by the water left
        for (int tries = 0; tries < 400 && out.size() < MAX_FISH && slots[0] < maxSlots; tries++) {
            float total = 0.0F;
            for (int k : allowed) {
                if (count[k] < Math.ceil(CAP[k] * scale) && COST[k] <= budget[0]) total += WEIGHT[k];
            }
            if (total <= 0.0F) {
                break;
            }
            float pick = random.nextFloat() * total;
            for (int k : allowed) {
                if (count[k] < Math.ceil(CAP[k] * scale) && COST[k] <= budget[0]) {
                    pick -= WEIGHT[k];
                    if (pick <= 0.0F) {
                        addFish(out, count, budget, slots, k, scale, random);
                        break;
                    }
                }
            }
        }
        if (out.isEmpty()) { // (a tiny tank: still one, the smallest kind that's on)
            int best = allowed.get(0);
            for (int k : allowed) {
                if (COST[k] < COST[best]) best = k;
            }
            out.add(best);
        }
        return out;
    }

    /** One fish of this kind - or, for neon tetras and sardines, a whole little school (one slot). */
    private static void addFish(List<Integer> out, int[] count, float[] budget, int[] slots, int k, float scale, java.util.Random random) {
        int n = 1;
        if (k == 3 || k == 17) {
            int room = (int) Math.ceil(CAP[k] * scale) - count[k];
            n = Math.max(1, Math.min(Math.min(room, MAX_FISH - out.size()), Math.min(4 + random.nextInt(5), (int) (budget[0] / COST[k]))));
        }
        for (int m = 0; m < n; m++) {
            out.add(k);
        }
        count[k] += n;
        budget[0] -= COST[k] * n;
        slots[0]++;
    }

    private static void placeFish(Floor floor) {
        java.util.List<BlockPos> water = new ArrayList<>(floor.blocks);
        water.sort(java.util.Comparator.comparingLong(BlockPos::asLong));
        java.util.Random random = new java.util.Random(floor.min.asLong() * 31L + water.size());
        List<Integer> chosen = chooseFish(floor, water.size(), random);
        floor.fishCount = chosen.size();
        List<BlockPos> floorCells = new ArrayList<>();
        for (BlockPos b : water) {
            if (b.getY() == floor.min.getY()) {
                floorCells.add(b);
            }
        }
        for (int i = 0; i < floor.fishCount; i++) {
            boolean crawler = crawler(chosen.get(i)); // (walks on the sand: only the bottom layer, grown sideways)
            BlockPos start = crawler ? floorCells.get(random.nextInt(floorCells.size())) : water.get(random.nextInt(water.size()));
            int[] lo = {start.getX(), start.getY(), start.getZ()}, hi = {start.getX(), start.getY(), start.getZ()};
            int[] limit = floor.ocean ? new int[] {24, 10, 24} : new int[] {12, 6, 12};
            for (int round = 0; round < (floor.ocean ? 60 : 24); round++) {
                int axis = random.nextInt(3);
                if (crawler && axis == 1) {
                    continue;
                }
                boolean up = random.nextBoolean();
                if (hi[axis] - lo[axis] + 1 >= limit[axis]) {
                    continue;
                }
                int[] nlo = lo.clone(), nhi = hi.clone();
                if (up) nhi[axis]++; else nlo[axis]--;
                int at = up ? nhi[axis] : nlo[axis];
                boolean all = true;
                for (int x = nlo[0]; x <= nhi[0] && all; x++) {
                    for (int y = nlo[1]; y <= nhi[1] && all; y++) {
                        for (int z = nlo[2]; z <= nhi[2] && all; z++) {
                            int c = axis == 0 ? x : axis == 1 ? y : z;
                            if (c == at && !floor.blocks.contains(new BlockPos(x, y, z))) {
                                all = false;
                            }
                        }
                    }
                }
                if (all) {
                    lo = nlo;
                    hi = nhi;
                }
            }
            floor.kinds[i] = chosen.get(i);
            for (int k = 0; k < 10; k++) {
                floor.rnd[i * 10 + k] = k >= 7 ? random.nextFloat() * 2.0F - 1.0F : random.nextFloat();
            }
            for (int k = 0; k < 3; k++) {
                int min = k == 0 ? floor.min.getX() : k == 1 ? floor.min.getY() : floor.min.getZ();
                floor.fish[i * 8 + k] = (lo[k] + hi[k] + 1) * 0.5F - min;   // middle (tank coordinates)
                floor.fish[i * 8 + 4 + k] = (hi[k] - lo[k] + 1) * 0.5F;     // reach each way
            }
        }
    }

    /**
     * The tank's outer faces (positions relative to the camera). Texture coordinates: across the face (0..1); colour:
     * which of the face's 4 edges are edges of the tank (and so get a frame): u = 0, u = 1, v = 0, v = 1.
     */
    private static MeshData mesh(Floor floor, List<Face> faces, Vec3 cam) {
        return mesh(floor, faces, cam, true);
    }

    /** frame: with the dark frame round the tank's edges (a vanilla tank's is drawn after its fish, over them: not here). */
    private static MeshData mesh(Floor floor, List<Face> faces, Vec3 cam, boolean frame) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int index = 0;
        for (Face f : faces) {
            int[] d = floor.faceData.computeIfAbsent(f, k -> faceData(floor, k));
            int uOff = 2 * index++; // (which face this is, for its list of fish: the shader takes it back out of u)
            int flags = frame ? d[20] : 0;
            int r = flags & 0xFF, g = (flags >> 8) & 0xFF, bl = (flags >> 16) & 0xFF, a = (flags >>> 24) & 0xFF;
            for (int c = 0; c < 4; c++) {
                int o = c * 5;
                b.addVertex((float) (d[o] - cam.x), (float) (d[o + 1] - cam.y), (float) (d[o + 2] - cam.z)).setUv(d[o + 3] + uOff, d[o + 4]).setColor(r, g, bl, a);
            }
        }
        return b.build();
    }

    /** A face's corners (x, y, z in the world, u, v: 5 numbers each, 4 of them) and its frame's edges (the 21st). */
    private static int[] faceData(Floor floor, Face f) {
        Direction side = f.side();
        Direction du = side.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
        Direction dv = side.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
        int flags = (framed(floor, f.pos(), du.getOpposite(), side) ? 0xFF : 0)
                | (framed(floor, f.pos(), du, side) ? 0xFF00 : 0)
                | (framed(floor, f.pos(), dv.getOpposite(), side) ? 0xFF0000 : 0)
                | (framed(floor, f.pos(), dv, side) ? 0xFF000000 : 0);
        int x = f.pos().getX(), y = f.pos().getY(), z = f.pos().getZ();
        int[][] corners = switch (side) {
            case UP -> new int[][] {{x, y + 1, z}, {x, y + 1, z + 1}, {x + 1, y + 1, z + 1}, {x + 1, y + 1, z}};
            case DOWN -> new int[][] {{x, y, z}, {x + 1, y, z}, {x + 1, y, z + 1}, {x, y, z + 1}};
            case NORTH -> new int[][] {{x + 1, y, z}, {x, y, z}, {x, y + 1, z}, {x + 1, y + 1, z}};
            case SOUTH -> new int[][] {{x, y, z + 1}, {x + 1, y, z + 1}, {x + 1, y + 1, z + 1}, {x, y + 1, z + 1}};
            case WEST -> new int[][] {{x, y, z}, {x, y, z + 1}, {x, y + 1, z + 1}, {x, y + 1, z}};
            case EAST -> new int[][] {{x + 1, y, z + 1}, {x + 1, y, z}, {x + 1, y + 1, z}, {x + 1, y + 1, z + 1}};
        };
        int[] d = new int[21];
        for (int c = 0; c < 4; c++) {
            int ox = corners[c][0] - x, oy = corners[c][1] - y, oz = corners[c][2] - z;
            d[c * 5] = corners[c][0];
            d[c * 5 + 1] = corners[c][1];
            d[c * 5 + 2] = corners[c][2];
            d[c * 5 + 3] = side.getAxis() == Direction.Axis.X ? oz : ox;
            d[c * 5 + 4] = side.getAxis() == Direction.Axis.Y ? oz : oy;
        }
        d[20] = flags;
        return d;
    }

    /** A tank's outside faces: 4 corners (x, y, z, in the world) each. */
    private static float[] faceCorners(Floor floor) {
        if (floor.corners != null) {
            return floor.corners;
        }
        float[] out = new float[floor.faces.size() * 12];
        int k = 0;
        for (Face f : floor.faces) {
            int x = f.pos().getX(), y = f.pos().getY(), z = f.pos().getZ();
            int[][] corners = switch (f.side()) {
                case UP -> new int[][] {{x, y + 1, z}, {x, y + 1, z + 1}, {x + 1, y + 1, z + 1}, {x + 1, y + 1, z}};
                case DOWN -> new int[][] {{x, y, z}, {x + 1, y, z}, {x + 1, y, z + 1}, {x, y, z + 1}};
                case NORTH -> new int[][] {{x + 1, y, z}, {x, y, z}, {x, y + 1, z}, {x + 1, y + 1, z}};
                case SOUTH -> new int[][] {{x, y, z + 1}, {x + 1, y, z + 1}, {x + 1, y + 1, z + 1}, {x, y + 1, z + 1}};
                case WEST -> new int[][] {{x, y, z}, {x, y, z + 1}, {x, y + 1, z + 1}, {x, y + 1, z}};
                case EAST -> new int[][] {{x + 1, y, z + 1}, {x + 1, y, z}, {x + 1, y + 1, z}, {x + 1, y + 1, z + 1}};
            };
            for (int[] c : corners) {
                out[k++] = c[0];
                out[k++] = c[1];
                out[k++] = c[2];
            }
        }
        floor.corners = out;
        return out;
    }

    /**
     * The dark frame round a tank's edges, as strips (4 corners each, in the world, a hair out from the glass): along
     * every edge of an outside face where the tank ends (as the shader draws it, 0.05 wide).
     */
    private static final float[][] STRIP_RECT = {{0, 0.05F, 0, 1}, {1 - 0.05F, 1, 0, 1}, {0, 1, 0, 0.05F}, {0, 1, 1 - 0.05F, 1}};

    private static float[] frameStrips(Floor floor, List<Face> shown) {
        final float out = 0.002F;
        float[] all = new float[shown.size() * 48];
        int count = 0;
        for (Face f : shown) { // (only the faces turned towards you, as the shader draws it: the back edges are seen through the water, not over it)
            Direction side = f.side();
            Direction du = side.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
            Direction dv = side.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
            float[][] rect = STRIP_RECT; // (u0, u1, v0, v1)
            float bx = f.pos().getX() + (side.getStepX() > 0 ? 1 : 0) + side.getStepX() * out;
            float by = f.pos().getY() + (side.getStepY() > 0 ? 1 : 0) + side.getStepY() * out;
            float bz = f.pos().getZ() + (side.getStepZ() > 0 ? 1 : 0) + side.getStepZ() * out;
            for (int e = 0; e < 4; e++) {
                Direction toward = e == 0 ? du.getOpposite() : e == 1 ? du : e == 2 ? dv.getOpposite() : dv;
                if (!framed(floor, f.pos(), toward, side)) continue;
                float[] r = rect[e];
                for (int k = 0; k < 4; k++) {
                    float uu = k == 0 || k == 3 ? r[0] : r[1], vv = k < 2 ? r[2] : r[3];
                    all[count + k * 3] = bx + du.getStepX() * uu + dv.getStepX() * vv;
                    all[count + k * 3 + 1] = by + du.getStepY() * uu + dv.getStepY() * vv;
                    all[count + k * 3 + 2] = bz + du.getStepZ() * uu + dv.getStepZ() * vv;
                }
                count += 12;
            }
        }
        return count == all.length ? all : java.util.Arrays.copyOf(all, count);
    }

    /** Each kind's body (as the shader's): half its length, its tail's length; for sizing the vanilla tanks' models. */
    static float[] species(int kind) {
        return SPECIES[kind];
    }

    /** Whether the edge of this face towards {@code d} is an edge of the tank (not where it carries on, flat or round a corner). */
    private static boolean framed(Floor floor, BlockPos pos, Direction d, Direction side) {
        BlockPos next = pos.relative(d);
        return !floor.blocks.contains(next) || floor.blocks.contains(next.relative(side));
    }

    private static void scan(ClientLevel level, int centerX, int centerZ) {
        FLOORS.clear();
        Map<BlockPos, Integer> tiles = new HashMap<>(); // (the kind of aquarium block: kindOf)
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(centerX + dx, centerZ + dz, false);
                if (chunk == null) {
                    continue;
                }
                LevelChunkSection[] sections = chunk.getSections();
                int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
                for (int i = 0; i < sections.length; i++) {
                    LevelChunkSection section = sections[i];
                    if (section == null || section.hasOnlyAir() || !section.maybeHas(s -> s.getBlock() instanceof AquariumBlock)) {
                        continue;
                    }
                    int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                if (section.getBlockState(x, y, z).getBlock() instanceof AquariumBlock tank) {
                                    tiles.put(new BlockPos(baseX + x, baseY + y, baseZ + z), kindOf(tank));
                                }
                            }
                        }
                    }
                }
            }
        }
        FLOORS.clear();
        FLOORS.addAll(build(level, tiles));
        if (FLOORS.size() > 4096) {
            FLOORS.clear();
        }
    }

    /** Touching blocks -> tanks (in the world, or in an island's own blocks). */
    /** 0 the aquarium, 1 the ocean one, 2 and 3 their vanilla ones, 4 the deep sea one, 5 the reef, 6 the jungle river (each kind its own tanks). */
    private static int kindOf(AquariumBlock tank) {
        if (tank.theme() > 0) {
            return 4 + tank.theme();
        }
        return tank.deep() ? 4 : (tank.ocean() ? 1 : 0) + (tank instanceof com.example.skyblocks.VanillaAquariumBlock ? 2 : 0);
    }

    private static List<Floor> build(net.minecraft.world.level.BlockGetter level, Map<BlockPos, Integer> tiles) {
        List<Floor> out = new ArrayList<>();
        // touching aquarium blocks -> tanks
        Set<BlockPos> done = new HashSet<>();
        BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
        for (BlockPos start : tiles.keySet()) {
            if (done.contains(start)) {
                continue;
            }
            Floor floor = new Floor();
            int code = tiles.get(start);
            floor.ocean = code == 1 || code == 3;
            floor.vanilla = code == 2 || code == 3;
            floor.deep = code == 4;
            floor.theme = code == 5 ? 1 : code == 6 ? 2 : 0;
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            done.add(start);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                floor.blocks.add(p);
                minX = Math.min(minX, p.getX()); minY = Math.min(minY, p.getY()); minZ = Math.min(minZ, p.getZ());
                maxX = Math.max(maxX, p.getX()); maxY = Math.max(maxY, p.getY()); maxZ = Math.max(maxZ, p.getZ());
                for (Direction d : Direction.values()) {
                    n.setWithOffset(p, d);
                    Integer kind = tiles.get(n);
                    if (kind != null && kind == code) { // (the same kind of tank: one tank)
                        if (!done.contains(n)) {
                            BlockPos next = n.immutable();
                            done.add(next);
                            queue.add(next);
                        }
                        continue; // (between two tiles: hidden)
                    }
                    if (!level.getBlockState(n).isSolidRender(level, n)) {
                        floor.faces.add(new Face(p, d));
                    }
                }
            }
            floor.min = new BlockPos(minX, minY, minZ);
            floor.sizeX = maxX - minX + 1;
            floor.sizeY = maxY - minY + 1;
            floor.sizeZ = maxZ - minZ + 1;
            // the tank's shape for the shader (so an L-shaped tank isn't traced as a full box)
            int volume = floor.sizeX * floor.sizeY * floor.sizeZ;
            floor.full = floor.blocks.size() == volume || volume > MAX_BITS;
            if (!floor.full) {
                for (BlockPos b : floor.blocks) {
                    int index = (b.getX() - minX) + floor.sizeX * ((b.getZ() - minZ) + floor.sizeZ * (b.getY() - minY));
                    floor.occupancy[index / 24] += (float) (1 << (index % 24));
                }
            }
            // a lid on it with its own light set (the first one found, if there are several)
            for (BlockPos b : floor.blocks) {
                if (!floor.blocks.contains(b.above())) {
                    BlockState above = level.getBlockState(b.above());
                    if (above.getBlock() instanceof com.example.skyblocks.AquariumLidBlock && above.getValue(com.example.skyblocks.AquariumLidBlock.LIGHT) > 0) {
                        floor.lidLight = above.getValue(com.example.skyblocks.AquariumLidBlock.LIGHT) - 1;
                        break;
                    }
                }
            }
            findLightAbove(level, floor);
            placeFish(floor);
            placeDecor(floor);
            out.add(floor);
        }
        return out;
    }

    /**
     * Is there a light source over the tank - a lamp, a torch, glowstone, a lantern, a lid with its light on - up to 8
     * blocks above its top? The beams come down only then: how strong, and from where (the lights' middle, weighted by
     * how bright, nearer counting more).
     */
    private static void findLightAbove(net.minecraft.world.level.BlockGetter level, Floor floor) {
        double sum = 0, wx = 0, wy = 0, wz = 0;
        int columns = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (BlockPos b : floor.blocks) {
            if (floor.blocks.contains(b.above()) || columns++ > 400) continue;
            for (int up = 1; up <= 8; up++) {
                m.set(b.getX(), b.getY() + up, b.getZ());
                BlockState st = level.getBlockState(m);
                int lum = st.getLightEmission(level, m);
                if (st.getBlock() instanceof com.example.skyblocks.AquariumLidBlock) lum = Math.max(lum, 12); // (its own light, shining down in)
                if (lum > 0) {
                    double w = lum / 15.0 / (1.0 + 0.15 * (up - 1));
                    sum += w;
                    wx += w * (b.getX() + 0.5 - floor.min.getX());
                    wy += w * (b.getY() + up + 0.5 - floor.min.getY());
                    wz += w * (b.getZ() + 0.5 - floor.min.getZ());
                    break;
                }
                if (st.canOcclude()) break; // (a solid block: nothing above it shines through)
            }
            // a light hanging or standing just off the tank's edge counts too (checked from the edge columns, one block out)
        }
        floor.beamLight = (float) Math.min(1.0, sum * 0.8);
        if (sum > 0) {
            floor.beamPos[0] = (float) (wx / sum);
            floor.beamPos[1] = (float) (wy / sum);
            floor.beamPos[2] = (float) (wz / sum);
        }
    }

    // ---- in Sky Islands (on pedestals and in paintings) ----

    /** The tanks in an island (built once per island view). */
    public static final class Island {
        public static final Island EMPTY = new Island(List.of());
        final List<Floor> floors;

        Island(List<Floor> floors) {
            this.floors = floors;
        }

        public boolean isEmpty() {
            return floors.isEmpty();
        }
    }

    private record IslandJob(Island island, Matrix4f pose) {}

    private static final List<IslandJob> ISLANDS = new ArrayList<>();

    public static Island islandSet(net.minecraft.world.level.BlockGetter island, int sizeX, int height, int sizeZ) {
        Map<BlockPos, Integer> tiles = new HashMap<>();
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) {
                    BlockPos p = new BlockPos(x, y, z);
                    BlockState state = island.getBlockState(p);
                    if (state.getBlock() instanceof AquariumBlock b) {
                        tiles.put(p, kindOf(b) == 4 ? 4 : kindOf(b) & 1); // (on an island: as the aquariums)
                    }
                }
            }
        }
        return tiles.isEmpty() ? Island.EMPTY : new Island(build(island, tiles));
    }

    /** A Sky Island on a pedestal with these, drawn this frame with this pose (drawn after the block entities). */
    public static void queueIsland(Island island, Matrix4f pose) {
        if (!island.isEmpty() && ISLANDS.size() < 64) {
            ISLANDS.add(new IslandJob(island, new Matrix4f(pose)));
        }
    }

    /** Inside an Island Painting's window (its target bound, its mask set): drawn now, in the island's coordinates by pose. */
    public static void drawInWindow(Island island, Matrix4f pose) {
        if (island.isEmpty() || shader == null || Minecraft.getInstance().level == null) {
            return;
        }
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        org.joml.Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        try {
            stack.mul(pose);
            RenderSystem.applyModelViewMatrix();
            draw(island.floors, Vec3.ZERO, modelView, projection, true, new ArrayList<>(), Double.MAX_VALUE / 4);
        } finally {
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void drawIslands(Matrix4f view, Matrix4f projection) {
        List<IslandJob> jobs = new ArrayList<>(ISLANDS);
        ISLANDS.clear();
        if (jobs.isEmpty() || shader == null) {
            return;
        }
        InfinityMirrorRenderer.scoped(view, projection, overlay -> {
            for (IslandJob job : jobs) {
                Matrix4f modelView = new Matrix4f(view).mul(job.pose());
                org.joml.Matrix4fStack stack = RenderSystem.getModelViewStack();
                stack.pushMatrix();
                try {
                    stack.mul(job.pose());
                    RenderSystem.applyModelViewMatrix();
                    List<Runnable> shapes = new ArrayList<>();
                    draw(job.island().floors, Vec3.ZERO, modelView, projection, !overlay, shapes, Double.MAX_VALUE / 4);
                    InfinityMirrorRenderer.recordShapes(overlay, shapes, overlay ? 0.012F : 0.0F);
                } finally {
                    stack.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                }
            }
        });
    }
}
