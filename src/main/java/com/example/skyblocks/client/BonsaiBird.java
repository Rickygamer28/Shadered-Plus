package com.example.skyblocks.client;

import com.example.skyblocks.BonsaiBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A songbird visiting a grown bonsai at dawn (some mornings, not every one): it flies in and lands on top of the tree,
 * hops from one perch to another, looks about, sings a little trill, and after a while flies off. Come too close and
 * it's off at once - sneak up and it stays. Only drawn (each player sees their own).
 */
final class BonsaiBird {
    private BonsaiBird() {}

    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/misc/white.png");
    private static final int FLY = 30, HOP = 8;

    private static final class Visit {
        long day = Long.MIN_VALUE;
        /** 0 waiting, 1 flying in, 2 on the tree, 3 flying off, 4 gone for the day. */
        int phase;
        float startedAt, leaveAt, nextHop, singAt = -1000;
        int perch, from = -1, notes;
        float yaw, fromYaw;
        final Vector3f away = new Vector3f();
        RandomSource random;
    }

    private static final java.util.Map<BonsaiBlockEntity, Visit> VISITS = new java.util.WeakHashMap<>();

    /** (The render test: a visit made now, whatever the time of day.) */
    static boolean testNow;

    /** The perches in the block's own space (root: the block's pose; at: the tree's pose as drawn); null if none. */
    @Nullable
    static float[][] perches(Matrix4f root, Matrix4f at, @Nullable float[][] own) {
        if (own == null || own.length == 0) return null;
        Matrix4f m = new Matrix4f(root).invert().mul(at);
        float[][] out = new float[own.length][];
        Vector3f v = new Vector3f();
        for (int i = 0; i < own.length; i++) {
            m.transformPosition(own[i][0], own[i][1], own[i][2], v);
            out[i] = new float[] {v.x, v.y, v.z};
        }
        return out;
    }

    /** Whether a bird's about (its flight reaches well past the pot). */
    static boolean about(BonsaiBlockEntity be) {
        Visit v = VISITS.get(be);
        return v != null && (v.phase == 1 || v.phase == 2 || v.phase == 3);
    }

    static void render(BonsaiBlockEntity be, @Nullable float[][] perches, float pt, PoseStack pose, MultiBufferSource buffers) {
        if (!(be.getLevel() instanceof ClientLevel level)) return;
        Visit v = VISITS.get(be);
        if (perches == null) {
            if (v != null) VISITS.remove(be);
            return;
        }
        if (v == null) VISITS.put(be, v = new Visit());
        float now = level.getGameTime() + pt;
        long dayTime = level.getDayTime();
        long day = Math.floorDiv(dayTime + 1000, 24000L);
        long h = (be.getBlockPos().asLong() * 31 + day) * 0x9E3779B97F4A7C15L;
        if (v.day != day) { // (a new morning: will one come today?)
            v.day = day;
            v.phase = ((h >>> 33) & 0xFF) < 115 && !level.dimensionType().hasFixedTime() ? 0 : 4;
            v.random = RandomSource.create(h);
        }
        long start = day * 24000L - 1000 + ((h >>> 45) & 0x7FF) % 1500, stay = 600 + ((h >>> 20) & 0x3FF) % 800;
        if (testNow && (v.phase == 0 || v.phase == 4)) {
            v.phase = 0;
            start = dayTime;
            testNow = false;
        }
        if (v.phase == 0 && dayTime >= start && dayTime < start + stay) { // (here it comes)
            v.phase = 1;
            v.startedAt = now;
            v.leaveAt = now + (start + stay - dayTime);
            v.perch = v.random.nextInt(perches.length);
            float a = v.random.nextFloat() * Mth.TWO_PI;
            v.away.set(Mth.sin(a) * 3.5F, 1.8F + v.random.nextFloat(), Mth.cos(a) * 3.5F);
            v.yaw = (float) Mth.atan2(-v.away.x, -v.away.z);
        }
        if (v.phase == 0 || v.phase == 4) return;
        var player = Minecraft.getInstance().player;
        if (v.phase == 2 && (now >= v.leaveAt || player != null && !player.isCrouching()
                && player.distanceToSqr(be.getBlockPos().getCenter()) < 2.5 * 2.5)) { // (time to go - or startled)
            v.phase = 3;
            v.startedAt = now;
            float a = v.random.nextFloat() * Mth.TWO_PI;
            v.away.set(Mth.sin(a) * 4.0F, 2.2F + v.random.nextFloat(), Mth.cos(a) * 4.0F);
            level.playLocalSound(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 1, be.getBlockPos().getZ() + 0.5,
                    SoundEvents.PARROT_FLY, SoundSource.AMBIENT, 0.25F, 1.6F, false);
        }
        int p = Math.min(v.perch, perches.length - 1);
        float[] at = perches[p];
        float x, y, z, yaw, flap = 0, hop = 0, headYaw = 0, headUp = 0;
        boolean flying = false;
        if (v.phase == 1 || v.phase == 3) {
            float e = Mth.clamp((now - v.startedAt) / FLY, 0, 1);
            if (v.phase == 1 && e >= 1) {
                v.phase = 2;
                v.nextHop = now + 60 + v.random.nextInt(80);
                v.singAt = now + 20 + v.random.nextInt(40);
            } else if (v.phase == 3 && e >= 1) {
                v.phase = 4;
                return;
            }
            float k = v.phase == 1 ? 1 - e : e; // (how far out it is)
            float glide = v.phase == 1 ? e * e * (3 - 2 * e) : e * e;
            float kk = v.phase == 1 ? 1 - glide : glide;
            x = at[0] + v.away.x * kk;
            y = at[1] + v.away.y * kk + 0.25F * Mth.sin(Mth.PI * k);
            z = at[2] + v.away.z * kk;
            yaw = v.phase == 1 ? (float) Mth.atan2(-v.away.x, -v.away.z) : (float) Mth.atan2(v.away.x, v.away.z);
            if (v.phase == 1) v.yaw = yaw;
            flap = Mth.sin(now * 2.6F);
            flying = true;
        } else {
            // on the tree: hopping to another perch now and then, looking round, singing
            if (now >= v.nextHop && perches.length > 1) {
                v.from = p;
                int to = v.random.nextInt(perches.length - 1);
                v.perch = to >= p ? to + 1 : to;
                v.startedAt = now;
                v.fromYaw = v.yaw;
                float[] b = perches[v.perch];
                v.yaw = (float) Mth.atan2(b[0] - at[0], b[2] - at[2]);
                v.nextHop = now + HOP + 50 + v.random.nextInt(90);
                p = v.perch;
                at = perches[p];
            }
            float e = v.from >= 0 ? Mth.clamp((now - v.startedAt) / HOP, 0, 1) : 1;
            float[] a = v.from >= 0 && e < 1 ? perches[Math.min(v.from, perches.length - 1)] : at;
            x = Mth.lerp(e, a[0], at[0]);
            y = Mth.lerp(e, a[1], at[1]);
            z = Mth.lerp(e, a[2], at[2]);
            hop = e < 1 ? Mth.sin(e * Mth.PI) * 0.07F : 0;
            if (e < 1) flap = Mth.sin(now * 2.6F) * 0.6F;
            yaw = v.yaw;
            headYaw = 35.0F * Mth.sin(now * 0.11F + be.getBlockPos().getX()) * (Mth.sin(now * 0.037F) > 0 ? 1 : 0.2F);
            float sing = now - v.singAt;
            if (sing >= 0 && sing < 16) { // (its trill: head up, a run of little notes)
                headUp = 22.0F;
                headYaw *= 0.2F;
                int note = (int) (sing / 3);
                if (note > v.notes - 1 && note < 5) {
                    v.notes = note + 1;
                    level.playLocalSound(be.getBlockPos().getX() + 0.5, be.getBlockPos().getY() + 1, be.getBlockPos().getZ() + 0.5,
                            SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.AMBIENT, 0.22F, 1.55F + 0.1F * ((note * 7 + (int) v.day) % 5), false);
                }
            } else if (sing >= 16) {
                v.singAt = now + 70 + v.random.nextInt(110);
                v.notes = 0;
            }
        }
        int light = LevelRenderer.getLightColor(level, be.getBlockPos().above());
        pose.pushPose();
        pose.translate(x, y + hop, z);
        pose.mulPose(Axis.YP.rotation(yaw));
        draw(pose, buffers.getBuffer(RenderType.entitySolid(WHITE)), light, flap, flying, headYaw, headUp);
        pose.popPose();
    }

    private static final int BACK = 0x7A5C40, BREAST = 0xD9742B, WING = 0x5E4630, DARK = 0x2E241B, LEGS = 0x6A5442, PALE = 0xE8DCC8;

    /** The bird, facing +z, its feet at the origin (block units). */
    private static void draw(PoseStack pose, VertexConsumer vc, int light, float flap, boolean flying, float headYaw, float headUp) {
        PoseStack.Pose p = pose.last();
        if (!flying) {
            box(vc, p, -0.018F, 0, -0.004F, -0.012F, 0.025F, 0.004F, LEGS, light);
            box(vc, p, 0.012F, 0, -0.004F, 0.018F, 0.025F, 0.004F, LEGS, light);
        }
        pose.pushPose();
        if (flying) pose.mulPose(Axis.XP.rotationDegrees(-8)); // (level in flight)
        p = pose.last();
        box(vc, p, -0.034F, 0.022F, -0.05F, 0.034F, 0.082F, 0.055F, BACK, light); // (its body)
        box(vc, p, -0.03F, 0.02F, 0.015F, 0.03F, 0.07F, 0.066F, BREAST, light); // (its red breast)
        box(vc, p, -0.024F, 0.018F, -0.03F, 0.024F, 0.03F, 0.03F, PALE, light); // (pale underneath)
        // its tail, cocked up
        pose.pushPose();
        pose.translate(0, 0.06F, -0.045F);
        pose.mulPose(Axis.XP.rotationDegrees(flying ? -5 : -28));
        box(vc, pose.last(), -0.018F, -0.008F, -0.07F, 0.018F, 0.006F, 0, WING, light);
        pose.popPose();
        // wings: folded at its sides, or beating
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(side * 0.033F, 0.072F, 0.0F);
            if (flying || flap != 0) pose.mulPose(Axis.ZP.rotationDegrees(side * (-20.0F + 70.0F * flap)));
            PoseStack.Pose w = pose.last();
            if (flying || flap != 0) {
                box(vc, w, side < 0 ? -0.1F : 0, -0.004F, -0.04F, side < 0 ? 0 : 0.1F, 0.004F, 0.035F, WING, light);
            } else {
                box(vc, w, side < 0 ? -0.006F : 0, -0.042F, -0.055F, side < 0 ? 0 : 0.006F, 0.004F, 0.04F, WING, light);
            }
            pose.popPose();
        }
        // its head: turned, tipped up to sing
        pose.pushPose();
        pose.translate(0, 0.078F, 0.045F);
        pose.mulPose(Axis.YP.rotationDegrees(headYaw));
        pose.mulPose(Axis.XP.rotationDegrees(-headUp));
        PoseStack.Pose hd = pose.last();
        box(vc, hd, -0.026F, -0.006F, -0.02F, 0.026F, 0.044F, 0.03F, BACK, light);
        box(vc, hd, -0.022F, -0.008F, 0.012F, 0.022F, 0.022F, 0.034F, BREAST, light); // (its face)
        box(vc, hd, -0.006F, 0.012F, 0.03F, 0.006F, 0.02F, 0.05F, DARK, light); // (beak)
        box(vc, hd, -0.027F, 0.022F, 0.008F, -0.024F, 0.031F, 0.017F, DARK, light); // (eyes)
        box(vc, hd, 0.024F, 0.022F, 0.008F, 0.027F, 0.031F, 0.017F, DARK, light);
        pose.popPose();
        pose.popPose();
    }

    private static void box(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, int light) {
        float[][] f = {
                {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0},
                {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0},
                {x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1, 0, 0},
                {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0},
                {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1},
                {x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, 0, 0, 1}};
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        for (float[] q : f) {
            for (int k = 0; k < 4; k++) {
                vc.addVertex(p, q[k * 3], q[k * 3 + 1], q[k * 3 + 2]).setColor(r, g, b, 255).setUv(0.5F, 0.5F)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, q[12], q[13], q[14]);
            }
        }
    }
}
