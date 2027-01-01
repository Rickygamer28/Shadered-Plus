package com.example.skyblocks.client;

import com.example.skyblocks.GlowColourBlockEntity;
import com.example.skyblocks.LavaLampBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * A lava lamp's glass: a box round it, traced in shaders/core/lava_lamp (the round glass, the liquid, the wax blobs
 * rising and sinking). The vertex colour carries the wax colour (RGB mode worked out here) and, in its alpha, on / off.
 */
public class LavaLampRenderer implements BlockEntityRenderer<GlowColourBlockEntity> {
    static ShaderInstance shader;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws java.io.IOException {
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "lava_lamp"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> shader = s);
        }
    }

    /** Seconds of game time (for the shaders' movement), kept small. */
    static float seconds() {
        Minecraft mc = Minecraft.getInstance();
        long t = mc.level == null ? 0L : mc.level.getGameTime();
        return (float) (((t % 72_000L) + mc.getTimer().getGameTimeDeltaPartialTick(false)) / 20.0);
    }

    abstract static class Types extends RenderType {
        static final RenderType LAMP = create("skyblocks_lava_lamp", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096,
                false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTexturingState(new TexturingStateShard("skyblocks_lava_lamp_camera", () -> {
                            if (shader != null) {
                                shader.safeGetUniform("LampTime").set(seconds());
                                shader.safeGetUniform("ItemMode").set(0.0F);
                            }
                        }, () -> {}))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(CULL)
                        .createCompositeState(false));
        /** As an item: drawn at once (LampInv is this one lamp's), see LavaLampItemRenderer. */
        static final RenderType ITEM = create("skyblocks_lava_lamp_item", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256,
                false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTexturingState(new TexturingStateShard("skyblocks_lava_lamp_item", () -> {
                            if (shader != null) {
                                shader.safeGetUniform("LampTime").set(seconds());
                                shader.safeGetUniform("ItemMode").set(1.0F);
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

    public LavaLampRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(GlowColourBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls - all of it, light and all: nothing to see)
        if (shader == null) {
            return;
        }
        boolean on = be.getBlockState().hasProperty(LavaLampBlock.LIT) && be.getBlockState().getValue(LavaLampBlock.LIT);
        int c = GlowColourBlockEntity.shown(be, seconds());
        // its wax warming up after it's switched on (half a minute before it rises freely, as a real lamp's does) and
        // cooling once it's off (sinking and settling over twenty seconds); a lamp first seen is as warm as it would be
        long nowNanos = System.nanoTime();
        if (be.warmth < 0.0F) {
            be.warmth = on ? 1.0F : 0.0F;
        } else {
            float dt = Math.min((nowNanos - be.warmthTime) / 1.0E9F, 60.0F);
            be.warmth = on ? Math.min(1.0F, be.warmth + dt / WARM_UP) : Math.max(0.0F, be.warmth - dt / COOL_DOWN);
        }
        be.warmthTime = nowNanos;
        // (alpha: lit, 128 and up, or not; and how warm, in the rest)
        int warm = Math.round(be.warmth * 127.0F);
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255, a = on ? 128 + warm : warm;
        VertexConsumer vc = buffers.getBuffer(Types.LAMP);
        boolean big = be.getBlockState().getBlock() instanceof com.example.skyblocks.BigLavaLampBlock;
        if (on && be.warmth > 0.05F) { // (its glow on the room round it, in its wax's colour - brighter as it warms)
            ShaderLightRenderer.add(poseStack, 0.5F, big ? 1.0F : 0.55F, 0.5F, (big ? 4.5F : 3.0F) * (0.5F + 0.5F * be.warmth), soft(c));
        }
        float two = 4.0F * (be.second() + 1); // (+ 40 on the corner's u: two-colour wax, the second a dye's - 0 none)
        if (big) {
            // the big lamp: the same lamp stretched (see the shader), its glass from 0.55 to 1.62 blocks up
            box(vc, poseStack.last().pose(), 0.5F - 0.175F * BIG_H, 0.305F * BIG_V + BIG_Y, 0.5F - 0.175F * BIG_H,
                    0.5F + 0.175F * BIG_H, 0.805F * BIG_V + BIG_Y, 0.5F + 0.175F * BIG_H, r, g, b, a, (be.glitter() ? 3.0F : 1.0F) + two, seed(be) + 2.0F * be.speed());
        } else { // (big: 1 the big lamp; + 2 a glitter lamp - the shader's, from the corner's u: + 10 a time)
            box(vc, poseStack.last().pose(), 0.325F, 0.305F, 0.325F, 0.675F, 0.805F, 0.675F, r, g, b, a, (be.glitter() ? 2.0F : 0.0F) + two, seed(be) + 2.0F * be.speed());
        }
    }

    /** A colour half way to white: a soft tint for the room's glow (it tints what's lit: full colour would drown it). */
    static int soft(int c) {
        return ((c >> 16 & 255) + 255) / 2 << 16 | ((c >> 8 & 255) + 255) / 2 << 8 | ((c & 255) + 255) / 2;
    }

    /** Seconds its wax takes to warm up once switched on, and to cool once off. */
    static final float WARM_UP = 30.0F, COOL_DOWN = 20.0F;

    /** Each lamp's own timing (from where it stands). */
    private static float seed(GlowColourBlockEntity be) {
        long h = be.getBlockPos().asLong() * 0x9E3779B97F4A7C15L;
        return (float) ((h >>> 40) & 0xFFFF) / 65536.0F;
    }

    /** The big lamp: the small one's shape scaled across, up, and moved up (the same numbers as the shader's). */
    static final float BIG_H = 1.55F, BIG_V = 2.2F, BIG_Y = -0.143F;
    /** The item being drawn: from its drawn position back into the lamp's own space. */
    static final Matrix4f ITEM_INV = new Matrix4f();

    /** A lamp's glass as an item, drawn at once with its own matrix (small or big, wax colour, on). */
    static void drawItem(PoseStack poseStack, MultiBufferSource buffers, boolean big, int colour) {
        if (shader == null) {
            return;
        }
        Matrix4f m = poseStack.last().pose();
        ITEM_INV.set(m).invert();
        buffers = DrawNow.into(buffers); // (Iris's: drawn later, together - this one drawn now, with its own matrix)
        int r = (colour >> 16) & 255, g = (colour >> 8) & 255, b = colour & 255;
        VertexConsumer vc = buffers.getBuffer(Types.ITEM);
        if (big) {
            box(vc, m, 0.5F - 0.175F * BIG_H, 0.305F * BIG_V + BIG_Y, 0.5F - 0.175F * BIG_H,
                    0.5F + 0.175F * BIG_H, 0.805F * BIG_V + BIG_Y, 0.5F + 0.175F * BIG_H, r, g, b, 255, 1.0F, 2.0F);
        } else {
            box(vc, m, 0.325F, 0.305F, 0.325F, 0.675F, 0.805F, 0.675F, r, g, b, 255, 0.0F, 2.0F); // (seed 0, its pace as ever: + 2)
        }
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch(Types.ITEM); // (now, while the matrix is this lamp's)
        }
    }

    public net.minecraft.world.phys.AABB getRenderBoundingBox(GlowColourBlockEntity be) {
        net.minecraft.core.BlockPos p = be.getBlockPos();
        return new net.minecraft.world.phys.AABB(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 2, p.getZ() + 1);
    }

    /** A box's six faces, facing out. */
    static void box(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int r, int g, int b, int a, float big, float seed) {
        for (int[] q : FACES) { // (the same six faces, facing out, corner by corner - as ever)
            for (int corner : q) {
                vc.addVertex(m, (corner & 1) != 0 ? x1 : x0, (corner & 2) != 0 ? y1 : y0, (corner & 4) != 0 ? z1 : z0).setUv(corner + 10.0F * big, seed).setColor(r, g, b, a);
            }
        }
    }

    /** Each face's corners as bits (1 the far x, 2 the top, 4 the far z): south, north, east, west, up, down. */
    private static final int[][] FACES = {{4, 5, 7, 6}, {1, 0, 2, 3}, {5, 1, 3, 7}, {0, 4, 6, 2}, {6, 7, 3, 2}, {0, 1, 5, 4}};

    @Override
    public boolean shouldRenderOffScreen(GlowColourBlockEntity be) {
        return false;
    }
}
