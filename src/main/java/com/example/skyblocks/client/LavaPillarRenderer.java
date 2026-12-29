package com.example.skyblocks.client;

import com.example.skyblocks.LavaPillarBlock;
import com.example.skyblocks.LavaPillarBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * A lava lamp pillar's block: a box round its part of the glass, traced in shaders/core/lava_pillar with the whole
 * pillar's height and its bottom block's colours (each block drawn at once with its own place in the pillar).
 */
public class LavaPillarRenderer implements BlockEntityRenderer<LavaPillarBlockEntity> {
    static ShaderInstance shader;
    private static final Matrix4f POSE = new Matrix4f(), POSE_INV = new Matrix4f();
    private static float time, segY, height, seed;
    private static int wax, liquid;
    private static final float X0 = 0.14F, X1 = 0.86F, FOOT = 0.1875F;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerLavaPillarShader(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "lava_pillar"), DefaultVertexFormat.POSITION, s -> shader = s);
        }
    }

    private static void setUp() {
        if (shader == null) {
            return;
        }
        shader.safeGetUniform("PoseMat").set(POSE);
        shader.safeGetUniform("PoseInv").set(POSE_INV);
        shader.safeGetUniform("Time").set(time);
        shader.safeGetUniform("SegY").set(segY);
        shader.safeGetUniform("Height").set(height);
        shader.safeGetUniform("Seed").set(seed);
        shader.safeGetUniform("Wax").set(((wax >> 16) & 255) / 255.0F, ((wax >> 8) & 255) / 255.0F, (wax & 255) / 255.0F);
        shader.safeGetUniform("Liquid").set(((liquid >> 16) & 255) / 255.0F, ((liquid >> 8) & 255) / 255.0F, (liquid & 255) / 255.0F);
        shader.safeGetUniform("Glitter").set(glitter ? 1.0F : 0.0F);
        shader.safeGetUniform("Warm").set(warm);
    }

    /** (this draw's: a glitter pillar, how warm it is) */
    private static boolean glitter;
    private static float warm = 1.0F;

    abstract static class Types extends RenderType {
        static final RenderType GLASS = create("skyblocks_lava_pillar", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 256,
                false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTexturingState(new TexturingStateShard("skyblocks_lava_pillar_settings", LavaPillarRenderer::setUp, () -> {}))
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public LavaPillarRenderer(BlockEntityRendererProvider.Context context) {}

    private static final java.util.Map<BlockPos, long[]> STACKS = new java.util.HashMap<>();
    private static Level cacheLevel;

    /** A block changed on the client: a pillar block came, went or changed - its stacks worked out again. */
    static void blockChanged(net.minecraft.world.level.block.state.BlockState oldState, net.minecraft.world.level.block.state.BlockState newState) {
        if (oldState.getBlock() instanceof LavaPillarBlock || newState.getBlock() instanceof LavaPillarBlock) {
            STACKS.clear();
        }
    }

    @Override
    public void render(LavaPillarBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (shader == null || level == null) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(pos))) return; // (this block of it hidden behind walls)
        // (where its pillar starts and how tall it is: remembered, worked out again only once a pillar block changes -
        // not every block of a tall pillar walking the whole stack every frame)
        if (level != cacheLevel) {
            STACKS.clear();
            cacheLevel = level;
        }
        long[] stack = STACKS.get(pos);
        if (stack == null) {
            BlockPos b0 = LavaPillarBlock.bottom(level, pos);
            stack = new long[] {b0.asLong(), LavaPillarBlock.height(level, b0)};
            if (STACKS.size() > 4096) STACKS.clear();
            STACKS.put(pos.immutable(), stack);
        }
        BlockPos bottom = BlockPos.of(stack[0]);
        int h = (int) stack[1];
        LavaPillarBlockEntity base = level.getBlockEntity(bottom) instanceof LavaPillarBlockEntity b ? b : be;
        float seconds = ((level.getGameTime() % 240000L) + partialTick) / 20.0F;
        segY = pos.getY() - bottom.getY();
        height = h;
        seed = (float) ((bottom.asLong() * 0x9E3779B97F4A7C15L >>> 44) % 1000L) / 37.0F;
        // (RGB: the wax cycling through the rainbow, as a lava lamp's; off: the wax still, the lamp dark)
        wax = base.rgb() ? Mth.hsvToRgb((float) ((seconds * 0.07 + seed * 0.1) % 1.0), 0.85F, 1.0F) : base.wax();
        liquid = base.liquid();
        // its wax: warming up for half a minute once it's switched on (moving slowly at first), cooling once it's off
        // (slowing to a stop) - its own clock running at its pace, the bottom block's for the whole pillar
        long nowNanos = System.nanoTime();
        if (base.warmth < 0.0F || Double.isNaN(base.phase)) {
            base.warmth = base.lit() ? 1.0F : 0.0F;
            base.phase = base.lit() ? seconds : seed * 7.0F;
            base.warmthTime = nowNanos;
        } else if (nowNanos != base.warmthTime) {
            float dt = Math.min((nowNanos - base.warmthTime) / 1.0E9F, 60.0F);
            base.warmth = base.lit() ? Math.min(1.0F, base.warmth + dt / LavaLampRenderer.WARM_UP) : Math.max(0.0F, base.warmth - dt / LavaLampRenderer.COOL_DOWN);
            float pace = base.speed() == 0 ? 0.5F : base.speed() == 2 ? 1.9F : 1.0F;
            float w = base.warmth * base.warmth * (3.0F - 2.0F * base.warmth);
            base.phase += dt * pace * w;
            base.warmthTime = nowNanos;
        }
        time = (float) (base.phase % 240000.0);
        glitter = base.glitter();
        warm = base.warmth;
        if (base.lit() && base.warmth > 0.05F) { // (its glow on the room round it, each block of it, in its wax's colour)
            ShaderLightRenderer.add(poseStack, 0.5F, 0.5F, 0.5F, 3.0F * (0.5F + 0.5F * base.warmth), LavaLampRenderer.soft(wax), 0.5F);
        }
        float glowK = 0.35F + 0.65F * base.warmth, liquidK = 0.3F + 0.7F * base.warmth;
        if (glowK < 0.999F) {
            wax = dim(wax, glowK);
            liquid = dim(liquid, liquidK);
        }
        POSE.set(poseStack.last().pose());
        POSE_INV.set(POSE).invert();
        float y0 = segY == 0 ? FOOT : 0.0F, y1 = segY == h - 1 ? 1.0F - FOOT : 1.0F;
        if (be.base() != null && level instanceof net.minecraft.client.multiplayer.ClientLevel cl) { // (its foot and cap of another block)
            if (segY == 0) {
                BlockSkin.box(be.base(), cl, pos, poseStack, buffers, light, overlay, 2, 0, 2, 14, 3, 14);
            }
            if (segY == h - 1) {
                BlockSkin.box(be.base(), cl, pos, poseStack, buffers, light, overlay, 3, 13, 3, 13, 16, 13);
            }
        }
        MultiBufferSource.BufferSource source = DrawNow.now(buffers);
        box(source.getBuffer(Types.GLASS), poseStack.last().pose(), y0 - 0.002F, y1 + 0.002F);
        source.endBatch(Types.GLASS);
    }

    private static int dim(int c, float k) {
        return ((int) (((c >> 16) & 255) * k) << 16) | ((int) (((c >> 8) & 255) * k) << 8) | (int) ((c & 255) * k);
    }

    /** As an item: a pillar one block tall, the wax rainbow-cycling, at once with this pose. */
    static void drawItem(PoseStack poseStack, MultiBufferSource buffers) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (shader == null) {
            return;
        }
        float seconds = mc.level == null ? 0.0F : ((mc.level.getGameTime() % 240000L) + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20.0F;
        time = seconds;
        segY = 0.0F;
        height = 1.0F;
        seed = 3.0F;
        wax = com.example.skyblocks.LavaPillarBlockEntity.DEFAULT_WAX;
        glitter = false;
        warm = 1.0F;
        liquid = com.example.skyblocks.LavaPillarBlockEntity.DEFAULT_LIQUID;
        POSE.set(poseStack.last().pose());
        POSE_INV.set(POSE).invert();
        MultiBufferSource.BufferSource source = DrawNow.now(buffers);
        box(source.getBuffer(Types.GLASS), poseStack.last().pose(), FOOT - 0.002F, 1.0F - FOOT + 0.002F);
        source.endBatch(Types.GLASS);
    }

    private static void box(VertexConsumer vc, Matrix4f m, float y0, float y1) {
        float[][] faces = {
                {X0, y0, X0, X1, y0, X0, X1, y0, X1, X0, y0, X1}, {X0, y1, X0, X0, y1, X1, X1, y1, X1, X1, y1, X0},
                {X0, y0, X0, X0, y1, X0, X1, y1, X0, X1, y0, X0}, {X0, y0, X1, X1, y0, X1, X1, y1, X1, X0, y1, X1},
                {X0, y0, X0, X0, y0, X1, X0, y1, X1, X0, y1, X0}, {X1, y0, X0, X1, y1, X0, X1, y1, X1, X1, y0, X1}};
        for (float[] f : faces) {
            for (int i = 0; i < 12; i += 3) {
                vc.addVertex(m, f[i], f[i + 1], f[i + 2]);
            }
        }
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
