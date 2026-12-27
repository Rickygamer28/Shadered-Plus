package com.example.skyblocks.client;

import com.example.skyblocks.TrophyBlock;
import com.example.skyblocks.TrophyBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

/** A trophy's plaque: who, which game, what score - engraved on the front of its stand. */
public class TrophyRenderer implements BlockEntityRenderer<TrophyBlockEntity> {
    private final Font font;

    public TrophyRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public void render(TrophyBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getBlockState().getBlock() instanceof TrophyBlock)) {
            return;
        }
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()))) return; // (hidden behind walls)
        shine(be, poseStack, buffers);
        if (be.name().isEmpty()) {
            return;
        }
        Direction facing = be.getBlockState().getValue(TrophyBlock.FACING);
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot() + 180.0F)));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        line(poseStack, buffers, be.name(), 2.6F / 16, 0.0035F, 0xFF3A2400, light);
        line(poseStack, buffers, be.game() + " - " + be.score(), 1.3F / 16, 0.0025F, 0xFF5A3A00, light);
        poseStack.popPose();
    }

    // ---- its shine: now and then a glint of light twinkles on the cup, here and there over it ----

    /** Where a glint can catch (the model's pixels, before it's turned): round the rim, on the bowl, the handles. */
    private static final float[][] GLINTS = {{4.2F, 13.4F, 4.2F}, {11.8F, 13.4F, 4.2F}, {8.0F, 13.5F, 4.0F}, {5.0F, 11.5F, 4.5F}, {10.6F, 10.2F, 4.5F},
            {6.2F, 9.6F, 4.5F}, {3.0F, 11.8F, 7.2F}, {13.0F, 11.8F, 7.2F}, {11.8F, 13.4F, 11.8F}, {4.2F, 13.4F, 11.8F}, {8.0F, 4.0F, 4.0F}};
    private static final float EVERY = 2.6F, LASTS = 0.7F;

    private static void shine(TrophyBlockEntity be, PoseStack poseStack, MultiBufferSource buffers) {
        double t = LavaLampRenderer.seconds() + (be.getBlockPos().hashCode() & 1023) * 0.37;
        long slot = (long) Math.floor(t / EVERY);
        float age = (float) (t - slot * EVERY);
        if (GroupSevenTest.trophyShine()) age = LASTS * 0.5F; // (the render test: caught mid-twinkle)
        if (age > LASTS) return;
        long h = slot * 0x9E3779B97F4A7C15L ^ be.getBlockPos().asLong();
        h ^= h >>> 29;
        float[] p = GLINTS[(int) Math.floorMod(h, (long) GLINTS.length)];
        float k = (float) Math.sin(age / LASTS * Math.PI), size = (0.9F + 0.6F * k) / 16 * k;
        // (where it is: turned as the cup is)
        Direction facing = be.getBlockState().getValue(TrophyBlock.FACING);
        org.joml.Vector3f at = new org.joml.Vector3f(p[0] / 16 - 0.5F, p[1] / 16, p[2] / 16 - 0.5F - 0.01F)
                .rotateY((float) Math.toRadians(-(facing.toYRot() + 180.0F))).add(0.5F, 0, 0.5F);
        org.joml.Vector3f[] cam = MachineRenderers.camera();
        // (turning slowly as it twinkles)
        float spin = age * 1.6F;
        org.joml.Vector3f r = new org.joml.Vector3f(cam[0]).mul((float) Math.cos(spin)).add(new org.joml.Vector3f(cam[1]).mul((float) Math.sin(spin)));
        org.joml.Vector3f u = new org.joml.Vector3f(cam[1]).mul((float) Math.cos(spin)).sub(new org.joml.Vector3f(cam[0]).mul((float) Math.sin(spin)));
        com.mojang.blaze3d.vertex.VertexConsumer v = buffers.getBuffer(net.minecraft.client.renderer.RenderType.lightning());
        org.joml.Matrix4f m = poseStack.last().pose();
        float bright = k;
        // four long thin arms, and a soft glow round its middle
        arm(v, m, at, r, u, size * 2.2F, size * 0.16F, bright);
        arm(v, m, at, new org.joml.Vector3f(r).negate(), u, size * 2.2F, size * 0.16F, bright);
        arm(v, m, at, u, r, size * 1.6F, size * 0.14F, bright);
        arm(v, m, at, new org.joml.Vector3f(u).negate(), r, size * 1.6F, size * 0.14F, bright);
        arm(v, m, at, new org.joml.Vector3f(r).add(u).normalize(), new org.joml.Vector3f(r).sub(u).normalize(), size * 0.7F, size * 0.5F, bright * 0.6F);
        arm(v, m, at, new org.joml.Vector3f(r).add(u).normalize().negate(), new org.joml.Vector3f(r).sub(u).normalize(), size * 0.7F, size * 0.5F, bright * 0.6F);
        arm(v, m, at, new org.joml.Vector3f(r).sub(u).normalize(), new org.joml.Vector3f(r).add(u).normalize(), size * 0.7F, size * 0.5F, bright * 0.6F);
        arm(v, m, at, new org.joml.Vector3f(r).sub(u).normalize().negate(), new org.joml.Vector3f(r).add(u).normalize(), size * 0.7F, size * 0.5F, bright * 0.6F);
    }

    /** One arm of a glint: from its middle (bright) out along dir to its tip (dark), side wide at the middle. */
    private static void arm(com.mojang.blaze3d.vertex.VertexConsumer v, org.joml.Matrix4f m, org.joml.Vector3f c, org.joml.Vector3f dir, org.joml.Vector3f side,
                            float len, float wide, float a) {
        float r = a, g = a * 0.9F, b = a * 0.62F; // (warm, gold-white)
        float sx = side.x * wide, sy = side.y * wide, sz = side.z * wide;
        v.addVertex(m, c.x, c.y, c.z).setColor(r, g, b, 1.0F);
        v.addVertex(m, c.x + sx, c.y + sy, c.z + sz).setColor(r * 0.35F, g * 0.35F, b * 0.35F, 1.0F);
        v.addVertex(m, c.x + dir.x * len, c.y + dir.y * len, c.z + dir.z * len).setColor(0, 0, 0, 1.0F);
        v.addVertex(m, c.x - sx, c.y - sy, c.z - sz).setColor(r * 0.35F, g * 0.35F, b * 0.35F, 1.0F);
        // (and its other face)
        v.addVertex(m, c.x - sx, c.y - sy, c.z - sz).setColor(r * 0.35F, g * 0.35F, b * 0.35F, 1.0F);
        v.addVertex(m, c.x + dir.x * len, c.y + dir.y * len, c.z + dir.z * len).setColor(0, 0, 0, 1.0F);
        v.addVertex(m, c.x + sx, c.y + sy, c.z + sz).setColor(r * 0.35F, g * 0.35F, b * 0.35F, 1.0F);
        v.addVertex(m, c.x, c.y, c.z).setColor(r, g, b, 1.0F);
    }

    private void line(PoseStack poseStack, MultiBufferSource buffers, String text, float y, float scale, int colour, int light) {
        float room = 8.6F / 16;
        float w = font.width(text) * scale;
        if (w > room) scale *= room / w;
        poseStack.pushPose();
        poseStack.translate(0.5F, y, 3.95F / 16);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.scale(scale, -scale, scale);
        font.drawInBatch(text, -font.width(text) / 2.0F, -4.0F, colour, false, poseStack.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, light);
        poseStack.popPose();
    }
}
