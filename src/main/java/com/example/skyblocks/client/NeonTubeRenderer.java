package com.example.skyblocks.client;

import com.example.skyblocks.NeonTubeBlock;
import com.example.skyblocks.NeonTubeBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Neon tubes: on each side of the space that has one, a glowing tube 1.5 pixels off the surface, from the middle of the
 * side out to each edge it joins at - straight on to the next tube on the same surface, into the corner where it meets
 * another side's tube in the same space, or over the edge to a tube on the next surface round. On its own: straight
 * across the way it was laid.
 */
public class NeonTubeRenderer implements BlockEntityRenderer<NeonTubeBlockEntity> {
    private static final float OFF = 1.5F / 16, CORE = 0.9F / 16, GLOW = 1.6F / 16;

    public NeonTubeRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(NeonTubeBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.25))) return; // (hidden behind walls - all of it, light and all: nothing to see)
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || !(state.getBlock() instanceof NeonTubeBlock)) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        int rgb = neon(state.getValue(NeonTubeBlock.COLOR).getTextureDiffuseColor());
        litNow = lit(be, pos, level);
        Matrix4f m = poseStack.last().pose();
        VertexConsumer glow = buffers.getBuffer(RenderType.debugQuads());
        // how many tubes each side's joins on its own surface (and over its edges): corners only join two that would
        // otherwise end there - an L where a tube turns from the floor up a wall, not rungs between two running alongside
        int[] runs = RUNS; // (which ways each one runs, as bits - kept, cleared each time)
        java.util.Arrays.fill(runs, 0);
        for (Direction face : Direction.values()) {
            if (!NeonTubeBlock.has(state, face)) continue;
            for (Direction d : Direction.values()) {
                if (d.getAxis() == face.getAxis()) continue;
                if (NeonTubeBlock.has(level.getBlockState(pos.relative(d)), face)
                        || NeonTubeBlock.has(level.getBlockState(pos.relative(d).relative(face)), d.getOpposite())) {
                    runs[face.ordinal()] |= 1 << d.ordinal();
                }
            }
        }
        for (Direction face : Direction.values()) {
            if (!NeonTubeBlock.has(state, face)) continue;
            // the tube's line on this side: the middle of the side, OFF out from the surface
            Vector3f c = MIDDLE.set(0.5F, 0.5F, 0.5F).add(face.getStepX() * (0.5F - OFF), face.getStepY() * (0.5F - OFF), face.getStepZ() * (0.5F - OFF));
            int joined = 0;
            for (Direction d : Direction.values()) {
                if (d.getAxis() == face.getAxis()) continue;
                float reach;
                if (NeonTubeBlock.has(level.getBlockState(pos.relative(d)), face)) {
                    reach = 0.5F; // (on to the next tube on the same surface)
                } else if (NeonTubeBlock.has(level.getBlockState(pos.relative(d).relative(face)), d.getOpposite())) {
                    reach = 0.5F + OFF; // (over the edge, round to the next surface)
                } else if (NeonTubeBlock.has(state, d) && only(runs[face.ordinal()], d.getAxis()) && only(runs[d.ordinal()], face.getAxis())) {
                    reach = 0.5F - OFF; // (into the corner, to the tube on that side)
                } else {
                    continue;
                }
                arm(glow, m, c, d, reach, rgb);
                joined++;
            }
            if (joined == 0) { // (on its own: straight across, the way it was laid)
                Direction.Axis a = be.axis(face);
                if (a == null || a == face.getAxis()) {
                    a = face.getAxis() == Direction.Axis.Y ? Direction.Axis.X : Direction.Axis.Y;
                }
                arm(glow, m, c, Direction.fromAxisAndDirection(a, Direction.AxisDirection.POSITIVE), 0.42F, rgb);
                arm(glow, m, c, Direction.fromAxisAndDirection(a, Direction.AxisDirection.NEGATIVE), 0.42F, rgb);
            }
            box(glow, m, c, c, GLOW * 0.6F, dim(rgb, litNow), 255); // (the joint)
        }
    }

    /** (The tube being drawn: how lit it is now.) */
    private static float litNow = 1.0F;

    /** How lit its run's glow is now (NeonTubeBlockEntity's mode), 0..1. */
    private static float lit(NeonTubeBlockEntity be, BlockPos pos, Level level) {
        float t = (float) LavaLampRenderer.seconds();
        return switch (be.mode()) {
            case 1 -> { // flickering: steady most of the time, now and then a stutter (each tube its own)
                int n = (int) Math.floor(t * 14.0F);
                double r = hash(pos.hashCode() * 31 + n), slow = hash(pos.hashCode() * 17 + (int) Math.floor(t * 0.7F));
                yield slow < 0.25 && r < 0.55 ? 0.25F + 0.3F * (float) r : 1.0F;
            }
            case 2 -> 0.55F + 0.45F * net.minecraft.util.Mth.sin(t * 2.2F); // pulsing: the whole run breathing together
            case 3 -> { // chasing: a bright run racing along, block by block
                float k = (float) ((pos.getX() + pos.getY() + pos.getZ()) * 0.25 - t * 1.6);
                float f = k - (float) Math.floor(k);
                yield 0.3F + 0.7F * (float) Math.pow(1.0F - f, 3.0);
            }
            case 4 -> { // to the beat of a screen playing near
                float b = com.example.skyblocks.client.tv.TvPlayers.beatNear(pos.getCenter(), 24);
                yield b < 0 ? 0.45F : 0.35F + 0.65F * b;
            }
            default -> 1.0F;
        };
    }

    private static double hash(int n) {
        double x = Math.sin(n * 12.9898) * 43758.5453;
        return x - Math.floor(x);
    }

    /** A colour this lit (0..1). */
    private static int dim(int rgb, float k) {
        if (k >= 0.999F) return rgb;
        return ((int) (((rgb >> 16) & 255) * k) << 16) | ((int) (((rgb >> 8) & 255) * k) << 8) | (int) ((rgb & 255) * k);
    }

    /** Whether a tube runs only along this axis (or nowhere): then it turns the corner here. */
    private static boolean only(int runs, Direction.Axis axis) {
        for (Direction d : Direction.values()) {
            if ((runs & (1 << d.ordinal())) != 0 && d.getAxis() != axis) return false;
        }
        return true;
    }

    private static final int[] RUNS = new int[6];
    /** A box's faces: each corner as bits (1 the far x, 2 the top, 4 the far z). */
    private static final int[][] BOX = {{0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}};
    private static final Vector3f MIDDLE = new Vector3f(), END = new Vector3f();

    /** A tube from the middle {@code c} out along {@code d} for {@code reach}: its bright core and its glow. */
    private static void arm(VertexConsumer vc, Matrix4f m, Vector3f c, Direction d, float reach, int rgb) {
        Vector3f end = END.set(c).add(d.getStepX() * reach, d.getStepY() * reach, d.getStepZ() * reach);
        box(vc, m, c, end, CORE / 2, dim(0xFFFFFF & mix(rgb, 0xFFFFFF, 0.55F), litNow), 255);
        box(vc, m, c, end, GLOW / 2, dim(rgb, litNow), 90);
    }

    private static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** A box round the line from a to b, {@code r} out from it each way. */
    private static void box(VertexConsumer vc, Matrix4f m, Vector3f a, Vector3f b, float r, int rgb, int alpha) {
        float x0 = Math.min(a.x, b.x) - r, y0 = Math.min(a.y, b.y) - r, z0 = Math.min(a.z, b.z) - r;
        float x1 = Math.max(a.x, b.x) + r, y1 = Math.max(a.y, b.y) + r, z1 = Math.max(a.z, b.z) + r;
        int cr = (rgb >> 16) & 255, cg = (rgb >> 8) & 255, cb = rgb & 255;
        for (int[] q : BOX) { // (the same six faces, corner by corner, as ever)
            for (int k : q) {
                vc.addVertex(m, (k & 1) != 0 ? x1 : x0, (k & 2) != 0 ? y1 : y0, (k & 4) != 0 ? z1 : z0).setColor(cr, cg, cb, alpha);
            }
        }
    }

    /** A dye's colour as neon: as bright as it goes, its hue kept, a little white in it. */
    static int neon(int c) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        int max = Math.max(1, Math.max(r, Math.max(g, b)));
        r = Math.min(255, r * 255 / max + 30);
        g = Math.min(255, g * 255 / max + 30);
        b = Math.min(255, b * 255 / max + 30);
        return (r << 16) | (g << 8) | b;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
