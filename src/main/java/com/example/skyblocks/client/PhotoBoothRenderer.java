package com.example.skyblocks.client;

import com.example.skyblocks.PhotoBoothBlock;
import com.example.skyblocks.PhotoBoothBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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
 * A photo booth's lights (PhotoBoothBlock): its marquee glowing softly over the front; counting down, three lamps lighting
 * one by one before each shot, then its two flash panels bursting white, fading.
 */
public class PhotoBoothRenderer implements BlockEntityRenderer<PhotoBoothBlockEntity> {
    private static final ResourceLocation GLOW = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/jump_pad_ring.png");
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/misc/white.png");

    public PhotoBoothRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(PhotoBoothBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be.getLevel() == null || !be.getBlockState().hasProperty(PhotoBoothBlock.FACING)) return;
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return;
        float now = be.getLevel().getGameTime() + partialTick;
        long started = be.startedAt();
        float t = started < 0 ? -1 : now - started;
        int shot = t < 0 ? -1 : (int) (t / PhotoBoothBlockEntity.APART);
        float into = t < 0 ? 0 : t - shot * PhotoBoothBlockEntity.APART;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - be.getBlockState().getValue(PhotoBoothBlock.FACING).toYRot()));
        // (as built facing north: its front towards -z, at z = -0.44 for the upper half)
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        PoseStack.Pose p = pose.last();
        float z = -6.5F / 16 - 0.003F;
        // the marquee: warm, breathing
        float breathe = 0.75F + 0.25F * Mth.sin(now * 0.08F);
        rect(vc, p, -5.0F / 16, 27.2F / 16, 5.0F / 16, 29.4F / 16, z, 255, 214, 120, (int) (140 * breathe));
        // the countdown lamps (over the lens), lighting one by one before each shot
        for (int i = 0; i < 3; i++) {
            boolean on = shot >= 0 && shot < PhotoBoothBlockEntity.SHOTS && into >= 20 * i;
            float x = (i - 1) * 2.2F / 16;
            int r = on ? 255 : 90, g = on ? (i == 2 ? 60 : 180) : 70, b = on ? 60 : 60;
            rect(vc, p, x - 0.7F / 16, 25.0F / 16, x + 0.7F / 16, 26.4F / 16, z, r, g, b, on ? 255 : 150);
        }
        // the flash: both panels bursting white just as each shot's taken, fading
        // (a shot's taken at the end of each interval: its flash fades over the start of the next - the last one's, after the session ends)
        if (t >= 0 && shot >= 1 && into < 8) {
            flash(buffers, p, z, 1.0F - into / 8.0F);
        } else if (t < 0 && now - be.endedAt < 8) {
            flash(buffers, p, z, 1.0F - (now - be.endedAt) / 8.0F);
        }
        pose.popPose();
    }

    private static void flash(MultiBufferSource buffers, PoseStack.Pose p, float z, float k) {
        if (k <= 0) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        int a = Mth.clamp((int) (255 * k), 0, 255);
        rect(vc, p, -6.2F / 16, 17.5F / 16, -3.2F / 16, 23.5F / 16, z - 0.001F, 255, 255, 250, a);
        rect(vc, p, 3.2F / 16, 17.5F / 16, 6.2F / 16, 23.5F / 16, z - 0.001F, 255, 255, 250, a);
        VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOW)); // (a soft burst of light round it)
        float s = 0.9F + 0.6F * (1 - k);
        rect(glow, p, -s, 1.3F - s, s, 1.3F + s, z - 0.02F, 255, 255, 245, (int) (a * 0.6F));
    }

    /** A flat lit rectangle facing out (-z). */
    private static void rect(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float x1, float y1, float z, int r, int g, int b, int a) {
        vc.addVertex(p, x1, y1, z).setColor(r, g, b, a).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, -1);
        vc.addVertex(p, x1, y0, z).setColor(r, g, b, a).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, -1);
        vc.addVertex(p, x0, y0, z).setColor(r, g, b, a).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, -1);
        vc.addVertex(p, x0, y1, z).setColor(r, g, b, a).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 0, -1);
    }

    @Override
    public AABB getRenderBoundingBox(PhotoBoothBlockEntity be) {
        return new AABB(be.getBlockPos()).expandTowards(0, 1, 0).inflate(1.0);
    }
}
