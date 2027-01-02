package com.example.skyblocks.client;

import com.example.skyblocks.BeachColours;
import com.example.skyblocks.PoolLightBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A pool light's lens, glowing in its colour (or slowly going round the colours); under water, its glow spreading out
 * into the water in front of it, soft and wide.
 */
public class PoolLightRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    private static final ResourceLocation LENS = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/block/pool_light_lens.png");
    private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/pool_light_glow.png");
    /** How long round all the colours (ticks). */
    private static final float CYCLE = 480.0F;

    public PoolLightRenderer(BlockEntityRendererProvider.Context context) {}

    /** Its colour now (rgb). */
    static int colour(SimpleRenderedBlockEntity be, BlockState state, float partialTick) {
        if (!state.getValue(PoolLightBlock.CYCLE) || be.getLevel() == null) {
            return state.getValue(BeachColours.COLOR).getTextureDiffuseColor() & 0xFFFFFF;
        }
        float t = (be.getLevel().getGameTime() + partialTick) / CYCLE + (be.getBlockPos().hashCode() & 255) / 256.0F;
        return Mth.hsvToRgb(t - (float) Math.floor(t), 0.75F, 1.0F) & 0xFFFFFF;
    }

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof PoolLightBlock) || be.getLevel() == null) return;
        Direction f = state.getValue(PoolLightBlock.FACING);
        int rgb = colour(be, state, partialTick);
        // (a little lighter at its lens: most of it white-hot)
        int lens = 0xFF000000 | mix(rgb, 0xFFFFFF, 0.45F);
        Vector3f n = f.step();
        pose.pushPose();
        pose.translate(0.5 + n.x() * (-0.5 + 1.55 / 16), 0.5 + n.y() * (-0.5 + 1.55 / 16), 0.5 + n.z() * (-0.5 + 1.55 / 16));
        pose.mulPose(f.getRotation()); // (y up turned to face its way)
        PoseStack.Pose p = pose.last();
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(LENS));
        float r = 4.0F / 16;
        vc.addVertex(p, -r, 0, -r).setColor(lens).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 1, 0);
        vc.addVertex(p, -r, 0, r).setColor(lens).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 1, 0);
        vc.addVertex(p, r, 0, r).setColor(lens).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 1, 0);
        vc.addVertex(p, r, 0, -r).setColor(lens).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 1, 0);
        pose.popPose();
        // its glow, out into the water (none in air, nor in a shader pack's shadow)
        boolean wet = state.getValue(PoolLightBlock.WATERLOGGED) || be.getLevel().getFluidState(be.getBlockPos().relative(f)).is(FluidTags.WATER);
        if (!wet || com.example.skyblocks.client.iris.IrisCompat.renderingShadowPass()) return;
        Quaternionf facing = Minecraft.getInstance().gameRenderer.getMainCamera().rotation();
        VertexConsumer glow = buffers.getBuffer(RenderType.eyes(GLOW));
        sprite(glow, pose, facing, 0.5 + n.x() * 0.15, 0.5 + n.y() * 0.15, 0.5 + n.z() * 0.15, 0.9F, rgb, 1.0F);
        sprite(glow, pose, facing, 0.5 + n.x() * 0.9, 0.5 + n.y() * 0.9, 0.5 + n.z() * 0.9, 2.6F, rgb, 0.55F);
        sprite(glow, pose, facing, 0.5 + n.x() * 2.0, 0.5 + n.y() * 2.0, 0.5 + n.z() * 2.0, 4.6F, rgb, 0.24F);
    }

    /** A soft round glow facing the camera, of this size, in this colour this strong (added over what's behind). */
    private static void sprite(VertexConsumer vc, PoseStack pose, Quaternionf facing, double x, double y, double z, float size, int rgb, float k) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(facing);
        PoseStack.Pose p = pose.last();
        int c = 0xFF000000 | ((int) (((rgb >> 16) & 255) * k) << 16) | ((int) (((rgb >> 8) & 255) * k) << 8) | (int) ((rgb & 255) * k);
        float h = size / 2;
        vc.addVertex(p, -h, -h, 0).setColor(c).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(p, h, -h, 0).setColor(c).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(p, h, h, 0).setColor(c).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        vc.addVertex(p, -h, h, 0).setColor(c).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, 1);
        pose.popPose();
    }

    private static int mix(int a, int b, float k) {
        int r = (int) Mth.lerp(k, (a >> 16) & 255, (b >> 16) & 255), g = (int) Mth.lerp(k, (a >> 8) & 255, (b >> 8) & 255),
                bl = (int) Mth.lerp(k, a & 255, b & 255);
        return r << 16 | g << 8 | bl;
    }

    @Override
    public AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(3.0); // (its glow, reaching out into the water)
    }
}
