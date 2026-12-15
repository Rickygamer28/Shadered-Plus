package com.example.skyblocks.client;

import com.example.skyblocks.BigDoorBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * The big doors (BigDoorBlock), drawn from their bottom middle block, in their own frame of reference: x across (-1.5 ..
 * 1.5, your right as you look at its front), y up (0 .. 3), z out of its front.
 *
 * The blast door: a heavy frame round two halves split corner to corner (bottom left to top right), sliding apart along
 * that line into the frame as it opens - cut off where they go into it - hazard stripes along their meeting edges,
 * warning lamps flashing while it moves, steam where they part. The iris door: a round shutter in a square plate
 * (shaders/core/door_fx mode 7 does its blades).
 */
public class BigDoorRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {

    public BigDoorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(2.0, 0.0, 2.0).expandTowards(0.0, 3.0, 0.0);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || ShaderDoorRenderer.shader == null || !(state.getBlock() instanceof BigDoorBlock block)) {
            return;
        }
        boolean open = state.getValue(BigDoorBlock.OPEN);
        long now = System.nanoTime();
        float target = open ? 1.0F : 0.0F;
        // (clientA: how far open it's drawn; clientB below 0: not drawn yet; clientTick: the last frame)
        if (be.clientB == 0.0F) {
            be.clientA = target;
            be.clientB = 1.0F;
        } else {
            float dt = Mth.clamp((now - be.clientTick) / 1.0e9F, 0.0F, 0.1F);
            float speed = block.kind() == BigDoorBlock.Kind.BLAST ? 0.55F : 0.9F;
            be.clientA = be.clientA < target ? Math.min(target, be.clientA + dt * speed) : Math.max(target, be.clientA - dt * speed);
        }
        be.clientTick = now;
        float a = be.clientA;
        boolean moving = a > 0.001F && a < 0.999F;
        float ease = a * a * (3.0F - 2.0F * a);
        BlockPos pos = be.getBlockPos();
        Direction front = state.getValue(BigDoorBlock.FACING);
        float lit0 = ShaderDoorRenderer.lit(level, pos.above()), lit1 = ShaderDoorRenderer.lit(level, pos.above(2));
        int seed = (int) Math.floorMod(pos.asLong() * 31L, 1000L);
        pose.pushPose();
        pose.translate(0.5F, 0.0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        ShaderDoorRenderer.Ctx c = new ShaderDoorRenderer.Ctx(pose, buffers, lit0, lit1, seed, Math.round(a * 1000), 0, light);
        if (block.kind() == BigDoorBlock.Kind.IRIS) {
            iris(c, a, moving);
            Direction right = front.getCounterClockWise();
            if (!level.getBlockState(pos.relative(right, -2).above()).isAir() && !level.getBlockState(pos.relative(right, 2).above()).isAir()) {
                // (set in a wall: a soft glow fills the corners round its ring)
                VertexConsumer vc = buffers.getBuffer(ShaderDoorRenderer.Types.CLEAR);
                PoseStack.Pose m = pose.last();
                float[][] k = {{-1.5F, 0.0F}, {1.5F, 0.0F}, {1.5F, 3.0F}, {-1.5F, 3.0F}};
                for (float[] q : k) {
                    ShaderDoorRenderer.fx(vc, m, q[0], q[1], 0.0F, q[0] + 1.5F, q[1], c.lit(q[1]), 0.9F, 0.58F, 1.0F, ShaderDoorRenderer.RING_HAZE, seed, c.open(), c.since(), 0, 0, 1);
                }
            }
        } else {
            blast(c, ease, moving, level.getGameTime() + partialTick);
            if (moving && level.random.nextInt(3) == 0) {
                // (steam where the halves part)
                float k = level.random.nextFloat() * 2.0F - 1.0F;
                Direction right = front.getCounterClockWise();
                double x = pos.getX() + 0.5 + right.getStepX() * k * 1.2 + front.getStepX() * 0.3, y = pos.getY() + 1.5 + k * 1.2;
                double z = pos.getZ() + 0.5 + right.getStepZ() * k * 1.2 + front.getStepZ() * 0.3;
                level.addParticle(ParticleTypes.CLOUD, x, y, z, front.getStepX() * 0.03, 0.02, front.getStepZ() * 0.03);
            }
        }
        pose.popPose();
    }

    // ---- the iris door ----

    private static void iris(ShaderDoorRenderer.Ctx c, float a, boolean moving) {
        VertexConsumer vc = c.buffers().getBuffer(ShaderDoorRenderer.Types.SOLID);
        PoseStack.Pose m = c.pose().last();
        float h = 0.12F;
        float g = moving ? 1.0F : 0.0F;
        for (float z : new float[] {h, -h}) {
            boolean back = z < 0;
            put(vc, m, -1.5F, 0.0F, z, back ? 1.5F : -1.5F, -1.5F, c.lit(0), g, ShaderDoorRenderer.IRIS, c, z);
            put(vc, m, 1.5F, 0.0F, z, back ? -1.5F : 1.5F, -1.5F, c.lit(0), g, ShaderDoorRenderer.IRIS, c, z);
            put(vc, m, 1.5F, 3.0F, z, back ? -1.5F : 1.5F, 1.5F, c.lit(2), g, ShaderDoorRenderer.IRIS, c, z);
            put(vc, m, -1.5F, 3.0F, z, back ? 1.5F : -1.5F, 1.5F, c.lit(2), g, ShaderDoorRenderer.IRIS, c, z);
        }
    }

    private static void put(VertexConsumer vc, PoseStack.Pose m, float x, float y, float z, float u, float v, float lit, float g, int mode, ShaderDoorRenderer.Ctx c,
                            float face) {
        put(vc, m, x, y, z, u, v, lit, g, 0.0F, mode, c, face);
    }

    private static void put(VertexConsumer vc, PoseStack.Pose m, float x, float y, float z, float u, float v, float lit, float g, float b, int mode,
                            ShaderDoorRenderer.Ctx c, float face) {
        vc.addVertex(m, x, y, z).setColor(lit, g, b, 1.0F).setUv(u, v).setUv1(mode, c.seed()).setUv2(c.open(), c.since()).setNormal(m, 0.0F, 0.0F, face >= 0 ? 1.0F : -1.0F);
    }

    // ---- the blast door ----

    private static void blast(ShaderDoorRenderer.Ctx c, float ease, boolean moving, float t) {
        // the two halves: split along the line from its bottom left to its top right, sliding apart along it
        float slide = ease * 2.2F; // (3 / sqrt 2 and a little: all the way out of its 3x3)
        float in0 = -1.5F, in1 = 1.5F, b0 = 0.0F, b1 = 3.0F;
        // (in door coordinates: x from its left 0 .. 3, y 0 .. 3; the split is y = x)
        float[][] upperLeft = {{0, 0}, {3, 3}, {0, 3}};
        float[][] lowerRight = {{0, 0}, {3, 0}, {3, 3}};
        half(c, upperLeft, -slide * 0.7071F, slide * 0.7071F, 0.0F, in0, in1, b0, b1);
        half(c, lowerRight, slide * 0.7071F, -slide * 0.7071F, 1.0F, in0, in1, b0, b1);
    }

    /** One half: its triangle moved (dx, dy), cut to its 3 by 3 (what's slid out of that burnt away), faces, and the edges it has. */
    private static void half(ShaderDoorRenderer.Ctx c, float[][] tri, float dx, float dy, float which, float in0, float in1, float b0, float b1) {
        List<float[]> poly = new ArrayList<>();
        for (float[] p : tri) {
            poly.add(new float[] {p[0] - 1.5F + dx, p[1] + dy, p[0], p[1]}); // (where it is; where on the half - for its look)
        }
        poly = clip(poly, 0, in0, true);
        poly = clip(poly, 0, in1, false);
        poly = clip(poly, 1, b0, true);
        poly = clip(poly, 1, b1, false);
        if (poly.size() < 3) {
            return;
        }
        VertexConsumer vc = c.buffers().getBuffer(ShaderDoorRenderer.Types.SOLID);
        PoseStack.Pose m = c.pose().last();
        float h = 0.18F;
        // faces: a fan of quads (the last corner doubled when a triangle's left)
        for (float z : new float[] {h, -h}) {
            for (int i = 1; i + 1 < poly.size(); i += 2) {
                float[] p0 = poly.get(0), p1 = poly.get(i), p2 = poly.get(i + 1), p3 = poly.get(Math.min(i + 2, poly.size() - 1));
                float[][] q = z > 0 ? new float[][] {p0, p1, p2, p3} : new float[][] {p3, p2, p1, p0};
                for (float[] p : q) {
                    float edge = Math.min(Math.min(p[0] - in0, in1 - p[0]), Math.min(p[1] - b0, b1 - p[1]));
                    put(vc, m, p[0], p[1], z, p[2], p[3], c.lit(p[1]), which, Math.max(edge, 0.0F) / 3.0F, ShaderDoorRenderer.BLAST, c, z);
                }
            }
        }
        // its sides (all round what's left of it)
        for (int i = 0; i < poly.size(); i++) {
            float[] p = poly.get(i), q = poly.get((i + 1) % poly.size());
            float len = (float) Math.hypot(q[0] - p[0], q[1] - p[1]);
            if (len < 1.0e-4F || dx != 0.0F && onCut(p, q, in0, in1, b0, b1)) {
                continue; // (where it's burnt away: no side)
            }
            float nx = (q[1] - p[1]) / len, ny = -(q[0] - p[0]) / len; // (out of it: its corners go round anticlockwise)
            ShaderDoorRenderer.fx(vc, m, p[0], p[1], -h, 0, 0, c.lit(p[1]), ShaderDoorRenderer.STEEL, 0, 1, ShaderDoorRenderer.FRAME, c.seed(), c.open(), 0, nx, ny, 0);
            ShaderDoorRenderer.fx(vc, m, q[0], q[1], -h, len, 0, c.lit(q[1]), ShaderDoorRenderer.STEEL, 0, 1, ShaderDoorRenderer.FRAME, c.seed(), c.open(), 0, nx, ny, 0);
            ShaderDoorRenderer.fx(vc, m, q[0], q[1], h, len, 0.36F, c.lit(q[1]), ShaderDoorRenderer.STEEL, 0, 1, ShaderDoorRenderer.FRAME, c.seed(), c.open(), 0, nx, ny, 0);
            ShaderDoorRenderer.fx(vc, m, p[0], p[1], h, 0, 0.36F, c.lit(p[1]), ShaderDoorRenderer.STEEL, 0, 1, ShaderDoorRenderer.FRAME, c.seed(), c.open(), 0, nx, ny, 0);
        }
    }

    private static boolean onCut(float[] p, float[] q, float in0, float in1, float b0, float b1) {
        float e = 1.0e-3F;
        return Math.abs(p[0] - in0) < e && Math.abs(q[0] - in0) < e || Math.abs(p[0] - in1) < e && Math.abs(q[0] - in1) < e
                || Math.abs(p[1] - b0) < e && Math.abs(q[1] - b0) < e || Math.abs(p[1] - b1) < e && Math.abs(q[1] - b1) < e;
    }

    /** Sutherland-Hodgman: a polygon (x, y, u, v) cut by a line along one axis, keeping the side above (keepAbove) or below the limit. */
    private static List<float[]> clip(List<float[]> in, int axis, float limit, boolean keepAbove) {
        List<float[]> out = new ArrayList<>();
        int n = in.size();
        for (int i = 0; i < n; i++) {
            float[] p = in.get(i), q = in.get((i + 1) % n);
            boolean pin = keepAbove ? p[axis] >= limit : p[axis] <= limit;
            boolean qin = keepAbove ? q[axis] >= limit : q[axis] <= limit;
            if (pin) {
                out.add(p);
            }
            if (pin != qin) {
                float k = (limit - p[axis]) / (q[axis] - p[axis]);
                out.add(new float[] {Mth.lerp(k, p[0], q[0]), Mth.lerp(k, p[1], q[1]), Mth.lerp(k, p[2], q[2]), Mth.lerp(k, p[3], q[3])});
            }
        }
        return out;
    }
}
