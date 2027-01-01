package com.example.skyblocks.client;

import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.WaterfallBlock;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/** The waterfall: a sheet of water from the spout down the wall to what's below, foam and mist where it lands. */
public class WaterfallRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    static ShaderInstance shader;
    private static float time, length;
    private static final int MAX = 48;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerWaterfallShader(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "waterfall"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType WATER = create("skyblocks_waterfall", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256,
                false, true, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTexturingState(new TexturingStateShard("skyblocks_waterfall_time", () -> {
                            if (shader != null) {
                                shader.safeGetUniform("Time").set(time);
                                shader.safeGetUniform("Length").set(length);
                            }
                        }, () -> {}))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    /** A salmon, now and then leaping up it (the game's own salmon model). */
    private final net.minecraft.client.model.SalmonModel<?> salmon;
    private static final ResourceLocation SALMON = ResourceLocation.withDefaultNamespace("textures/entity/fish/salmon.png");
    /** How long a leap lasts (ticks); (the render test) cold or not whatever the biome - -1 as it is, 0 not, 1 frozen. */
    private static final int LEAP = 26;
    static int testFrozen = -1;
    /** (the render test: every salmon this far through a leap, 0 .. 1 - below 0, as it goes) */
    static float testLeap = -1.0F;

    public WaterfallRenderer(BlockEntityRendererProvider.Context context) {
        salmon = new net.minecraft.client.model.SalmonModel<>(context.bakeLayer(net.minecraft.client.model.geom.ModelLayers.SALMON));
    }

    /** Frozen: water, in a place cold enough to snow. */
    static boolean frozen(ClientLevel level, BlockPos pos) {
        if (testFrozen >= 0) return testFrozen == 1;
        return level.getBiome(pos).value().coldEnoughToSnow(pos);
    }

    /** How far through a leap its salmon is (0 .. 1), or below 0: none now. */
    private static float leap(BlockPos pos, long tick, float partialTick) {
        if (testLeap >= 0.0F) return testLeap;
        long period = 420 + Math.floorMod(pos.hashCode() * 31, 360);
        long at = Math.floorMod(tick + Math.floorMod(pos.hashCode(), 997), period);
        return at < LEAP ? (at + partialTick) / LEAP : -1.0F;
    }

    /** Each waterfall's fall (blocks) and when it was looked at: again each second, not every frame (up to MAX blocks each look). */
    private static final java.util.Map<SimpleRenderedBlockEntity, long[]> FALLS = new java.util.WeakHashMap<>();

    static int fallen(SimpleRenderedBlockEntity be, ClientLevel level, BlockPos pos) {
        long now = level.getGameTime();
        long[] f = FALLS.get(be);
        if (f == null || now - f[0] >= 20 || now < f[0]) {
            f = new long[] {now, fall(level, pos)};
            FALLS.put(be, f);
        }
        return (int) f[1];
    }

    /** How far it falls: down to the first thing below that stops water (or MAX). */
    private static int fall(ClientLevel level, BlockPos pos) {
        for (int i = 1; i <= MAX; i++) {
            BlockState s = level.getBlockState(pos.below(i));
            if (!s.isAir() && (s.blocksMotion() || !s.getFluidState().isEmpty())) {
                return i;
            }
        }
        return MAX;
    }

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (shader == null || !(be.getLevel() instanceof ClientLevel level) || !(be.getBlockState().getBlock() instanceof WaterfallBlock)) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        Direction facing = be.getBlockState().getValue(WaterfallBlock.FACING);
        int blocks = fallen(be, level, pos);
        float top = 10.0F / 16, bottom = 1.0F - blocks; // (the top of the block it lands on)
        length = top - bottom;
        time = ((level.getGameTime() % 240000L) + partialTick) / 20.0F + (pos.asLong() & 63);
        // (its water not drawn when every chunk section it's in is hidden from you, behind walls - its splashes as ever)
        com.noodlegamer76.shadered.client.util.SkyblockType sky = be instanceof com.example.skyblocks.WaterfallBlockEntity w ? w.sky() : null;
        int width = be.getBlockState().hasProperty(WaterfallBlock.WIDTH) ? be.getBlockState().getValue(WaterfallBlock.WIDTH) : 1;
        boolean frozen = sky == null && frozen(level, pos);
        if (EntitySightCulling.inView(getRenderBoundingBox(be))) {
            if (frozen) {
                frozen(level, pos, facing, blocks, bottom, top, poseStack, buffers, width, overlay);
            } else {
                draw(level, pos, facing, bottom, top, poseStack, buffers, width, sky, partialTick);
                if (sky == null && blocks >= 3) leapingSalmon(level, pos, facing, bottom, blocks, poseStack, buffers, partialTick, overlay);
            }
        }
        if (!frozen) splashes(be, level, pos, facing, bottom, sky != null, blocks);
    }

    /** Its sheet's half-width (blocks): narrow, as it always was, wide. */
    private static final float[] HALF = {3.0F / 16.0F, 5.5F / 16.0F, 7.0F / 16.0F};
    private final SkyWindow.Quads quads = new SkyWindow.Quads();

    private void draw(ClientLevel level, BlockPos pos, Direction facing, float bottom, float top, PoseStack poseStack, MultiBufferSource buffers,
                      int width, com.noodlegamer76.shadered.client.util.SkyblockType sky, float partialTick) {
        float lit = Math.max(0.3F, brightness(level, pos, facing));

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot() + 180.0F)));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        Matrix4f m = poseStack.last().pose();
        float half = HALF[Math.max(0, Math.min(2, width))], xa = 0.5F - half, xb = 0.5F + half;
        float z0 = 11.0F / 16, z1 = 9.5F / 16, lip = 1.5F / 16;
        float pz = z1 - 0.2F, r = 0.75F * (0.55F + 0.45F * half / HALF[1]);
        if (sky != null) { // a sky pouring down: a window into it, the same shape, its edges glowing a little
            RenderType window = SkyWindow.type(sky.name(), "NORMAL");
            if (window != null) {
                quads.clear();
                quads.add(xa, top + lip, z0, xb, top + lip, z0, xb, top, z1, xa, top, z1);
                quads.add(xa, top, z1, xb, top, z1, xb, bottom, z1 + 0.5F / 16, xa, bottom, z1 + 0.5F / 16);
                int seg = 12; // (its pool where it lands: round)
                for (int i = 0; i < seg; i++) {
                    float a0 = i * Mth.TWO_PI / seg, a1 = (i + 1) * Mth.TWO_PI / seg, rr = r * 0.8F;
                    float y = bottom + 0.02F;
                    quads.add(0.5F, y, pz, 0.5F + Mth.cos(a0) * rr, y, pz + Mth.sin(a0) * rr * 0.7F, 0.5F + Mth.cos(a1) * rr, y, pz + Mth.sin(a1) * rr * 0.7F,
                            0.5F + Mth.cos(a1) * rr, y, pz + Mth.sin(a1) * rr * 0.7F);
                }
                SkyWindow.draw(buffers, window, m, quads.data, quads.count);
                VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
                for (int side = 0; side < 2; side++) {
                    float x = side == 0 ? xa : xb, out = side == 0 ? -0.05F : 0.05F;
                    glow.addVertex(m, x, top, z1).setColor(220, 230, 255, 120);
                    glow.addVertex(m, x, bottom, z1 + 0.5F / 16).setColor(220, 230, 255, 120);
                    glow.addVertex(m, x + out, bottom, z1 + 0.5F / 16).setColor(200, 210, 255, 0);
                    glow.addVertex(m, x + out, top, z1).setColor(200, 210, 255, 0);
                }
            }
            poseStack.popPose();
            return;
        }
        MultiBufferSource.BufferSource source = DrawNow.now(buffers);
        VertexConsumer vc = source.getBuffer(Types.WATER);
        int c = (int) (lit * 255);
        // over the lip (curving out from the spout), then straight down the wall
        quad(vc, m, xa, xb, top + lip, z0, top, z1, 0.0F, lip, c, 200);
        quad(vc, m, xa, xb, top, z1, bottom, z1 + 0.5F / 16, lip, lip + length, c, 200);
        // the foam where it lands
        vc.addVertex(m, 0.5F - r, bottom + 0.02F, pz - r).setUv(0, 0).setColor(c, c, c, 255);
        vc.addVertex(m, 0.5F - r, bottom + 0.02F, pz + r).setUv(0, 1).setColor(c, c, c, 255);
        vc.addVertex(m, 0.5F + r, bottom + 0.02F, pz + r).setUv(1, 1).setColor(c, c, c, 255);
        vc.addVertex(m, 0.5F + r, bottom + 0.02F, pz - r).setUv(1, 0).setColor(c, c, c, 255);
        source.endBatch(Types.WATER);
        rainbow(level, pos, buffers, m, bottom, pz, r, partialTick);
        poseStack.popPose();
    }

    /**
     * On a sunny day, with the sun behind you: a little rainbow in its mist, an arc of colour over where it lands
     * (fainter the more the sun is to one side).
     */
    private static void rainbow(ClientLevel level, BlockPos pos, MultiBufferSource buffers, Matrix4f m, float bottom, float pz, float r, float partialTick) {
        if (!testRainbow && (level.isRaining() || !level.dimensionType().hasSkyLight())) {
            return;
        }
        float day = Mth.clamp((level.getSkyDarken(partialTick) - 0.55F) / 0.35F, 0.0F, 1.0F);
        BlockPos foot = BlockPos.containing(pos.getX() + 0.5, pos.getY() + bottom + 0.5, pos.getZ() + 0.5);
        float sun = Mth.clamp((level.getBrightness(net.minecraft.world.level.LightLayer.SKY, foot) - 11) / 4.0F, 0.0F, 1.0F);
        if (day * sun <= 0.0F && !testRainbow) {
            return;
        }
        float a = level.getSunAngle(partialTick);
        org.joml.Vector3f sunDir = new org.joml.Vector3f(-Mth.sin(a), Mth.cos(a), 0.0F);
        org.joml.Vector3f look = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        float behind = Mth.clamp(-look.dot(sunDir) * 2.2F, 0.0F, 1.0F);
        float k = testRainbow ? 1.0F : day * sun * behind;
        if (k <= 0.02F) {
            return;
        }
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        int[] bands = RAINBOW;
        int seg = 20;
        float r0 = r * 0.55F, bw = r * 0.06F, cz = pz - 0.15F, cy = bottom + 0.05F;
        for (int b = 0; b < bands.length; b++) {
            float ri = r0 + b * bw, ro = ri + bw;
            int col = bands[bands.length - 1 - b];
            int cr = col >> 16 & 255, cg = col >> 8 & 255, cb = col & 255, al = (int) (42 * k * (b == 0 || b == bands.length - 1 ? 0.6F : 1.0F));
            for (int i = 0; i < seg; i++) {
                float a0 = (float) Math.PI * i / seg, a1 = (float) Math.PI * (i + 1) / seg;
                float fade0 = Mth.sin(a0), fade1 = Mth.sin(a1); // (softer where it meets the water)
                vc.addVertex(m, 0.5F + Mth.cos(a0) * ri, cy + Mth.sin(a0) * ri, cz).setColor(cr, cg, cb, (int) (al * fade0));
                vc.addVertex(m, 0.5F + Mth.cos(a1) * ri, cy + Mth.sin(a1) * ri, cz).setColor(cr, cg, cb, (int) (al * fade1));
                vc.addVertex(m, 0.5F + Mth.cos(a1) * ro, cy + Mth.sin(a1) * ro, cz).setColor(cr, cg, cb, (int) (al * fade1));
                vc.addVertex(m, 0.5F + Mth.cos(a0) * ro, cy + Mth.sin(a0) * ro, cz).setColor(cr, cg, cb, (int) (al * fade0));
            }
        }
    }

    private static final int[] RAINBOW = {0xFF3B30, 0xFF9500, 0xFFE14D, 0x4CD964, 0x34AADC, 0x5856D6, 0xAF52DE};
    /** (The render test: the rainbow shown, whatever the light.) */
    public static boolean testRainbow;

    private static void splashes(SimpleRenderedBlockEntity be, ClientLevel level, BlockPos pos, Direction facing, float bottom, boolean sky, int blocks) {
        // splashes and a little mist where it lands (now and then, not every frame)
        long now = level.getGameTime();
        if (now != be.clientTick && !net.minecraft.client.Minecraft.getInstance().isPaused()) {
            be.clientTick = now;
            Direction out = facing;
            double bx = pos.getX() + 0.5 + out.getStepX() * 0.1, bz = pos.getZ() + 0.5 + out.getStepZ() * 0.1, by = pos.getY() + bottom + 0.1;
            if (sky) { // (a sky: a spark now and then where it lands, no water)
                if (level.random.nextInt(4) == 0) {
                    level.addParticle(ParticleTypes.END_ROD, bx + (level.random.nextDouble() - 0.5) * 0.6, by + 0.05, bz + (level.random.nextDouble() - 0.5) * 0.6,
                            0, 0.03, 0);
                }
                return;
            }
            if (level.random.nextInt(2) == 0) {
                level.addParticle(ParticleTypes.SPLASH, bx + (level.random.nextDouble() - 0.5) * 0.6, by, bz + (level.random.nextDouble() - 0.5) * 0.6, 0, 0.1, 0);
            }
            // (a salmon leaping out of the pool, and falling back in: a splash each time)
            if (blocks >= 3) {
                float k = leap(pos, now, 0.0F), kLast = leap(pos, now - 1, 0.0F);
                boolean jumped = k >= 0.0F && kLast < 0.0F, landed = k < 0.0F && kLast >= 0.0F;
                if (jumped || landed) {
                    double sx = pos.getX() + 0.5 + out.getStepX() * 0.25, sz = pos.getZ() + 0.5 + out.getStepZ() * 0.25;
                    for (int i = 0; i < 10; i++) {
                        level.addParticle(ParticleTypes.SPLASH, sx + (level.random.nextDouble() - 0.5) * 0.5, by + 0.1, sz + (level.random.nextDouble() - 0.5) * 0.5,
                                0, 0.15, 0);
                    }
                    level.playLocalSound(sx, by, sz, jumped ? net.minecraft.sounds.SoundEvents.SALMON_FLOP : net.minecraft.sounds.SoundEvents.GENERIC_SPLASH,
                            net.minecraft.sounds.SoundSource.NEUTRAL, 0.5F, 1.2F, false);
                }
            }
            if (level.random.nextInt(6) == 0) {
                level.addParticle(ParticleTypes.CLOUD, bx + (level.random.nextDouble() - 0.5) * 0.5, by + 0.1, bz + (level.random.nextDouble() - 0.5) * 0.5,
                        out.getStepX() * 0.01, 0.02, out.getStepZ() * 0.01);
            }
        }
    }

    /** Its salmon leaping: out of the pool up the front of the falling water, nose up, over at the top and back down in. */
    private void leapingSalmon(ClientLevel level, BlockPos pos, Direction facing, float bottom, int blocks, PoseStack poseStack, MultiBufferSource buffers,
                               float partialTick, int overlay) {
        float k = leap(pos, level.getGameTime(), partialTick);
        if (k < 0.0F) return;
        float h = Math.min(2.6F, blocks - 1.2F);
        float y = bottom + 0.15F + 4.0F * h * k * (1.0F - k);
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot() + 180.0F)));
        // (in the falling water's frame: out in front of it is -z; the fish a little way out, further at the top of its leap)
        poseStack.translate(0.0F, y, 9.5F / 16 - 0.5F - 0.22F - 0.12F * Mth.sin(Mth.PI * k));
        poseStack.mulPose(Axis.XP.rotationDegrees(-80.0F + 160.0F * k)); // (nose up, then over and down)
        poseStack.translate(0.0F, -0.15F, 0.0F);
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);
        try { // (its tail flicking)
            salmon.root().getChild("body_back").yRot = Mth.sin((level.getGameTime() + partialTick) * 1.6F) * 0.5F;
        } catch (RuntimeException ignored) {
        }
        int lit = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos.below(Math.max(1, (int) Math.ceil(-y))));
        salmon.renderToBuffer(poseStack, buffers.getBuffer(salmon.renderType(SALMON)), lit, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
    }

    private static final BlockState PACKED = net.minecraft.world.level.block.Blocks.PACKED_ICE.defaultBlockState(),
            ICE = net.minecraft.world.level.block.Blocks.ICE.defaultBlockState(), SNOW = net.minecraft.world.level.block.Blocks.SNOW_BLOCK.defaultBlockState();

    /**
     * Frozen: a column of ice where the water fell, knobbly down its length, icicles hanging off the spout's lip and a
     * mound of ice and snow where it would land - still, silent.
     */
    private static void frozen(ClientLevel level, BlockPos pos, Direction facing, int blocks, float bottom, float top, PoseStack poseStack,
                               MultiBufferSource buffers, int width, int overlay) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot() + 180.0F)));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        float half = HALF[Math.max(0, Math.min(2, width))] * 16.0F, xa = 8.0F - half, xb = 8.0F + half;
        float zs = 9.5F; // (the falling water's face, pixels)
        long seed = pos.asLong();
        // the column: a block's height at a time (its texture tiling down it), each a little wider or narrower
        for (int k = 0; k < blocks; k++) {
            float y1 = (top - k) * 16.0F, y0 = Math.max(bottom * 16.0F, y1 - 16.0F);
            if (y1 <= y0) break;
            float j = ((float) ((seed * 31 + k * 7919) & 7) / 7.0F - 0.5F) * 1.0F;
            int lit = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos.below(k));
            BlockSkin.box(PACKED, level, pos, poseStack, buffers, lit, overlay, xa - 0.4F - j, y0, zs - 1.6F - j * 0.5F, xb + 0.4F + j, y1, zs + 0.6F);
            // (a bulge of ice part way down each block)
            BlockSkin.box(PACKED, level, pos, poseStack, buffers, lit, overlay, xa + 0.6F, y0 + 4.0F, zs - 2.4F - j, xb - 0.6F, y0 + 10.0F, zs - 1.2F);
        }
        // icicles off the lip, hanging down in front of the spout
        int top16 = (int) (top * 16.0F);
        int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos);
        int n = 3 + width * 2;
        for (int i = 0; i < n; i++) {
            float x = xa - 1.0F + (xb - xa + 2.0F) * (i + 0.5F) / n;
            float len = 2.5F + ((seed >> (i * 3)) & 7) * 0.6F;
            float z = 11.6F;
            float w = 0.7F;
            for (int s = 0; s < 3; s++) {
                float y1 = top16 + 1.4F - s * len / 3.0F, y0 = y1 - len / 3.0F;
                BlockSkin.box(ICE, level, pos, poseStack, buffers, light, overlay, x - w, y0, z - w, x + w, y1, z + w);
                w *= 0.62F;
            }
        }
        // where it would land: a mound of ice, snow on it
        float yb = bottom * 16.0F;
        int litBottom = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos.below(blocks - 1));
        BlockSkin.box(PACKED, level, pos, poseStack, buffers, litBottom, overlay, xa - 3.0F, yb, zs - 6.0F, xb + 3.0F, yb + 2.0F, zs + 0.8F);
        BlockSkin.box(PACKED, level, pos, poseStack, buffers, litBottom, overlay, xa - 1.5F, yb + 2.0F, zs - 4.0F, xb + 1.5F, yb + 3.5F, zs + 0.6F);
        BlockSkin.box(SNOW, level, pos, poseStack, buffers, litBottom, overlay, xa - 2.6F, yb + 2.0F, zs - 5.6F, xa + 1.0F, yb + 2.6F, zs - 3.0F);
        BlockSkin.box(SNOW, level, pos, poseStack, buffers, litBottom, overlay, xb - 1.0F, yb + 2.0F, zs - 5.6F, xb + 2.6F, yb + 2.6F, zs - 3.0F);
        poseStack.popPose();
    }

    private static float brightness(ClientLevel level, BlockPos pos, Direction facing) {
        int packed = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos.relative(facing));
        float sky = LightTexture.sky(packed) / 15.0F * (1.0F - level.getSkyDarken() / 15.0F), block = LightTexture.block(packed) / 15.0F;
        return Math.min(1.0F, Math.max(sky, block) * 0.9F + 0.1F);
    }

    /** A strip from (y0, z0) at the top to (y1, z1) at the bottom, across x0-x1; v along it. */
    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float x1, float y0, float z0, float y1, float z1, float v0, float v1, int c, int a) {
        vc.addVertex(m, x0, y0, z0).setUv(1, v0).setColor(c, c, c, a);
        vc.addVertex(m, x1, y0, z0).setUv(0, v0).setColor(c, c, c, a);
        vc.addVertex(m, x1, y1, z1).setUv(0, v1).setColor(c, c, c, a);
        vc.addVertex(m, x0, y1, z1).setUv(1, v1).setColor(c, c, c, a);
    }

    @Override
    public boolean shouldRenderOffScreen(SimpleRenderedBlockEntity be) {
        return true;
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).expandTowards(0, -MAX, 0).inflate(1.0);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
