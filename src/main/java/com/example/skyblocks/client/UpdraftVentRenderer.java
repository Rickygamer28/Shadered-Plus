package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.UpdraftVentBlock;
import com.example.skyblocks.UpdraftVentBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * An updraft vent (UpdraftVentBlock): its fan turning under its grate, and the wind it blows - faint streaks rising up
 * its column, fading out at its top.
 */
public class UpdraftVentRenderer implements BlockEntityRenderer<UpdraftVentBlockEntity> {
    private static final ResourceLocation FAN = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/updraft_fan.png");
    private static final ResourceLocation STREAK = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/updraft_streak.png");
    /** Its streaks: where in the block (x, z), how fast, how wide, each its own. */
    private static final float[][] STREAKS = {{0.3F, 0.35F, 1.0F, 0.09F}, {0.68F, 0.3F, 1.3F, 0.07F}, {0.5F, 0.62F, 0.85F, 0.1F},
            {0.25F, 0.72F, 1.15F, 0.06F}, {0.74F, 0.7F, 0.95F, 0.08F}};

    public UpdraftVentRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(UpdraftVentBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null || !(be.getBlockState().getBlock() instanceof UpdraftVentBlock)) return;
        int h = be.column;
        if (!EntitySightCulling.inView(new AABB(be.getBlockPos()).expandTowards(0, h, 0))) return;
        // the fan, under the grate
        pose.pushPose();
        pose.translate(0.5, 9.0 / 16, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, be.oFan, be.fan)));
        VertexConsumer fan = buffers.getBuffer(RenderType.entityCutoutNoCull(FAN));
        PoseStack.Pose fp = pose.last();
        int below = net.minecraft.client.renderer.LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        vertex(fan, fp, -0.45F, 0, -0.45F, 0, 0, 255, below, 0, 1, 0);
        vertex(fan, fp, -0.45F, 0, 0.45F, 0, 1, 255, below, 0, 1, 0);
        vertex(fan, fp, 0.45F, 0, 0.45F, 1, 1, 255, below, 0, 1, 0);
        vertex(fan, fp, 0.45F, 0, -0.45F, 1, 0, 255, below, 0, 1, 0);
        pose.popPose();
        if (be.getBlockState().getValue(UpdraftVentBlock.POWERED) || h <= 0 || be.speed < 0.05F) return;
        // its wind: streaks up the column, two crossed planes each, scrolling up, fading towards the top
        float t = (be.getLevel().getGameTime() + partialTick) / 20.0F;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(STREAK));
        PoseStack.Pose p = pose.last();
        float top = 1.0F + h, a0 = 0.46F * be.speed;
        double cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(be.getBlockPos().getCenter());
        if (cam > 64 * 64) return;
        for (float[] s : STREAKS) {
            float v = -t * s[2] * 1.6F, rep = h / 3.0F; // (its dashes three blocks apart)
            for (int q = 0; q < 2; q++) {
                float dx = q == 0 ? s[3] : 0, dz = q == 0 ? 0 : s[3];
                int base = (int) (a0 * 255), tip = 0;
                vertex(vc, p, s[0] - dx, 1.0F, s[1] - dz, 0, v + rep, base, LightTexture.FULL_BRIGHT, 0, 0, 1);
                vertex(vc, p, s[0] + dx, 1.0F, s[1] + dz, 1, v + rep, base, LightTexture.FULL_BRIGHT, 0, 0, 1);
                vertex(vc, p, s[0] + dx, top, s[1] + dz, 1, v, tip, LightTexture.FULL_BRIGHT, 0, 0, 1);
                vertex(vc, p, s[0] - dx, top, s[1] - dz, 0, v, tip, LightTexture.FULL_BRIGHT, 0, 0, 1);
            }
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, int a, int light, float nx, float ny, float nz) {
        vc.addVertex(p, x, y, z).setColor(255, 255, 255, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    @Override
    public boolean shouldRenderOffScreen(UpdraftVentBlockEntity be) {
        return true; // (its column reaches well above it)
    }

    @Override
    public AABB getRenderBoundingBox(UpdraftVentBlockEntity be) {
        return new AABB(be.getBlockPos()).expandTowards(0, 1 + be.column, 0);
    }
}
