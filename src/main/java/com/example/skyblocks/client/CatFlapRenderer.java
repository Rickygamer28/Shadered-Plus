package com.example.skyblocks.client;

import com.example.skyblocks.CatFlapBlock;
import com.example.skyblocks.CatFlapBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A cat flap's little door, on both faces: swung smoothly out as a cat pushes through, and when it's let go swinging
 * back - past shut and back, smaller each time - till it hangs still.
 */
public class CatFlapRenderer implements BlockEntityRenderer<CatFlapBlockEntity> {
    private static final ResourceLocation DOOR = ResourceLocation.fromNamespaceAndPath("skyblocks", "block/cat_flap_door");
    /** (Its door's texture, looked up once - again after a resource reload.) */
    private static TextureAtlasSprite doorSprite;

    public static void forgetSprites() {
        doorSprite = null;
        lockSprites = null;
    }
    /** How far it swings out, pushed open (degrees). */
    private static final float OPEN = 70.0F;
    private static final float X0 = 4 / 16F, X1 = 12 / 16F, Y0 = 1.25F / 16, HINGE = 8.25F / 16;

    public CatFlapRenderer(BlockEntityRendererProvider.Context context) {}

    /** How far it's swung out now (degrees). */
    private static float angle(CatFlapBlockEntity be, boolean open) {
        long now = System.nanoTime();
        if (open != be.lastOpen) {
            be.swingFrom = angleAt(be, now);
            be.lastOpen = open;
            be.changedAt = now;
        }
        return angleAt(be, now);
    }

    static float angleAt(CatFlapBlockEntity be, long now) {
        if (be.changedAt == 0) return be.lastOpen ? OPEN : 0; // (as it was found)
        float t = (now - be.changedAt) / 1.0e9F;
        if (be.lastOpen) return be.swingFrom + (OPEN - be.swingFrom) * (1 - (float) Math.exp(-t * 14)); // (pushed open)
        if (t > 2.0F) return 0;
        return be.swingFrom * (float) Math.exp(-t * 4.5F) * (float) Math.cos(t * 13); // (let go: swinging back and forth, settling)
    }

    @Override
    public void render(CatFlapBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState st = be.getBlockState();
        if (be.getLevel() == null || !(st.getBlock() instanceof CatFlapBlock)) return;
        float a = angle(be, st.getValue(CatFlapBlock.OPEN));
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.5, 0, 0.5))) return;
        Direction facing = st.getValue(CatFlapBlock.FACING);
        TextureAtlasSprite door = doorSprite;
        if (door == null) doorSprite = door = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS).getSprite(DOOR);
        VertexConsumer v = buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() + 180.0F)); // (as its model's turned: its front to the north)
        pose.translate(-0.5F, 0, -0.5F);
        // one flap through the wall: swung out of the front (a > 0), or back through and out of the back (a < 0) - the other
        // side's door hanging flat meanwhile
        door(pose, v, door, -0.1F / 16, -0.25F / 16, Math.max(a, 0), LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing)));
        door(pose, v, door, 16.1F / 16, 16.25F / 16, Math.min(a, 0), LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing.getOpposite())));
        if (st.getValue(CatFlapBlock.LOCKED)) { // (locked: an iron bolt shot across the foot of its door, both sides, a red tab on it)
            TextureAtlasSprite[] lock = lockSprites;
            if (lock == null) {
                var atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
                lockSprites = lock = new TextureAtlasSprite[] {atlas.getSprite(ResourceLocation.withDefaultNamespace("block/iron_block")),
                        atlas.getSprite(ResourceLocation.withDefaultNamespace("block/redstone_block"))};
            }
            int front = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing)),
                    back = LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().relative(facing.getOpposite()));
            bolt(pose, v, lock, -0.5F / 16, -0.12F / 16, front);
            bolt(pose, v, lock, 16.12F / 16, 16.5F / 16, back);
        }
        pose.popPose();
    }

    private static TextureAtlasSprite[] lockSprites;

    /** The bolt: a bar of iron across the door's foot, from z0 to z1 (its plate on the wall beside it), a red tab in its middle. */
    private static void bolt(PoseStack pose, VertexConsumer v, TextureAtlasSprite[] s, float z0, float z1, int light) {
        PoseStack.Pose p = pose.last();
        float y0 = 3.1F / 16, y1 = 4.5F / 16, out = z0 < 0 ? -0.3F / 16 : 0.3F / 16; // (the tab standing proud of the bar)
        cube(v, p, s[0], 2.4F / 16, y0, z0, 13.6F / 16, y1, z1, light, 0.6F);
        cube(v, p, s[1], 7.0F / 16, y0 - 0.3F / 16, Math.min(z0, z0 + out), 9.0F / 16, y1 + 0.9F / 16, Math.max(z1, z1 + out), light, 1.0F);
    }

    private static void cube(VertexConsumer v, PoseStack.Pose p, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int light,
                             float shade) {
        float u0 = s.getU(0.3F), u1 = s.getU(0.7F), va = s.getV(0.3F), vb = s.getV(0.7F);
        float[][] f = {{x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, 0, 0, -1}, {x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, 0, 0, 1},
                {x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0}, {x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, -1, 0},
                {x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, -1, 0, 0}, {x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, 1, 0, 0}};
        float[][] uv = {{u0, vb}, {u1, vb}, {u1, va}, {u0, va}};
        for (float[] q : f) {
            float k = shade * (q[13] > 0 ? 1.0F : q[13] < 0 ? 0.55F : q[14] != 0 ? 0.85F : 0.7F);
            int c = 0xFF000000 | (int) (255 * k) << 16 | (int) (255 * k) << 8 | (int) (255 * k);
            for (int i = 0; i < 4; i++) {
                v.addVertex(p, q[i * 3], q[i * 3 + 1], q[i * 3 + 2]).setColor(c).setUv(uv[i][0], uv[i][1]).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(p, q[12], q[13], q[14]);
            }
        }
    }

    /** A door flat at z (hinged along its top, at hingeZ), swung this far about it, both its faces. */
    private static void door(PoseStack pose, VertexConsumer v, TextureAtlasSprite s, float z, float hingeZ, float angle, int light) {
        pose.pushPose();
        pose.translate(0, HINGE, hingeZ);
        pose.mulPose(Axis.XP.rotationDegrees(angle));
        pose.translate(0, -HINGE, -hingeZ);
        PoseStack.Pose p = pose.last();
        // (its picture as the model had it: x 4-12, y 1.25-8.25 of the texture)
        float u0 = s.getU(4 / 16F), u1 = s.getU(12 / 16F), v0 = s.getV(7.75F / 16), v1 = s.getV(14.75F / 16);
        quad(v, p, X1, Y0, X0, HINGE, z, u0, v1, u1, v0, light, -1);
        quad(v, p, X0, Y0, X1, HINGE, z, u0, v1, u1, v0, light, 1);
        pose.popPose();
    }

    /** From (xa, ya) to (xb, yb) at z, the texture's (u0, va)... facing -z (side -1) or +z. */
    private static void quad(VertexConsumer v, PoseStack.Pose p, float xa, float ya, float xb, float yb, float z, float u0, float va, float u1, float vb,
                             int light, int side) {
        v.addVertex(p, xa, ya, z).setColor(-1).setUv(u0, va).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0, side);
        v.addVertex(p, xb, ya, z).setColor(-1).setUv(u1, va).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0, side);
        v.addVertex(p, xb, yb, z).setColor(-1).setUv(u1, vb).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0, side);
        v.addVertex(p, xa, yb, z).setColor(-1).setUv(u0, vb).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 0, side);
    }
}
