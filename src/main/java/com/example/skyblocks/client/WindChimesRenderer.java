package com.example.skyblocks.client;

import com.example.skyblocks.WindChimesBlock;
import com.example.skyblocks.WindChimesBlockEntity;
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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Wind chimes: a wooden disc, eight metal tubes hanging round it on threads (the longest the lowest note), a striker in
 * their middle and a sail below it catching the wind - hung from the ceiling, or from a little hook on a stand. Each tube
 * swings when it's struck (ChimesSound: as it's heard) and gleams for a moment; all of them sway with the wind.
 */
public class WindChimesRenderer implements BlockEntityRenderer<WindChimesBlockEntity> {
    private static final float TOP = 0.9F, RING = 0.2F;

    public WindChimesRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public AABB getRenderBoundingBox(WindChimesBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(0.3);
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace(name));
    }

    @Override
    public void render(WindChimesBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null || !EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (or hidden behind walls)
        // the swing: each tube a damped pendulum
        long now = System.nanoTime();
        float dt = be.lastFrame == 0 ? 0 : Math.min(0.05F, (now - be.lastFrame) / 1e9F);
        be.lastFrame = now;
        float t = level.getGameTime() + partialTick;
        float wind = 0.6F + 0.6F * level.getRainLevel(partialTick) + 1.2F * level.getThunderLevel(partialTick);
        for (int i = 0; i < WindChimesBlock.TUBES; i++) {
            float k = 40.0F, damp = 2.2F;
            be.swingV[i] += (-k * be.swing[i] - damp * be.swingV[i]) * dt;
            be.swing[i] += be.swingV[i] * dt;
            be.swing[i] = Mth.clamp(be.swing[i], -0.6F, 0.6F);
            be.glow[i] = Math.max(0.0F, be.glow[i] - dt * 1.6F);
        }
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        // (its tubes: metal as ever, bamboo or glass - WindChimesBlockEntity.material)
        TextureAtlasSprite tube = sprite(be.material() == 1 ? "block/bamboo_block" : be.material() == 2 ? "block/light_blue_stained_glass" : "block/iron_block");
        TextureAtlasSprite wood = sprite("block/dark_oak_planks"), metal = sprite("block/iron_block"), thread = sprite("block/white_wool"),
                sail = sprite("block/oak_planks"), gold = sprite("block/gold_block");
        boolean hanging = be.getBlockState().getValue(WindChimesBlock.HANGING);
        pose.pushPose();
        pose.translate(0.5F, 0.0F, 0.5F);
        if (!hanging) {
            // the stand: a post at the back, an arm over to the middle, a hook
            box(pose, vc, wood, -0.04F, 0.0F, 0.33F, 0.04F, 1.02F, 0.41F, light, 1.0F);
            box(pose, vc, wood, -0.03F, 0.96F, -0.03F, 0.03F, 1.02F, 0.41F, light, 1.0F);
            box(pose, vc, wood, -0.12F, 0.0F, 0.25F, 0.12F, 0.05F, 0.49F, light, 1.0F);
        } else {
            box(pose, vc, metal, -0.012F, TOP, -0.012F, 0.012F, 1.0F, 0.012F, light, 0.8F); // (its chain up to the ceiling)
        }
        // the whole set sways a little in the wind
        float sway = Mth.sin(t * 0.07F) * 2.0F * wind + Mth.sin(t * 0.19F + 1.0F) * 1.0F * wind;
        pose.translate(0.0F, TOP, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(sway));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.cos(t * 0.05F) * 1.5F * wind));
        // its disc, and what it hangs by - up from the disc to the ceiling's chain or the stand's arm (no gap over it)
        disc(pose, vc, wood, 0.27F, -0.04F, 0.0F, light);
        box(pose, vc, metal, -0.012F, -0.045F, -0.012F, 0.012F, hanging ? 0.1F : 0.075F, 0.012F, light, 0.8F);
        if (!hanging) box(pose, vc, metal, -0.03F, 0.045F, -0.03F, 0.03F, 0.075F, 0.03F, light, 0.9F); // (the hook's eye)
        // the tubes
        for (int i = 0; i < WindChimesBlock.TUBES; i++) {
            double a = i * (Math.PI * 2 / WindChimesBlock.TUBES);
            float x = (float) Math.cos(a) * RING, z = (float) Math.sin(a) * RING;
            float len = 0.62F - i * (0.3F / (WindChimesBlock.TUBES - 1));
            float threadLen = 0.07F;
            pose.pushPose();
            pose.translate(x, -0.04F, z);
            float swing = be.swing[i] * 40.0F + Mth.sin(t * 0.13F + i * 1.7F) * 2.5F * wind;
            // (swinging out from the middle, as the striker knocks it)
            pose.mulPose(Axis.YP.rotation((float) -a));
            pose.mulPose(Axis.ZP.rotationDegrees(swing));
            box(pose, vc, thread, -0.004F, -threadLen, -0.004F, 0.004F, 0.0F, 0.004F, light, 1.0F);
            float glow = be.glow[i];
            int lit = glow > 0.05F ? LightTexture.pack(15, 15) : light;
            float bright = 0.85F + 0.15F * glow;
            prism(pose, vc, glow > 0.3F ? gold : tube, 0.022F, -threadLen - len, -threadLen, lit, bright);
            pose.popPose();
        }
        // the striker, and the sail it hangs over
        float strike = Mth.sin(t * 0.09F) * 6.0F * wind;
        pose.mulPose(Axis.XP.rotationDegrees(strike));
        box(pose, vc, thread, -0.004F, -0.395F, -0.004F, 0.004F, -0.04F, 0.004F, light, 1.0F);
        disc(pose, vc, wood, 0.07F, -0.39F, -0.36F, light);
        box(pose, vc, thread, -0.004F, -0.62F, -0.004F, 0.004F, -0.39F, 0.004F, light, 1.0F);
        box(pose, vc, sail, -0.07F, -0.8F, -0.006F, 0.07F, -0.62F, 0.006F, light, 1.0F);
        pose.popPose();
    }

    /** A box (its corners), every face from the sprite. */
    private static void box(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int light, float c) {
        PoseStack.Pose p = pose.last();
        float u0 = s.getU0(), u1 = s.getU(0.5F), v0 = s.getV0(), v1 = s.getV(0.5F);
        quad(p, vc, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, 0, 1, 0, light, c);
        quad(p, vc, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u0, v0, u1, v1, 0, -1, 0, light, c * 0.6F);
        quad(p, vc, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0, 0, 1, light, c * 0.8F);
        quad(p, vc, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, u0, v0, u1, v1, 0, 0, -1, light, c * 0.8F);
        quad(p, vc, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, u0, v0, u1, v1, 1, 0, 0, light, c * 0.7F);
        quad(p, vc, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, u0, v0, u1, v1, -1, 0, 0, light, c * 0.7F);
    }

    /** A six-sided tube, radius r, from y0 up to y1. */
    private static void prism(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float r, float y0, float y1, int light, float c) {
        PoseStack.Pose p = pose.last();
        for (int i = 0; i < 6; i++) {
            double a0 = i * Math.PI / 3, a1 = (i + 1) * Math.PI / 3, am = (a0 + a1) / 2;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r, x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float shade = c * (0.75F + 0.25F * (float) Math.cos(am - 0.8));
            float u0 = s.getU(i / 6.0F * 0.5F), u1 = s.getU((i + 1) / 6.0F * 0.5F);
            quad(p, vc, x0, y1, z0, x1, y1, z1, x1, y0, z1, x0, y0, z0, u0, s.getV0(), u1, s.getV1(), (float) Math.cos(am), 0, (float) Math.sin(am), light, shade);
        }
        // its ends
        float u0 = s.getU0(), u1 = s.getU(0.2F), v0 = s.getV0(), v1 = s.getV(0.2F);
        quad(p, vc, -r, y1, -r, r, y1, -r, r, y1, r, -r, y1, r, u0, v0, u1, v1, 0, 1, 0, light, c);
        quad(p, vc, -r, y0, r, r, y0, r, r, y0, -r, -r, y0, -r, u0, v0, u1, v1, 0, -1, 0, light, c * 0.6F);
    }

    /** A flat round disc (12 sides) of thickness 0.03, radius r, its top at y; x offset. */
    private static void disc(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float r, float y, float unused, int light) {
        PoseStack.Pose p = pose.last();
        float y0 = y - 0.03F;
        for (int i = 0; i < 12; i++) {
            double a0 = i * Math.PI / 6, a1 = (i + 1) * Math.PI / 6;
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r, x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float u0 = s.getU(0.5F), v0 = s.getV(0.5F), u1 = s.getU(0.5F + 0.4F * (float) Math.cos(a0)), v1 = s.getV(0.5F + 0.4F * (float) Math.sin(a0));
            float u2 = s.getU(0.5F + 0.4F * (float) Math.cos(a1)), v2 = s.getV(0.5F + 0.4F * (float) Math.sin(a1));
            vert(p, vc, 0, y, 0, u0, v0, 0, 1, 0, light, 1.0F);
            vert(p, vc, x1, y, z1, u2, v2, 0, 1, 0, light, 1.0F);
            vert(p, vc, x0, y, z0, u1, v1, 0, 1, 0, light, 1.0F);
            vert(p, vc, 0, y, 0, u0, v0, 0, 1, 0, light, 1.0F);
            vert(p, vc, 0, y0, 0, u0, v0, 0, -1, 0, light, 0.6F);
            vert(p, vc, x0, y0, z0, u1, v1, 0, -1, 0, light, 0.6F);
            vert(p, vc, x1, y0, z1, u2, v2, 0, -1, 0, light, 0.6F);
            vert(p, vc, 0, y0, 0, u0, v0, 0, -1, 0, light, 0.6F);
            float am = (float) ((a0 + a1) / 2);
            quad(p, vc, x0, y, z0, x1, y, z1, x1, y0, z1, x0, y0, z0, s.getU0(), s.getV0(), s.getU(0.1F), s.getV(0.05F), (float) Math.cos(am), 0, (float) Math.sin(am), light, 0.8F);
        }
    }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float u0, float v0, float u1, float v1, float nx, float ny, float nz, int light, float c) {
        vert(p, vc, x0, y0, z0, u0, v0, nx, ny, nz, light, c);
        vert(p, vc, x1, y1, z1, u1, v0, nx, ny, nz, light, c);
        vert(p, vc, x2, y2, z2, u1, v1, nx, ny, nz, light, c);
        vert(p, vc, x3, y3, z3, u0, v1, nx, ny, nz, light, c);
    }

    private static void vert(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, float c) {
        vc.addVertex(p, x, y, z).setColor(c, c, c, 1.0F).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
