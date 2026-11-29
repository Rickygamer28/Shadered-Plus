package com.example.skyblocks.client;

import com.example.skyblocks.ModItems;
import com.example.skyblocks.RecordCrateBlock;
import com.example.skyblocks.RecordCrateBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * A record crate's records: sleeves standing on end, their covers on them - the front one leaning forward to show its
 * cover, the rest upright behind it, a little of each showing above the one in front.
 */
public class RecordCrateRenderer implements BlockEntityRenderer<RecordCrateBlockEntity> {
    private static final float PX = 1.0F / 16;

    public RecordCrateRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(RecordCrateBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        int n = be.count();
        if (n == 0) return;
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(RecordCrateBlock.FACING).toYRot() + 180.0F));
        pose.translate(-0.5F, 0, -0.5F);
        pose.scale(PX, PX, PX);
        // (back to front, so the front one's drawn last)
        for (int i = n - 1; i >= 0; i--) {
            ItemStack s = be.get(i);
            float z = 3.2F + i * 1.05F;
            pose.pushPose();
            pose.translate(8, 1, z);
            pose.mulPose(Axis.XP.rotationDegrees(i == 0 ? -22 : -4 - (i % 3)));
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
