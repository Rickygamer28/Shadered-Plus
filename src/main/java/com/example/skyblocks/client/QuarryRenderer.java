package com.example.skyblocks.client;

import com.example.skyblocks.QuarryBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.common.Tags;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The quarry's four looks over its area: a laser bore (a gantry over it, a drill head moving to each block and a beam
 * melting it into glowing pixels), a singularity (a small black hole over its middle, what it digs spiralling up into it),
 * a sky hole (what it's dug opening onto a Shadered sky, its rim glowing) and a scanner (a scan plane sweeping each layer,
 * the ores below glowing through the ground). And the area's glowing outline while it's shown.
 */
public class QuarryRenderer implements BlockEntityRenderer<QuarryBlockEntity> {
    static ShaderInstance shader;
    static final int BEAM = 0, OUTLINE = 1, PLANE = 2, XRAY = 3, RIM = 4, PIXEL = 5;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerQuarry(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "quarry_fx"), DefaultVertexFormat.NEW_ENTITY, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType GLOW = create("skyblocks_quarry_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 8192, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        /** Seen through the ground. */
        static final RenderType XRAY = create("skyblocks_quarry_xray", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 8192, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public QuarryRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public AABB getRenderBoundingBox(QuarryBlockEntity q) {
        BlockPos a = q.cornerA(), b = q.cornerB();
        return new AABB(Math.min(a.getX(), q.getBlockPos().getX()) - 1, a.getY() - 1, Math.min(a.getZ(), q.getBlockPos().getZ()) - 1,
                Math.max(b.getX(), q.getBlockPos().getX()) + 2, b.getY() + 12, Math.max(b.getZ(), q.getBlockPos().getZ()) + 2);
    }

    @Override
    public boolean shouldRenderOffScreen(QuarryBlockEntity q) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public void render(QuarryBlockEntity q, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = q.getLevel();
        if (level == null || shader == null) return;
        if (com.example.skyblocks.client.iris.IrisDefer.defer(q, partialTick, pose, buffers)) return;
        BlockPos o = q.getBlockPos();
        BlockPos a = q.cornerA(), b = q.cornerB();
        // (its gantry and pylons lit by the light over it - the light the game gives a block entity is inside its own
        // block, dark in a solid one: they were drawn black)
        light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, o.above());
        // (the area, from the quarry: its min corner, its far corner + 1, its top)
        float x0 = a.getX() - o.getX(), z0 = a.getZ() - o.getZ(), x1 = b.getX() + 1 - o.getX(), z1 = b.getZ() + 1 - o.getZ();
        float top = 1.0F, layer = q.layer() - o.getY();
        float t = level.getGameTime() + partialTick;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(o.getX(), o.getY(), o.getZ());
        VertexConsumer glow = buffers.getBuffer(Types.GLOW);
        Matrix4f m = pose.last().pose();
        if (q.showArea() || !q.running()) {
            float[] c = {0.4F, 1.0F, 0.75F};
            rect(glow, m, eye, x0, z0, x1, z1, top + 0.02F, OUTLINE, c, 0.9F, 0.12F);
            if (q.running()) rect(glow, m, eye, x0, z0, x1, z1, layer + 0.02F, OUTLINE, c, 0.5F, 0.08F);
        }
        BlockPos cur = q.current();
        float cx = cur.getX() - o.getX() + 0.5F, cz = cur.getZ() - o.getZ() + 0.5F;
        switch (q.skin()) {
            case QuarryBlockEntity.LASER -> laser(q, pose, buffers, glow, eye, x0, z0, x1, z1, top, cx, cz, layer, t, light);
            case QuarryBlockEntity.SINGULARITY -> singularity(q, pose, buffers, x0, z0, x1, z1, top, t, partialTick);
            case QuarryBlockEntity.SKY_HOLE -> skyHole(q, pose, buffers, glow, eye, x0, z0, x1, z1, top, layer, t);
            case QuarryBlockEntity.SCANNER -> scanner(q, pose, buffers, glow, eye, x0, z0, x1, z1, top, layer, t, light);
            default -> {}
        }
    }

    // ---- the looks ----

    private void laser(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, VertexConsumer glow, Vec3 eye, float x0, float z0, float x1, float z1,
                       float top, float cx, float cz, float layer, float t, int light) {
        // what it's cut: melting down into the floor, glowing
        for (long[] e : mined(q)) {
            float age = t - e[1];
            if (age < 0 || age > 14) continue;
            float k = age / 14.0F;
            drawBlock(q, pose, buffers, e, 0.0F, 0.0F, 0.0F, 1.0F - k * 0.2F, 1.0F - k, 0.0F, 0.0F);
        }
        VertexConsumer solid = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite iron = sprite("block/iron_block"), dark = sprite("block/polished_blackstone"), lamp = sprite("block/redstone_lamp_on");
        float h = top + 3.0F, r = 0.18F;
        // the gantry: posts at its corners, rails along its sides
        for (float[] p : new float[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
            box(pose, solid, iron, p[0] - r, top - 1.0F, p[1] - r, p[0] + r, h + r, p[1] + r, light, 1.0F);
        }
        box(pose, solid, iron, x0 - r, h - r, z0 - r, x1 + r, h + r, z0 + r, light, 0.95F);
        box(pose, solid, iron, x0 - r, h - r, z1 - r, x1 + r, h + r, z1 + r, light, 0.95F);
        box(pose, solid, iron, x0 - r, h - r, z0 - r, x0 + r, h + r, z1 + r, light, 0.95F);
        box(pose, solid, iron, x1 - r, h - r, z0 - r, x1 + r, h + r, z1 + r, light, 0.95F);
        // the drill head, sliding to where it digs (a cross rail with it)
        float[] head = q.clientHead;
        float speed = 0.25F;
        head[0] = Mth.lerp(speed, head[0] == 0 && head[1] == 0 ? cx : head[0], cx);
        head[1] = Mth.lerp(speed, head[0] == 0 && head[1] == 0 ? cz : head[1], cz);
        float hx = head[0], hz = head[1];
        box(pose, solid, iron, hx - 0.12F, h - 0.12F, z0, hx + 0.12F, h + 0.12F, z1, light, 0.85F);
        box(pose, solid, dark, hx - 0.35F, h - 0.6F, hz - 0.35F, hx + 0.35F, h + 0.05F, hz + 0.35F, light, 1.0F);
        box(pose, solid, lamp, hx - 0.12F, h - 0.8F, hz - 0.12F, hx + 0.12F, h - 0.6F, hz + 0.12F, LightTexture.FULL_BRIGHT, 1.0F);
        glow = buffers.getBuffer(Types.GLOW); // (fetched again: the solid parts' batch came between)
        if (q.running()) {
            Matrix4f m = pose.last().pose();
            float[] c = {1.0F, 0.42F, 0.18F};
            beam(glow, m, eye, hx, h - 0.8F, hz, cx, layer + 0.5F, cz, 0.22F, BEAM, c, 1.0F);
            // where it hits: a white-hot flare
            pixel(glow, m, eye, cx, layer + 0.6F, cz, 0.9F, new float[] {1.0F, 0.7F, 0.4F}, 0.9F);
        }
        // what it melts: glowing pixels rising off each block
        pixelsRising(q, pose.last().pose(), glow, eye, t);
    }

    /** What it dug lately (a copy: the list's filled from the network thread's events). */
    private static List<long[]> mined(QuarryBlockEntity q) {
        synchronized (q.clientMined) {
            return new java.util.ArrayList<>(q.clientMined);
        }
    }

    /**
     * A block it dug, drawn where it was (moved by dx, dy, dz; its width and height scaled about its foot's middle; turned
     * about y and x), full bright.
     */
    private static void drawBlock(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, long[] e, float dx, float dy, float dz, float w, float h,
                                  float yaw, float pitch) {
        BlockState s = Block.stateById((int) e[2]);
        if (s.isAir() || w <= 0.01F || h <= 0.01F || s.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) return;
        BlockPos p = BlockPos.of(e[0]), o = q.getBlockPos();
        pose.pushPose();
        pose.translate(p.getX() - o.getX() + 0.5F + dx, p.getY() - o.getY() + dy, p.getZ() - o.getZ() + 0.5F + dz);
        if (yaw != 0 || pitch != 0) {
            pose.translate(0.0F, 0.5F * h, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.translate(0.0F, -0.5F * h, 0.0F);
        }
        pose.scale(w, h, w);
        pose.translate(-0.5F, 0.0F, -0.5F);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(s, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** A block's edges, glowing: x, y, z its lowest corner. */
    private static void wireCube(VertexConsumer vc, Matrix4f m, Vec3 eye, float x, float y, float z, float[] c, float a) {
        float[][] p = new float[8][];
        for (int i = 0; i < 8; i++) p[i] = new float[] {x + (i & 1), y + (i >> 1 & 1), z + (i >> 2 & 1)};
        int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] ed : edges) {
            beam(vc, m, eye, p[ed[0]][0], p[ed[0]][1], p[ed[0]][2], p[ed[1]][0], p[ed[1]][1], p[ed[1]][2], 0.05F, OUTLINE, c, a);
        }
    }

    private void pixelsRising(QuarryBlockEntity q, Matrix4f m, VertexConsumer glow, Vec3 eye, float t) {
        BlockPos o = q.getBlockPos();
        synchronized (q.clientMined) {
            for (long[] e : q.clientMined) {
                float age = t - e[1];
                if (age < 0 || age > 30) continue;
                BlockPos p = BlockPos.of(e[0]);
                int colour = colour(Block.stateById((int) e[2]), q.getLevel(), p);
                float[] c = {(colour >> 16 & 255) / 255.0F, (colour >> 8 & 255) / 255.0F, (colour & 255) / 255.0F};
                long seed = e[0] * 31 + e[1];
                for (int i = 0; i < 10; i++) {
                    float rx = rnd(seed, i * 3) - 0.5F, rz = rnd(seed, i * 3 + 1) - 0.5F, up = 0.6F + rnd(seed, i * 3 + 2) * 1.4F;
                    float k = age / 30.0F;
                    float x = p.getX() - o.getX() + 0.5F + rx * (0.8F + k), z = p.getZ() - o.getZ() + 0.5F + rz * (0.8F + k);
                    float y = p.getY() - o.getY() + 0.5F + up * k * 2.0F;
                    pixel(glow, m, eye, x, y, z, 0.12F * (1.0F - k * 0.5F), c, (1.0F - k) * 1.2F);
                }
            }
        }
    }

    private void singularity(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, float x0, float z0, float x1, float z1, float top, float t,
                             float partialTick) {
        BlockPos o = q.getBlockPos();
        float hx = (x0 + x1) / 2.0F, hz = (z0 + z1) / 2.0F, hy = top + 4.0F + Math.min(6.0F, Math.max(x1 - x0, z1 - z0) / 12.0F);
        BlockPos holeAt = BlockPos.containing(o.getX() + hx, o.getY() + hy, o.getZ() + hz);
        // what it digs, spiralling up into it
        Minecraft mc = Minecraft.getInstance();
        synchronized (q.clientMined) {
            for (long[] e : q.clientMined) {
                float age = t - e[1];
                if (age < 0 || age > 36) continue;
                BlockState s = Block.stateById((int) e[2]);
                if (s.isAir()) continue;
                BlockPos p = BlockPos.of(e[0]);
                float k = age / 36.0F, ease = k * k * (3 - 2 * k);
                float sx = p.getX() - o.getX() + 0.5F, sy = p.getY() - o.getY() + 0.5F, sz = p.getZ() - o.getZ() + 0.5F;
                float ex = holeAt.getX() - o.getX() + 0.5F, ey = holeAt.getY() - o.getY() + 0.5F, ez = holeAt.getZ() - o.getZ() + 0.5F;
                float ang = ease * 6.0F + e[0] % 7;
                float rad = (1.0F - ease) * 1.8F;
                float x = Mth.lerp(ease, sx, ex) + Mth.cos(ang) * rad * ease, y = Mth.lerp(ease * ease, sy, ey), z = Mth.lerp(ease, sz, ez) + Mth.sin(ang) * rad * ease;
                // (a moment first shaking in place, as it's pulled loose)
                if (age < 5) {
                    x = sx + (rnd(e[0], (int) age) - 0.5F) * 0.12F;
                    y = sy + age * 0.03F;
                    z = sz + (rnd(e[0], (int) age + 7) - 0.5F) * 0.12F;
                }
                float size = 1.0F - ease * 0.94F; // (the block itself at first, torn out whole, shrinking as it falls in)
                pose.pushPose();
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(age * 18.0F));
                pose.mulPose(Axis.XP.rotationDegrees(age * 11.0F));
                pose.scale(size, size, size);
                pose.translate(-0.5F, -0.5F, -0.5F);
                mc.getBlockRenderer().renderSingleBlock(s, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        // the hole itself (its bending of what's behind it: the black hole's own shader)
        pose.pushPose();
        pose.translate(holeAt.getX() - o.getX(), holeAt.getY() - o.getY(), holeAt.getZ() - o.getZ());
        BlackHoleRenderer.hole(holeAt, pose, buffers, 2, 1.0F, 0xFFB070);
        pose.popPose();
    }

    private void skyHole(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, VertexConsumer glow, Vec3 eye, float x0, float z0, float x1, float z1,
                         float top, float layer, float t) {
        SkyblockType sky = q.sky() != null ? q.sky() : defaultSky();
        Matrix4f m = pose.last().pose();
        // (on the floor of the layer being dug - inside the blocks not dug yet, so hidden by them: where it's dug, the sky
        // shows through instead of the ground under it)
        float y = layer + 0.01F;
        if (q.layer() < q.getBlockPos().getY() || q.mined() > 0) {
            float[] d = new float[2 * 4 * 5];
            int n = SkyQuads.quad(d, 0, at(m, x0, y, z0), at(m, x1, y, z0), at(m, x1, y, z1), at(m, x0, y, z1));
            SkyQuads.draw(sky, d, n, buffers);
        }
        float[] c = {0.75F, 0.45F, 1.0F};
        // what it digs: lifted out of the ground, drifting up and away into the sky, turning slowly and shrinking
        List<long[]> mined = mined(q);
        for (long[] e : mined) {
            float age = t - e[1];
            if (age < 0 || age > 50) continue;
            float k = age / 50.0F, rise = k * k * 7.0F + k * 0.6F;
            float drift = (rnd(e[0], 3) - 0.5F) * 1.5F * k;
            drawBlock(q, pose, buffers, e, drift, rise, (rnd(e[0], 5) - 0.5F) * 1.5F * k, 1.0F - k, 1.0F - k, age * 3.0F, age * 1.7F);
        }
        VertexConsumer glow2 = buffers.getBuffer(Types.GLOW);
        for (long[] e : mined) {
            float age = t - e[1];
            if (age < 0 || age > 50) continue;
            float k = age / 50.0F;
            BlockPos p = BlockPos.of(e[0]);
            float bx = p.getX() - q.getBlockPos().getX() + 0.5F + (rnd(e[0], 3) - 0.5F) * 1.5F * k;
            float by = p.getY() - q.getBlockPos().getY() + 0.5F + k * k * 7.0F + k * 0.6F;
            float bz = p.getZ() - q.getBlockPos().getZ() + 0.5F + (rnd(e[0], 5) - 0.5F) * 1.5F * k;
            // (a soft light round it, as it goes)
            pixel(glow2, m, eye, bx, by, bz, 1.2F * (1.0F - k), c, 0.35F * (1.0F - k));
        }
        rect(glow2, m, eye, x0, z0, x1, z1, top + 0.01F, RIM, c, 0.45F, 0.1F);
    }

    private void scanner(QuarryBlockEntity q, PoseStack pose, MultiBufferSource buffers, VertexConsumer glow, Vec3 eye, float x0, float z0, float x1, float z1,
                         float top, float layer, float t, int light) {
        VertexConsumer solid = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite dark = sprite("block/polished_deepslate"), lamp = sprite("block/sea_lantern");
        Matrix4f m = pose.last().pose();
        float[] c = {0.3F, 1.0F, 0.65F};
        // its pylons, at the corners
        for (float[] p : new float[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
            box(pose, solid, dark, p[0] - 0.25F, top - 1.0F, p[1] - 0.25F, p[0] + 0.25F, top + 1.4F, p[1] + 0.25F, light, 1.0F);
            box(pose, solid, lamp, p[0] - 0.18F, top + 1.4F, p[1] - 0.18F, p[0] + 0.18F, top + 1.75F, p[1] + 0.18F, LightTexture.FULL_BRIGHT, 1.0F);
        }
        glow = buffers.getBuffer(Types.GLOW);
        for (float[] p : new float[][] {{x0, z0}, {x1, z0}, {x0, z1}, {x1, z1}}) {
            pixel(glow, m, eye, p[0], top + 1.58F, p[1], 0.7F, c, 0.8F);
        }
        // what it digs: scanned away - the block thinning out into a glowing wire cube, its bits beamed up to the nearest
        // pylon
        List<long[]> mined = mined(q);
        float now = t;
        for (long[] e : mined) {
            float age = now - e[1];
            if (age < 0 || age > 10) continue;
            float k = age / 10.0F;
            drawBlock(q, pose, buffers, e, 0.0F, 0.0F, 0.0F, 1.0F - k, 1.0F - k, 0.0F, 0.0F);
        }
        glow = buffers.getBuffer(Types.GLOW);
        for (long[] e : mined) {
            float age = now - e[1];
            if (age < 0 || age > 26) continue;
            float k = age / 26.0F, fade = 1.0F - k;
            BlockPos p = BlockPos.of(e[0]);
            float bx = p.getX() - q.getBlockPos().getX(), by = p.getY() - q.getBlockPos().getY(), bz = p.getZ() - q.getBlockPos().getZ();
            wireCube(glow, m, eye, bx, by, bz, c, fade * 0.9F);
            // (its bits, beamed up to the nearest pylon's lamp)
            float px = bx + 0.5F < (x0 + x1) / 2 ? x0 : x1, pz = bz + 0.5F < (z0 + z1) / 2 ? z0 : z1, py = top + 1.58F;
            for (int i = 0; i < 4; i++) {
                float kk = Mth.clamp(k * 1.6F - i * 0.12F, 0.0F, 1.0F);
                if (kk <= 0 || kk >= 1) continue;
                float sx = bx + 0.2F + rnd(e[0], i) * 0.6F, sy = by + 0.2F + rnd(e[0], i + 9) * 0.6F, sz = bz + 0.2F + rnd(e[0], i + 17) * 0.6F;
                pixel(glow, m, eye, Mth.lerp(kk, sx, px), Mth.lerp(kk * kk, sy, py), Mth.lerp(kk, sz, pz), 0.14F, c, 1.0F - kk * 0.5F);
            }
        }
        if (!q.running()) return;
        // the scan plane, sweeping down through the layer being dug
        float sweep = 1.0F - ((t * 0.04F) % 1.0F);
        float y = layer + sweep;
        quadFlat(glow, m, x0, y, z0, x1, y, z1, PLANE, c, 1.0F);
    }

    /** A block's colour, for its glow: its map colour (an ore: its gem's). */
    private static int colour(BlockState s, Level level, BlockPos p) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        if (id.contains("diamond")) return 0x5AE8F0;
        if (id.contains("emerald")) return 0x40F070;
        if (id.contains("redstone")) return 0xFF3030;
        if (id.contains("lapis")) return 0x3060FF;
        if (id.contains("gold")) return 0xFFD040;
        if (id.contains("copper")) return 0xF08040;
        if (id.contains("iron")) return 0xE0B090;
        if (id.contains("coal")) return 0x707070;
        if (id.contains("quartz")) return 0xF0E8E0;
        int c = s.getMapColor(level, p).col;
        return c == 0 ? 0xC0C0C0 : c;
    }

    // ---- drawing ----

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace(name));
    }

    static SkyblockType defaultSky() {
        try {
            return SkyblockType.valueOf("SKYBLOCKS_NEBULA");
        } catch (IllegalArgumentException e) {
            return SkyblockType.values()[0];
        }
    }

    private static float[] at(Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformPosition(x, y, z, new Vector3f());
        return new float[] {v.x, v.y, v.z};
    }

    private static float rnd(long seed, int i) {
        long h = (seed + i * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        h ^= h >>> 31;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    private static void v(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float w, float[] c, float a, int mode) {
        vc.addVertex(m, x, y, z).setColor(c[0], c[1], c[2], Math.min(1.0F, a)).setUv(u, w).setUv1(mode, 0).setUv2(240, 240).setNormal(0, 1, 0);
    }

    /** A beam (a ribbon turned to the eye) from a to b, this wide. */
    private static void beam(VertexConsumer vc, Matrix4f m, Vec3 eye, float ax, float ay, float az, float bx, float by, float bz, float w, int mode, float[] c, float a) {
        Vector3f dir = new Vector3f(bx - ax, by - ay, bz - az);
        float len = dir.length();
        if (len < 1e-4) return;
        Vector3f mid = new Vector3f((ax + bx) / 2 - (float) eye.x, (ay + by) / 2 - (float) eye.y, (az + bz) / 2 - (float) eye.z);
        Vector3f side = dir.cross(mid, new Vector3f());
        if (side.lengthSquared() < 1e-8) side.set(1, 0, 0);
        side.normalize(w);
        v(vc, m, ax - side.x, ay - side.y, az - side.z, -1, 0, c, a, mode);
        v(vc, m, ax + side.x, ay + side.y, az + side.z, 1, 0, c, a, mode);
        v(vc, m, bx + side.x, by + side.y, bz + side.z, 1, len, c, a, mode);
        v(vc, m, bx - side.x, by - side.y, bz - side.z, -1, len, c, a, mode);
    }

    /** A rectangle's four sides as beams, at height y. */
    private static void rect(VertexConsumer vc, Matrix4f m, Vec3 eye, float x0, float z0, float x1, float z1, float y, int mode, float[] c, float a, float w) {
        beam(vc, m, eye, x0, y, z0, x1, y, z0, w, mode, c, a);
        beam(vc, m, eye, x1, y, z0, x1, y, z1, w, mode, c, a);
        beam(vc, m, eye, x1, y, z1, x0, y, z1, w, mode, c, a);
        beam(vc, m, eye, x0, y, z1, x0, y, z0, w, mode, c, a);
    }

    /** A glowing square turned to the eye. */
    private static void pixel(VertexConsumer vc, Matrix4f m, Vec3 eye, float x, float y, float z, float s, float[] c, float a) {
        Vector3f to = new Vector3f((float) eye.x - x, (float) eye.y - y, (float) eye.z - z).normalize();
        Vector3f right = new Vector3f(0, 1, 0).cross(to, new Vector3f());
        if (right.lengthSquared() < 1e-6) right.set(1, 0, 0);
        right.normalize(s / 2);
        Vector3f up = to.cross(right, new Vector3f()).normalize(s / 2);
        v(vc, m, x - right.x - up.x, y - right.y - up.y, z - right.z - up.z, 0, 0, c, a, PIXEL);
        v(vc, m, x + right.x - up.x, y + right.y - up.y, z + right.z - up.z, 1, 0, c, a, PIXEL);
        v(vc, m, x + right.x + up.x, y + right.y + up.y, z + right.z + up.z, 1, 1, c, a, PIXEL);
        v(vc, m, x - right.x + up.x, y - right.y + up.y, z - right.z + up.z, 0, 1, c, a, PIXEL);
    }

    private static void quadFlat(VertexConsumer vc, Matrix4f m, float x0, float y, float z0, float x1, float y1, float z1, int mode, float[] c, float a) {
        v(vc, m, x0, y, z0, x0, z0, c, a, mode);
        v(vc, m, x1, y, z0, x1, z0, c, a, mode);
        v(vc, m, x1, y, z1, x1, z1, c, a, mode);
        v(vc, m, x0, y, z1, x0, z1, c, a, mode);
    }

    /** A box's six faces (uv 0 .. 1 on each), glowing. */
    private static void cube(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float[] c, float a) {
        float[][][] f = {
                {{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}}, {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}},
                {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}}, {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}},
                {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}}, {{x1, y0, z0}, {x1, y0, z1}, {x1, y1, z1}, {x1, y1, z0}}};
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (float[][] face : f) {
            for (int i = 0; i < 4; i++) v(vc, m, face[i][0], face[i][1], face[i][2], uv[i][0], uv[i][1], c, a, XRAY);
        }
    }

    /** A solid box from the block atlas sprite (tiled a block a time along long sides). */
    private static void box(PoseStack pose, VertexConsumer vc, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int light, float c) {
        PoseStack.Pose p = pose.last();
        float u0 = s.getU0(), u1 = s.getU1(), v0 = s.getV0(), v1 = s.getV1();
        face(p, vc, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, 0, 1, 0, light, c);
        face(p, vc, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u0, v0, u1, v1, 0, -1, 0, light, c * 0.55F);
        face(p, vc, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, 0, 0, 1, light, c * 0.8F);
        face(p, vc, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, u0, v0, u1, v1, 0, 0, -1, light, c * 0.8F);
        face(p, vc, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, u0, v0, u1, v1, 1, 0, 0, light, c * 0.65F);
        face(p, vc, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, u0, v0, u1, v1, -1, 0, 0, light, c * 0.65F);
    }

    private static void face(PoseStack.Pose p, VertexConsumer vc, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                             float dx, float dy, float dz, float u0, float v0, float u1, float v1, float nx, float ny, float nz, int light, float c) {
        vc.addVertex(p, ax, ay, az).setColor(c, c, c, 1.0F).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, bx, by, bz).setColor(c, c, c, 1.0F).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, cx, cy, cz).setColor(c, c, c, 1.0F).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, dx, dy, dz).setColor(c, c, c, 1.0F).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
