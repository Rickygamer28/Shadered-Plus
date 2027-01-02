package com.example.skyblocks.client;

import com.example.skyblocks.DivingBoardBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A diving board's board: from the back of its stand out over the water, drawn bending - sagging a little at its end,
 * and after it's landed on, springing down and up and settling (harder the harder it was landed on).
 */
public class DivingBoardRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/block/diving_board.png");
    /** (As facing north: its back edge, where it's held at the stand's front, and its end - in the block's z.) */
    private static final float BACK = 1.0F, HOLD = 7.0F / 16, END = -15.0F / 16;
    private static final float X0 = 3.0F / 16, X1 = 13.0F / 16, THICK = 1.5F / 16, TOP = (float) (DivingBoardBlock.TOP / 16);
    private static final int SEGMENTS = 14;
    /** (Test: a flex as if landed on this long ago, ticks; -1 as it is.) */
    public static float testFlexAge = -1.0F;

    public DivingBoardRenderer(BlockEntityRendererProvider.Context context) {}

    /** How far down the board is at z (as facing north) - its sag, and its spring after a landing. */
    private static float drop(float z, float bend) {
        if (z >= HOLD) return 0.0F;
        float k = (HOLD - z) / (HOLD - END);
        return bend * k * k;
    }

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof DivingBoardBlock) || be.getLevel() == null) return;
        float age = testFlexAge >= 0 ? testFlexAge : be.getLevel().getGameTime() + partialTick - be.clientB;
        float hard = testFlexAge >= 0 ? 1.0F : be.clientA;
        float bend = 0.012F; // (its sag under its own weight)
        if (age >= 0 && age < 60) {
            // (pressed down as it's landed on, then springing back past level, a few times smaller - a damped spring)
            float amp = 0.07F + 0.16F * Math.min(1.0F, hard);
            bend += amp * (float) Math.exp(-age / 9.0) * (float) Math.cos(age * 0.75);
        }
        Direction facing = state.getValue(DivingBoardBlock.FACING);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - facing.toYRot()));
        pose.translate(-0.5, 0, -0.5);
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(TEXTURE));
        for (int i = 0; i < SEGMENTS; i++) {
            float z0 = BACK + (END - BACK) * i / SEGMENTS, z1 = BACK + (END - BACK) * (i + 1) / SEGMENTS;
            float t0 = TOP - drop(z0, bend), t1 = TOP - drop(z1, bend);
            float b0 = t0 - THICK, b1 = t1 - THICK;
            // (the texture along its length: 32 pixels down the board)
            float v0 = i / (float) SEGMENTS, v1 = (i + 1) / (float) SEGMENTS;
            float ny = 1.0F, nz = (t1 - t0) / Math.abs(z1 - z0); // (its top's slope: lit as it tilts)
            // top (grippy), bottom (white)
            quad(vc, p, light, X0, t0, z0, X1, t0, z0, X1, t1, z1, X0, t1, z1, 0.0F, v0, 0.625F, v1, 0, ny, -nz);
            quad(vc, p, light, X0, b1, z1, X1, b1, z1, X1, b0, z0, X0, b0, z0, 0.6875F, v1, 0.9375F, v0, 0, -1, 0);
            // its sides (white, with the edge line)
            quad(vc, p, light, X0, b0, z0, X0, t0, z0, X0, t1, z1, X0, b1, z1, 0.9375F, v0, 1.0F, v1, -1, 0, 0);
            quad(vc, p, light, X1, t0, z0, X1, b0, z0, X1, b1, z1, X1, t1, z1, 0.9375F, v0, 1.0F, v1, 1, 0, 0);
        }
        // its ends
        float te = TOP - drop(END, bend);
        quad(vc, p, light, X0, te - THICK, END, X0, te, END, X1, te, END, X1, te - THICK, END, 0.6875F, 0.95F, 0.9375F, 1.0F, 0, 0, -1);
        quad(vc, p, light, X1, TOP - THICK, BACK, X1, TOP, BACK, X0, TOP, BACK, X0, TOP - THICK, BACK, 0.6875F, 0.0F, 0.9375F, 0.05F, 0, 0, 1);
        pose.popPose();
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, int light, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, float u0, float v0, float u1, float v1,
                             float nx, float ny, float nz) {
        vc.addVertex(p, ax, ay, az).setColor(-1).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, bx, by, bz).setColor(-1).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, cx, cy, cz).setColor(-1).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, dx, dy, dz).setColor(-1).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    @Override
    public AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(1.0, 0.5, 1.0); // (its board reaches out over the next block)
    }
}
