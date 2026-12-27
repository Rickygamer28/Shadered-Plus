package com.example.skyblocks.client;

import com.example.skyblocks.ModItems;
import com.example.skyblocks.RecordCrateBlock;
import com.example.skyblocks.RecordCrateBlockEntity;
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
import net.minecraft.world.item.ItemStack;

/**
 * A record crate's records, flipped through as by hand: those already looked at flopped forward against the front,
 * the one showing - and those behind it - leaning back, its cover in full view. A flip swings the showing one forward
 * on its bottom edge with a little bounce as it lands on the others; past the last, they're all swept back upright,
 * back ones first.
 */
public class RecordCrateRenderer implements BlockEntityRenderer<RecordCrateBlockEntity> {
    private static final float PX = 1.0F / 16;
    /** Flipped forward; leaning back (degrees: forward is negative). */
    private static final float FORWARD = -24, BACK = 9;
    private static final Map<BlockPos, Anim> ANIMS = new HashMap<>();

    /** Each record's swing: its angle, its speed, when it may start moving, and what was showing last time. */
    private static final class Anim {
        final float[] angle = new float[RecordCrateBlockEntity.SIZE], speed = new float[RecordCrateBlockEntity.SIZE];
        final long[] wait = new long[RecordCrateBlockEntity.SIZE];
        int shown = -1;
        long last;
    }

    public RecordCrateRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(RecordCrateBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        int n = be.count();
        if (n == 0) return;
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.4))) return; // (hidden behind walls: nothing to see)

        int shown = be.shown();
        Anim a = ANIMS.computeIfAbsent(be.getBlockPos().immutable(), k -> new Anim());
        long now = System.nanoTime();
        if (a.shown < 0) {
            // (first seen: as they are, no swing)
            for (int i = 0; i < n; i++) a.angle[i] = i < shown ? FORWARD : BACK;
        } else if (shown < a.shown) {
            // (round to the first again: swept back, the back ones first)
            for (int i = 0; i < a.shown; i++) a.wait[i] = now + (long) ((a.shown - 1 - i) * 45e6);
        }
        a.shown = shown;
        float dt = a.last == 0 ? 0 : Math.min(0.05F, (now - a.last) / 1e9F);
        a.last = now;
        for (int i = 0; i < n; i++) {
            float target = i < shown ? FORWARD : BACK;
            if (now < a.wait[i]) continue;
            // (a spring, a little under-damped: it swings over, lands, and settles with a small bounce)
            for (float left = dt; left > 0; left -= 0.005F) {
                float step = Math.min(0.005F, left);
                float acc = 260 * (target - a.angle[i]) - 20 * a.speed[i];
                a.speed[i] += acc * step;
                a.angle[i] += a.speed[i] * step;
            }
        }
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(RecordCrateBlock.FACING).toYRot() + 180.0F));
        pose.translate(-0.5F, 0, -0.5F);
        pose.scale(PX, PX, PX);
        for (int i = 0; i < n; i++) {
            ItemStack s = be.get(i);
            float z = 3.2F + i * 1.05F;
            pose.pushPose();
            pose.translate(8, 1, z);
            // (a flipped one lifts a touch at the top of its swing, as a hand tips it over)
            float mid = Math.max(0, 1 - Math.abs(a.angle[i] - (FORWARD + BACK) / 2) / ((BACK - FORWARD) / 2));
            pose.translate(0, mid * 0.6F, 0);
            pose.mulPose(Axis.XP.rotationDegrees(a.angle[i]));
            sleeve(buffers, pose, s, light, overlay);
            pose.popPose();
        }
        pose.popPose();
    }

    /** A sleeve, 11 x 11, standing up from its bottom edge (its middle at x 0), the cover on its front and back. */
    private static void sleeve(MultiBufferSource buffers, PoseStack pose, ItemStack s, int light, int overlay) {
        float h = 11, w = 5.5F, t = 0.18F;
        boolean blank = s.is(ModItems.BLANK_RECORD.get());
        ResourceLocation cover = blank ? RecordDraw.SLEEVE : RecordDraw.label(s);
        if (cover == RecordDraw.PLAIN_LABEL) cover = RecordDraw.SLEEVE;
        PoseStack.Pose p = pose.last();
        VertexConsumer c = buffers.getBuffer(RenderType.entityCutoutNoCull(cover));
        RecordDraw.quad(c, p, w, 0, -t, -w, 0, -t, -w, h, -t, w, h, -t, 0, 0, -1, 0, 0, 1, 1, light, overlay);
        RecordDraw.quad(c, p, -w, 0, t, w, 0, t, w, h, t, -w, h, t, 0, 0, 1, 0, 0, 1, 1, light, overlay);
        VertexConsumer e = buffers.getBuffer(RenderType.entityCutoutNoCull(RecordDraw.SLEEVE));
        // (its edges: the sleeve's card)
        RecordDraw.quad(e, p, -w, h, -t, w, h, -t, w, h, t, -w, h, t, 0, 1, 0, 0.0F, 0.0F, 1.0F, 0.03F, light, overlay);
        RecordDraw.quad(e, p, -w, 0, t, -w, 0, -t, -w, h, -t, -w, h, t, -1, 0, 0, 0.0F, 0.0F, 0.03F, 1.0F, light, overlay);
        RecordDraw.quad(e, p, w, 0, -t, w, 0, t, w, h, t, w, h, -t, 1, 0, 0, 0.0F, 0.0F, 0.03F, 1.0F, light, overlay);
    }
}
