package com.example.skyblocks.client;

import com.example.skyblocks.JumpPadBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A jump pad's glowing ring (JumpPadBlock): pulsing gently in its strength's colour (green, cyan, gold, magenta), a
 * second ring flaring out from it whenever it throws something up; dark while a redstone signal has it off.
 */
public class JumpPadRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    private static final ResourceLocation RING = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/jump_pad_ring.png");
    private static final int[] COLOURS = {0x55FF7A, 0x45E6FF, 0xFFC83C, 0xFF5AE6};

    public JumpPadRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (be.getLevel() == null || !state.hasProperty(JumpPadBlock.STRENGTH)) return;
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()))) return;
        boolean off = state.getValue(JumpPadBlock.POWERED);
        int c = off ? 0x404850 : COLOURS[state.getValue(JumpPadBlock.STRENGTH) - 1];
        float t = be.getLevel().getGameTime() + partialTick;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(RING));
        PoseStack.Pose p = pose.last();
        float pulse = off ? 0.0F : 0.5F + 0.5F * Mth.sin(t * 0.15F);
        ring(vc, p, 0.42F + 0.02F * pulse, c, off ? 0.5F : 0.8F + 0.2F * pulse, 4.05F / 16);
        if (!off) ring(vc, p, 0.5F, c, 0.22F + 0.12F * pulse, 4.07F / 16); // (a soft halo round it)
        float age = t - be.clientB;
        if (!off && age >= 0 && age < 14) { // (it just threw something up: a ring flaring out)
            float k = age / 14.0F;
            ring(vc, p, 0.45F + 0.5F * k, c, (1.0F - k) * (1.0F - k), 4.1F / 16 + k * 0.4F);
        }
    }

    /** A flat ring on the pad (its texture's ring), r out from its middle, at y. */
    private static void ring(VertexConsumer vc, PoseStack.Pose p, float r, int c, float a, float y) {
        int R = c >> 16 & 255, G = c >> 8 & 255, B = c & 255, A = Mth.clamp((int) (a * 255), 0, 255);
        float x0 = 0.5F - r, x1 = 0.5F + r;
        vertex(vc, p, x0, y, x0, 0, 0, R, G, B, A);
        vertex(vc, p, x0, y, x1, 0, 1, R, G, B, A);
        vertex(vc, p, x1, y, x1, 1, 1, R, G, B, A);
        vertex(vc, p, x1, y, x0, 1, 0, R, G, B, A);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, int r, int g, int b, int a) {
        vc.addVertex(p, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 1, 0);
    }
}
