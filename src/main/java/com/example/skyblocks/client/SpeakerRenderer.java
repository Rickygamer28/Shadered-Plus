package com.example.skyblocks.client;

import com.example.skyblocks.SpeakerBlock;
import com.example.skyblocks.SpeakerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import org.joml.Matrix4f;

/**
 * The speaker's cone (and tweeter) on its front: pushed out with the bass, springing back, the dust cap and a ring of
 * light glowing on the beat.
 */
public class SpeakerRenderer implements BlockEntityRenderer<SpeakerBlockEntity> {
    private static final int SEGMENTS = 24;
    /** (Round the cone: worked out once.) */
    private static final float[] RING_C = new float[SEGMENTS + 1], RING_S = new float[SEGMENTS + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            float a = (float) (Math.PI * 2 * i / SEGMENTS);
            RING_C[i] = (float) Math.cos(a);
            RING_S[i] = (float) Math.sin(a);
        }
    }
    private static final Map<SpeakerBlockEntity, float[]> PUSH = new WeakHashMap<>();
    /** The light's colour this frame (the speaker's own, or the RGB rainbow). */
    private static float cr = 1.0F, cg = 0.3F, cb = 0.8F;

    public SpeakerRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SpeakerBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = be.getBlockState().getBlock() instanceof SpeakerBlock ? be.getBlockState().getValue(SpeakerBlock.FACING) : Direction.NORTH;
        MusicReactor.tick();
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.1))) return; // (hidden behind walls: nothing to see)
        float bass = testBass >= 0 ? testBass : MusicReactor.bass();
        // a little spring: the cone jumps out on a hit and settles back
        // (push: the cone's place and speed, the last frame's time, its rainbow's hue; the bass's slow level, its shockwave's age)
        float[] push = PUSH.computeIfAbsent(be, b -> new float[] {0.0F, 0.0F, System.nanoTime() / 1.0e9F, (b.getBlockPos().hashCode() & 255) / 255.0F, 0.0F, 9.0F});
        float now = System.nanoTime() / 1.0e9F;
        float dt = Math.min(0.05F, Math.max(0.0F, now - push[2]));
        push[2] = now;
        // (quiet: a gentler push; loud: harder)
        float target = bass * bass * 0.07F * (0.55F + 0.45F * com.example.skyblocks.SpeakerBlock.gain(be.getBlockState()));
        push[1] += ((target - push[0]) * 900.0F - push[1] * 30.0F) * dt;
        push[0] += push[1] * dt;
        float out = Math.max(-0.02F, Math.min(0.09F, push[0]));
        if (be.rgb()) {
            push[3] = (push[3] + dt * (0.08F + bass * 0.9F)) % 1.0F; // (round the rainbow, faster on the beat)
            float h = push[3] * 6.0F;
            cr = Math.max(0.0F, Math.min(1.0F, Math.abs(h - 3.0F) - 1.0F));
            cg = Math.max(0.0F, Math.min(1.0F, 2.0F - Math.abs(h - 2.0F)));
            cb = Math.max(0.0F, Math.min(1.0F, 2.0F - Math.abs(h - 4.0F)));
        } else {
            int c = be.colour();
            cr = ((c >> 16) & 255) / 255.0F;
            cg = ((c >> 8) & 255) / 255.0F;
            cb = (c & 255) / 255.0F;
        }

        if (be.getLevel() != null) { // (the light in front of it: inside a solid block there's none)
            light = net.minecraft.client.renderer.LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing));
        }
        int block = LightTexture.block(light), sky = LightTexture.sky(light);
        float lit = 0.18F + 0.82F * Math.max(block, sky) / 15.0F;
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() + 180.0F)); // (front = -z)
        poseStack.translate(0.0F, 0.0F, -0.5F);
        Matrix4f pose = poseStack.last().pose();
        VertexConsumer solid = buffers.getBuffer(DiscoBallRenderer.Types.SOLID_TWO_SIDED);
        // woofer (lower) and tweeter (upper), on the front panel (half a pixel in from the front)
        cone(solid, pose, 0.0F, -0.1F, 0.26F, 0.1F, out, lit, bass);
        cone(solid, pose, 0.0F, 0.35F, 0.075F, 0.03F, out * 0.35F, lit, bass);
        // a shockwave: on a hard hit of the bass (well over its level of late), a faint ring of air pushed out of the woofer
        push[4] += (bass - push[4]) * Math.min(1.0F, dt * 3.0F);
        push[5] += dt;
        if (bass > 0.45F && bass > push[4] + 0.16F && push[5] > 0.3F) {
            push[5] = 0.0F;
            if (be.getLevel() != null && be.getBlockState().hasProperty(SpeakerBlock.VOLUME) && be.getBlockState().getValue(SpeakerBlock.VOLUME) == 2) {
                // (loud: dust shaken off the cone)
                net.minecraft.core.BlockPos p = be.getBlockPos();
                var r = be.getLevel().random;
                for (int i = 0; i < 3; i++) {
                    be.getLevel().addParticle(net.minecraft.core.particles.ParticleTypes.WHITE_ASH,
                            p.getX() + 0.5 + facing.getStepX() * 0.56 + (r.nextFloat() - 0.5) * 0.4, p.getY() + 0.4 + (r.nextFloat() - 0.5) * 0.4,
                            p.getZ() + 0.5 + facing.getStepZ() * 0.56 + (r.nextFloat() - 0.5) * 0.4, facing.getStepX() * 0.04, 0.01, facing.getStepZ() * 0.04);
                }
            }
        }
        if (push[5] < WAVE) {
            float k = push[5] / WAVE;
            float rIn = 0.29F + 0.55F * k, rOut = rIn + 0.05F + 0.06F * k, z = 0.5F / 16.0F - 0.015F - 0.3F * k;
            float a = 0.45F * (1.0F - k) * (1.0F - k) * lit;
            wave(buffers.getBuffer(net.minecraft.client.renderer.RenderType.lightning()), pose, 0.0F, -0.1F, rIn, rOut, z,
                    (0.55F + 0.45F * cr) * a, (0.55F + 0.45F * cg) * a, (0.55F + 0.45F * cb) * a);
        }
        poseStack.popPose();
    }

    /**
     * A speaker cone on the front panel: a raised rubber surround (radius r0), the cone shaded darker towards the middle
     * (so it reads as dished), and the dust cap (radius r1) bulging out in the middle, glowing with the bass. Everything
     * moves out by `out` on a hit.
     */
    private static void cone(VertexConsumer v, Matrix4f pose, float cx, float cy, float r0, float r1, float out, float lit, float bass) {
        float panel = 0.5F / 16.0F;                 // the front panel's depth
        float zSurround = panel - 0.012F, zEdge = panel - 0.004F - out * 0.5F, zInner = panel - 0.006F - out, zCap = panel - 0.035F - out * 1.1F;
        float rs = r0 * 1.14F;
        for (int i = 0; i < SEGMENTS; i++) {
            float c0 = RING_C[i], s0 = RING_S[i], c1 = RING_C[i + 1], s1 = RING_S[i + 1];
            // metal mounting ring, then the rubber surround (lighter on top: light from above)
            float rm = r0 * 1.24F;
            float metal = (0.45F + 0.12F * s0) * lit;
            quad(v, pose, cx + c0 * rm, cy + s0 * rm, panel - 0.002F, cx + c1 * rm, cy + s1 * rm, panel - 0.002F,
                    cx + c1 * rs, cy + s1 * rs, panel - 0.004F, cx + c0 * rs, cy + s0 * rs, panel - 0.004F, metal, metal, metal * 1.04F);
            float rubber = (0.07F + 0.05F * (0.5F + 0.5F * s0)) * lit;
            quad(v, pose, cx + c0 * rs, cy + s0 * rs, panel - 0.004F, cx + c1 * rs, cy + s1 * rs, panel - 0.004F,
                    cx + c1 * r0, cy + s1 * r0, zSurround - out * 0.5F, cx + c0 * r0, cy + s0 * r0, zSurround - out * 0.5F, rubber, rubber, rubber);
            // the cone: lighter at the rim, darker towards the middle, faint ribs
            float rib = (i % 2 == 0) ? 1.0F : 0.92F;
            float rim = 0.2F * rib * lit, mid = 0.1F * rib * lit;
            v.addVertex(pose, cx + c0 * r0, cy + s0 * r0, zEdge).setColor(rim, rim, rim * 1.05F, 1.0F);
            v.addVertex(pose, cx + c1 * r0, cy + s1 * r0, zEdge).setColor(rim, rim, rim * 1.05F, 1.0F);
            v.addVertex(pose, cx + c1 * r1, cy + s1 * r1, zInner).setColor(mid, mid, mid * 1.05F, 1.0F);
            v.addVertex(pose, cx + c0 * r1, cy + s0 * r1, zInner).setColor(mid, mid, mid * 1.05F, 1.0F);
            // the dust cap: a little dome, glowing pink on the beat
            float glow = Math.min(1.0F, 0.1F * lit + bass * 0.9F);
            float hi = Math.min(1.0F, glow + 0.08F * lit);
            v.addVertex(pose, cx + c0 * r1, cy + s0 * r1, zInner).setColor(glow * cr, glow * cg, glow * cb, 1.0F);
            v.addVertex(pose, cx + c1 * r1, cy + s1 * r1, zInner).setColor(glow * cr, glow * cg, glow * cb, 1.0F);
            v.addVertex(pose, cx + c1 * r1 * 0.5F, cy + s1 * r1 * 0.5F, (zInner + zCap) * 0.5F - 0.004F).setColor(hi * cr, hi * cg, hi * cb, 1.0F);
            v.addVertex(pose, cx + c0 * r1 * 0.5F, cy + s0 * r1 * 0.5F, (zInner + zCap) * 0.5F - 0.004F).setColor(hi * cr, hi * cg, hi * cb, 1.0F);
            v.addVertex(pose, cx + c0 * r1 * 0.5F, cy + s0 * r1 * 0.5F, (zInner + zCap) * 0.5F - 0.004F).setColor(hi * cr, hi * cg, hi * cb, 1.0F);
            v.addVertex(pose, cx + c1 * r1 * 0.5F, cy + s1 * r1 * 0.5F, (zInner + zCap) * 0.5F - 0.004F).setColor(hi * cr, hi * cg, hi * cb, 1.0F);
            v.addVertex(pose, cx, cy, zCap).setColor(Math.min(1.0F, hi * cr + 0.05F), Math.min(1.0F, hi * cg + 0.05F), Math.min(1.0F, hi * cb + 0.05F), 1.0F);
            v.addVertex(pose, cx, cy, zCap).setColor(Math.min(1.0F, hi * cr + 0.05F), Math.min(1.0F, hi * cg + 0.05F), Math.min(1.0F, hi * cb + 0.05F), 1.0F);
        }
    }

    /** (The render test: the bass as if this loud; -1 as heard.) */
    static float testBass = -1;

    /** How long a shockwave lasts (seconds). */
    private static final float WAVE = 0.45F;

    /** A shockwave's ring (glowing faintly, added on): brightest in its middle, nothing at its edges. */
    private static void wave(VertexConsumer v, Matrix4f pose, float cx, float cy, float rIn, float rOut, float z, float r, float g, float b) {
        float rMid = (rIn + rOut) * 0.5F;
        for (int i = 0; i < SEGMENTS; i++) {
            float c0 = RING_C[i], s0 = RING_S[i], c1 = RING_C[i + 1], s1 = RING_S[i + 1];
            for (int half = 0; half < 2; half++) {
                float ra = half == 0 ? rIn : rMid, rb = half == 0 ? rMid : rOut;
                float ka = half == 0 ? 0.0F : 1.0F, kb = 1.0F - ka;
                // (wound to face out of the front, -z)
                v.addVertex(pose, cx + c0 * ra, cy + s0 * ra, z).setColor(r * ka, g * ka, b * ka, 1.0F);
                v.addVertex(pose, cx + c1 * ra, cy + s1 * ra, z).setColor(r * ka, g * ka, b * ka, 1.0F);
                v.addVertex(pose, cx + c1 * rb, cy + s1 * rb, z).setColor(r * kb, g * kb, b * kb, 1.0F);
                v.addVertex(pose, cx + c0 * rb, cy + s0 * rb, z).setColor(r * kb, g * kb, b * kb, 1.0F);
            }
        }
    }

    private static void quad(VertexConsumer v, Matrix4f pose, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3, float r, float g, float b) {
        v.addVertex(pose, x0, y0, z0).setColor(r, g, b, 1.0F);
        v.addVertex(pose, x1, y1, z1).setColor(r, g, b, 1.0F);
        v.addVertex(pose, x2, y2, z2).setColor(r, g, b, 1.0F);
        v.addVertex(pose, x3, y3, z3).setColor(r, g, b, 1.0F);
    }
}
