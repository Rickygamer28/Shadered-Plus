package com.example.skyblocks.client;

import com.example.skyblocks.GlowColourBlockEntity;
import com.example.skyblocks.LavaLampBlock;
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
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * The jellyfish tank's water: a box inside the case, each vertex carrying which corner it is (UV0.x) and how lit the
 * tank is (UV0.y), the colour the jellyfish's; shaders/core/jelly_tank traces the water, the jellyfish and the glass.
 */
public class JellyTankRenderer implements BlockEntityRenderer<GlowColourBlockEntity> {
    static ShaderInstance shader;
    static final Matrix4f ITEM_INV = new Matrix4f();

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws java.io.IOException {
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "jelly_tank"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType WATER = create("skyblocks_jelly_tank", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096,
                false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTexturingState(new TexturingStateShard("skyblocks_jelly_tank", () -> {
                            if (shader != null) {
                                shader.safeGetUniform("JellyTime").set(LavaLampRenderer.seconds());
                                shader.safeGetUniform("ItemMode").set(0.0F);
                                shader.safeGetUniform("JellyBeat").set(beat());
                                shader.safeGetUniform("JellyEv").set(EVENTS.fill());
                            }
                        }, () -> {}))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(CULL)
                        .createCompositeState(false));
        static final RenderType ITEM = create("skyblocks_jelly_tank_item", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256,
                false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTexturingState(new TexturingStateShard("skyblocks_jelly_tank_item", () -> {
                            if (shader != null) {
                                shader.safeGetUniform("JellyTime").set(LavaLampRenderer.seconds());
                                shader.safeGetUniform("ItemMode").set(1.0F);
                                shader.safeGetUniform("JellyBeat").set(0.0F);
                                shader.safeGetUniform("LampInv").set(ITEM_INV);
                            }
                        }, () -> {}))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public JellyTankRenderer(BlockEntityRendererProvider.Context context) {}

    /** Taps on the glass (their flinch lasts 2.5 s), per tank (by its lower block). */
    /** Taps kept for their shader 2.5 seconds; food 40 (the jellyfish gathered up at the top for it, glowing brighter). */
    static final TankEvents EVENTS = new TankEvents(2.5F, 40.0F);

    /** Fed: food sprinkled in near the middle of the top. */
    public static void feed(net.minecraft.core.BlockPos lower, int seed) {
        float x = 8.0F + ((seed & 31) / 31.0F - 0.5F) * 3.0F, z = 8.0F + (((seed >> 5) & 31) / 31.0F - 0.5F) * 3.0F;
        EVENTS.food(lower.asLong(), x, z, seed);
    }
    private static float beatShown;
    private static long beatAt;

    /** A tap at x, y, z on block pos of a jellyfish tank (either half): in the tank's pixels, for its shader. */
    public static void tap(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, float x, float y, float z) {
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof com.example.skyblocks.JellyfishTankBlock)) {
            return;
        }
        boolean upper = state.getValue(com.example.skyblocks.BigLavaLampBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER;
        net.minecraft.core.BlockPos lower = upper ? pos.below() : pos;
        EVENTS.tap(lower.asLong(), x * 16.0F, (y + (upper ? 1.0F : 0.0F)) * 16.0F, z * 16.0F);
    }

    /**
     * The music near you, for the jellyfish to pulse to: a disc, the game's music, a note block (MusicReactor), or a
     * television's (TvPlayers) - eased, so a beat swells and fades rather than flickers.
     */
    private static float beat() {
        if (BeatRenderers.testBeat >= 0.0F) {
            return BeatRenderers.testBeat;
        }
        MusicReactor.tick();
        var mc = net.minecraft.client.Minecraft.getInstance();
        float now = Math.min(MusicReactor.bass() * 1.4F, 1.0F);
        if (mc.gameRenderer != null) {
            now = Math.max(now, Math.max(0.0F, com.example.skyblocks.client.tv.TvPlayers.beatNear(mc.gameRenderer.getMainCamera().getPosition(), 24)));
        }
        long at = System.nanoTime();
        float dt = beatAt == 0L ? 1.0F : Math.min((at - beatAt) / 1.0e9F, 0.25F);
        beatAt = at;
        beatShown += (Math.min(now, 1.0F) - beatShown) * Math.min(1.0F, dt * (now > beatShown ? 14.0F : 4.0F));
        return beatShown;
    }

    /** The water's box (block units, 2 tall), each face facing out, each vertex with its corner. */
    static void box(VertexConsumer vc, Matrix4f m, int r, int g, int b, float lit) {
        box(vc, m, r, g, b, lit, 0, 0);
    }

    private static final int[][] FACES = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}, {2, 6, 7, 3}, {0, 1, 5, 4}};

    /** (slot: a tap lately, TankEvents's - carried in the alpha, 255 nothing; kind: which jellyfish, carried with the corner) */
    static void box(VertexConsumer vc, Matrix4f m, int r, int g, int b, float lit, int slot, int kind) {
        int a = 255 - slot;
        float x0 = 2.0F / 16.0F, y0 = 3.3F / 16.0F, z0 = 2.0F / 16.0F, x1 = 14.0F / 16.0F, y1 = 29.0F / 16.0F, z1 = 14.0F / 16.0F;
        for (int[] f : FACES) {
            for (int k : f) {
                vc.addVertex(m, (k & 1) != 0 ? x1 : x0, (k & 2) != 0 ? y1 : y0, (k & 4) != 0 ? z1 : z0).setColor(r, g, b, a).setUv(k + 8 * kind, lit);
            }
        }
    }

    /** How lit the tank looks now (easing on and off). */
    private static float litShown(GlowColourBlockEntity be, boolean lit) {
        long now = System.nanoTime();
        if (be.shownLit < 0.0F) {
            be.shownLit = lit ? 1.0F : 0.0F;
        } else {
            float dt = Math.min((now - be.shownLitTime) / 1.0e9F, 0.25F);
            be.shownLit = lit ? Math.min(be.shownLit + dt / 0.8F, 1.0F) : Math.max(be.shownLit - dt / 0.8F, 0.0F);
        }
        be.shownLitTime = now;
        return be.shownLit;
    }

    @Override
    public void render(GlowColourBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (shader == null || !EntitySightCulling.inView(getRenderBoundingBox(be))) { // (behind walls: not drawn)
            return;
        }
        int c = GlowColourBlockEntity.shown(be, LavaLampRenderer.seconds());
        var st = be.getBlockState();
        boolean lit = st.hasProperty(LavaLampBlock.LIT) && st.getValue(LavaLampBlock.LIT);
        int kind = st.hasProperty(com.example.skyblocks.JellyfishTankBlock.KIND) ? st.getValue(com.example.skyblocks.JellyfishTankBlock.KIND) : 0;
        box(buffers.getBuffer(Types.WATER), poseStack.last().pose(), (c >> 16) & 255, (c >> 8) & 255, c & 255, litShown(be, lit),
                EVENTS.slot(be.getBlockPos().asLong()), kind);
    }

    /** As an item: drawn now with this item's matrix. */
    static void drawItem(PoseStack poseStack, MultiBufferSource buffers, int colour) {
        if (shader == null) {
            return;
        }
        Matrix4f m = poseStack.last().pose();
        ITEM_INV.set(m).invert();
        buffers = DrawNow.into(buffers); // (Iris's: drawn later, together - this one drawn now, with its own matrix)
        box(buffers.getBuffer(Types.ITEM), m, (colour >> 16) & 255, (colour >> 8) & 255, colour & 255, 1.0F);
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch(Types.ITEM);
        }
    }

    public net.minecraft.world.phys.AABB getRenderBoundingBox(GlowColourBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(1.0);
    }
}
