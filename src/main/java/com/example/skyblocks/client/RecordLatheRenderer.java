package com.example.skyblocks.client;

import com.example.skyblocks.ModItems;
import com.example.skyblocks.RecordLatheBlock;
import com.example.skyblocks.RecordLatheBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * A record lathe's moving parts: its platter (turning while it cuts) and the record on it - a blank, its grooves
 * appearing from the edge in as they're cut; the cutter's carriage riding its rail, the cutting head over the record
 * with its microscope, its stylus down on the vinyl; the shavings curling up off the cut; and the sound's wave and the
 * cut's progress on its little screen.
 */
public class RecordLatheRenderer implements BlockEntityRenderer<RecordLatheBlockEntity> {
    private static final ResourceLocation PLATTER = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/turntable_platter.png");
    private static final ResourceLocation METAL = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/turntable_metal.png");
    private static final float PX = 1.0F / 16;
    /** The platter's middle and size; the record's; where the grooves start and end (pixels). */
    private static final float CX = 6.8F, CZ = 7.6F, PR = 4.6F, RR = 4.4F, OUTER = 4.2F, INNER = 1.8F, REST = 12.4F;
    private static final Map<BlockPos, float[]> STATE = new HashMap<>();
    private static final Map<BlockPos, Long> LAST = new HashMap<>();
    /** (The render test: as if a cut were this far along.) */
    public static float testProgress = -1;

    public RecordLatheRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(RecordLatheBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null) return;
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.3))) return; // (hidden behind walls: nothing to see)
        ItemStack rec = be.record();
        boolean cutting = be.cutting() || testProgress >= 0;
        float progress = testProgress >= 0 ? testProgress : be.progress(pt);
        BlockPos key = be.getBlockPos().immutable();
        float[] s = STATE.computeIfAbsent(key, k -> new float[] {0, 0, REST});
        long now = System.nanoTime();
        Long last = LAST.put(key, now);
        float dt = last == null ? 0 : Math.min(0.1F, (now - last) / 1e9F);
        s[1] += ((cutting ? 200.0F : 0.0F) - s[1]) * Math.min(1, dt * 2.0F); // (its spin: up to 33 1/3, and down)
        s[0] = (s[0] + s[1] * dt) % 360.0F;
        float headTarget = cutting ? CX + OUTER - (OUTER - INNER) * progress : REST;
        s[2] += (headTarget - s[2]) * Math.min(1, dt * (cutting ? 6 : 2.5F));
        float time = (be.getLevel().getGameTime() % 72000 + pt) / 20.0F;

        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(RecordLatheBlock.FACING).toYRot() + 180.0F));
        pose.translate(-0.5F, 0, -0.5F);
        pose.scale(PX, PX, PX);

        // the platter and what's on it
        pose.pushPose();
        pose.translate(CX, 0, CZ);
        pose.mulPose(Axis.YP.rotationDegrees(-s[0]));
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        VertexConsumer metal = buffers.getBuffer(RenderType.entityCutoutNoCull(METAL));
        RecordDraw.rim(metal, pose.last(), 0, 0, PR, 5.6F, 6.3F, light, overlay);
        RecordDraw.disc(buffers.getBuffer(RenderType.entityCutoutNoCull(PLATTER)), pose.last(), 0, 0, PR, 6.3F, true, light, overlay);
        if (!rec.isEmpty()) {
            if (rec.is(ModItems.BLANK_RECORD.get())) {
                // (a blank: smooth - its grooves from its edge in to where the cutter is)
                int colour = RecordDraw.vinyl(rec); // (dyed: the pale blank and grooves in its colour)
                VertexConsumer b = buffers.getBuffer(RenderType.entityCutoutNoCull(colour == -1 ? RecordDraw.BLANK : RecordDraw.BLANK_LIGHT));
                RecordDraw.tint = colour;
                RecordDraw.disc(b, pose.last(), 0, 0, RR, 6.4F, true, light, overlay);
                RecordDraw.rim(b, pose.last(), 0, 0, RR, 6.3F, 6.4F, light, overlay);
                if (cutting) {
                    float r = Math.max(INNER, s[2] - CX);
                    RecordDraw.ring(buffers.getBuffer(RenderType.entityCutoutNoCull(colour == -1 ? RecordDraw.VINYL : RecordDraw.VINYL_LIGHT)), pose.last(),
                            0, 0, r, OUTER, RR, 6.402F, light, overlay);
                }
                RecordDraw.tint = -1;
                RecordDraw.disc(buffers.getBuffer(RenderType.entityCutoutNoCull(RecordDraw.BLANK_LABEL)), pose.last(), 0, 0, RR * 0.36F, 6.405F, true, light, overlay);
            } else {
                RecordDraw.record(buffers, pose.last(), rec, 0, 0, RR, 6.35F, 0.1F, light, overlay);
            }
        }
        RecordDraw.box(buffers.getBuffer(RenderType.entityCutoutNoCull(METAL)), pose.last(), -0.16F, -0.16F, 6.3F, 0.16F, 0.16F, 6.9F, 0, 0, 0.25F, 0.25F, light, overlay);
        pose.popPose();

        // the cutter: its carriage on the rail, its arm out over the record, its head, microscope and stylus
        float hx = s[2];
        boolean down = cutting && Math.abs(hx - headTarget) < 0.3F;
        float drop = down ? 0 : 0.5F;
        VertexConsumer m = buffers.getBuffer(RenderType.entityCutoutNoCull(METAL));
        PoseStack.Pose p = pose.last();
        RecordDraw.box(m, p, hx - 1.0F, 7.0F, 11.5F, hx + 1.0F, 8.9F, 13.6F, 0.5F, 0, 1, 0.5F, light, overlay);               // (carriage)
        RecordDraw.box(m, p, hx - 0.35F, 7.9F + drop, CZ - 0.4F, hx + 0.35F, 8.4F + drop, 11.5F, 0, 0, 0.25F, 1, light, overlay); // (arm)
        RecordDraw.box(m, p, hx - 0.8F, 6.9F + drop, CZ - 0.9F, hx + 0.8F, 8.0F + drop, CZ + 0.8F, 0.5F, 0, 1, 0.5F, light, overlay); // (head)
        RecordDraw.box(m, p, hx - 0.12F, 6.42F + drop, CZ - 0.15F, hx + 0.12F, 6.9F + drop, CZ + 0.15F, 0, 0.75F, 0.25F, 1, light, overlay); // (stylus)
        RecordDraw.box(m, p, hx + 0.25F, 8.0F + drop, CZ - 0.6F, hx + 0.75F, 9.6F + drop, CZ - 0.1F, 0, 0, 0.25F, 1, light, overlay);   // (microscope)
        RecordDraw.box(m, p, hx + 0.15F, 9.6F + drop, CZ - 0.7F, hx + 0.85F, 10.0F + drop, CZ, 0.5F, 0, 1, 0.5F, light, overlay);       // (its eyepiece)
        // shavings: threads curling up off the cut, the newest at the stylus, older ones drifting up and away
        if (down) {
            VertexConsumer sw = buffers.getBuffer(RenderType.entityCutoutNoCull(RecordDraw.VINYL));
            for (int k = 0; k < 3; k++) {
                float age = (time * 1.3F + k / 3.0F) % 1.0F;
                curl(sw, p, hx, 6.5F, CZ, age, k, light, overlay);
            }
        }

        // its screen: the sound's wave running across it, the cut's progress along its bottom (lit), or ready (dim)
        Matrix4f sm = pose.last().pose();
        VertexConsumer g = buffers.getBuffer(RenderType.textBackground());
        int full = LightTexture.FULL_BRIGHT;
        float sz = 11.78F, x0 = 4.2F, x1 = 1.2F, y0 = 9.85F, y1 = 11.55F, ym = (y0 + y1) / 2;
        if (cutting) {
            int bars = 24;
            for (int i = 0; i < bars; i++) {
                float a = x0 - (x0 - x1) * i / bars, b = x0 - (x0 - x1) * (i + 0.7F) / bars;
                float amp = 0.15F + 0.65F * Math.abs(Mth.sin(time * 9 + i * 0.9F) * Mth.sin(time * 3.7F + i * 0.31F));
                quad(g, sm, a, ym - amp, b, ym + amp, sz, 0xFF5BFF6A, full);
            }
            quad(g, sm, x0, y0 - 0.05F, x0 - (x0 - x1) * progress, y0 + 0.12F, sz - 0.002F, 0xFFFF9F3A, full);
        } else if (!rec.isEmpty() && !rec.is(ModItems.BLANK_RECORD.get())) {
            quad(g, sm, x0, ym - 0.04F, x1, ym + 0.04F, sz, 0xFF5BFF6A, full); // (done: a steady line)
        } else {
            quad(g, sm, x0, ym - 0.03F, x1, ym + 0.03F, sz, 0xFF2A5A34, full); // (ready)
        }
        pose.popPose();
    }

    /** One curl of shaving: from the stylus, spiralling up and back as it ages (0 new, 1 gone). */
    private static void curl(VertexConsumer v, PoseStack.Pose p, float x, float y, float z, float age, int k, int light, int overlay) {
        int n = 10;
        float len = Math.min(1, age * 3), w = 0.07F;
        float px = x, py = y, pz = z;
        for (int i = 1; i <= n; i++) {
            float t = i / (float) n * len;
            float a = t * 9 + k * 2.1F;
            float nx = x + 0.15F + t * 1.2F + Mth.cos(a) * 0.35F * t + age * 0.6F, ny = y + t * 1.6F + age * 1.2F, nz = z + Mth.sin(a) * 0.35F * t - age * 0.3F;
            RecordDraw.quad(v, p, px, py, pz, nx, ny, nz, nx, ny + w, nz, px, py + w, pz, 0, 0, -1, 0.1F, 0.45F, 0.12F, 0.5F, light, overlay);
            RecordDraw.quad(v, p, px, py + w, pz, nx, ny + w, nz, nx, ny, nz, px, py, pz, 0, 0, 1, 0.1F, 0.45F, 0.12F, 0.5F, light, overlay);
            px = nx;
            py = ny;
            pz = nz;
        }
    }

    private static void quad(VertexConsumer v, Matrix4f m, float xa, float ya, float xb, float yb, float z, int c, int light) {
        v.addVertex(m, xa, ya, z).setColor(c).setLight(light);
        v.addVertex(m, xb, ya, z).setColor(c).setLight(light);
        v.addVertex(m, xb, yb, z).setColor(c).setLight(light);
        v.addVertex(m, xa, yb, z).setColor(c).setLight(light);
    }
}
