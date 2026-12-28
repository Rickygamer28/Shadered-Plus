package com.example.skyblocks.client;

import com.example.skyblocks.TerrariumBlock;
import com.example.skyblocks.TerrariumBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * The terrarium's two geckos: they wander to somewhere new, stop and look round, flick their tongues, and walk on -
 * legs stepping, tails swaying. Desert: a spotted leopard gecko; jungle: a green crested gecko (textures/block/gecko_*).
 */
public class TerrariumRenderer implements BlockEntityRenderer<TerrariumBlockEntity> {
    private static final float FLOOR = 3.0F, MIN = 4.0F, MAX = 12.0F, SIZE = 1.0F;
    public TerrariumRenderer(BlockEntityRendererProvider.Context context) {}

    /** Where its geckos may go: its own tank and, joined, the tanks next to it (pixels of its block). */
    private static float[] bounds(TerrariumBlockEntity be) {
        net.minecraft.world.level.block.state.BlockState s = be.getBlockState();
        float x0 = s.getValue(TerrariumBlock.WEST) ? MIN - 16 : MIN, x1 = s.getValue(TerrariumBlock.EAST) ? MAX + 16 : MAX;
        float z0 = s.getValue(TerrariumBlock.NORTH) ? MIN - 16 : MIN, z1 = s.getValue(TerrariumBlock.SOUTH) ? MAX + 16 : MAX;
        return new float[] {x0, x1, z0, z1};
    }

    /** Night out there (its heat lamp low and red, its geckos curled up asleep) - unless a cricket's about. */
    static boolean night(ClientLevel level) {
        if (GroupEightTest.terrariumNight() != null) return GroupEightTest.terrariumNight();
        long t = level.getDayTime() % 24000;
        return t > 13000 && t < 23000;
    }

    /** The cricket: sitting a while, then a hop somewhere new (kept inside); the gecko nearest it stalking it, and snapping it up. */
    private static void cricket(TerrariumBlockEntity be, RandomSource r, float[] b) {
        be.cpx = be.cx;
        be.cpz = be.cz;
        be.cpy = be.cy;
        if (be.cy > FLOOR || be.cvy > 0) { // (in the air)
            be.cvy -= 0.35F;
            be.cx = Mth.clamp(be.cx + be.cvx, b[0] + 0.5F, b[1] - 0.5F);
            be.cz = Mth.clamp(be.cz + be.cvz, b[2] + 0.5F, b[3] - 0.5F);
            be.cy = Math.max(FLOOR, be.cy + be.cvy);
            if (be.cy <= FLOOR) be.cvy = be.cvx = be.cvz = 0;
        } else if (--be.hopIn <= 0) {
            float a = r.nextFloat() * Mth.TWO_PI, s = 0.45F + r.nextFloat() * 0.35F;
            be.cvx = Mth.sin(a) * s;
            be.cvz = Mth.cos(a) * s;
            be.cvy = 1.6F;
            be.hopIn = 14 + r.nextInt(30);
        }
        TerrariumBlockEntity.Gecko hunter = null;
        float best = Float.MAX_VALUE;
        for (TerrariumBlockEntity.Gecko g : be.geckos) {
            float d = (g.x - be.cx) * (g.x - be.cx) + (g.z - be.cz) * (g.z - be.cz);
            if (d < best) {
                best = d;
                hunter = g;
            }
        }
        if (hunter != null) {
            hunter.tx = be.cx;
            hunter.tz = be.cz;
            hunter.pause = 0;
            hunter.hunting = true;
            float want = (float) Mth.atan2(be.cx - hunter.x, be.cz - hunter.z);
            float turn = Mth.wrapDegrees((want - hunter.yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
            if (best < 3.4F * 3.4F && Math.abs(turn) < 0.35F && be.cy <= FLOOR + 0.5F) { // (in reach, facing it, it on the ground: snap)
                hunter.tongue = 6;
                hunter.pause = 50;
                hunter.hunting = false;
                be.cricket = false;
            }
        }
    }

    private static void tick(TerrariumBlockEntity be, RandomSource r, boolean night) {
        float[] b = bounds(be);
        if (be.cricket) cricket(be, r, b);
        boolean asleep = night && !be.cricket;
        if (!be.placed) {
            be.placed = true;
            for (TerrariumBlockEntity.Gecko g : be.geckos) {
                g.x = g.px = g.tx = Mth.lerp(r.nextFloat(), MIN, MAX);
                g.z = g.pz = g.tz = Mth.lerp(r.nextFloat(), MIN, MAX);
                g.yaw = g.pyaw = r.nextFloat() * Mth.TWO_PI;
                g.pause = 20 + r.nextInt(40);
            }
        }
        for (TerrariumBlockEntity.Gecko g : be.geckos) {
            g.px = g.x;
            g.pz = g.z;
            g.pyaw = g.yaw;
            if (g.tongue > 0) g.tongue--;
            g.asleep = asleep;
            if (asleep) continue; // (curled up where it is, till morning)
            if (!be.cricket) g.hunting = false;
            if (g.pause > 0) {
                g.pause--;
                if (r.nextInt(60) == 0) g.tongue = 6;
                if (r.nextInt(40) == 0) g.yaw += (r.nextFloat() - 0.5F) * 0.8F; // (looking round)
                if (g.pause == 0) {
                    boolean pond = be.getBlockState().getValue(TerrariumBlock.SCENE) == 2;
                    for (int tries = 0; tries < 6; tries++) { // (the pond's: somewhere not in its pool)
                        g.tx = Mth.lerp(r.nextFloat(), b[0], b[1]);
                        g.tz = Mth.lerp(r.nextFloat(), b[2], b[3]);
                        if (!pond || g.tx < 2.5F || g.tx > 9.5F || g.tz < 2.5F || g.tz > 9.5F) break;
                    }
                }
                continue;
            }
            float dx = g.tx - g.x, dz = g.tz - g.z;
            float dist = Mth.sqrt(dx * dx + dz * dz);
            if (dist < 0.3F) {
                g.pause = 30 + r.nextInt(90);
                continue;
            }
            float want = (float) Mth.atan2(dx, dz);
            float turn = Mth.wrapDegrees((want - g.yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
            g.yaw += Mth.clamp(turn, -0.25F, 0.25F);
            if (Math.abs(turn) < 0.8F) {
                float step = g.hunting && dist < 6.0F ? 0.07F : 0.12F; // (creeping up on it, close)
                g.x += Mth.sin(g.yaw) * step;
                g.z += Mth.cos(g.yaw) * step;
                g.walked += step;
            }
        }
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(TerrariumBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(1.0, 0.0, 1.0);
    }

    @Override
    public void render(TerrariumBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getLevel() instanceof ClientLevel level) || !(be.getBlockState().getBlock() instanceof TerrariumBlock)) {
            return;
        }
        long now = level.getGameTime();
        if (now != be.tickedAt) {
            int steps = be.tickedAt < 0 ? 1 : (int) Math.min(5, now - be.tickedAt);
            be.tickedAt = now;
            boolean night = night(level);
            for (int i = 0; i < steps; i++) tick(be, level.random, night);
        }
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls: their lives go on, unseen)
        int scene = be.getBlockState().getValue(TerrariumBlock.SCENE);
        TextureAtlasSprite sprite = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, scene == 0 ? "block/gecko_desert" : "block/gecko_jungle"));
        if (night(level)) lamp(poseStack, buffers); // (its heat lamp low and red)
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        float t = now + partialTick;
        for (int i = 0; i < be.geckos.length; i++) {
            TerrariumBlockEntity.Gecko g = be.geckos[i];
            float x = Mth.lerp(partialTick, g.px, g.x), z = Mth.lerp(partialTick, g.pz, g.z);
            float yaw = g.pyaw + Mth.wrapDegrees((g.yaw - g.pyaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * partialTick;
            boolean walking = g.pause == 0 && !g.asleep;
            float stride = walking ? Mth.sin(g.walked * 2.2F) * 0.45F : 0.0F;
            float sway = g.asleep ? 1.35F : Mth.sin(t * 0.15F + i * 2.0F) * (walking ? 0.5F : 0.2F) + (walking ? Mth.sin(g.walked * 2.2F) * 0.25F : 0.0F);
            float breathe = 1.0F + Mth.sin(t * (g.asleep ? 0.08F : 0.2F) + i) * (g.asleep ? 0.035F : 0.02F); // (asleep: tail curled round, slow deep breaths)
            poseStack.pushPose();
            poseStack.translate(x / 16.0F, FLOOR / 16.0F, z / 16.0F);
            poseStack.mulPose(Axis.YP.rotation(yaw));
            poseStack.scale(SIZE, SIZE * breathe, SIZE);
            PoseStack.Pose pose = poseStack.last();
            // (+z is its front; pixels) body, head, snout, eyes, legs, tail
            box(vc, pose, sprite, -1.3F, 0.7F, -2.0F, 1.3F, 2.0F, 2.0F, BACK, SIDE, light, overlay);
            box(vc, pose, sprite, -1.15F, 0.8F, 2.0F, 1.15F, 2.1F, 4.0F, HEAD, SIDE, light, overlay);
            box(vc, pose, sprite, -0.85F, 0.8F, 4.0F, 0.85F, 1.7F, 4.7F, HEAD, SIDE, light, overlay);
            float eyeLo = g.asleep ? 1.52F : 1.35F, eyeHi = g.asleep ? 1.66F : 1.85F; // (asleep: eyes shut to slits)
            box(vc, pose, sprite, -1.35F, eyeLo, 3.0F, -1.1F, eyeHi, 3.5F, EYE, EYE, light, overlay);
            box(vc, pose, sprite, 1.1F, eyeLo, 3.0F, 1.35F, eyeHi, 3.5F, EYE, EYE, light, overlay);
            if (scene == 1) { // (a crested gecko's crests over its eyes and down its back)
                box(vc, pose, sprite, -1.2F, 2.1F, 2.4F, -0.8F, 2.4F, 3.8F, SIDE, SIDE, light, overlay);
                box(vc, pose, sprite, 0.8F, 2.1F, 2.4F, 1.2F, 2.4F, 3.8F, SIDE, SIDE, light, overlay);
            }
            if (g.tongue > 0) {
                box(vc, pose, sprite, -0.15F, 1.0F, 4.7F, 0.15F, 1.15F, 4.7F + g.tongue * 0.15F, TONGUE, TONGUE, light, overlay);
            }
            for (int leg = 0; leg < 4; leg++) {
                float side = leg % 2 == 0 ? -1 : 1, at = leg < 2 ? 1.3F : -1.3F;
                float swing = (leg == 0 || leg == 3 ? stride : -stride);
                float lift = Math.max(0.0F, (leg == 0 || leg == 3 ? 1 : -1) * Mth.cos(g.walked * 2.2F)) * (walking ? 0.3F : 0.0F);
                float in = side * 1.3F, out = side * 2.3F, toe = side * 2.9F;
                box(vc, pose, sprite, Math.min(in, out), 0.7F, at - 0.35F + swing * 0.5F, Math.max(in, out), 1.15F, at + 0.35F + swing * 0.5F,
                        BACK, SIDE, light, overlay);
                box(vc, pose, sprite, Math.min(out - side * 0.3F, toe), lift, at - 0.55F + swing, Math.max(out - side * 0.3F, toe), 0.75F + lift,
                        at + 0.55F + swing, BACK, BELLY, light, overlay);
            }
            // the tail: four pieces, thinner and thinner, swaying
            float tx = 0, tz = -2.0F, w = 1.0F, h = 0.95F;
            for (int k = 0; k < 4; k++) {
                float bend = sway * (k + 1) * 0.3F;
                float nx = tx + Mth.sin(bend) * 1.3F, nz = tz - Mth.cos(bend) * 1.3F;
                box(vc, pose, sprite, Math.min(tx, nx) - w, 0.7F, Math.min(tz, nz), Math.max(tx, nx) + w, 0.7F + h, Math.max(tz, nz), BACK, SIDE, light, overlay);
                tx = nx;
                tz = nz;
                w *= 0.72F;
                h *= 0.78F;
            }
            poseStack.popPose();
        }
        if (be.cricket) { // (the cricket: a little dark body, its long back legs folded up beside it)
            float x = Mth.lerp(partialTick, be.cpx, be.cx), y = Mth.lerp(partialTick, be.cpy, be.cy), z = Mth.lerp(partialTick, be.cpz, be.cz);
            TextureAtlasSprite brown = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ResourceLocation.withDefaultNamespace("block/brown_terracotta"));
            poseStack.pushPose();
            poseStack.translate(x / 16.0F, y / 16.0F, z / 16.0F);
            poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(be.cvx, be.cvz)));
            PoseStack.Pose pose = poseStack.last();
            box(vc, pose, brown, -0.3F, 0.15F, -0.7F, 0.3F, 0.6F, 0.6F, BACK, SIDE, light, overlay);
            box(vc, pose, brown, -0.25F, 0.2F, 0.6F, 0.25F, 0.55F, 0.9F, BACK, SIDE, light, overlay);
            box(vc, pose, brown, -0.55F, 0.0F, -0.6F, -0.35F, 0.7F, 0.1F, BACK, SIDE, light, overlay);
            box(vc, pose, brown, 0.35F, 0.0F, -0.6F, 0.55F, 0.7F, 0.1F, BACK, SIDE, light, overlay);
            poseStack.popPose();
        }
    }

    /** Its heat lamp at night: glowing a low red, a faint red light falling from it. */
    private static void lamp(PoseStack poseStack, MultiBufferSource buffers) {
        TextureAtlasSprite white = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.withDefaultNamespace("block/white_concrete"));
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose p = poseStack.last();
        float x0 = 10.5F / 16, x1 = 13F / 16, z0 = 10.5F / 16, z1 = 13F / 16, y = 13.27F / 16, u = white.getU(0.5F), v = white.getV(0.5F);
        int full = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
        vc.addVertex(p, x0, y, z0).setColor(255, 70, 40, 255).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(full).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x1, y, z0).setColor(255, 70, 40, 255).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(full).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x1, y, z1).setColor(255, 70, 40, 255).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(full).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x0, y, z1).setColor(255, 70, 40, 255).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(full).setNormal(p, 0, -1, 0);
        // (its light, falling and spreading onto the floor below - fading as it goes)
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        float fy = 3.05F / 16, fx0 = 7.5F / 16, fx1 = 15F / 16, fz0 = 7.5F / 16, fz1 = 15F / 16;
        float[][] top = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}}, bottom = {{fx0, fz0}, {fx1, fz0}, {fx1, fz1}, {fx0, fz1}};
        for (int k = 0; k < 4; k++) {
            int n = (k + 1) % 4;
            for (int side = 0; side < 2; side++) { // (both faces)
                int a = side == 0 ? k : n, b = side == 0 ? n : k;
                glow.addVertex(p.pose(), top[a][0], y, top[a][1]).setColor(0.32F, 0.07F, 0.03F, 1.0F);
                glow.addVertex(p.pose(), top[b][0], y, top[b][1]).setColor(0.32F, 0.07F, 0.03F, 1.0F);
                glow.addVertex(p.pose(), bottom[b][0], fy, bottom[b][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
                glow.addVertex(p.pose(), bottom[a][0], fy, bottom[a][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
            }
        }
        // (a red pool of light on the floor under it)
        float cx = 11.75F / 16, cz = 11.75F / 16;
        for (int k = 0; k < 4; k++) {
            int n = (k + 1) % 4;
            glow.addVertex(p.pose(), cx, fy, cz).setColor(0.22F, 0.05F, 0.02F, 1.0F);
            glow.addVertex(p.pose(), cx, fy, cz).setColor(0.22F, 0.05F, 0.02F, 1.0F);
            glow.addVertex(p.pose(), bottom[n][0], fy, bottom[n][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
            glow.addVertex(p.pose(), bottom[k][0], fy, bottom[k][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
            glow.addVertex(p.pose(), bottom[k][0], fy, bottom[k][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F); // (and seen from below)
            glow.addVertex(p.pose(), bottom[n][0], fy, bottom[n][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
            glow.addVertex(p.pose(), cx, fy, cz).setColor(0.22F, 0.05F, 0.02F, 1.0F);
            glow.addVertex(p.pose(), cx, fy, cz).setColor(0.22F, 0.05F, 0.02F, 1.0F);
        }
    }

    /** Parts of the gecko's texture (pixels: x0, y0, x1, y1). */
    private static final float[] BACK = {0, 0, 8, 8}, SIDE = {8, 0, 16, 8}, BELLY = {0, 8, 8, 16}, HEAD = {8, 8, 16, 16},
            EYE = {15, 15, 16, 16}, TONGUE = {14, 15, 15, 16};

    /** A box (pixels): its top from {@code top}, its sides from {@code side}, underneath the belly. */
    private static void box(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, float x0, float y0, float z0, float x1, float y1, float z1,
            float[] top, float[] side, int light, int overlay) {
        float a = x0 / 16, b = y0 / 16, c = z0 / 16, d = x1 / 16, e = y1 / 16, f = z1 / 16;
        float[] bottom = top == EYE || top == TONGUE ? top : BELLY;
        quad(vc, pose, sp, top, light, overlay, 0, 1, 0, a, e, c, a, e, f, d, e, f, d, e, c);
        quad(vc, pose, sp, bottom, light, overlay, 0, -1, 0, a, b, f, a, b, c, d, b, c, d, b, f);
        quad(vc, pose, sp, side, light, overlay, 0, 0, -1, d, e, c, d, b, c, a, b, c, a, e, c);
        quad(vc, pose, sp, side, light, overlay, 0, 0, 1, a, e, f, a, b, f, d, b, f, d, e, f);
        quad(vc, pose, sp, side, light, overlay, -1, 0, 0, a, e, c, a, b, c, a, b, f, a, e, f);
        quad(vc, pose, sp, side, light, overlay, 1, 0, 0, d, e, f, d, b, f, d, b, c, d, e, c);
    }

    /** Four corners (top-left, bottom-left, bottom-right, top-right of the texture part). */
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, float[] r, int light, int overlay, float nx, float ny, float nz,
            float... p) {
        float u0 = sp.getU(r[0] / 16), u1 = sp.getU(r[2] / 16), v0 = sp.getV(r[1] / 16), v1 = sp.getV(r[3] / 16);
        float[][] uv = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
        float shade = ny > 0 ? 1.0F : ny < 0 ? 0.55F : nz != 0 ? 0.85F : 0.7F;
        int c = (int) (255 * shade);
        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(c, c, c, 255).setUv(uv[i][0], uv[i][1])
                    .setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }
}
