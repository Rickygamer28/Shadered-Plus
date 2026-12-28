package com.example.skyblocks.client;

import com.example.skyblocks.HotSpringBlock;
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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The hot spring's water: its animated milky blue surface (textures/block/hot_spring_water, rippling and bubbling), see
 * through to the pale stone, glowing faintly of its own; reaching across into the next spring where they join.
 */
public class HotSpringRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    private static final ResourceLocation WATER = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/hot_spring_water");

    public HotSpringRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof HotSpringBlock)) {
            return;
        }
        boolean n = state.getValue(HotSpringBlock.NORTH), s = state.getValue(HotSpringBlock.SOUTH);
        boolean e = state.getValue(HotSpringBlock.EAST), w = state.getValue(HotSpringBlock.WEST);
        float x0 = w ? 0.0F : 2.0F / 16.0F, x1 = e ? 1.0F : 14.0F / 16.0F, z0 = n ? 0.0F : 2.0F / 16.0F, z1 = s ? 1.0F : 14.0F / 16.0F;
        float y = HotSpringBlock.SURFACE;
        TextureAtlasSprite sp = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WATER);
        // (a little light of its own: the warm water glows softly at night)
        int glow = LightTexture.pack(Math.max(LightTexture.block(light), 9), LightTexture.sky(light));
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose pose = poseStack.last();
        // (the texture's position by world position, so joined springs are one water)
        v(vc, pose, sp, x0, y, z0, glow, overlay);
        v(vc, pose, sp, x0, y, z1, glow, overlay);
        v(vc, pose, sp, x1, y, z1, glow, overlay);
        v(vc, pose, sp, x1, y, z0, glow, overlay);
        if (state.getValue(HotSpringBlock.DUCK) && be.getLevel() != null
                && EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()))) { // (behind walls: not drawn)
            duck(be, poseStack, buffers, net.minecraft.client.renderer.LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above())); // (lit as the air over it)
        }
    }

    // ---- the toy duck: drifting round its spring, bobbing; someone getting in sets it spinning ----

    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/fm_glow_white");
    /** Its pieces (x from tail to beak, y up, z across - block units) and colours. */
    private static final float[][] PARTS = {
            {-0.09F, 0.0F, -0.06F, 0.08F, 0.075F, 0.06F}, {-0.115F, 0.04F, -0.03F, -0.07F, 0.1F, 0.03F},
            {-0.05F, 0.025F, 0.06F, 0.04F, 0.062F, 0.07F}, {-0.05F, 0.025F, -0.07F, 0.04F, 0.062F, -0.06F},
            {0.025F, 0.07F, -0.04F, 0.1F, 0.14F, 0.04F}, {0.1F, 0.087F, -0.025F, 0.135F, 0.104F, 0.025F},
            {0.07F, 0.108F, 0.04F, 0.088F, 0.124F, 0.044F}, {0.07F, 0.108F, -0.044F, 0.088F, 0.124F, -0.04F}};
    private static final int[] COLOURS = {0xFFD62A, 0xFFD62A, 0xF2C21E, 0xF2C21E, 0xFFDA36, 0xFF8C1E, 0x161616, 0x161616};
    /** Per spring: its spin (angle, speed), when last drawn, how many were in it last time looked, when looked. */
    private static final java.util.Map<net.minecraft.world.level.block.entity.BlockEntity, double[]> SPIN = new java.util.WeakHashMap<>();

    /** (the render test: how fast this spring's duck is spinning, radians a second) */
    static double spin(net.minecraft.core.BlockPos pos) {
        for (var e : SPIN.entrySet()) {
            if (e.getKey().getBlockPos().equals(pos)) return e.getValue()[1];
        }
        return -1;
    }

    private static void duck(SimpleRenderedBlockEntity be, PoseStack poseStack, MultiBufferSource buffers, int light) {
        net.minecraft.world.level.Level level = be.getLevel();
        double now = LavaLampRenderer.seconds();
        double[] sp = SPIN.computeIfAbsent(be, k -> new double[] {0, 0, now, -1, -1});
        float dt = (float) Math.max(0.0, Math.min(0.25, now - sp[2]));
        sp[2] = now;
        long tick = level.getGameTime();
        if (tick - (long) sp[4] >= 4 || tick < sp[4]) { // (a look every few ticks: who's in the water)
            sp[4] = tick;
            int in = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(be.getBlockPos()).expandTowards(0, 0.5, 0)).size();
            if (sp[3] >= 0 && in > sp[3]) {
                sp[1] = 14.0; // (a splash: round it goes)
            }
            sp[3] = in;
        }
        sp[1] *= Math.exp(-dt * 1.3);
        sp[0] = (sp[0] + sp[1] * dt) % (Math.PI * 2);
        long h = be.getBlockPos().asLong() * 0x9E3779B97F4A7C15L;
        float ph = ((h >>> 40) & 0xFFFF) / 65536.0F * 20.0F;
        float t = (float) now;
        float x = 0.5F + 0.17F * net.minecraft.util.Mth.sin(t * 0.13F + ph), z = 0.5F + 0.17F * net.minecraft.util.Mth.sin(t * 0.11F + ph * 1.7F + 1.0F);
        float vx = 0.13F * net.minecraft.util.Mth.cos(t * 0.13F + ph), vz = 0.11F * net.minecraft.util.Mth.cos(t * 0.11F + ph * 1.7F + 1.0F);
        float yaw = (float) Math.atan2(vz, vx) + (float) sp[0];
        float bob = 0.008F * net.minecraft.util.Mth.sin(t * 2.2F + ph) + 0.012F * (float) Math.min(1.0, sp[1] / 14.0) * net.minecraft.util.Mth.sin(t * 9.0F);
        poseStack.pushPose();
        poseStack.translate(x, HotSpringBlock.SURFACE - 0.022F + bob, z);
        poseStack.mulPose(com.mojang.math.Axis.YP.rotation(-yaw));
        poseStack.mulPose(com.mojang.math.Axis.XP.rotation(0.06F * net.minecraft.util.Mth.sin(t * 1.7F + ph)));
        poseStack.mulPose(com.mojang.math.Axis.ZP.rotation(0.05F * net.minecraft.util.Mth.sin(t * 1.3F + ph * 0.7F)));
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose pose = poseStack.last();
        float u = (white.getU0() + white.getU1()) * 0.5F, w = (white.getV0() + white.getV1()) * 0.5F;
        for (int i = 0; i < PARTS.length; i++) {
            box(vc, pose, PARTS[i], COLOURS[i], u, w, light);
        }
        poseStack.popPose();
    }

    private static final int[][] BOX = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}, {2, 6, 7, 3}, {0, 1, 5, 4}};
    private static final float[][] BOX_N = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}};

    private static void box(VertexConsumer vc, PoseStack.Pose pose, float[] b, int c, float u, float w, int light) {
        int r = c >> 16 & 255, g = c >> 8 & 255, bl = c & 255;
        for (int f = 0; f < 6; f++) {
            for (int k : BOX[f]) {
                vc.addVertex(pose, (k & 1) != 0 ? b[3] : b[0], (k & 2) != 0 ? b[4] : b[1], (k & 4) != 0 ? b[5] : b[2]).setColor(r, g, bl, 255).setUv(u, w)
                        .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, BOX_N[f][0], BOX_N[f][1], BOX_N[f][2]);
            }
        }
    }

    private static void v(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, float x, float y, float z, int light, int overlay) {
        vc.addVertex(pose, x, y, z).setColor(255, 255, 255, 214).setUv(sp.getU(x), sp.getV(z)).setOverlay(overlay).setLight(light)
                .setNormal(pose, 0, 1, 0);
    }
}
