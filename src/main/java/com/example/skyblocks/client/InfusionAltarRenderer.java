package com.example.skyblocks.client;

import com.example.skyblocks.InfusionAltarBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The item on the infusion altar, floating over it and slowly turning (its painted shaders drawn with it) - and round
 * it, a soft ring of light on the altar's top and motes of light drifting up round the item, amethyst touched with the
 * item's own colour; infused, the ring flares and a ring of light sweeps out, the motes swirling faster.
 */
public class InfusionAltarRenderer implements BlockEntityRenderer<InfusionAltarBlockEntity> {
    /** The altar's top (blocks); how long a flare lasts (ticks); how many motes. */
    private static final float TOP = 13.0F / 16.0F + 0.004F, FLARE = 30.0F;
    private static final int MOTES = 8, SEGMENTS = 32;
    /** (Scratch: the camera's right and up.) */
    private static final Vector3f RIGHT = new Vector3f(), UP = new Vector3f();

    public InfusionAltarRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(InfusionAltarBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ItemStack item = be.item();
        if (item.isEmpty() || be.getLevel() == null) {
            return;
        }
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls)
        float t = be.getLevel().getGameTime() + partialTick;
        pose.pushPose();
        pose.translate(0.5F, 1.25F + Mth.sin(t * 0.06F) * 0.05F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(t * 1.5F));
        pose.scale(0.75F, 0.75F, 0.75F);
        int lit = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        Minecraft.getInstance().getItemRenderer().renderStatic(item, ItemDisplayContext.FIXED, lit, overlay, pose, buffers, be.getLevel(),
                (int) be.getBlockPos().asLong());
        pose.popPose();
        glow(be, item, t, pose, buffers);
    }

    /** Its glow: the ring on its top, the motes, and a flare when it's infused. */
    private static void glow(InfusionAltarBlockEntity be, ItemStack item, float t, PoseStack pose, MultiBufferSource buffers) {
        float[] c = BeamColours.of(item);
        float r = 0.55F * c[0] + 0.45F * 0.72F, g = 0.55F * c[1] + 0.45F * 0.42F, b = 0.55F * c[2] + 0.45F * 1.0F;
        float since = t - be.flareAt;
        float flare = since >= 0 && since < FLARE ? 1.0F - since / FLARE : 0.0F;
        VertexConsumer v = buffers.getBuffer(RenderType.lightning());
        Matrix4f m = pose.last().pose();
        float pulse = 0.4F + 0.12F * Mth.sin(t * 0.08F);
        ring(v, m, 0.30F, 0.42F, r, g, b, Math.min(1.0F, pulse + 0.6F * flare));
        if (flare > 0) { // (a ring of light sweeping out over the altar and past it)
            float out = 0.42F + (1.0F - flare) * 1.1F;
            ring(v, m, out - 0.05F, out, r, g, b, 0.8F * flare);
        }
        // the motes: drifting up round it, turning, brightest halfway - faster, and further out, as it flares
        Quaternionf cam = Minecraft.getInstance().gameRenderer.getMainCamera().rotation();
        cam.transform(RIGHT.set(1, 0, 0));
        cam.transform(UP.set(0, 1, 0));
        for (int i = 0; i < MOTES; i++) {
            float phase = (t * (0.012F + 0.02F * flare) + i / (float) MOTES) % 1.0F;
            float ang = i * Mth.TWO_PI / MOTES + t * 0.025F + phase * 1.4F;
            float rad = 0.32F + 0.04F * Mth.sin(t * 0.1F + i) + 0.25F * flare * Mth.sin(phase * Mth.PI);
            float x = 0.5F + Mth.cos(ang) * rad, z = 0.5F + Mth.sin(ang) * rad, y = TOP + 0.05F + phase * 0.85F;
            float a = Mth.sin(phase * Mth.PI) * Math.min(1.0F, 0.7F + flare);
            float s = 0.028F + 0.012F * flare;
            mote(v, m, x, y, z, s, r * 0.6F + 0.4F, g * 0.6F + 0.4F, b * 0.6F + 0.4F, a);
        }
    }

    /** A flat ring of light on its top, between these radii (both its faces). */
    private static void ring(VertexConsumer v, Matrix4f m, float in, float out, float r, float g, float b, float a) {
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float ix0 = 0.5F + c0 * in, iz0 = 0.5F + s0 * in, ix1 = 0.5F + c1 * in, iz1 = 0.5F + s1 * in;
            float ox0 = 0.5F + c0 * out, oz0 = 0.5F + s0 * out, ox1 = 0.5F + c1 * out, oz1 = 0.5F + s1 * out;
            // (bright at its inner edge, fading out)
            v.addVertex(m, ix0, TOP, iz0).setColor(r, g, b, a);
            v.addVertex(m, ix1, TOP, iz1).setColor(r, g, b, a);
            v.addVertex(m, ox1, TOP, oz1).setColor(r, g, b, 0.0F);
            v.addVertex(m, ox0, TOP, oz0).setColor(r, g, b, 0.0F);
            v.addVertex(m, ox0, TOP, oz0).setColor(r, g, b, 0.0F);
            v.addVertex(m, ox1, TOP, oz1).setColor(r, g, b, 0.0F);
            v.addVertex(m, ix1, TOP, iz1).setColor(r, g, b, a);
            v.addVertex(m, ix0, TOP, iz0).setColor(r, g, b, a);
        }
    }

    /** A small square of light turned to the eye. */
    private static void mote(VertexConsumer v, Matrix4f m, float x, float y, float z, float s, float r, float g, float b, float a) {
        float rx = RIGHT.x * s, ry = RIGHT.y * s, rz = RIGHT.z * s, ux = UP.x * s, uy = UP.y * s, uz = UP.z * s;
        v.addVertex(m, x - rx - ux, y - ry - uy, z - rz - uz).setColor(r, g, b, a);
        v.addVertex(m, x + rx - ux, y + ry - uy, z + rz - uz).setColor(r, g, b, a);
        v.addVertex(m, x + rx + ux, y + ry + uy, z + rz + uz).setColor(r, g, b, a);
        v.addVertex(m, x - rx + ux, y - ry + uy, z - rz + uz).setColor(r, g, b, a);
        v.addVertex(m, x - rx + ux, y - ry + uy, z - rz + uz).setColor(r, g, b, a);
        v.addVertex(m, x + rx + ux, y + ry + uy, z + rz + uz).setColor(r, g, b, a);
        v.addVertex(m, x + rx - ux, y + ry - uy, z + rz - uz).setColor(r, g, b, a);
        v.addVertex(m, x - rx - ux, y - ry - uy, z - rz - uz).setColor(r, g, b, a);
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(InfusionAltarBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(1.0, 0.0, 1.0).expandTowards(0, 1.0, 0); // (its flare sweeps past it)
    }
}
