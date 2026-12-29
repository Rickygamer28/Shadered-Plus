package com.example.skyblocks.client;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.TurntableBlock;
import com.example.skyblocks.TurntableBlockEntity;
import com.example.skyblocks.client.tv.TvPlayers;
import com.example.skyblocks.client.tv.VideoPlayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * A turntable's moving parts: its platter (its rubber mat, a strobe-dotted rim) turning at 33 1/3 while it plays, the
 * record on it, the tone arm - swung from its rest onto the record, lowered, and crossing it as the song goes - and the
 * record's cover on its stand behind.
 */
public class TurntableRenderer implements BlockEntityRenderer<TurntableBlockEntity> {
    private static final ResourceLocation PLATTER = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/turntable_platter.png");
    private static final ResourceLocation METAL = ResourceLocation.fromNamespaceAndPath("skyblocks", "textures/entity/turntable_metal.png");
    private static final float PX = 1.0F / 16;
    /** The platter's middle and size, the arm's pivot and length (the model's, in pixels). */
    private static final float CX = 7, CZ = 7.6F, PR = 5.4F, RR = 5.15F, PIVX = 12.9F, PIVZ = 11.8F, ARM = 8.5F;
    /** (How far from the platter's middle the arm's head sits at each quarter degree it's turned in: worked out once.) */
    private static final float[] REACH = new float[241];

    static {
        for (int i = 0; i <= 240; i++) {
            float r = (float) Math.toRadians(i * 0.25F);
            float hx = PIVX - Mth.sin(r) * ARM, hz = PIVZ - Mth.cos(r) * ARM;
            REACH[i] = (float) Math.hypot(hx - CX, hz - CZ);
        }
    }

    public TurntableRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(TurntableBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null) return;
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.1))) return; // (hidden behind walls: nothing to see)
        ItemStack rec = be.record();
        boolean has = !rec.isEmpty() && !be.source().isEmpty();
        VideoPlayer player = has ? TvPlayers.get(be) : null; // (its sound: started here, played by TvPlayers)
        long dur = player == null ? 0 : player.duration();
        // (played through: the arm back on its rest, the platter stopping - as a real one does at a record's end)
        boolean over = has && dur > 0 && be.position(pt) >= dur && player.atLast();
        long pos = be.position(pt);
        // (turning from the moment a record's on: the music comes once the needle's down)
        boolean playing = has && !over && !be.paused();
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(TurntableBlock.FACING).toYRot() + 180.0F));
        pose.translate(-0.5F, 0, -0.5F);
        pose.scale(PX, PX, PX); // (from here on: pixels)

        // its spin: kept per turntable, slowing to a stop and starting up as a real one does
        float[] arm = be.anim;
        long now = System.nanoTime();
        long last = be.animLast;
        be.animLast = now;
        float dt = last == 0 ? 0 : Math.min(0.1F, (now - last) / 1e9F);
        float speed = arm[2];
        speed += ((playing ? 200.0F : 0.0F) - speed) * Math.min(1, dt * 2.5F);
        arm[2] = speed;
        arm[1] = (arm[1] + speed * dt) % 360.0F;

        // the platter: its rim (strobe dots) and its mat
        pose.pushPose();
        pose.translate(CX, 0, CZ);
        pose.mulPose(Axis.YP.rotationDegrees(-arm[1]));
        pose.mulPose(Axis.XP.rotationDegrees(-90)); // (its discs drawn in XY: laid flat, facing up)
        VertexConsumer metal = buffers.getBuffer(RenderType.entityCutoutNoCull(METAL));
        RecordDraw.rim(metal, pose.last(), 0, 0, PR, 3.1F, 3.9F, light, overlay);
        VertexConsumer mat = buffers.getBuffer(RenderType.entityCutoutNoCull(PLATTER));
        RecordDraw.disc(mat, pose.last(), 0, 0, PR, 3.9F, true, light, overlay);
        if (has) {
            RecordDraw.record(buffers, pose.last(), rec, 0, 0, RR, 4.0F, 0.12F, light, overlay);
        }
        // the spindle
        RecordDraw.box(buffers.getBuffer(RenderType.entityCutoutNoCull(METAL)), pose.last(), -0.18F, -0.18F, 3.9F, 0.18F, 0.18F, 4.6F, 0, 0, 0.25F, 0.25F, light, overlay);
        pose.popPose();

        // the tone arm: where it should be - at rest, or on the record, its place across it as far along as the song is
        float target = 0, down = 0;
        if (has && !over) {
            long p = Math.max(0, pos);
            float along = dur > 0 ? Mth.clamp(p / (float) dur, 0, 1) : (p % 240000) / 240000.0F;
            target = angleFor(4.8F - 2.6F * along);
            down = pos > -350 ? 1 : 0; // (the needle lowered just before the music)
        }
        arm[0] += (target - arm[0]) * Math.min(1, dt * 3);
        float lowered = Math.abs(arm[0] - target) < 1.5F ? down : 0;
        pose.pushPose();
        pose.translate(PIVX, 4.9F - 0.35F * lowered, PIVZ);
        pose.mulPose(Axis.YP.rotationDegrees(arm[0]));
        VertexConsumer m = buffers.getBuffer(RenderType.entityCutoutNoCull(METAL));
        RecordDraw.box(m, pose.last(), -0.17F, -0.15F, -ARM + 0.6F, 0.17F, 0.19F, 0.4F, 0, 0, 0.25F, 1, light, overlay);         // (its tube)
        RecordDraw.box(m, pose.last(), -0.55F, -0.45F, -ARM - 0.3F, 0.55F, 0.15F, -ARM + 0.9F, 0.5F, 0, 1, 0.5F, light, overlay); // (its head)
        RecordDraw.box(m, pose.last(), -0.12F, -0.75F, -ARM - 0.15F, 0.12F, -0.45F, -ARM + 0.2F, 0, 0.75F, 0.25F, 1, light, overlay); // (its stylus)
        RecordDraw.box(m, pose.last(), -0.6F, -0.3F, 0.6F, 0.6F, 0.5F, 1.9F, 0.5F, 0.5F, 1, 1, light, overlay);                    // (its counterweight)
        pose.popPose();

        // the cover on its stand at the back
        if (!rec.isEmpty()) {
            VertexConsumer c = buffers.getBuffer(RenderType.entityCutoutNoCull(RecordDraw.label(rec)));
            RecordDraw.quad(c, pose.last(), 4.8F, 3.6F, 13.15F, 1.6F, 3.6F, 13.15F, 1.6F, 6.8F, 13.15F, 4.8F, 6.8F, 13.15F, 0, 0, -1, 0, 0, 1, 1, light, overlay);
        }
        pose.popPose();
    }

    /** The arm's angle (degrees, inward) for its head to sit this far from the platter's middle. */
    private static float angleFor(float radius) {
        float best = 0, bestErr = Float.MAX_VALUE;
        for (int i = 0; i <= 240; i++) {
            float err = Math.abs(REACH[i] - radius);
            if (err < bestErr) {
                bestErr = err;
                best = i * 0.25F;
            }
        }
        return best;
    }

    @Override
    public boolean shouldRenderOffScreen(TurntableBlockEntity be) {
        return false;
    }
}
