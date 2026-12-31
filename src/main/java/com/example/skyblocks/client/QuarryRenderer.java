package com.example.skyblocks.client;

import com.example.skyblocks.QuarryBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.common.Tags;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The quarry's five looks over its area: a laser bore (a gantry crane over it, its head moving to each block, a beam
 * melting it - sparks, scorch, heat - and the melt carried home along the rails), a singularity (a small black hole over
 * its middle, what it digs torn out and spiralling up into it), a nanobot swarm (a cloud of tiny glowing bots eating each
 * block a little cube at a time, the bits streaming home), a scanner (a scan plane sweeping each layer, what it digs
 * scanned away) and a crystal resonator (a floating crystal humming rings down, what it digs shattering into shards that
 * fly up into it). And the area's glowing outline while it's shown.
 */
public class QuarryRenderer implements BlockEntityRenderer<QuarryBlockEntity> {
    static ShaderInstance shader;
    static final int BEAM = 0, OUTLINE = 1, PLANE = 2, XRAY = 3, RIM = 4, PIXEL = 5, BEAM2 = 6, SCORCH = 7, RING = 8, BLOB = 9;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerQuarry(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "quarry_fx"), DefaultVertexFormat.NEW_ENTITY, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType GLOW = create("skyblocks_quarry_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 8192, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        /** Seen through the ground. */
        static final RenderType XRAY = create("skyblocks_quarry_xray", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 8192, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    private final net.minecraft.client.model.PlayerModel<net.minecraft.world.entity.LivingEntity> wide, slim;

    public QuarryRenderer(BlockEntityRendererProvider.Context context) {
        wide = new net.minecraft.client.model.PlayerModel<>(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER), false);
        slim = new net.minecraft.client.model.PlayerModel<>(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public AABB getRenderBoundingBox(QuarryBlockEntity q) {
        BlockPos a = q.cornerA(), b = q.cornerB();
        return new AABB(Math.min(a.getX(), q.getBlockPos().getX()) - 1, a.getY() - 1, Math.min(a.getZ(), q.getBlockPos().getZ()) - 1,
                Math.max(b.getX(), q.getBlockPos().getX()) + 2, b.getY() + 12, Math.max(b.getZ(), q.getBlockPos().getZ()) + 2);
    }

    @Override
    public boolean shouldRenderOffScreen(QuarryBlockEntity q) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public void render(QuarryBlockEntity q, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = q.getLevel();
        if (level == null || shader == null) return;
        if (com.example.skyblocks.client.iris.IrisDefer.defer(q, partialTick, pose, buffers)) return;
        if (!EntitySightCulling.inView(getRenderBoundingBox(q))) return; // (hidden behind walls)
        BlockPos o = q.getBlockPos();
        BlockPos a = q.cornerA(), b = q.cornerB();
        // (its gantry and pylons lit by the light over it - the light the game gives a block entity is inside its own
        // block, dark in a solid one: they were drawn black)
        light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, o.above());
        // (the area, from the quarry: its min corner, its far corner + 1, its top)
        float x0 = a.getX() - o.getX(), z0 = a.getZ() - o.getZ(), x1 = b.getX() + 1 - o.getX(), z1 = b.getZ() + 1 - o.getZ();
        float top = 1.0F, layer = q.layer() - o.getY();
        float t = level.getGameTime() + partialTick;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(o.getX(), o.getY(), o.getZ());
        VertexConsumer glow = buffers.getBuffer(Types.GLOW);
        Matrix4f m = pose.last().pose();
        if (q.showArea()) {
            QuarryMap.render(q, partialTick, pose, buffers); // (its progress map, over it)
            glow = buffers.getBuffer(Types.GLOW); // (fetched again: the map's batches came between)
        }
        if (q.showArea() || !q.working()) {
            float[] c = {0.4F, 1.0F, 0.75F};
            rect(glow, m, eye, x0, z0, x1, z1, top + 0.02F, OUTLINE, c, 0.9F, 0.12F);
            if (q.working()) rect(glow, m, eye, x0, z0, x1, z1, layer + 0.02F, OUTLINE, c, 0.5F, 0.08F);
        }
        BlockPos cur = q.current();
        float cx = cur.getX() - o.getX() + 0.5F, cz = cur.getZ() - o.getZ() + 0.5F;
        switch (q.skin()) {
            case QuarryBlockEntity.LASER -> laser(q, pose, buffers, glow, eye, x0, z0, x1, z1, top, cx, cz, layer, t, light);
            case QuarryBlockEntity.SINGULARITY -> singularity(q, pose, buffers, x0, z0, x1, z1, top, t, partialTick);
            case QuarryBlockEntity.NANOBOTS -> nanobots(q, pose, buffers, eye, x0, z0, x1, z1, top, cx, cz, layer, t);
            case QuarryBlockEntity.CRYSTAL -> crystal(q, pose, buffers, eye, x0, z0, x1, z1, top, cx, cz, layer, t);
            case QuarryBlockEntity.MINI -> mini(q, pose, buffers, cur, cx, cz, layer, t);
            case QuarryBlockEntity.SCANNER -> scanner(q, pose, buffers, glow, eye, x0, z0, x1, z1, top, layer, t, light);
            default -> {}
        }
    }

    // ---- the looks ----

    private static VertexConsumer solid(MultiBufferSource buffers) {
        return buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
    }

    private void laser(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, VertexConsumer glow, Vec3 eye, float x0, float z0, float x1, float z1,
                       float top, float cx, float cz, float layer, float t, int light) {
        List<long[]> mined = mined(q);
        // what it's cut: melting down into the floor, glowing
        for (long[] e : mined) {
            float age = t - e[1];
            if (age < 0 || age > 14) continue;
            float k = age / 14.0F;
            drawBlock(q, pose, buffers, e, 0.0F, 0.0F, 0.0F, 1.0F - k * 0.2F, 1.0F - k, 0.0F, 0.0F);
        }
        // (its girders' buffer asked for again before each: the model parts drawn between ask for others, and where the
        // buffers don't keep one apiece - drawn over a shader pack - that ends the one before)
        TextureAtlasSprite girder = sprite("skyblocks:block/quarry/laser_girder"), metal = sprite("skyblocks:block/quarry/laser_metal");
        float h = top + 3.0F, r = 0.18F;
        // the gantry: yellow lattice girders - posts at its corners on bolted feet, rails along its sides, capped where they meet
        for (float[] p : new float[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
            girder(pose, solid(buffers), girder, p[0] - r, top - 0.8F, p[1] - r, p[0] + r, h - 0.2F, p[1] + r, 1, light);
            part(LASER_FOOT, pose, buffers, p[0] - 0.5F, top - 1.0F, p[1] - 0.5F, light);
            part(LASER_CAP, pose, buffers, p[0] - 0.5F, h - 0.25F, p[1] - 0.5F, light);
        }
        girder(pose, solid(buffers), girder, x0 + r, h - r, z0 - r, x1 - r, h + r, z0 + r, 0, light);
        girder(pose, solid(buffers), girder, x0 + r, h - r, z1 - r, x1 - r, h + r, z1 + r, 0, light);
        girder(pose, solid(buffers), girder, x0 - r, h - r, z0 + r, x0 + r, h + r, z1 - r, 2, light);
        girder(pose, solid(buffers), girder, x1 - r, h - r, z0 + r, x1 + r, h + r, z1 - r, 2, light);
        // the bridge (sliding along the rails) and the trolley on it (sliding along the bridge), the head hung under it
        float[] head = q.clientHead;
        if (head[0] == 0 && head[1] == 0) {
            head[0] = cx;
            head[1] = cz;
            head[2] = t;
        }
        // (eased there by the time gone, not by the frame)
        float k = 1.0F - (float) Math.pow(0.42, Mth.clamp(t - head[2], 0.0F, 5.0F));
        head[2] = t;
        head[0] = Mth.lerp(k, head[0], cx);
        head[1] = Mth.lerp(k, head[1], cz);
        float hx = head[0], hz = head[1];
        girder(pose, solid(buffers), girder, hx - 0.32F, h - 0.1F, z0 + 0.36F, hx - 0.2F, h + 0.12F, z1 - 0.36F, 2, light);
        girder(pose, solid(buffers), girder, hx + 0.2F, h - 0.1F, z0 + 0.36F, hx + 0.32F, h + 0.12F, z1 - 0.36F, 2, light);
        boolean on = q.working() && ((int) (t / 10)) % 2 == 0;
        for (float zz : new float[] {z0, z1}) {
            // (its end trucks on the rails, hazard-striped, each with a warning lamp blinking while it works)
            part(LASER_TRUCK, pose, buffers, hx - 0.5F, h + r, zz - 0.5F, light);
            part(on ? LASER_LAMP_ON : LASER_LAMP_OFF, pose, buffers, hx - 0.5F, h + r, zz - 0.5F, on ? LightTexture.FULL_BRIGHT : light);
        }
        float hh = h - 1.0F; // (the head's top)
        part(LASER_TROLLEY, pose, buffers, hx - 0.5F, h + 0.12F, hz - 0.5F, light);
        box(pose, solid(buffers), metal, hx - 0.04F, hh + 0.1F, hz - 0.04F, hx + 0.04F, h + 0.13F, hz + 0.04F, light, 0.6F); // its cable
        part(LASER_HEAD, pose, buffers, hx - 0.5F, hh - 1.0F, hz - 0.5F, light);
        part(LASER_HEAD_GLOW, pose, buffers, hx - 0.5F, hh - 1.0F, hz - 0.5F, LightTexture.FULL_BRIGHT);
        glow = buffers.getBuffer(Types.GLOW); // (fetched again: the solid parts' batch came between)
        Matrix4f m = pose.last().pose();
        float[] hot = {1.0F, 0.42F, 0.18F}, white = {1.0F, 0.9F, 0.75F}, spark = {1.0F, 0.75F, 0.3F};
        float ey = hh - 0.99F, hy = layer + 0.5F;
        if (q.working()) {
            float pulse = 0.85F + 0.15F * Mth.sin(t * 0.9F);
            // the beam: a pulsing white-hot core in its glow, a spiral of light winding down it, wider where it bites
            beam(glow, m, eye, hx, ey, hz, cx, hy, cz, 0.34F * pulse, BEAM2, hot, 1.0F);
            beam(glow, m, eye, hx, ey, hz, cx, hy, cz, 0.08F, BEAM, white, 1.0F);
            beam(glow, m, eye, cx, hy + 0.9F, cz, cx, hy, cz, 0.55F * pulse, BEAM2, hot, 0.8F);
            float len = Math.max(0.5F, ey - hy);
            for (int i = 0; i < 18; i++) {
                float s = ((t * 0.035F + i / 18.0F) % 1.0F);
                float y = ey - s * len, a = y * 3.2F - t * 0.35F;
                float rr = 0.16F + 0.1F * s;
                float px = Mth.lerp(s, hx, cx) + Mth.cos(a) * rr, pz = Mth.lerp(s, hz, cz) + Mth.sin(a) * rr;
                pixel(glow, m, eye, px, y, pz, 0.07F, white, 0.9F);
            }
            // where it bites: a white-hot flare, the floor round it scorched and glowing
            blob(glow, m, eye, cx, hy + 0.1F, cz, 1.6F * pulse, white, 1.0F);
            quadUnit(glow, m, cx - 1.6F, layer + 0.03F, cz - 1.6F, cx + 1.6F, cz + 1.6F, SCORCH, hot, 0.9F);
            // sparks spraying off it, arcing down
            for (int i = 0; i < 22; i++) {
                float ph = (t * 0.06F + rnd(i, 1)) % 1.0F;
                float ang = rnd(i, 2) * Mth.TWO_PI + (int) (t * 0.06F + rnd(i, 1)) * 2.3F;
                float vx = Mth.cos(ang) * (0.8F + rnd(i, 3) * 1.4F), vz = Mth.sin(ang) * (0.8F + rnd(i, 3) * 1.4F), vy = 1.2F + rnd(i, 4) * 1.6F;
                float sx = cx + vx * ph, sz = cz + vz * ph, sy = hy + 0.4F + vy * ph - 3.0F * ph * ph;
                float ph2 = Math.max(0.0F, ph - 0.05F);
                float qx = cx + vx * ph2, qz = cz + vz * ph2, qy = hy + 0.4F + vy * ph2 - 3.0F * ph2 * ph2;
                beam(glow, m, eye, qx, qy, qz, sx, sy, sz, 0.03F, BEAM, spark, 1.0F - ph);
            }
            // hot air over it; a wisp of smoke now and then
            BlockPos o = q.getBlockPos();
            HeatShimmer.hot(o.getX() + cx, o.getY() + hy + 0.3, o.getZ() + cz, 1.8F, 0.7F);
            long tick = (long) t;
            if (tick != q.clientSmoke && q.getLevel() != null) {
                q.clientSmoke = tick;
                if ((tick & 1) == 0) {
                    q.getLevel().addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE, o.getX() + cx + (rnd(tick, 1) - 0.5F) * 0.8F, o.getY() + hy + 0.6F,
                            o.getZ() + cz + (rnd(tick, 2) - 0.5F) * 0.8F, 0.0, 0.04, 0.0);
                }
            }
        }
        // what it melts: glowing pixels rising off each block
        pixelsRising(q, m, glow, eye, t);
        // ... and carried home: a glowing blob of each, up to the bridge, along the rails and down to the quarry
        float qx = 0.5F, qz = 0.5F;
        float cornerX = Math.abs(x0 - qx) < Math.abs(x1 - qx) ? x0 : x1, cornerZ = Math.abs(z0 - qz) < Math.abs(z1 - qz) ? z0 : z1;
        BlockPos o = q.getBlockPos();
        for (long[] e : mined) {
            float age = t - e[1] - 10.0F;
            if (age < 0 || age > 70) continue;
            BlockPos p = BlockPos.of(e[0]);
            float sx = p.getX() - o.getX() + 0.5F, sy = p.getY() - o.getY() + 0.5F, sz = p.getZ() - o.getZ() + 0.5F;
            float[][] path = {{sx, sy, sz}, {sx, h + 0.25F, sz}, {cornerX, h + 0.25F, sz}, {cornerX, h + 0.25F, cornerZ}, {cornerX, top - 0.2F, cornerZ},
                    {qx, top + 0.1F, qz}};
            float[] at = along(path, age / 70.0F);
            int colour = colour(Block.stateById((int) e[2]), q.getLevel(), p);
            float[] c = {Math.min(1.0F, (colour >> 16 & 255) / 255.0F + 0.35F), Math.min(1.0F, (colour >> 8 & 255) / 255.0F + 0.15F), (colour & 255) / 255.0F};
            float wob = 1.0F + 0.12F * Mth.sin(t * 0.7F + e[0]);
            blob(glow, m, eye, at[0], at[1], at[2], 0.5F * wob, c, 1.0F);
            pixel(glow, m, eye, at[0], at[1], at[2], 0.14F, white, 0.9F);
        }
    }

    /** A point a fraction {@code f} of the way along a path (by length). */
    private static float[] along(float[][] path, float f) {
        float total = 0;
        float[] seg = new float[path.length - 1];
        for (int i = 0; i < seg.length; i++) {
            float dx = path[i + 1][0] - path[i][0], dy = path[i + 1][1] - path[i][1], dz = path[i + 1][2] - path[i][2];
            seg[i] = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            total += seg[i];
        }
        float want = Mth.clamp(f, 0.0F, 1.0F) * total;
        for (int i = 0; i < seg.length; i++) {
            if (want <= seg[i] || i == seg.length - 1) {
                float k = seg[i] < 1e-4F ? 0 : Mth.clamp(want / seg[i], 0.0F, 1.0F);
                return new float[] {Mth.lerp(k, path[i][0], path[i + 1][0]), Mth.lerp(k, path[i][1], path[i + 1][1]), Mth.lerp(k, path[i][2], path[i + 1][2])};
            }
            want -= seg[i];
        }
        return path[path.length - 1];
    }

    /** What it dug lately (a copy: the list's filled from the network thread's events). */
    private static List<long[]> mined(QuarryBlockEntity q) {
        synchronized (q.clientMined) {
            return new java.util.ArrayList<>(q.clientMined);
        }
    }

    /**
     * A block it dug, drawn where it was (moved by dx, dy, dz; its width and height scaled about its foot's middle; turned
     * about y and x), full bright.
     */
    private static void drawBlock(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, long[] e, float dx, float dy, float dz, float w, float h,
                                  float yaw, float pitch) {
        BlockState s = Block.stateById((int) e[2]);
        if (s.isAir() || w <= 0.01F || h <= 0.01F || s.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return;
        BlockPos p = BlockPos.of(e[0]), o = q.getBlockPos();
        pose.pushPose();
        pose.translate(p.getX() - o.getX() + 0.5F + dx, p.getY() - o.getY() + dy, p.getZ() - o.getZ() + 0.5F + dz);
        if (yaw != 0 || pitch != 0) {
            pose.translate(0.0F, 0.5F * h, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.translate(0.0F, -0.5F * h, 0.0F);
        }
        pose.scale(w, h, w);
        pose.translate(-0.5F, 0.0F, -0.5F);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(s, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static final int[][] EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
    /** (Scratch vectors for the beams, glows and shards: worked out and used at once, never kept.) */
    private static final Vector3f S_DIR = new Vector3f(), S_MID = new Vector3f(), S_SIDE = new Vector3f(), S_TO = new Vector3f(),
            S_RIGHT = new Vector3f(), S_UP = new Vector3f(), S_N = new Vector3f(), S_T = new Vector3f();

    /** A block's edges, glowing: x, y, z its lowest corner. */
    private static void wireCube(VertexConsumer vc, Matrix4f m, Vec3 eye, float x, float y, float z, float[] c, float a) {
        // (its corners numbered x + 2y + 4z)
        for (int[] ed : EDGES) {
            int i = ed[0], j = ed[1];
            beam(vc, m, eye, x + (i & 1), y + (i >> 1 & 1), z + (i >> 2 & 1), x + (j & 1), y + (j >> 1 & 1), z + (j >> 2 & 1), 0.05F, OUTLINE, c, a);
        }
    }

    private void pixelsRising(QuarryBlockEntity q, Matrix4f m, VertexConsumer glow, Vec3 eye, float t) {
        BlockPos o = q.getBlockPos();
        synchronized (q.clientMined) {
            for (long[] e : q.clientMined) {
                float age = t - e[1];
                if (age < 0 || age > 30) continue;
                BlockPos p = BlockPos.of(e[0]);
                int colour = colour(Block.stateById((int) e[2]), q.getLevel(), p);
                float[] c = {(colour >> 16 & 255) / 255.0F, (colour >> 8 & 255) / 255.0F, (colour & 255) / 255.0F};
                long seed = e[0] * 31 + e[1];
                for (int i = 0; i < 10; i++) {
                    float rx = rnd(seed, i * 3) - 0.5F, rz = rnd(seed, i * 3 + 1) - 0.5F, up = 0.6F + rnd(seed, i * 3 + 2) * 1.4F;
                    float k = age / 30.0F;
                    float x = p.getX() - o.getX() + 0.5F + rx * (0.8F + k), z = p.getZ() - o.getZ() + 0.5F + rz * (0.8F + k);
                    float y = p.getY() - o.getY() + 0.5F + up * k * 2.0F;
                    pixel(glow, m, eye, x, y, z, 0.12F * (1.0F - k * 0.5F), c, (1.0F - k) * 1.2F);
                }
            }
        }
    }

    private void singularity(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, float x0, float z0, float x1, float z1, float top, float t,
                             float partialTick) {
        BlockPos o = q.getBlockPos();
        float hx = (x0 + x1) / 2.0F, hz = (z0 + z1) / 2.0F, hy = top + 1.8F + Math.min(2.5F, Math.max(x1 - x0, z1 - z0) / 20.0F); // (low over the ground)
        BlockPos holeAt = BlockPos.containing(o.getX() + hx, o.getY() + hy, o.getZ() + hz);
        // what it digs, spiralling up into it
        Minecraft mc = Minecraft.getInstance();
        synchronized (q.clientMined) {
            for (long[] e : q.clientMined) {
                float age = t - e[1];
                if (age < 0 || age > 36) continue;
                BlockState s = Block.stateById((int) e[2]);
                if (s.isAir()) continue;
                BlockPos p = BlockPos.of(e[0]);
                float k = age / 36.0F, ease = k * k * (3 - 2 * k);
                float sx = p.getX() - o.getX() + 0.5F, sy = p.getY() - o.getY() + 0.5F, sz = p.getZ() - o.getZ() + 0.5F;
                float ex = holeAt.getX() - o.getX() + 0.5F, ey = holeAt.getY() - o.getY() + 0.5F, ez = holeAt.getZ() - o.getZ() + 0.5F;
                float ang = ease * 6.0F + e[0] % 7;
                float rad = (1.0F - ease) * 1.8F;
                float x = Mth.lerp(ease, sx, ex) + Mth.cos(ang) * rad * ease, y = Mth.lerp(ease * ease, sy, ey), z = Mth.lerp(ease, sz, ez) + Mth.sin(ang) * rad * ease;
                // (a moment first shaking in place, as it's pulled loose)
                if (age < 5) {
                    x = sx + (rnd(e[0], (int) age) - 0.5F) * 0.12F;
                    y = sy + age * 0.03F;
                    z = sz + (rnd(e[0], (int) age + 7) - 0.5F) * 0.12F;
                }
                float size = 1.0F - ease * 0.94F; // (the block itself at first, torn out whole, shrinking as it falls in)
                pose.pushPose();
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(age * 18.0F));
                pose.mulPose(Axis.XP.rotationDegrees(age * 11.0F));
                pose.scale(size, size, size);
                pose.translate(-0.5F, -0.5F, -0.5F);
                mc.getBlockRenderer().renderSingleBlock(s, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        // the hole itself (its bending of what's behind it: the black hole's own shader)
        pose.pushPose();
        pose.translate(holeAt.getX() - o.getX(), holeAt.getY() - o.getY(), holeAt.getZ() - o.getZ());
        BlackHoleRenderer.hole(holeAt, pose, buffers, 2, 1.0F, 0xFFB070);
        pose.popPose();
    }

    // ---- the nanobot swarm ----

    private void nanobots(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, Vec3 eye, float x0, float z0, float x1, float z1, float top,
                          float cx, float cz, float layer, float t) {
        List<long[]> mined = mined(q);
        BlockPos o = q.getBlockPos();
        // what they're eating: the block coming apart a little cube at a time, the bits lifting off as they go
        for (long[] e : mined) {
            float age = t - e[1];
            if (age < 0 || age > 20) continue;
            float k = age / 20.0F;
            for (int v = 0; v < 27; v++) {
                float gone = rnd(e[0], v) * 0.8F + (2 - v / 9) * 0.07F; // (the top ones first)
                if (k > 1.0F - gone) continue;
                float vx = (v % 3) / 3.0F, vy = 2.0F / 3.0F - (v / 9) / 3.0F, vz = (v / 3 % 3) / 3.0F;
                float lift = Math.max(0.0F, k - (1.0F - gone) + 0.25F) * 1.2F;
                drawBlock(q, pose, buffers, e, vx - 1.0F / 3.0F, vy + lift * 0.5F, vz - 1.0F / 3.0F, 1.0F / 3.0F, 1.0F / 3.0F, 0.0F, 0.0F);
            }
        }
        VertexConsumer glow = buffers.getBuffer(Types.GLOW);
        Matrix4f m = pose.last().pose();
        float[] teal = {0.25F, 1.0F, 0.85F}, white = {0.85F, 1.0F, 1.0F}, gold = {1.0F, 0.85F, 0.4F};
        // the swarm: a churning cloud round where it's eating
        float sy = layer + 0.7F;
        int n = q.working() ? 150 : 60;
        for (int i = 0; i < n; i++) {
            float a = rnd(i, 1) * Mth.TWO_PI + t * (0.05F + rnd(i, 2) * 0.12F) * (i % 2 == 0 ? 1 : -1);
            float b = rnd(i, 3) * Mth.PI + Mth.sin(t * 0.04F + i) * 0.4F;
            float rr = (0.35F + rnd(i, 4) * 0.9F) * (1.0F + 0.15F * Mth.sin(t * 0.13F + i * 1.7F));
            float px = cx + Mth.cos(a) * Mth.sin(b) * rr, py = sy + Mth.cos(b) * rr * 0.7F, pz = cz + Mth.sin(a) * Mth.sin(b) * rr;
            float blink = 0.6F + 0.4F * Mth.sin(t * 0.5F + i * 2.1F);
            pixel(glow, m, eye, px, py, pz, i % 9 == 0 ? 0.07F : 0.045F, i % 13 == 0 ? gold : (i % 5 == 0 ? white : teal), blink);
        }
        blob(glow, m, eye, cx, sy, cz, 3.0F, teal, 0.3F); // (its haze)
        // the stream home: an arc of light from where they eat to the quarry, the bits of what they ate riding it
        float qx = 0.5F, qy = 1.25F, qz = 0.5F;
        float dist = (float) Math.sqrt((cx - qx) * (cx - qx) + (cz - qz) * (cz - qz) + (sy - qy) * (sy - qy));
        float arch = 1.5F + dist * 0.18F;
        if (q.working()) {
            int bits = Math.min(140, 40 + (int) (dist * 6));
            for (int i = 0; i < bits; i++) {
                float s = (t * 0.25F / Math.max(1.0F, dist) + rnd(i, 7)) % 1.0F;
                float[] p = arc(cx, sy, cz, qx, qy, qz, arch, s);
                float j = 0.12F * (1.0F - Math.abs(s - 0.5F) * 2.0F) + 0.04F;
                pixel(glow, m, eye, p[0] + (rnd(i, 8) - 0.5F) * j * 2, p[1] + (rnd(i, 9) - 0.5F) * j * 2, p[2] + (rnd(i, 10) - 0.5F) * j * 2,
                        0.05F, i % 7 == 0 ? gold : teal, 0.9F);
            }
        }
        for (long[] e : mined) {
            float age = t - e[1];
            if (age < 4 || age > 60) continue;
            BlockPos p = BlockPos.of(e[0]);
            int colour = colour(Block.stateById((int) e[2]), q.getLevel(), p);
            float[] c = {(colour >> 16 & 255) / 255.0F, (colour >> 8 & 255) / 255.0F, (colour & 255) / 255.0F};
            float bx = p.getX() - o.getX() + 0.5F, by = p.getY() - o.getY() + 0.5F, bz = p.getZ() - o.getZ() + 0.5F;
            for (int i = 0; i < 8; i++) {
                float s = Mth.clamp((age - 4 - i * 1.5F) / 40.0F, 0.0F, 1.0F);
                if (s <= 0 || s >= 1) continue;
                float[] pt = arc(bx, by, bz, qx, qy, qz, arch, s);
                pixel(glow, m, eye, pt[0], pt[1], pt[2], 0.09F, c, 1.0F);
            }
        }
        // where they come home: a glowing intake on the quarry
        float pulse = 0.8F + 0.2F * Mth.sin(t * 0.3F);
        blob(glow, m, eye, qx, qy, qz, 1.4F * pulse, teal, 1.0F);
        pixel(glow, m, eye, qx, qy, qz, 0.3F, white, 0.9F);
    }

    /** A point s of the way along an arc from a to b, rising {@code arch} at its middle. */
    private static float[] arc(float ax, float ay, float az, float bx, float by, float bz, float arch, float s) {
        return new float[] {Mth.lerp(s, ax, bx), Mth.lerp(s, ay, by) + Mth.sin(s * Mth.PI) * arch, Mth.lerp(s, az, bz)};
    }

    // ---- a little you ----

    /** The skins of those who've placed quarries (looked up once each, when they're not on the server to ask). */
    private static final java.util.Map<java.util.UUID, net.minecraft.client.resources.PlayerSkin> SKINS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<java.util.UUID> ASKED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static net.minecraft.client.resources.PlayerSkin skinOf(QuarryBlockEntity q) {
        Minecraft mc = Minecraft.getInstance();
        java.util.UUID id = q.owner();
        if (id == null) return net.minecraft.client.resources.DefaultPlayerSkin.get(new java.util.UUID(q.getBlockPos().asLong(), 0x5ab1L));
        if (mc.getConnection() != null) {
            var info = mc.getConnection().getPlayerInfo(id);
            if (info != null) return info.getSkin();
        }
        var known = SKINS.get(id);
        if (known != null) return known;
        if (ASKED.add(id)) {
            net.minecraft.world.level.block.entity.SkullBlockEntity.fetchGameProfile(id).thenAccept(found -> found.ifPresent(profile ->
                    mc.getSkinManager().getOrLoad(profile).thenAccept(skin -> SKINS.put(id, skin))));
        }
        return net.minecraft.client.resources.DefaultPlayerSkin.get(id);
    }

    private void mini(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, BlockPos cur, float cx, float cz, float layer, float t) {
        Minecraft mc = Minecraft.getInstance();
        Level level = q.getLevel();
        BlockPos o = q.getBlockPos();
        List<long[]> mined = mined(q);
        // what it's dug: the block breaking (its bits flying) and tossed back over its shoulder, home to the quarry
        for (long[] e : mined) {
            float age = t - e[1];
            if (age < 0 || age > 26) continue;
            BlockPos p = BlockPos.of(e[0]);
            if (e.length > 3 && e[3] == 0 && age < 4) {
                e[3] = 1;
                level.addDestroyBlockEffect(p, Block.stateById((int) e[2]));
            }
            float k = age / 26.0F;
            float bx = p.getX() - o.getX() + 0.5F, by = p.getY() - o.getY(), bz = p.getZ() - o.getZ() + 0.5F;
            float[] at = arc(bx, by, bz, 0.5F, 1.0F, 0.5F, 2.0F + 0.15F * (float) Math.sqrt((bx - 0.5F) * (bx - 0.5F) + (bz - 0.5F) * (bz - 0.5F)), k);
            float size = 0.45F - 0.15F * k;
            drawBlock(q, pose, buffers, e, at[0] - bx, at[1] - by, at[2] - bz, size, size, age * 20.0F, age * 13.0F);
        }
        // where it stands: on the floor of the block it dug last, by the one it's digging
        float tx, ty, tz;
        if (!mined.isEmpty()) {
            BlockPos last = BlockPos.of(mined.get(mined.size() - 1)[0]);
            tx = last.getX() - o.getX() + 0.5F;
            ty = last.getY() - o.getY();
            tz = last.getZ() - o.getZ() + 0.5F;
        } else {
            tx = cx;
            ty = layer + 1.0F;
            tz = cz;
        }
        // the block it's on now: the next one there is (it faces it, cracks it)
        BlockPos next = q.clientNext();
        float nx = next == null ? cx : next.getX() - o.getX() + 0.5F, nz = next == null ? cz : next.getZ() - o.getZ() + 0.5F;
        if (mined.isEmpty() && next != null) {
            // (none dug yet: beside it, on its quarry's side)
            tx = nx;
            tz = nz - 1.0F;
            ty = next.getY() - o.getY() + 1.0F;
        }
        if (next != null && Math.abs(tx - nx) < 0.1F && Math.abs(tz - nz) < 0.1F) ty = next.getY() - o.getY() + 1.0F; // (it's right under: on top of it)
        float[] me = q.clientMini;
        if (me[3] == 0) {
            me[0] = tx;
            me[1] = ty;
            me[2] = tz;
            me[3] = 1;
            me[5] = t;
        }
        float ox = me[0], oz = me[2];
        // (eased there by the time gone, not by the frame: as quick at 30 frames a second as at 144)
        float dt = Mth.clamp(t - me[5], 0.0F, 5.0F);
        me[5] = t;
        float kxz = 1.0F - (float) Math.pow(0.55, dt), ky = 1.0F - (float) Math.pow(0.42, dt);
        me[0] = Mth.lerp(kxz, me[0], tx);
        me[1] = Mth.lerp(ky, me[1], ty);
        me[2] = Mth.lerp(kxz, me[2], tz);
        float moved = (float) Math.sqrt((me[0] - ox) * (me[0] - ox) + (me[2] - oz) * (me[2] - oz));
        float walk = Mth.clamp(moved / Math.max(0.05F, dt) * 3.0F, 0.0F, 1.0F);
        float fx = nx - me[0], fz = nz - me[2];
        if (fx * fx + fz * fz > 0.01F) me[4] = (float) Math.toDegrees(Math.atan2(fx, fz)); // (straight under it: as it was)
        float yaw = me[4];
        // its swing: raised slowly, brought down as the block breaks
        float interval = Math.max(3.0F, q.clientDigInterval);
        boolean posing = RenderTest.ON && !q.working(); // (the render test: a stopped one swings on, to be looked at)
        float ph = q.working() ? ((t - q.clientLastDig) / interval) % 1.0F : posing ? (t / 20.0F) % 1.0F : 0.0F;
        if (ph < 0) ph += 1.0F;
        float arm = !q.working() && !posing ? -0.2F : ph < 0.75F ? Mth.lerp(ph / 0.75F, -0.45F, -2.25F) : Mth.lerp((ph - 0.75F) / 0.25F, -2.25F, -0.45F);
        // the block it's digging: cracking as it goes
        if (q.working() && level != null && next != null) {
            BlockPos at = next;
            BlockState st = level.getBlockState(at);
            if (!st.isAir()) {
                int stage = Mth.clamp((int) (((t - q.clientLastDig) / interval) * 10), 0, 9);
                pose.pushPose();
                pose.translate(at.getX() - o.getX(), at.getY() - o.getY(), at.getZ() - o.getZ());
                VertexConsumer crack = new com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator(
                        buffers.getBuffer(net.minecraft.client.resources.model.ModelBakery.DESTROY_TYPES.get(stage)), pose.last(), 1.0F);
                mc.getBlockRenderer().renderBreakingTexture(st, at, level, pose, crack);
                pose.popPose();
            }
        }
        // the little one itself: in its owner's skin, a pickaxe in its hand
        var skin = skinOf(q);
        var model = skin.model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM ? slim : wide;
        for (var part : new net.minecraft.client.model.geom.ModelPart[] {model.head, model.hat, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg}) {
            part.xRot = part.yRot = part.zRot = 0.0F;
        }
        model.setAllVisible(true);
        model.young = false; // (a model's a baby till it's told otherwise: big head, half-size body and arms, the pickaxe left in the air)
        model.crouching = false;
        model.riding = false;
        float stride = Mth.sin(t * 0.6F) * 0.9F * walk;
        model.rightLeg.xRot = stride;
        model.leftLeg.xRot = -stride;
        model.leftArm.xRot = -stride * 0.8F;
        model.rightArm.xRot = walk > 0.5F ? stride * 0.8F : arm;
        model.rightArm.yRot = walk > 0.5F ? 0.0F : -0.15F;
        model.body.yRot = walk > 0.5F ? 0.0F : Mth.sin(Math.max(0.0F, ph - 0.75F) / 0.25F * Mth.PI) * 0.15F;
        model.head.xRot = 0.35F;
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
        float bob = Math.abs(Mth.sin(t * 0.6F)) * 0.04F * walk;
        int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, BlockPos.containing(o.getX() + me[0], o.getY() + me[1] + 0.3, o.getZ() + me[2]));
        float sc = 0.4F;
        pose.pushPose();
        pose.translate(me[0], me[1] + bob, me[2]);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F + yaw)); // (as a mob's turned: facing the block)
        pose.scale(sc, sc, sc);
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(skin.texture())), light, OverlayTexture.NO_OVERLAY);
        pose.pushPose();
        model.translateToHand(net.minecraft.world.entity.HumanoidArm.RIGHT, pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
        pose.mulPose(Axis.YP.rotationDegrees(180.0F));
        pose.translate(1.0F / 16.0F, 0.125F, -0.625F);
        mc.getItemRenderer().renderStatic(q.pick(), net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, light, OverlayTexture.NO_OVERLAY, pose,
                buffers, level, 0);
        pose.popPose();
        pose.popPose();
    }

    // ---- the crystal resonator ----

    private void crystal(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, Vec3 eye, float x0, float z0, float x1, float z1, float top,
                         float cx, float cz, float layer, float t) {
        List<long[]> mined = mined(q);
        BlockPos o = q.getBlockPos();
        float hx = (x0 + x1) / 2.0F, hz = (z0 + z1) / 2.0F;
        float hy = top + 4.0F + Math.min(6.0F, Math.max(x1 - x0, z1 - z0) / 12.0F) + Mth.sin(t * 0.05F) * 0.15F;
        // what it takes: shaking loose, then shattering into shards that fly up into the crystal
        int arriving = 0;
        for (long[] e : mined) {
            float age = t - e[1];
            if (age < 0 || age > 44) continue;
            BlockPos p = BlockPos.of(e[0]);
            float bx = p.getX() - o.getX() + 0.5F, by = p.getY() - o.getY() + 0.5F, bz = p.getZ() - o.getZ() + 0.5F;
            if (age < 7) {
                float j = 0.05F * age / 7.0F;
                drawBlock(q, pose, buffers, e, (rnd(e[0], (int) (t * 3)) - 0.5F) * j, (rnd(e[0], (int) (t * 3) + 5) - 0.5F) * j,
                        (rnd(e[0], (int) (t * 3) + 9) - 0.5F) * j, 1.0F, 1.0F, 0.0F, 0.0F);
                continue;
            }
            float k = (age - 7) / 37.0F;
            if (k > 0.92F) arriving++;
            for (int i = 0; i < 9; i++) {
                float kk = Mth.clamp(k * (1.0F + rnd(e[0], i) * 0.35F) - rnd(e[0], i + 20) * 0.15F, 0.0F, 1.0F);
                float ease = kk * kk * (3 - 2 * kk);
                float ox = (rnd(e[0], i + 30) - 0.5F) * 0.7F, oy = (rnd(e[0], i + 40) - 0.5F) * 0.7F, oz = (rnd(e[0], i + 50) - 0.5F) * 0.7F;
                // (out first - burst apart - then curving up and in)
                float burst = Mth.sin(Math.min(1.0F, kk * 3.0F) * Mth.HALF_PI) * (1.0F - ease);
                float x = Mth.lerp(ease, bx + ox, hx) + ox * burst * 1.6F, y = Mth.lerp(ease * ease, by + oy, hy) + burst * 0.8F,
                        z = Mth.lerp(ease, bz + oz, hz) + oz * burst * 1.6F;
                float size = 0.3F * (1.0F - ease * 0.85F);
                drawBlock(q, pose, buffers, e, x - bx, y - by + 0.5F - size / 2, z - bz, size, size, age * 23.0F + i * 40, age * 17.0F + i * 25);
            }
        }
        // the crystal: a tall six-sided shard of amethyst, turning, glowing from inside; three small ones round it
        VertexConsumer glass = buffers.getBuffer(RenderType.entityTranslucentEmissive(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite am = sprite("block/amethyst_block");
        float spin = t * 0.8F;
        shard(pose, glass, am, hx, hy, hz, 0.55F, 1.4F, 1.0F, spin, 0xFFD0A8FF);
        for (int i = 0; i < 3; i++) {
            float a = t * 0.03F + i * Mth.TWO_PI / 3;
            shard(pose, glass, am, hx + Mth.cos(a) * 1.5F, hy + Mth.sin(t * 0.07F + i) * 0.3F, hz + Mth.sin(a) * 1.5F, 0.16F, 0.4F, 0.3F, -spin * 2 + i * 60,
                    0xFFE0C8FF);
        }
        VertexConsumer glow = buffers.getBuffer(Types.GLOW);
        Matrix4f m = pose.last().pose();
        float[] violet = {0.7F, 0.45F, 1.0F}, pale = {0.95F, 0.85F, 1.0F};
        float flash = Math.min(1.0F, arriving * 0.35F);
        float hum = 0.75F + 0.25F * Mth.sin(t * 0.25F) + flash;
        blob(glow, m, eye, hx, hy + 0.1F, hz, 4.5F * hum, violet, 0.55F);
        blob(glow, m, eye, hx, hy + 0.1F, hz, 1.6F * hum, pale, 0.8F);
        if (q.working()) {
            // its hum: rings of sound pulsing down from it onto where it's working, widening as they fall
            for (int i = 0; i < 4; i++) {
                float ph = (t * 0.03F + i / 4.0F) % 1.0F;
                float x = Mth.lerp(ph, hx, cx), y = Mth.lerp(ph, hy - 1.0F, layer + 1.05F), z = Mth.lerp(ph, hz, cz);
                float rad = Mth.lerp(ph, 0.7F, 2.6F);
                float a = Mth.sin(ph * Mth.PI) * 0.9F;
                quadUnit(glow, m, x - rad, y, z - rad, x + rad, z + rad, RING, violet, a);
            }
            // and a thread of light down to it
            beam(glow, m, eye, hx, hy - 1.0F, hz, cx, layer + 0.6F, cz, 0.05F, BEAM, violet, 0.55F);
            blob(glow, m, eye, cx, layer + 0.6F, cz, 1.4F, violet, 0.7F);
        }
        // the shards' trails, glowing
        for (long[] e : mined) {
            float age = t - e[1];
            if (age < 7 || age > 44) continue;
            float k = (age - 7) / 37.0F;
            BlockPos p = BlockPos.of(e[0]);
            float bx = p.getX() - o.getX() + 0.5F, by = p.getY() - o.getY() + 0.5F, bz = p.getZ() - o.getZ() + 0.5F;
            for (int i = 0; i < 9; i += 2) {
                float kk = Mth.clamp(k * (1.0F + rnd(e[0], i) * 0.35F) - rnd(e[0], i + 20) * 0.15F, 0.0F, 1.0F);
                float ease = kk * kk * (3 - 2 * kk);
                float ox = (rnd(e[0], i + 30) - 0.5F) * 0.7F, oy = (rnd(e[0], i + 40) - 0.5F) * 0.7F, oz = (rnd(e[0], i + 50) - 0.5F) * 0.7F;
                float burst = Mth.sin(Math.min(1.0F, kk * 3.0F) * Mth.HALF_PI) * (1.0F - ease);
                float x = Mth.lerp(ease, bx + ox, hx) + ox * burst * 1.6F, y = Mth.lerp(ease * ease, by + oy, hy) + burst * 0.8F,
                        z = Mth.lerp(ease, bz + oz, hz) + oz * burst * 1.6F;
                blob(glow, m, eye, x, y, z, 0.5F * (1.0F - ease * 0.6F), violet, 0.8F);
            }
        }
    }

    /** A six-sided crystal shard (a bipyramid) at x, y, z: this wide, this tall up and down from its middle, turned, tinted (ARGB). */
    private static void shard(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float x, float y, float z, float w, float up, float down, float turn,
                              int argb) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        PoseStack.Pose p = pose.last();
        int a = argb >>> 24, r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1(), um = (u0 + u1) / 2;
        for (int i = 0; i < 6; i++) {
            float a0 = i * Mth.TWO_PI / 6, a1 = (i + 1) * Mth.TWO_PI / 6;
            float ax = Mth.cos(a0) * w, az = Mth.sin(a0) * w, bx = Mth.cos(a1) * w, bz = Mth.sin(a1) * w;
            for (int half = 0; half < 2; half++) {
                float tip = half == 0 ? up : -down;
                Vector3f n = S_N.set(bx - ax, 0, bz - az).cross(S_T.set(-ax, tip, -az)).normalize();
                if (half == 1) n.negate();
                int shade = 200 + (int) (55 * Math.max(0.0F, n.y * (half == 0 ? 1 : 0.5F) + 0.3F));
                int rr = r * shade / 255, gg = g * shade / 255, bb = b * shade / 255;
                // (a triangle: its tip given twice)
                float px0 = half == 0 ? ax : bx, pz0 = half == 0 ? az : bz, px1 = half == 0 ? bx : ax, pz1 = half == 0 ? bz : az;
                shardVertex(vc, p, px0, 0, pz0, u0, v1, rr, gg, bb, a, n);
                shardVertex(vc, p, px1, 0, pz1, u1, v1, rr, gg, bb, a, n);
                shardVertex(vc, p, 0, tip, 0, um, v0, rr, gg, bb, a, n);
                shardVertex(vc, p, 0, tip, 0, um, v0, rr, gg, bb, a, n);
            }
        }
        pose.popPose();
    }

    private void scanner(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, VertexConsumer glow, Vec3 eye, float x0, float z0, float x1, float z1,
                         float top, float layer, float t, int light) {
        VertexConsumer solid = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite dark = sprite("block/polished_deepslate"), lamp = sprite("block/sea_lantern");
        Matrix4f m = pose.last().pose();
        float[] c = {0.3F, 1.0F, 0.65F};
        // its pylons, at the corners
        for (float[] p : new float[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
            box(pose, solid, dark, p[0] - 0.25F, top - 1.0F, p[1] - 0.25F, p[0] + 0.25F, top + 1.4F, p[1] + 0.25F, light, 1.0F);
            box(pose, solid, lamp, p[0] - 0.18F, top + 1.4F, p[1] - 0.18F, p[0] + 0.18F, top + 1.75F, p[1] + 0.18F, LightTexture.FULL_BRIGHT, 1.0F);
        }
        glow = buffers.getBuffer(Types.GLOW);
        for (float[] p : new float[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
            pixel(glow, m, eye, p[0], top + 1.58F, p[1], 0.7F, c, 0.8F);
        }
        // what it digs: scanned away - the block thinning out into a glowing wire cube, its bits beamed up to the nearest
        // pylon
        List<long[]> mined = mined(q);
        float now = t;
        for (long[] e : mined) {
            float age = now - e[1];
            if (age < 0 || age > 10) continue;
            float k = age / 10.0F;
            drawBlock(q, pose, buffers, e, 0.0F, 0.0F, 0.0F, 1.0F - k, 1.0F - k, 0.0F, 0.0F);
        }
        glow = buffers.getBuffer(Types.GLOW);
        for (long[] e : mined) {
            float age = now - e[1];
            if (age < 0 || age > 26) continue;
            float k = age / 26.0F, fade = 1.0F - k;
            BlockPos p = BlockPos.of(e[0]);
            float bx = p.getX() - q.getBlockPos().getX(), by = p.getY() - q.getBlockPos().getY(), bz = p.getZ() - q.getBlockPos().getZ();
            wireCube(glow, m, eye, bx, by, bz, c, fade * 0.9F);
            // (its bits, beamed up to the nearest pylon's lamp)
            float px = bx + 0.5F < (x0 + x1) / 2 ? x0 : x1, pz = bz + 0.5F < (z0 + z1) / 2 ? z0 : z1, py = top + 1.58F;
            for (int i = 0; i < 4; i++) {
                float kk = Mth.clamp(k * 1.6F - i * 0.12F, 0.0F, 1.0F);
                if (kk <= 0 || kk >= 1) continue;
                float sx = bx + 0.2F + rnd(e[0], i) * 0.6F, sy = by + 0.2F + rnd(e[0], i + 9) * 0.6F, sz = bz + 0.2F + rnd(e[0], i + 17) * 0.6F;
                pixel(glow, m, eye, Mth.lerp(kk, sx, px), Mth.lerp(kk * kk, sy, py), Mth.lerp(kk, sz, pz), 0.14F, c, 1.0F - kk * 0.5F);
            }
        }
        if (!q.working()) return;
        // the scan plane, sweeping down through the layer being dug
        float sweep = 1.0F - ((t * 0.04F) % 1.0F);
        float y = layer + sweep;
        quadFlat(glow, m, x0, y, z0, x1, y, z1, PLANE, c, 1.0F);
    }

    /** A block's colour, for its glow: its map colour (an ore: its gem's). */
    private static int colour(BlockState s, Level level, BlockPos p) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (id.contains("diamond")) return 0x5AE8F0;
        if (id.contains("emerald")) return 0x40F070;
        if (id.contains("redstone")) return 0xFF3030;
        if (id.contains("lapis")) return 0x3060FF;
        if (id.contains("gold")) return 0xFFD040;
        if (id.contains("copper")) return 0xF08040;
        if (id.contains("iron")) return 0xE0B090;
        if (id.contains("coal")) return 0x707070;
        if (id.contains("quartz")) return 0xF0E8E0;
        int c = s.getMapColor(level, p).col;
        return c == 0 ? 0xC0C0C0 : c;
    }

    // ---- drawing ----

    private static void shardVertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, int r, int g, int b, int a, Vector3f n) {
        vc.addVertex(p, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, n.x, n.y, n.z);
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.parse(name));
    }

    private static float[] at(Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformPosition(x, y, z, new Vector3f());
        return new float[] {v.x, v.y, v.z};
    }

    private static float rnd(long seed, int i) {
        long h = (seed + i * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 31;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    static void v(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float w, float[] c, float a, int mode) {
        vc.addVertex(m, x, y, z).setColor(c[0], c[1], c[2], Math.min(1.0F, a)).setUv(u, w).setUv1(mode, 0).setUv2(240, 240).setNormal(0, 1, 0);
    }

    /** A beam (a ribbon turned to the eye) from a to b, this wide. */
    private static void beam(VertexConsumer vc, Matrix4f m, Vec3 eye, float ax, float ay, float az, float bx, float by, float bz, float w, int mode, float[] c, float a) {
        Vector3f dir = S_DIR.set(bx - ax, by - ay, bz - az);
        float len = dir.length();
        if (len < 1e-4) return;
        Vector3f mid = S_MID.set((ax + bx) / 2 - (float) eye.x, (ay + by) / 2 - (float) eye.y, (az + bz) / 2 - (float) eye.z);
        Vector3f side = dir.cross(mid, S_SIDE);
        if (side.lengthSquared() < 1e-8) side.set(1, 0, 0);
        side.normalize(w);
        v(vc, m, ax - side.x, ay - side.y, az - side.z, -1, 0, c, a, mode);
        v(vc, m, ax + side.x, ay + side.y, az + side.z, 1, 0, c, a, mode);
        v(vc, m, bx + side.x, by + side.y, bz + side.z, 1, len, c, a, mode);
        v(vc, m, bx - side.x, by - side.y, bz - side.z, -1, len, c, a, mode);
    }

    /** A rectangle's four sides as beams, at height y. */
    private static void rect(VertexConsumer vc, Matrix4f m, Vec3 eye, float x0, float z0, float x1, float z1, float y, int mode, float[] c, float a, float w) {
        beam(vc, m, eye, x0, y, z0, x1, y, z0, w, mode, c, a);
        beam(vc, m, eye, x1, y, z0, x1, y, z1, w, mode, c, a);
        beam(vc, m, eye, x1, y, z1, x0, y, z1, w, mode, c, a);
        beam(vc, m, eye, x0, y, z1, x0, y, z0, w, mode, c, a);
    }

    /** A soft round glow turned to the eye (this wide). */
    private static void blob(VertexConsumer vc, Matrix4f m, Vec3 eye, float x, float y, float z, float s, float[] c, float a) {
        Vector3f to = S_TO.set((float) eye.x - x, (float) eye.y - y, (float) eye.z - z).normalize();
        Vector3f right = S_RIGHT.set(0, 1, 0).cross(to);
        if (right.lengthSquared() < 1e-6) right.set(1, 0, 0);
        right.normalize(s / 2);
        Vector3f up = to.cross(right, S_UP).normalize(s / 2);
        v(vc, m, x - right.x - up.x, y - right.y - up.y, z - right.z - up.z, 0, 0, c, a, BLOB);
        v(vc, m, x + right.x - up.x, y + right.y - up.y, z + right.z - up.z, 1, 0, c, a, BLOB);
        v(vc, m, x + right.x + up.x, y + right.y + up.y, z + right.z + up.z, 1, 1, c, a, BLOB);
        v(vc, m, x - right.x + up.x, y - right.y + up.y, z - right.z + up.z, 0, 1, c, a, BLOB);
    }

    /** A glowing square turned to the eye. */
    private static void pixel(VertexConsumer vc, Matrix4f m, Vec3 eye, float x, float y, float z, float s, float[] c, float a) {
        Vector3f to = S_TO.set((float) eye.x - x, (float) eye.y - y, (float) eye.z - z).normalize();
        Vector3f right = S_RIGHT.set(0, 1, 0).cross(to);
        if (right.lengthSquared() < 1e-6) right.set(1, 0, 0);
        right.normalize(s / 2);
        Vector3f up = to.cross(right, S_UP).normalize(s / 2);
        v(vc, m, x - right.x - up.x, y - right.y - up.y, z - right.z - up.z, 0, 0, c, a, PIXEL);
        v(vc, m, x + right.x - up.x, y + right.y - up.y, z + right.z - up.z, 1, 0, c, a, PIXEL);
        v(vc, m, x + right.x + up.x, y + right.y + up.y, z + right.z + up.z, 1, 1, c, a, PIXEL);
        v(vc, m, x - right.x + up.x, y - right.y + up.y, z - right.z + up.z, 0, 1, c, a, PIXEL);
    }

    /** A flat square, its uv 0 .. 1 corner to corner. */
    private static void quadUnit(VertexConsumer vc, Matrix4f m, float x0, float y, float z0, float x1, float z1, int mode, float[] c, float a) {
        v(vc, m, x0, y, z0, 0, 0, c, a, mode);
        v(vc, m, x1, y, z0, 1, 0, c, a, mode);
        v(vc, m, x1, y, z1, 1, 1, c, a, mode);
        v(vc, m, x0, y, z1, 0, 1, c, a, mode);
    }

    private static void quadFlat(VertexConsumer vc, Matrix4f m, float x0, float y, float z0, float x1, float y1, float z1, int mode, float[] c, float a) {
        v(vc, m, x0, y, z0, x0, z0, c, a, mode);
        v(vc, m, x1, y, z0, x1, z0, c, a, mode);
        v(vc, m, x1, y, z1, x1, z1, c, a, mode);
        v(vc, m, x0, y, z1, x0, z1, c, a, mode);
    }

    /** A box's six faces (uv 0 .. 1 on each), glowing. */
    private static void cube(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float[] c, float a) {
        float[][][] f = {
                {{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}}, {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}},
                {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}}, {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}},
                {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}}, {{x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}}};
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (float[][] face : f) {
            for (int i = 0; i < 4; i++) v(vc, m, face[i][0], face[i][1], face[i][2], uv[i][0], uv[i][1], c, a, XRAY);
        }
    }

    /** A solid box from the block atlas sprite (tiled a block a time along long sides). */
    public static final net.minecraft.client.resources.model.ModelResourceLocation LASER_HEAD = laserModel("laser_head"),
            LASER_HEAD_GLOW = laserModel("laser_head_glow"), LASER_TROLLEY = laserModel("laser_trolley"), LASER_TRUCK = laserModel("laser_truck"),
            LASER_LAMP_ON = laserModel("laser_lamp_on"), LASER_LAMP_OFF = laserModel("laser_lamp_off"), LASER_FOOT = laserModel("laser_foot"),
            LASER_CAP = laserModel("laser_cap"), LASER_GIRDER = laserModel("laser_girder");
    public static final net.minecraft.client.resources.model.ModelResourceLocation[] MODELS = {LASER_HEAD, LASER_HEAD_GLOW, LASER_TROLLEY, LASER_TRUCK,
            LASER_LAMP_ON, LASER_LAMP_OFF, LASER_FOOT, LASER_CAP, LASER_GIRDER};

    private static net.minecraft.client.resources.model.ModelResourceLocation laserModel(String name) {
        return net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "block/quarry/" + name));
    }

    /** One of its modelled parts, its corner at x y z. */
    private static void part(net.minecraft.client.resources.model.ModelResourceLocation name, PoseStack pose, MultiBufferSource buffers, float x, float y,
                             float z, int light) {
        pose.pushPose();
        pose.translate(x, y, z);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(),
                buffers.getBuffer(net.minecraft.client.renderer.Sheets.cutoutBlockSheet()), null,
                Minecraft.getInstance().getModelManager().getModel(name), 1.0F, 1.0F, 1.0F, light, OverlayTexture.NO_OVERLAY,
                net.neoforged.neoforge.client.model.data.ModelData.EMPTY, RenderType.cutout());
        pose.popPose();
    }

    /** A girder along an axis (0 x, 1 y, 2 z), its lattice repeating a block at a time. */
    private static void girder(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int axis,
                               int light) {
        float from = axis == 0 ? x0 : axis == 1 ? y0 : z0, to = axis == 0 ? x1 : axis == 1 ? y1 : z1;
        int n = Math.max(1, Math.round(to - from));
        for (int i = 0; i < n; i++) {
            float a = from + (to - from) * i / n, b = from + (to - from) * (i + 1) / n;
            if (axis == 0) box(pose, vc, s, a, y0, z0, b, y1, z1, light, 1.0F);
            else if (axis == 1) boxUp(pose, vc, s, x0, a, z0, x1, b, z1, light);
            else boxZ(pose, vc, s, x0, y0, a, x1, y1, b, light);
        }
    }

    /** A box whose side faces have their texture turned to run up it. */
    private static void boxUp(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        PoseStack.Pose p = pose.last();
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        // (u runs up: the lattice stands upright)
        face(p, vc, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, u0, v0, u1, v1, 0, 0, 1, light, 0.8F);
        face(p, vc, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, u0, v0, u1, v1, 0, 0, -1, light, 0.8F);
        face(p, vc, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, u0, v0, u1, v1, 1, 0, 0, light, 0.65F);
        face(p, vc, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, u0, v0, u1, v1, -1, 0, 0, light, 0.65F);
    }

    /** A box along z whose texture runs along it on every face. */
    private static void boxZ(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        PoseStack.Pose p = pose.last();
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        face(p, vc, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, u0, v0, u1, v1, 0, 1, 0, light, 1.0F);
        face(p, vc, x1, y0, z0, x1, y0, z1, x0, y0, z1, x0, y0, z0, u0, v0, u1, v1, 0, -1, 0, light, 0.55F);
        face(p, vc, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, u0, v0, u1, v1, 1, 0, 0, light, 0.65F);
        face(p, vc, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1, u0, v0, u1, v1, -1, 0, 0, light, 0.65F);
    }

    private static void box(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int light, float c) {
        PoseStack.Pose p = pose.last();
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        face(p, vc, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, 0, 1, 0, light, c);
        face(p, vc, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u0, v0, u1, v1, 0, -1, 0, light, c * 0.55F);
        face(p, vc, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0, 0, 1, light, c * 0.8F);
        face(p, vc, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, u0, v0, u1, v1, 0, 0, -1, light, c * 0.8F);
        face(p, vc, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, u0, v0, u1, v1, 1, 0, 0, light, c * 0.65F);
        face(p, vc, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, u0, v0, u1, v1, -1, 0, 0, light, c * 0.65F);
    }

    private static void face(PoseStack.Pose p, VertexConsumer vc, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz, float u0, float v0, float u1, float v1, float nx, float ny, float nz, int light, float c) {
        vc.addVertex(p, ax, ay, az).setColor(c, c, c, 1.0F).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, bx, by, bz).setColor(c, c, c, 1.0F).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, cx, cy, cz).setColor(c, c, c, 1.0F).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, dx, dy, dz).setColor(c, c, c, 1.0F).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
