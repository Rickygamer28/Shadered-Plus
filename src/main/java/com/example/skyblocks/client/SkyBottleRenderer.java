package com.example.skyblocks.client;

import com.example.skyblocks.SkyBottleBlock;
import com.example.skyblocks.SkyBottleBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

/** A bottle of sky: its sky inside the glass - a window into it, the bottle's shape. */
public class SkyBottleRenderer implements BlockEntityRenderer<SkyBottleBlockEntity> {
    private final SkyWindow.Quads quads = new SkyWindow.Quads();

    public SkyBottleRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SkyBottleBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()))) return;
        RenderType window = SkyWindow.type(be.sky().name(), "NORMAL");
        if (window == null) return;
        boolean hung = be.getBlockState().getValue(SkyBottleBlock.HANGING);
        float lift = hung ? 2.0F / 16 : 0.0F;
        // (just inside the glass: its body, and up into its shoulders)
        float x0 = 5.4F / 16, x1 = 10.6F / 16, y0 = 0.4F / 16 + lift, y1 = 7.6F / 16 + lift;
        quads.clear();
        box(x0, y0, x0, x1, y1, x1);
        box(6.4F / 16, y1, 6.4F / 16, 9.6F / 16, y1 + 0.9F / 16, 9.6F / 16);
        SkyWindow.draw(buffers, window, poseStack.last().pose(), quads.data, quads.count);
    }

    /** A box's six faces, each facing out. */
    private void box(float a, float b, float c, float d, float e, float f) {
        quads.add(a, b, c, a, e, c, d, e, c, d, b, c); // north
        quads.add(d, b, f, d, e, f, a, e, f, a, b, f); // south
        quads.add(a, b, f, a, e, f, a, e, c, a, b, c); // west
        quads.add(d, b, c, d, e, c, d, e, f, d, b, f); // east
        quads.add(a, e, c, a, e, f, d, e, f, d, e, c); // up
        quads.add(a, b, f, a, b, c, d, b, c, d, b, f); // down
    }
}
