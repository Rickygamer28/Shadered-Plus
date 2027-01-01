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
    /** Its cup, gold, silver and bronze - drawn here only while it's spun round (TrophyBlock.SPINNING). */
    public static final net.minecraft.client.resources.model.ModelResourceLocation[] CUPS = {cup("trophy_cup"), cup("trophy_cup_silver"), cup("trophy_cup_bronze")};

    private static net.minecraft.client.resources.model.ModelResourceLocation cup(String name) {
        return net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "block/" + name));
    }

    public TrophyRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public void render(TrophyBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getBlockState().getBlock() instanceof TrophyBlock)) {
            return;
        }
        // (spun round, cheered: seen starting and stopping here - the cup drawn turning meanwhile, and a moment after it stops,
        //  till the chunk's own model has its cup back)
        double now = LavaLampRenderer.seconds();
        boolean spinning = be.getBlockState().getValue(TrophyBlock.SPINNING);
        if (spinning != be.spinSeen) {
            be.spinSeen = spinning;
            if (spinning) be.spunAt = now;
            else be.stoppedAt = now;
        }
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()))) return; // (hidden behind walls)
        Direction facing = be.getBlockState().getValue(TrophyBlock.FACING);
        if (spinning || now - be.stoppedAt < 0.5) {
            drawCup(be, facing, spinning ? now - be.spunAt : 9.0, poseStack, buffers, light);
        } else {
            shine(be, poseStack, buffers);
        }
        if (be.name().isEmpty() || net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .distanceToSqr(be.getBlockPos().getCenter()) > 32 * 32) {
            return; // (its engraving: from further than this, smaller than a pixel - not worth laying out its letters)
        }
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot() + 180.0F)));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        // (the winner's face beside their name, from their skin - the lines then in the room left beside it)
        net.minecraft.resources.ResourceLocation skin = skin(be);
        float mid = 0.0F, room = 8.6F / 16;
        if (skin != null) {
            face(poseStack, buffers, skin, light);
            mid = 1.575F / 16;
            room = 5.45F / 16;
        }
        line(poseStack, buffers, be.name(), 2.6F / 16, 0.0035F, 0xFF3A2400, light, mid, room);
        line(poseStack, buffers, be.game() + " - " + be.score(), 1.3F / 16, 0.0025F, 0xFF5A3A00, light, mid, room);
        poseStack.popPose();
    }

    // ---- spun round: its cup turned once about its stem, quick and slowing to a stop ----

    private static void drawCup(TrophyBlockEntity be, Direction facing, double age, PoseStack poseStack, MultiBufferSource buffers, int light) {
        float t = (float) Math.min(1.0, Math.max(0.0, age / 1.0));
        float turned = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
        int place = be.getBlockState().getValue(TrophyBlock.PLACE);
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot() + 180.0F) + 360.0F * turned));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        net.minecraft.client.Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(),
                buffers.getBuffer(net.minecraft.client.renderer.Sheets.cutoutBlockSheet()), be.getBlockState(),
                net.minecraft.client.Minecraft.getInstance().getModelManager().getModel(CUPS[place - 1]), 1.0F, 1.0F, 1.0F, light,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, net.neoforged.neoforge.client.model.data.ModelData.EMPTY,
                net.minecraft.client.renderer.RenderType.cutout());
        poseStack.popPose();
    }

    // ---- the winner's face: their skin's face (and its hat layer), engraved in on the plaque's left ----

    @org.jetbrains.annotations.Nullable
    private static net.minecraft.resources.ResourceLocation skin(TrophyBlockEntity be) {
        net.minecraft.world.item.component.ResolvableProfile p = be.profile();
        if (p == null) return null;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        // (the winner here now: their skin as this server has it; otherwise as their profile says - the default skin till it's loaded)
        if (mc.getConnection() != null && p.id().isPresent()) {
            net.minecraft.client.multiplayer.PlayerInfo info = mc.getConnection().getPlayerInfo(p.id().get());
            if (info != null) return info.getSkin().texture();
        }
        return mc.getSkinManager().getInsecureSkin(p.gameProfile()).texture();
    }

    private static void face(PoseStack poseStack, MultiBufferSource buffers, net.minecraft.resources.ResourceLocation skin, int light) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 1.95F / 16, 3.95F / 16);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        float x0 = -4.3F / 16, x1 = x0 + 2.8F / 16, y0 = -1.4F / 16, y1 = 1.4F / 16;
        quad(buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(skin)), poseStack.last(), x0, y0, x1, y1, 0.0F, 8, 8, light);
        // (the hat layer: a shade bigger, over it)
        float grow = 0.12F / 16;
        quad(buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(skin)), poseStack.last(),
                x0 - grow, y0 - grow, x1 + grow, y1 + grow, 0.02F / 16, 40, 8, light);
        poseStack.popPose();
    }

    /** A square of the skin (its 8 x 8 pixels from u, v of its 64 x 64) facing out, from x0, y0 to x1, y1. */
    private static void quad(com.mojang.blaze3d.vertex.VertexConsumer v, PoseStack.Pose pose, float x0, float y0, float x1, float y1, float z,
                             int u, int vv, int light) {
        float u0 = u / 64.0F, u1 = (u + 8) / 64.0F, v0 = vv / 64.0F, v1 = (vv + 8) / 64.0F;
        int ov = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        v.addVertex(pose, x0, y0, z).setColor(-1).setUv(u0, v1).setOverlay(ov).setLight(light).setNormal(pose, 0, 0, 1);
        v.addVertex(pose, x1, y0, z).setColor(-1).setUv(u1, v1).setOverlay(ov).setLight(light).setNormal(pose, 0, 0, 1);
        v.addVertex(pose, x1, y1, z).setColor(-1).setUv(u1, v0).setOverlay(ov).setLight(light).setNormal(pose, 0, 0, 1);
        v.addVertex(pose, x0, y1, z).setColor(-1).setUv(u0, v0).setOverlay(ov).setLight(light).setNormal(pose, 0, 0, 1);
    }

    // ---- its shine: now and then a glint of light twinkles on the cup, here and there over it ----

    /** Where a glint can catch (the model's pixels, before it's turned): round the rim, on the bowl, the handles. */
    private static final float[][] GLINTS = {{4.2F, 13.4F, 4.2F}, {11.8F, 13.4F, 4.2F}, {8.0F, 13.5F, 4.0F}, {5.0F, 11.5F, 4.5F}, {10.6F, 10.2F, 4.5F},
            {6.2F, 9.6F, 4.5F}, {3.0F, 11.8F, 7.2F}, {13.0F, 11.8F, 7.2F}, {11.8F, 13.4F, 11.8F}, {4.2F, 13.4F, 11.8F}, {8.0F, 4.0F, 4.0F}};
    private static final float EVERY = 2.6F, LASTS = 0.7F;
    private static final float[] GOLD = {1.0F, 0.9F, 0.62F}, SILVER = {0.92F, 0.96F, 1.0F}, BRONZE = {1.0F, 0.74F, 0.5F};
    private static float[] tint = GOLD;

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
        int place = be.getBlockState().getValue(TrophyBlock.PLACE);
        tint = place == 2 ? SILVER : place == 3 ? BRONZE : GOLD;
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
        float r = a * tint[0], g = a * tint[1], b = a * tint[2]; // (warm gold-white; cool for silver, coppery for bronze)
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

    /** A line of the engraving, centred mid across (on the plaque, from its middle) and shrunk to fit room. */
    private void line(PoseStack poseStack, MultiBufferSource buffers, String text, float y, float scale, int colour, int light, float mid, float room) {
        float w = font.width(text) * scale;
        if (w > room) scale *= room / w;
        poseStack.pushPose();
        poseStack.translate(0.5F, y, 3.95F / 16);
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
        poseStack.translate(mid, 0.0F, 0.0F);
        poseStack.scale(scale, -scale, scale);
        font.drawInBatch(text, -font.width(text) / 2.0F, -4.0F, colour, false, poseStack.last().pose(), buffers,
                Font.DisplayMode.POLYGON_OFFSET, 0, light);
        poseStack.popPose();
    }
}
