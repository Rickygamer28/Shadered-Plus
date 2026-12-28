package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.WhirlpoolBlockEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * The whirlpool singularity: alone, a vortex swirling down in its frame - each fluid it holds a band of its own, flowing
 * round and down the funnel in a spiral (shaders/core/whirlpool), the bands stirred into each other where they meet -
 * rising from the bottom of its frame, wider and taller the fuller it is. In its
 * containment tank: the tank filled with what it holds, in layers by how heavy each is (the lightest - gases - at the
 * top), its surface rippling when something comes in or goes out, the whirlpool swirling down from it in the middle.
 */
public class WhirlpoolRenderer implements BlockEntityRenderer<WhirlpoolBlockEntity> {
    private static final int SEGMENTS = 24, RINGS = 14;
    /** (In a tank: the vortex's shape, scaled up to the tank.) */
    private static final float TANK_RIM = 0.42F, TANK_DEPTH = 0.46F;
    /** The vortex's throat: just over its frame's floor. */
    private static final float BOTTOM = 0.2F;

    /** How wide (its rim's radius) and tall the vortex is, by how full it is. */
    private static float rim(float full) {
        return 0.12F + 0.3F * full;
    }

    private static float depth(float full) {
        return 0.1F + 0.56F * full;
    }

    public WhirlpoolRenderer(BlockEntityRendererProvider.Context context) {}

    /** One fluid as it's drawn: its picture, tint, brightness, how much of the whole. */
    record Look(TextureAtlasSprite sprite, int argb, boolean glows, float share, boolean gas, int density, int mean, FluidStack stack, long amount,
                        boolean hot, int viscosity) {}

    private static Look look(FluidStack fluid, long amount, long total) {
        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid.getFluid());
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ext.getStillTexture(fluid));
        int tint = ext.getTintColor(fluid);
        net.neoforged.neoforge.fluids.FluidType type = fluid.getFluid().getFluidType();
        return new Look(sprite, tint | 0xFF000000, type.getLightLevel(fluid) > 0, total <= 0 ? 0 : (float) amount / total,
                type.isLighterThanAir(), type.getDensity(fluid), StorageSkins.fluidColour(fluid), fluid, amount, type.getTemperature(fluid) >= 1000,
                type.getViscosity(fluid));
    }

    @Override
    public void render(WhirlpoolBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        // (in a tank it's drawn from afar: not when every chunk section it's in is hidden from you, behind walls - its
        // gauge easing on as ever)
        boolean seen = be.tank() <= 0 || EntitySightCulling.inView(getRenderBoundingBox(be));
        if (be.tank() > 0) {
            if (be.entries().isEmpty()) {
                be.shownFull = be.shownFull < 0 ? 0 : be.shownFull * 0.95F;
            }
            if (seen) {
                gauges(be, poseStack.last(), buffers, light);
            }
        }
        if (be.entries().isEmpty()) {
            return;
        }
        if (!seen) {
            float full = be.fullness();
            be.shownFull = be.shownFull < 0 ? full : be.shownFull + (full - be.shownFull) * 0.05F;
            return;
        }
        List<Look> looks = LOOKS; // (kept from frame to frame: whirlpools are drawn one at a time, on the render thread)
        looks.clear();
        for (WhirlpoolBlockEntity.Entry e : be.entries()) {
            looks.add(look(e.fluid, e.amount, be.total()));
        }
        ownOrder = be.ownOrder();
        float full = be.fullness();
        be.shownFull = be.shownFull < 0 ? full : be.shownFull + (full - be.shownFull) * 0.05F;

        float seconds = (System.currentTimeMillis() % 3_600_000L) / 1000.0F;
        if (be.skin() != 0 && !be.still() && StorageSkins.ready()) {
            // (one of its other skins: the water planet, the bubbles, the fluid helix - StorageSkins; alone, inside its
            // frame; in a tank, filling it)
            int n = Math.min(10, be.entries().size());
            int[] rgb = RGB_N[n];
            float[] shares = SHARES_N[n];
            int glow = 0;
            float[][] sprites = SPRITES_N[n];
            // (lightest first: on the planet, the light ones on top and the heavy ones at the bottom)
            int[] order = order(be.entries().size());
            if (!be.ownOrder()) { // (as listed: the top of the list first - on top, the first strand)
                for (int i = 1; i < be.entries().size(); i++) { // (kept in order where alike, as a sort of the list always did)
                    int v = order[i], j = i - 1;
                    while (j >= 0 && looks.get(order[j]).density() > looks.get(v).density()) {
                        order[j + 1] = order[j];
                        j--;
                    }
                    order[j + 1] = v;
                }
            }
            for (int i = 0; i < n; i++) {
                int k = order[i];
                rgb[i] = StorageSkins.fluidColour(be.entries().get(k).fluid);
                sprites[i] = StorageSkins.fluidSprite(be.entries().get(k).fluid);
                shares[i] = looks.get(k).share();
                if (looks.get(k).glows()) {
                    glow |= 1 << i;
                }
            }
            float half = be.tank() > 0 ? (be.tank() - 1) / 2.0F - 0.53F : 0.37F;
            // (alone: lifted a little, so the box it's traced in starts over its frame's floor plate - the plate hid its
            // lowest part, the helix's foot and anything short, seen from above)
            poseStack.pushPose();
            if (be.tank() <= 0) poseStack.translate(0.0F, 0.07F, 0.0F);
            StorageSkins.draw(poseStack, buffers, StorageSkins.PLANET + be.skin() - 1, Math.max(be.shownFull, 0.05F), be.tank() > 0, half, rgb, shares, glow, sprites);
            poseStack.popPose();
            return;
        }
        if (be.tank() > 0) {
            tank(be, looks, poseStack, buffers, light, seconds);
        } else if (be.still() && layersSkin(be, looks, poseStack, buffers, 0.365F)) {
            // (still: what it holds settled in layers inside its frame - StorageSkins)
        } else if (be.still()) {
            // (a plain tank: what it holds in layers inside its frame)
            layers(be, looks, poseStack, buffers.getBuffer(Types.POOL), light, seconds,
                    0.135F, 0.19F, 0.865F, 0.86F, false);
        } else {
            // (alone: it starts small at the bottom of its frame, and grows wider and taller the more it holds)
            float grown = Math.max(be.shownFull, 0.05F);
            vortex(looks, rim(grown), depth(grown), BOTTOM + depth(grown), poseStack, buffers, light, seconds);
            pours(be, looks, poseStack.last(), buffers.getBuffer(Types.POOL), light, seconds, 0.5F, 0.5F, rim(grown) * 0.62F, 0.97F,
                    BOTTOM + depth(grown), 0.045F);
        }
    }

    /**
     * What's being piped in, poured into the whirlpool (as the plain tank's streams): a stream of each fluid falling
     * from above onto its funnel's rim - each at its own place round it - and a splash where it lands. Faded in and out
     * (over a second and a bit after the last of it came in).
     */
    private static void pours(WhirlpoolBlockEntity be, List<Look> looks, PoseStack.Pose pose, VertexConsumer v, int light, float t, float cx, float cz,
                              float ring, float top, float surface, float w) {
        long now = System.currentTimeMillis();
        int k = 0;
        TextureAtlasSprite white = null;
        for (Look l : looks) {
            Long at = be.pouredAt.get(l.stack().getFluid());
            if (at == null || l.gas() || k >= 6) continue;
            float age = (now - at) / 1000.0F;
            if (age > 1.6F || age < 0.0F) continue;
            float fade = Math.min(1.0F, age / 0.12F) * Math.min(1.0F, (1.6F - age) / 0.5F); // (in quickly, out softly)
            int slot = Math.floorMod(BuiltInRegistries.FLUID.getKey(l.stack().getFluid()).hashCode(), 6) + k;
            float ang = slot * 1.047F + 0.4F;
            float x = cx + Mth.cos(ang) * ring, z = cz + Mth.sin(ang) * ring;
            if (top - surface < 0.04F) continue;
            int lit = l.glows() ? LightTexture.FULL_BRIGHT : light;
            int argb = (l.argb() & 0x00FFFFFF) | ((int) (0xF0 * fade) << 24);
            float ww = w * (0.55F + 0.45F * fade);
            // (its picture running down it)
            for (float y0 = surface; y0 < top - 0.001F; y0 += 0.25F) {
                float y1 = Math.min(top, y0 + 0.25F), vv = frac(y0 * 0.7F + t * 2.0F) * 0.7F;
                float vh = vv + (y1 - y0) * 0.3F;
                for (int sd = 0; sd < 4; sd++) {
                    float ax = sd == 0 ? x - ww : sd == 1 ? x + ww : x - ww, az = sd == 2 ? z - ww : sd == 3 ? z + ww : z - ww;
                    float bx = sd == 0 ? x - ww : sd == 1 ? x + ww : x + ww, bz = sd == 2 ? z - ww : sd == 3 ? z + ww : z + ww;
                    vertex(v, pose, ax, y1, az, l.sprite(), 0.3F, vv, argb, lit);
                    vertex(v, pose, ax, y0, az, l.sprite(), 0.3F, vh, argb, lit);
                    vertex(v, pose, bx, y0, bz, l.sprite(), 0.5F, vh, argb, lit);
                    vertex(v, pose, bx, y1, bz, l.sprite(), 0.5F, vv, argb, lit);
                }
            }
            // the splash: a ring spreading out on the surface, over and over while it pours
            if (white == null) white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
            float ph = frac(t * 2.2F + slot * 0.37F), rad = ww * (1.4F + 2.6F * ph);
            int ring2 = (int) (150 * fade * (1.0F - ph));
            int col = (0xFFFFFF & 0x00FFFFFF) | ring2 << 24;
            int seg = 10;
            for (int i = 0; i < seg; i++) {
                float a0 = i * Mth.TWO_PI / seg, a1 = (i + 1) * Mth.TWO_PI / seg, r0 = rad * 0.8F, y = surface + 0.004F;
                vertex(v, pose, x + Mth.cos(a0) * r0, y, z + Mth.sin(a0) * r0, white, 0.5F, 0.5F, col, lit);
                vertex(v, pose, x + Mth.cos(a0) * rad, y, z + Mth.sin(a0) * rad, white, 0.5F, 0.5F, col, lit);
                vertex(v, pose, x + Mth.cos(a1) * rad, y, z + Mth.sin(a1) * rad, white, 0.5F, 0.5F, col, lit);
                vertex(v, pose, x + Mth.cos(a1) * r0, y, z + Mth.sin(a1) * r0, white, 0.5F, 0.5F, col, lit);
            }
            k++;
        }
    }

    // ---- alone: the vortex ----

    // ---- the whirlpool shader: the funnel's fluids flowing round and down it, their bands stirred into each other ----

    /** (The whirlpool being drawn shows its fluids in its list's order - WhirlpoolBlockEntity.ownOrder.) */
    private static boolean ownOrder;

    static ShaderInstance shader;
    /** (This whirlpool's bands, for the shader: their pictures' rectangles, tints, where each ends; how many.) */
    private static final float[] RECTS = new float[24], TINTS = new float[24], EDGES = new float[8];
    /**
     * (Its shape, for the shader: alone, 6 times its fluids' pictures round it, its throat dark; in a tank (z 1) see
     * tankWhirlpool and the shader's tank().)
     */
    private static final float[] SHAPE = {6.0F, 1.0F, 0.0F, 0.0F};

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws java.io.IOException {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "whirlpool"), DefaultVertexFormat.PARTICLE, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType FUNNEL = create("skyblocks_whirlpool", DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS, 8192,
                false, true, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTextureState(new TextureStateShard(InventoryMenu.BLOCK_ATLAS, false, false))
                        .setTexturingState(new TexturingStateShard("skyblocks_whirlpool_bands", () -> {
                            if (shader != null) {
                                shader.safeGetUniform("Time").set((System.currentTimeMillis() % 3_600_000L) / 1000.0F);
                                for (int i = 0; i < 6; i++) {
                                    shader.safeGetUniform("Rect" + i).set(RECTS[i * 4], RECTS[i * 4 + 1], RECTS[i * 4 + 2], RECTS[i * 4 + 3]);
                                    shader.safeGetUniform("Tint" + i).set(TINTS[i * 4], TINTS[i * 4 + 1], TINTS[i * 4 + 2], TINTS[i * 4 + 3]);
                                }
                                shader.safeGetUniform("EdgesA").set(EDGES[0], EDGES[1], EDGES[2], EDGES[3]);
                                shader.safeGetUniform("EdgesB").set(EDGES[4], EDGES[5], EDGES[6], EDGES[7]);
                                shader.safeGetUniform("Shape").set(SHAPE[0], SHAPE[1], SHAPE[2], SHAPE[3]);
                            }
                        }, () -> {}))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setLightmapState(LIGHTMAP)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(true));

        /**
         * The fluids' textured pieces (the pool, the plain tank's layers): like an entity's see-through skin, but drawn into
         * the main picture - with Fabulous graphics an entity's goes to a picture of its own, mixed in afterwards by
         * depth, and the glass round the tank came out wrong (parts of the pool missing behind it).
         */
        static final RenderType POOL = create("skyblocks_whirlpool_pool", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536,
                true, true, CompositeState.builder()
                        .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                        .setTextureState(new TextureStateShard(InventoryMenu.BLOCK_ATLAS, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setLightmapState(LIGHTMAP)
                        .setOverlayState(OVERLAY)
                        // (its depth not kept: whatever order it's drawn in - some mods put everything off to be drawn
                        // together later - the whirlpool behind the water is never hidden by it)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(true));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    // (lists and rings kept from frame to frame, filled again for each whirlpool drawn - the same order, the same numbers)
    private static final List<Look> LOOKS = new ArrayList<>(), BANDS = new ArrayList<>(), RING_BANDS = new ArrayList<>();
    private static final float[] RING_R = new float[RINGS + 1], RING_Y = new float[RINGS + 1], RING_TURN = new float[RINGS + 1];
    private static float[] meshR = new float[0], meshY = new float[0];

    /** The vortex, its rim this wide round the block's middle at {@code top}, its throat {@code depth} below. */
    private static void vortex(List<Look> looks, float rim, float depth, float top, PoseStack poseStack, MultiBufferSource buffers, int light, float t) {
        if (shader != null && DrawNow.of(buffers) instanceof MultiBufferSource.BufferSource source) {
            funnel(looks, rim, depth, top, poseStack, source, light);
            return;
        }
        vortexWith(looks, rim, depth, top, poseStack, buffers.getBuffer(Types.POOL), light, t);
    }

    /** (Without the shader: the funnel's rings, each band its fluid's picture.) */
    private static void vortexWith(List<Look> looks, float rim, float depth, float top, PoseStack poseStack, VertexConsumer v, int light, float t) {
        // bands from the rim inwards: the most first
        List<Look> bands = RING_BANDS;
        bands.clear();
        bands.addAll(looks);
        if (!ownOrder) bands.sort((a, b) -> Float.compare(b.share, a.share)); // (as listed: the top of the list outermost)
        if (bands.size() > 6) {
            bands = bands.subList(0, 6);
        }
        float sum = 0;
        for (Look l : bands) {
            sum += l.share;
        }
        float throat = 0.035F;
        PoseStack.Pose pose = poseStack.last();
        float[] r = RING_R, y = RING_Y, turn = RING_TURN;
        for (int k = 0; k <= RINGS; k++) {
            float u = (float) k / RINGS;
            r[k] = throat + (rim - throat) * (float) Math.pow(1.0 - u, 1.4);
            y[k] = top - depth * (float) Math.pow(u, 1.8);
            // (a spiral, turning as one: each ring turned a little further than the one outside it - by a fixed amount, so
            // the funnel's pieces never twist round on themselves as time goes on)
            turn[k] = (t * 1.3F) % (float) (Math.PI * 2) + 2.2F * (float) Math.log(rim / r[k]);
        }
        float acc = 0;
        int band = 0;
        for (int k = 0; k < RINGS; k++) {
            // which band this ring is in
            float mid = (k + 0.5F) / RINGS * sum;
            while (band < bands.size() - 1 && mid > acc + bands.get(band).share) {
                acc += bands.get(band).share;
                band++;
            }
            Look l = bands.get(band);
            int lit = l.glows ? LightTexture.FULL_BRIGHT : light;
            int argb = (l.argb & 0x00FFFFFF) | 0xE6000000;
            for (int s = 0; s < SEGMENTS; s++) {
                double a0 = Math.PI * 2 * s / SEGMENTS, a1 = Math.PI * 2 * (s + 1) / SEGMENTS;
                float x00 = 0.5F + r[k] * (float) Math.cos(a0 + turn[k]), z00 = 0.5F + r[k] * (float) Math.sin(a0 + turn[k]);
                float x01 = 0.5F + r[k] * (float) Math.cos(a1 + turn[k]), z01 = 0.5F + r[k] * (float) Math.sin(a1 + turn[k]);
                float x10 = 0.5F + r[k + 1] * (float) Math.cos(a0 + turn[k + 1]), z10 = 0.5F + r[k + 1] * (float) Math.sin(a0 + turn[k + 1]);
                float x11 = 0.5F + r[k + 1] * (float) Math.cos(a1 + turn[k + 1]), z11 = 0.5F + r[k + 1] * (float) Math.sin(a1 + turn[k + 1]);
                float u0 = (s % 4) / 4.0F, u1 = u0 + 0.25F, v0 = (k % 4) / 4.0F, v1 = v0 + 0.25F;
                // (darker deeper in; lighter spiral arms of foam winding down it)
                double arm = Math.sin(3.0 * (a0 + turn[k]) + Math.log(r[k] / rim) * 6.0);
                int shade = shade(argb, (1.0F - 0.55F * k / RINGS) * (0.8F + 0.35F * (float) Math.max(0.0, arm)));
                vertex(v, pose, x00, y[k], z00, l.sprite, u0, v0, shade, lit);
                vertex(v, pose, x10, y[k + 1], z10, l.sprite, u0, v1, shade, lit);
                vertex(v, pose, x11, y[k + 1], z11, l.sprite, u1, v1, shade, lit);
                vertex(v, pose, x01, y[k], z01, l.sprite, u1, v0, shade, lit);
            }
        }
        // the throat: dark
        Look l = bands.get(bands.size() - 1);
        for (int s = 0; s < SEGMENTS; s++) {
            double a0 = Math.PI * 2 * s / SEGMENTS, a1 = Math.PI * 2 * (s + 1) / SEGMENTS;
            float yb = y[RINGS];
            vertex(v, pose, 0.5F, yb - 0.03F, 0.5F, l.sprite, 0.5F, 0.5F, 0xF0050A10, light);
            vertex(v, pose, 0.5F, yb - 0.03F, 0.5F, l.sprite, 0.5F, 0.5F, 0xF0050A10, light);
            vertex(v, pose, 0.5F + throat * (float) Math.cos(a1), yb, 0.5F + throat * (float) Math.sin(a1), l.sprite, 0.6F, 0.6F, 0xF0050A10, light);
            vertex(v, pose, 0.5F + throat * (float) Math.cos(a0), yb, 0.5F + throat * (float) Math.sin(a0), l.sprite, 0.4F, 0.6F, 0xF0050A10, light);
        }
    }

    /** The funnel, drawn now with the whirlpool shader: still rings, the fluids flowing over them in the shader. */
    private static void funnel(List<Look> looks, float rim, float depth, float top, PoseStack poseStack, MultiBufferSource.BufferSource source, int light) {
        bands(looks);
        // (nothing else flushed: only its own batch, drawn at once below with this whirlpool's uniforms)
        SHAPE[0] = 6.0F;
        SHAPE[1] = 1.0F;
        SHAPE[2] = 0.0F;
        SHAPE[3] = 0.0F;
        VertexConsumer v = source.getBuffer(Types.FUNNEL);
        funnelMesh(v, poseStack.last(), 0.5F, 0.5F, rim, 0.035F, depth, top, light, RINGS, 2, 0.5F);
        source.endBatch(Types.FUNNEL);
    }

    /** This whirlpool's fluids, for the shader: the most first (outermost), at most six. */
    private static List<Look> bands(List<Look> looks) {
        List<Look> bands = BANDS;
        bands.clear();
        bands.addAll(looks);
        if (!ownOrder) bands.sort((a, b) -> Float.compare(b.share, a.share)); // (as listed: the top of the list outermost)
        if (bands.size() > 6) {
            bands = bands.subList(0, 6);
        }
        float sum = 0;
        for (Look l : bands) {
            sum += l.share;
        }
        float acc = 0;
        java.util.Arrays.fill(EDGES, 1.0F);
        for (int i = 0; i < 6; i++) {
            Look l = bands.get(Math.min(i, bands.size() - 1));
            RECTS[i * 4] = l.sprite.getU0();
            RECTS[i * 4 + 1] = l.sprite.getV0();
            RECTS[i * 4 + 2] = l.sprite.getU1();
            RECTS[i * 4 + 3] = l.sprite.getV1();
            TINTS[i * 4] = ((l.argb >> 16) & 0xFF) / 255.0F;
            TINTS[i * 4 + 1] = ((l.argb >> 8) & 0xFF) / 255.0F;
            TINTS[i * 4 + 2] = (l.argb & 0xFF) / 255.0F;
            TINTS[i * 4 + 3] = l.glows ? 1.0F : 0.0F;
            if (i < bands.size()) {
                acc += l.share;
                EDGES[i] = sum > 0 ? acc / sum : 1.0F;
            }
        }
        EDGES[6] = bands.size();
        return bands;
    }

    /** The funnel's rings round (cx, cz): its rim at {@code top}, down {@code depth} to its throat. */
    private static void funnelMesh(VertexConsumer v, PoseStack.Pose pose, float cx, float cz, float rim, float throat, float depth, float top, int light,
                                   int rings, int step, float darken) {
        if (meshR.length < rings + 1) {
            meshR = new float[rings + 1];
            meshY = new float[rings + 1];
        }
        float[] r = meshR, y = meshY;
        for (int k = 0; k <= rings; k++) {
            float u = (float) k / rings;
            r[k] = throat + (rim - throat) * (float) Math.pow(1.0 - u, 1.4);
            y[k] = top - depth * (float) Math.pow(u, 1.8);
        }
        for (int k = 0; k < rings; k++) {
            float s0 = (float) k / rings, s1 = (float) (k + 1) / rings;
            int c0 = funnelColour(s0, darken), c1 = funnelColour(s1, darken);
            for (int s = 0; s < SEG; s += step) {
                float u0 = (float) s / SEG, u1 = (float) (s + step) / SEG;
                float ca = COS[s], sa = SIN[s], cb = COS[s + step], sb = SIN[s + step];
                funnelVertex(v, pose, cx + r[k] * ca, y[k], cz + r[k] * sa, u0, s0, c0, light);
                funnelVertex(v, pose, cx + r[k + 1] * ca, y[k + 1], cz + r[k + 1] * sa, u0, s1, c1, light);
                funnelVertex(v, pose, cx + r[k + 1] * cb, y[k + 1], cz + r[k + 1] * sb, u1, s1, c1, light);
                funnelVertex(v, pose, cx + r[k] * cb, y[k], cz + r[k] * sb, u1, s0, c0, light);
            }
        }
    }

    /** (The funnel's way round, worked out once: SEG pieces - alone, every other one.) */
    private static final int SEG = 64;
    private static final float[] COS = new float[SEG + 1], SIN = new float[SEG + 1];

    static {
        for (int i = 0; i <= SEG; i++) {
            double a = Math.PI * 2 * i / SEG;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
        COS[SEG] = COS[0];
        SIN[SEG] = SIN[0];
    }

    /** (Darker deeper in.) */
    private static int funnelColour(float down, float darken) {
        int g = (int) (255 * (1.0F - darken * down));
        return 0xE6000000 | (g << 16) | (g << 8) | g;
    }

    private static void funnelVertex(VertexConsumer v, PoseStack.Pose pose, float x, float y, float z, float u, float w, int argb, int light) {
        v.addVertex(pose, x, y, z).setUv(u, w).setColor(argb).setLight(light);
    }

    // ---- in its tank: the tank filled, in layers ----

    private static void tank(WhirlpoolBlockEntity be, List<Look> looks, PoseStack poseStack, MultiBufferSource buffers, int light, float t) {
        tankInside(be, looks, poseStack, buffers, light, t);

    }

    /**
     * Still: what it holds settled in layers, drawn with the storage skins' shader - the heaviest at the bottom, gases
     * hanging from the top, each its own picture, the lines between them moving gently, glowing ones glowing, fizz
     * rising in them. (False without the shader: the plain layers instead.)
     */
    /** Arrays of each length up to ten (StorageSkins goes by their length), kept: filled anew for each drawing. */
    private static final int[][] RGB_N = new int[11][];
    private static final float[][] SHARES_N = new float[11][];
    private static final float[][][] SPRITES_N = new float[11][][];
    private static int[] ORDER = new int[16];

    static {
        for (int i = 0; i <= 10; i++) {
            RGB_N[i] = new int[i];
            SHARES_N[i] = new float[i];
            SPRITES_N[i] = new float[i][];
        }
    }

    /** 0, 1, 2 .. n-1, in a kept array. */
    private static int[] order(int n) {
        if (ORDER.length < n) {
            ORDER = new int[Math.max(n, ORDER.length * 2)];
        }
        for (int i = 0; i < n; i++) {
            ORDER[i] = i;
        }
        return ORDER;
    }

    /** Settled layers' order: liquids first, heaviest first; then the gases, lightest first (as listed: the list's end first). */
    private static int layerOrder(List<Look> looks, boolean own, int a, int b) {
        if (own) {
            return Integer.compare(b, a); // (as listed: the top of the list on top - the bottom of it at the bottom)
        }
        Look la = looks.get(a), lb = looks.get(b);
        if (la.gas != lb.gas) {
            return la.gas ? 1 : -1;
        }
        return la.gas ? Integer.compare(la.density, lb.density) : Integer.compare(lb.density, la.density);
    }

    private static boolean layersSkin(WhirlpoolBlockEntity be, List<Look> looks, PoseStack poseStack, MultiBufferSource buffers, float half) {
        if (!StorageSkins.ready() || looks.isEmpty()) {
            return false;
        }
        int n = Math.min(10, Math.min(looks.size(), be.entries().size()));
        int[] order = order(n);
        // (liquids first, heaviest first - from the bottom up; then the gases, lightest first - from the top down)
        boolean own = be.ownOrder();
        for (int i = 1; i < n; i++) { // (kept in order where alike, as a sort of the list always did)
            int v = order[i], j = i - 1;
            while (j >= 0 && layerOrder(looks, own, order[j], v) > 0) {
                order[j + 1] = order[j];
                j--;
            }
            order[j + 1] = v;
        }
        int[] rgb = RGB_N[n];
        float[] shares = SHARES_N[n];
        float[][] sprites = SPRITES_N[n];
        int glow = 0, gas = 0;
        for (int i = 0; i < n; i++) {
            int k = order[i];
            rgb[i] = StorageSkins.fluidColour(be.entries().get(k).fluid);
            sprites[i] = StorageSkins.fluidSprite(be.entries().get(k).fluid);
            shares[i] = looks.get(k).share;
            glow |= looks.get(k).glows ? 1 << i : 0;
            gas |= looks.get(k).gas ? 1 << i : 0;
        }
        StorageSkins.gasBits = gas;
        StorageSkins.draw(poseStack, buffers, StorageSkins.LAYERS, Math.max(be.shownFull, 0.0F), be.tank() > 0, half, rgb, shares, glow, sprites);
        StorageSkins.gasBits = 0;
        return true;
    }

    private static void tankInside(WhirlpoolBlockEntity be, List<Look> looks, PoseStack poseStack, MultiBufferSource buffers, int light, float t) {
        int r = (be.tank() - 1) / 2;
        float inset = 0.01F;
        if (be.still()) {
            PlainTank.draw(be, looks, poseStack, buffers, light, t, -(r - 1) + inset, r - inset, r);
            return;
        }
        float lo = -(r - 1) + inset, hi = r - inset;
        if (shader != null && DrawNow.of(buffers) instanceof MultiBufferSource.BufferSource source) {
            tankWhirlpool(be, looks, poseStack, source, light, lo, hi);
            float full = Math.max(be.shownFull, 0.02F);
            float surface = lo + (hi - lo) * (0.3F + 0.6F * full);
            pours(be, looks, poseStack.last(), buffers.getBuffer(Types.POOL), light, t, (lo + hi) * 0.5F, (lo + hi) * 0.5F, (hi - lo) * 0.3F, hi - 0.02F,
                    surface, 0.07F);
        } else { // (without the shader: the funnel alone, filling the tank)
            float width = 2 * r - 1, full = Math.max(be.shownFull, 0.05F);
            poseStack.pushPose();
            poseStack.translate(0.5F, -(r - 1), 0.5F);
            poseStack.scale(width, width, width);
            poseStack.translate(-0.5F, 0.0F, -0.5F);
            float depth = 0.1F + 0.82F * full;
            vortex(looks, rim(full), depth, 0.03F + depth, poseStack, buffers, light, t);
            poseStack.popPose();
        }
    }

    /**
     * The whirlpool look in its tank: a pool of what it holds reaching every wall, its surface swirling in a spiral; the
     * funnel dipping from its middle (half the tank across even nearly empty, wider the fuller); below the funnel's
     * throat a twisting spout down to the floor, landing in a ring of foam.
     */
    private static void tankWhirlpool(WhirlpoolBlockEntity be, List<Look> looks, PoseStack poseStack, MultiBufferSource.BufferSource source,
                                      int light, float lo, float hi) {
        float full = Math.max(be.shownFull, 0.02F);
        float width = hi - lo, half = width / 2.0F, height = hi - lo;
        float surface = lo + height * (0.3F + 0.6F * full);   // (the pool rises as it fills)
        PoseStack.Pose pose = poseStack.last();
        List<Look> bands = bands(looks);
        // (for the shader: its pictures at most 32 times round, out at the walls; how far out its furthest corner is)
        float far = half * 1.45F;
        SHAPE[0] = 32.0F;
        SHAPE[1] = 0.0F;
        SHAPE[2] = 1.0F;
        SHAPE[3] = far;
        poolFloor(source.getBuffer(Types.POOL), pose, bands.get(0), lo, hi, light);
        source.endBatch(Types.POOL);
        VertexConsumer v = source.getBuffer(Types.FUNNEL);
        // its points worked out once (TankLook: each once, not once for every piece it's a corner of) and kept while the
        // tank's fill and size stay the same; each frame only placed and sent, the pieces in the same order
        TankLook look = be.tankLook instanceof TankLook kept ? kept : new TankLook();
        if (!look.fits(full, lo, hi)) {
            look.build(full, lo, hi); // (filling or draining: worked out again, into the same arrays)
        }
        be.tankLook = look;
        look.draw(v, pose.pose(), light);
        source.endBatch(Types.FUNNEL);
        // the pool's sides against the glass and its floor (the outermost fluid), see-through - drawn after the funnel, so
        // from the side the funnel is seen through the water, not hidden behind it
        poolWalls(source.getBuffer(Types.POOL), pose, bands.get(0), lo, hi, surface, light);
        source.endBatch(Types.POOL); // (right after the whirlpool, over it)
    }

    static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "block/fm_glow_white");

    /**
     * The pool against the glass: its colour deepening and thickening towards the floor, its own picture faintly over
     * that (so it reads as that fluid, not a wall of noise), a bright line where its surface meets the glass, and its
     * floor dim under it.
     */
    private static void poolWalls(VertexConsumer v, PoseStack.Pose pose, Look l, float lo, float hi, float surface, int light) {
        if (surface - lo < 0.01F) {
            return;
        }
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        int lit = l.glows ? LightTexture.FULL_BRIGHT : light;
        int deep = tone(l.mean, 0.55F, 0.72F), top = tone(l.mean, 1.0F, 0.36F), line = tone(l.mean, 1.55F, 0.85F);
        int detail = (l.argb & 0x00FFFFFF) | (46 << 24);
        float[][] sides = {{lo, lo, hi, lo}, {hi, hi, lo, hi}, {lo, hi, lo, lo}, {hi, lo, hi, hi}};
        for (float[] s : sides) {
            flat(v, pose, white, s[0], s[1], s[2], s[3], lo, surface, deep, top, lit);
            flat(v, pose, white, s[0], s[1], s[2], s[3], surface - 0.035F, surface, line, line, lit);
        }
        // (its picture, faintly, a block at a time)
        for (float a = lo; a < hi - 0.001F; a = Math.min(hi, (float) Math.floor(a) + 1)) {
            float b = Math.min(hi, (float) Math.floor(a) + 1);
            column(v, pose, l, a, lo, b, lo, lo, surface - 0.035F, detail, lit);
            column(v, pose, l, b, hi, a, hi, lo, surface - 0.035F, detail, lit);
            column(v, pose, l, lo, b, lo, a, lo, surface - 0.035F, detail, lit);
            column(v, pose, l, hi, a, hi, b, lo, surface - 0.035F, detail, lit);
        }
    }

    /**
     * The brass gauges on its tank's bottom corners: a needle on each dial, from empty (lower left) round over the top to
     * full (lower right), sliding as it fills and drains and flicking when something goes in or out.
     */
    private static void gauges(WhirlpoolBlockEntity be, PoseStack.Pose pose, MultiBufferSource buffers, int light) {
        int r = (be.tank() - 1) / 2;
        float since = (System.currentTimeMillis() - be.rippleAt) / 1000.0F;
        float f = Math.max(0.0F, Math.min(1.0F, be.shownFull)) + 0.035F * (float) Math.sin(since * 18.0F) * (float) Math.exp(-since * 3.0F);
        double angle = Math.toRadians(225.0 - 270.0 * Math.max(-0.02F, Math.min(1.02F, f)));
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        VertexConsumer v = buffers.getBuffer(Types.POOL);
        float out = 0.5F / 16.0F + 0.004F, cy = -r + 9.0F / 16.0F, len = 4.6F / 16.0F, half = 0.45F / 16.0F;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                float minX = sx * r, minZ = sz * r;
                // its two outer faces: across x (normal along x) and across z (normal along z)
                for (int face = 0; face < 2; face++) {
                    float nx = face == 0 ? sx : 0, nz = face == 0 ? 0 : sz;
                    float px = face == 0 ? (sx < 0 ? minX - out : minX + 1 + out) : minX + 0.5F;
                    float pz = face == 0 ? minZ + 0.5F : (sz < 0 ? minZ - out : minZ + 1 + out);
                    // (seen from outside: its right is forward x up, forward being into the face)
                    float rx = nz, rz = -nx;
                    float tx = px + rx * cos * len, ty = cy + sin * len, tz = pz + rz * cos * len;
                    float wx = -rx * sin * half, wy = cos * half, wz = -rz * sin * half; // (across the needle)
                    int red = 0xFFC8281E, hub = 0xFF3A2A12;
                    needleQuad(v, pose, white, px + wx, cy + wy, pz + wz, tx, ty, tz, px - wx, cy - wy, pz - wz, red, light);
                    float hb = 0.9F / 16.0F;
                    needleQuad(v, pose, white, px + rx * hb, cy + hb, pz + rz * hb, px - rx * hb, cy + hb, pz - rz * hb, px - rx * hb, cy - hb, pz - rz * hb,
                            hub, light);
                    needleQuad(v, pose, white, px + rx * hb, cy + hb, pz + rz * hb, px - rx * hb, cy - hb, pz - rz * hb, px + rx * hb, cy - hb, pz + rz * hb,
                            hub, light);
                }
            }
        }
    }

    /** A triangle (as a quad with its last corner twice), seen from both sides. */
    private static void needleQuad(VertexConsumer v, PoseStack.Pose pose, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                                   float x2, float y2, float z2, int argb, int light) {
        float u = 0.5F;
        vertex(v, pose, x0, y0, z0, s, u, u, argb, light);
        vertex(v, pose, x1, y1, z1, s, u, u, argb, light);
        vertex(v, pose, x2, y2, z2, s, u, u, argb, light);
        vertex(v, pose, x2, y2, z2, s, u, u, argb, light);
        vertex(v, pose, x2, y2, z2, s, u, u, argb, light);
        vertex(v, pose, x2, y2, z2, s, u, u, argb, light);
        vertex(v, pose, x1, y1, z1, s, u, u, argb, light);
        vertex(v, pose, x0, y0, z0, s, u, u, argb, light);
    }

    /** A fluid's four sides from y0 to y1, its picture a block at a time. */
    static void sides(VertexConsumer v, PoseStack.Pose pose, Look l, float lo, float hi, float y0, float y1, int argb, int lit) {
        for (float a = lo; a < hi - 0.001F; a = Math.min(hi, (float) Math.floor(a) + 1)) {
            float b = Math.min(hi, (float) Math.floor(a) + 1);
            column(v, pose, l, a, lo, b, lo, y0, y1, argb, lit);
            column(v, pose, l, b, hi, a, hi, y0, y1, argb, lit);
            column(v, pose, l, lo, b, lo, a, y0, y1, argb, lit);
            column(v, pose, l, hi, a, hi, b, y0, y1, argb, lit);
        }
    }

    static void floorQuad(VertexConsumer v, PoseStack.Pose pose, Look l, float lo, float hi, int argb, int lit) {
        floorQuad(v, pose, l, lo, hi, lo + 0.003F, argb, lit);
    }

    /** A fluid's flat face at height y, its picture a block at a time. */
    static void floorQuad(VertexConsumer v, PoseStack.Pose pose, Look l, float lo, float hi, float y, int argb, int lit) {
        for (float a = lo; a < hi - 0.001F; a = Math.min(hi, (float) Math.floor(a) + 1)) {
            float b = Math.min(hi, (float) Math.floor(a) + 1);
            for (float c = lo; c < hi - 0.001F; c = Math.min(hi, (float) Math.floor(c) + 1)) {
                float d = Math.min(hi, (float) Math.floor(c) + 1);
                float u0 = frac(a), u1 = u0 + (b - a), v0 = frac(c), v1 = v0 + (d - c);
                vertex(v, pose, a, y, c, l.sprite, u0, v0, argb, lit);
                vertex(v, pose, b, y, c, l.sprite, u1, v0, argb, lit);
                vertex(v, pose, b, y, d, l.sprite, u1, v1, argb, lit);
                vertex(v, pose, a, y, d, l.sprite, u0, v1, argb, lit);
            }
        }
    }

    /** The pool's floor, dim under it (drawn before the funnel: the foam where the spout lands lies over it). */
    private static void poolFloor(VertexConsumer v, PoseStack.Pose pose, Look l, float lo, float hi, int light) {
        TextureAtlasSprite white = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WHITE);
        int lit = l.glows ? LightTexture.FULL_BRIGHT : light, floor = tone(l.mean, 0.45F, 0.8F);
        float y = lo + 0.003F, u = 0.5F;
        vertex(v, pose, lo, y, lo, white, u, u, floor, lit);
        vertex(v, pose, hi, y, lo, white, u, u, floor, lit);
        vertex(v, pose, hi, y, hi, white, u, u, floor, lit);
        vertex(v, pose, lo, y, hi, white, u, u, floor, lit);
    }

    /** A flat-coloured upright quad from (xa, za) to (xb, zb), {@code c0} at its foot to {@code c1} at its top. */
    private static void flat(VertexConsumer v, PoseStack.Pose pose, TextureAtlasSprite white, float xa, float za, float xb, float zb, float y0, float y1,
                             int c0, int c1, int lit) {
        float u = 0.5F;
        vertex(v, pose, xa, y1, za, white, u, u, c1, lit);
        vertex(v, pose, xa, y0, za, white, u, u, c0, lit);
        vertex(v, pose, xb, y0, zb, white, u, u, c0, lit);
        vertex(v, pose, xb, y1, zb, white, u, u, c1, lit);
    }

    /** A colour darkened (k < 1) or lightened towards white (k > 1), this see-through. */
    private static int tone(int rgb, float k, float alpha) {
        return Math.round(alpha * 255) << 24 | toned(rgb >> 16 & 255, k) << 16 | toned(rgb >> 8 & 255, k) << 8 | toned(rgb & 255, k);
    }

    private static int toned(int c, float k) {
        return k <= 1.0F ? Math.round(c * k) : Math.min(255, Math.round(c + (255 - c) * (k - 1.0F)));
    }

    /**
     * The whirlpool's look in its tank, worked out for one fill (and tank): every point (where, its texture spot, its
     * colour) and every piece's four corners, in the order they've always been sent.
     */
    private static final class TankLook {
        float full = Float.NaN, lo, hi;
        float[] x = new float[0], y = x, z = x, u = x, xi = x;
        int[] red = new int[0], green = red, blue = red, alpha = red;
        int[] quads = red;
        int points, corners;
        private final org.joml.Vector3f at = new org.joml.Vector3f();
        /** The funnel's profile (kept: worked out anew for each fill). */
        private float[] pr = new float[0], py = pr, ps = pr, pl = pr, px = pr;

        boolean fits(float full, float lo, float hi) {
            return full == this.full && lo == this.lo && hi == this.hi;
        }

        void build(float full, float lo, float hi) {
            points = 0;
            corners = 0;
            this.full = full;
            this.lo = lo;
            this.hi = hi;
            float width = hi - lo, half = width / 2.0F, height = hi - lo;
            float surface = lo + height * (0.3F + 0.6F * full);   // (the pool rises as it fills)
            float rim = width * (0.25F + 0.17F * full);            // (half the tank across at the least)
            float throatY = lo + height * 0.14F, throat = Math.max(0.07F, width * 0.035F);
            float far = half * 1.45F;
            int rings = 8;
            int funnelRings = 20, drop = Math.max(4, Math.round((throatY - lo) * 3.0F));
            int count = funnelRings + drop + 1;
            int total = (SEG + 1) * (rings + 1) + (SEG + 1) * count + (SEG / 2 + 1) * 4;
            if (x.length < total) {
                x = new float[total];
                y = new float[total];
                z = new float[total];
                u = new float[total];
                xi = new float[total];
                red = new int[total];
                green = new int[total];
                blue = new int[total];
                alpha = new int[total];
            }
            int needed = (SEG * rings + SEG * (count - 1) + SEG / 2 * 3) * 4;
            if (quads.length < needed) {
                quads = new int[needed];
            }
            // its surface: from the walls (s -1) in to the funnel's lip (s 0), round it - flat, so how far in (xi) is
            // log(lip / how far out)
            int surfaceAt = points;
            for (int j = 0; j <= SEG; j++) {
                float w = wall(Math.PI * 2 * j / SEG, half);
                for (int m = 0; m <= rings; m++) {
                    float f = (float) m / rings;
                    float ra = w + (rim - w) * f;
                    point(ra, COS[j], SIN[j], surface, (float) j / SEG, (float) Math.log(rim / ra), 1.0F, f - 1.0F, far, 0xD8);
                }
            }
            for (int j = 0; j < SEG; j++) {
                for (int m = 0; m < rings; m++) {
                    int a = surfaceAt + j * (rings + 1) + m, b = surfaceAt + (j + 1) * (rings + 1) + m;
                    quad(a, a + 1, b + 1, b);
                }
            }
            // the funnel from its lip down to its throat, then on down as the spout to the floor, flaring where it lands:
            // one surface turned round its middle, its profile worked out here - how far out, how high, which band (s),
            // how light, and how far in along it (xi: each bit of the way over how far out it is there)
            if (pr.length < count) {
                pr = new float[count];
                py = new float[count];
                ps = new float[count];
                pl = new float[count];
                px = new float[count];
            }
            float[] pr = this.pr, py = this.py, ps = this.ps, pl = this.pl, px = this.px;
            float darken = 0.3F;
            px[0] = 0.0F;
            for (int k = 0; k <= funnelRings; k++) {
                float t = (float) k / funnelRings;
                pr[k] = throat + (rim - throat) * (float) Math.pow(1.0 - t, 1.4);
                py[k] = surface - (surface - throatY) * (float) Math.pow(t, 1.8);
                ps[k] = t;
                pl[k] = 1.0F - darken * t;
            }
            for (int k = 1; k <= drop; k++) {
                float f = (float) k / drop;
                int i = funnelRings + k;
                py[i] = throatY - (throatY - lo) * f;
                pr[i] = throat * (1.0F - 0.3F * f + 0.9F * (float) Math.pow(f, 8));
                ps[i] = 1.0F;
                pl[i] = 1.0F - darken + darken * 0.5F * f; // (lighter towards the floor)
            }
            for (int k = 1; k < count; k++) {
                float dr = pr[k] - pr[k - 1], dy = py[k] - py[k - 1];
                px[k] = px[k - 1] + (float) Math.sqrt(dr * dr + dy * dy) / ((pr[k] + pr[k - 1]) * 0.5F);
            }
            int funnelAt = points;
            for (int k = 0; k < count; k++) {
                for (int j = 0; j <= SEG; j++) {
                    point(pr[k], COS[j], SIN[j], py[k], (float) j / SEG, px[k], pl[k], ps[k], far, 0xE6);
                }
            }
            for (int k = 0; k < count - 1; k++) {
                for (int j = 0; j < SEG; j++) {
                    int a = funnelAt + k * (SEG + 1) + j, b = funnelAt + (k + 1) * (SEG + 1) + j;
                    quad(a, b, b + 1, a + 1);
                }
            }
            // where it lands: a low crown of foam round its foot, thinning out across the floor (s 2 and up: the
            // shader's crown - the spout's fluid, foaming; fading to nothing at its edge)
            float foot = pr[count - 1], footXi = px[count - 1];
            // (starting right at the spout's foot: no gap between them; a little lip of splash, then thinning out)
            float[] cr = {foot, foot * 1.45F, foot * 2.1F, foot * 2.9F};
            float[] cy = {py[count - 1], lo + 0.09F, lo + 0.035F, lo + 0.01F};
            float[] cs = {2.0F, 2.03F, 2.07F, 2.12F};
            int[] ca = {0xE6, 0xC0, 0x50, 0x00};
            int crownAt = points, across = SEG / 2 + 1;
            for (int m = 0; m < 4; m++) {
                float cx = footXi - (float) Math.log(cr[m] / foot);
                for (int j = 0; j <= SEG; j += 2) {
                    point(cr[m], COS[j], SIN[j], cy[m], (float) j / SEG, cx, 1.0F, cs[m], far, ca[m]);
                }
            }
            for (int m = 0; m < 3; m++) {
                for (int j = 0; j < SEG / 2; j++) {
                    int a = crownAt + m * across + j, b = crownAt + (m + 1) * across + j;
                    quad(b, a, a + 1, b + 1);
                }
            }
        }

        /** A point: how far out (r) round which way (c, sn), how high; its colour as tankVertex always worked it out. */
        private void point(float r, float c, float sn, float py, float pu, float pxi, float shade, float s, float far, int a) {
            int n = points++;
            x[n] = 0.5F + r * c;
            y[n] = py;
            z[n] = 0.5F + r * sn;
            u[n] = pu;
            xi[n] = pxi;
            red[n] = Math.round(255 * Math.min(1.0F, shade));
            green[n] = Math.round(255 * Math.max(0.0F, Math.min(1.0F, (s + 1.0F) / 3.2F)));
            blue[n] = Math.round(255 * Math.min(1.0F, r / far));
            alpha[n] = a;
        }

        private void quad(int a, int b, int c, int d) {
            quads[corners++] = a;
            quads[corners++] = b;
            quads[corners++] = c;
            quads[corners++] = d;
        }

        /** Each point placed once (as addVertex(pose, ...) places it), then the pieces sent. */
        void draw(VertexConsumer v, org.joml.Matrix4f pose, int light) {
            float[] px = PLACED_X.length >= points ? PLACED_X : (PLACED_X = new float[points]);
            float[] py = PLACED_Y.length >= points ? PLACED_Y : (PLACED_Y = new float[points]);
            float[] pz = PLACED_Z.length >= points ? PLACED_Z : (PLACED_Z = new float[points]);
            for (int n = 0; n < points; n++) {
                pose.transformPosition(x[n], y[n], z[n], at);
                px[n] = at.x;
                py[n] = at.y;
                pz[n] = at.z;
            }
            for (int q = 0; q < corners; q++) {
                int n = quads[q];
                v.addVertex(px[n], py[n], pz[n]).setUv(u[n], xi[n]).setColor(red[n], green[n], blue[n], alpha[n]).setLight(light);
            }
        }
    }

    /** Where the tank's points went this frame (render thread only). */
    private static float[] PLACED_X = new float[0], PLACED_Y = new float[0], PLACED_Z = new float[0];

    /** How far from the tank's middle its wall is, this way round (the tank square, {@code half} to each side). */
    private static float wall(double a, float half) {
        return half / (float) Math.max(Math.abs(Math.cos(a)), Math.abs(Math.sin(a)));
    }

    /**
     * What it holds in layers in the box from (lo, lo, lo) to (hi, top, hi): heavy at the bottom, gases at the top; the
     * whirlpool swirling down from the liquid's surface in the middle, if {@code swirling}.
     */
    private static void layers(WhirlpoolBlockEntity be, List<Look> looks, PoseStack poseStack, VertexConsumer v, int light, float t,
                               float lo, float bottomY, float hi, float topY, boolean swirling) {
        float x0 = lo, x1 = hi, z0 = lo, z1 = hi, floor = bottomY, ceiling = topY;
        float height = ceiling - floor;
        float filled = height * Math.min(1.0F, be.shownFull);
        // heavy at the bottom, gases hanging from the top
        List<Look> liquids = new ArrayList<>(), gases = new ArrayList<>();
        for (Look l : looks) {
            (l.gas ? gases : liquids).add(l);
        }
        if (be.ownOrder()) {
            // (as listed: the top of the list on top, all of them settled as liquids)
            liquids.clear();
            gases.clear();
            for (int i = looks.size() - 1; i >= 0; i--) liquids.add(looks.get(i));
        } else {
            liquids.sort((a, b) -> Integer.compare(b.density, a.density));
            gases.sort((a, b) -> Integer.compare(a.density, b.density));
        }
        float liquidShare = 0;
        for (Look l : liquids) {
            liquidShare += l.share;
        }
        // (how much the surface moves: a while after something came in or went out, then barely)
        float since = (System.currentTimeMillis() - be.rippleAt) / 1000.0F;
        float ripple = (0.015F + 0.07F * Math.max(0.0F, 1.0F - since / 2.5F)) * Math.min(1.0F, (hi - lo) / 3.0F);
        PoseStack.Pose pose = poseStack.last();
        // the whirlpool itself, swirling down from the liquid's surface in the middle of the tank (as wide as most of
        // the tank, as deep as the liquid lets it be)
        float liquidH = filled * liquidShare;
        float width = hi - lo;
        float scale = width * 0.38F / TANK_RIM, scaleY = Math.min(scale, liquidH * 0.85F / TANK_DEPTH);
        boolean swirl = swirling && !liquids.isEmpty() && liquidH > 0.3F;
        float hole = swirl ? TANK_RIM * scale * 0.9F : 0.0F;
        float y = floor;
        for (int i = 0; i < liquids.size(); i++) {
            Look l = liquids.get(i);
            float h = filled * l.share;
            boolean topmost = i == liquids.size() - 1;
            box(v, pose, l, x0, y, z0, x1, y + h, z1, i == 0, topmost ? ripple : -1.0F, hole, light, t, 0.85F);
            y += h;
        }
        if (swirl) {
            poseStack.pushPose();
            poseStack.translate(0.5F, floor + liquidH + 0.01F, 0.5F);
            poseStack.scale(scale, scaleY, scale);
            poseStack.translate(-0.5F, -TANK_DEPTH, -0.5F);
            vortexWith(liquids, TANK_RIM, TANK_DEPTH, TANK_DEPTH, poseStack, v, light, t);
            poseStack.popPose();
        }
        float yTop = ceiling;
        for (int i = 0; i < gases.size(); i++) {
            Look l = gases.get(i);
            float h = filled * l.share;
            box(v, pose, l, x0, yTop - h, z0, x1, yTop, z1, true, -1.0F, 0.0F, light, t, 0.45F);
            yTop -= h;
        }
    }

    /**
     * A box of one fluid, its sides cut into block-sized squares (its picture once a block). {@code ripple} >= 0: its
     * top drawn, rippling that much, with a round hole {@code hole} wide round the block's middle (the whirlpool's);
     * {@code bottom}: its bottom drawn.
     */
    private static void box(VertexConsumer v, PoseStack.Pose pose, Look l, float x0, float y0, float z0, float x1, float y1, float z1,
                            boolean bottom, float ripple, float hole, int light, float t, float alpha) {
        if (y1 - y0 < 0.002F) {
            return;
        }
        int lit = l.glows ? LightTexture.FULL_BRIGHT : light;
        int argb = (l.argb & 0x00FFFFFF) | ((int) (alpha * 255) << 24);
        int side = shade(argb, 0.8F);
        // the four sides
        for (float a = x0; a < x1 - 0.001F; a = Math.min(x1, (float) Math.floor(a) + 1)) {
            float b = Math.min(x1, (float) Math.floor(a) + 1);
            column(v, pose, l, a, z0, b, z0, y0, y1, side, lit);
            column(v, pose, l, b, z1, a, z1, y0, y1, side, lit);
        }
        for (float a = z0; a < z1 - 0.001F; a = Math.min(z1, (float) Math.floor(a) + 1)) {
            float b = Math.min(z1, (float) Math.floor(a) + 1);
            column(v, pose, l, x0, b, x0, a, y0, y1, side, lit);
            column(v, pose, l, x1, a, x1, b, y0, y1, side, lit);
        }
        // top (rippling, a quarter block a square, round the whirlpool's hole)
        if (ripple >= 0) {
            for (float a = x0; a < x1 - 0.001F; a = Math.min(x1, (float) Math.floor(a * 4) / 4 + 0.25F)) {
                float b = Math.min(x1, (float) Math.floor(a * 4) / 4 + 0.25F);
                for (float c = z0; c < z1 - 0.001F; c = Math.min(z1, (float) Math.floor(c * 4) / 4 + 0.25F)) {
                    float d = Math.min(z1, (float) Math.floor(c * 4) / 4 + 0.25F);
                    float mx = (a + b) * 0.5F - 0.5F, mz = (c + d) * 0.5F - 0.5F;
                    if (mx * mx + mz * mz < hole * hole) {
                        continue;
                    }
                    float u0 = frac(a), u1 = u0 + (b - a), v0 = frac(c), v1 = v0 + (d - c);
                    float yaa = y1 + wave(a, c, t, ripple), yab = y1 + wave(a, d, t, ripple), ybb = y1 + wave(b, d, t, ripple), yba = y1 + wave(b, c, t, ripple);
                    vertex(v, pose, a, yaa, c, l.sprite, u0, v0, argb, lit);
                    vertex(v, pose, a, yab, d, l.sprite, u0, v1, argb, lit);
                    vertex(v, pose, b, ybb, d, l.sprite, u1, v1, argb, lit);
                    vertex(v, pose, b, yba, c, l.sprite, u1, v0, argb, lit);
                }
            }
        }
        // bottom, a square a block
        for (float a = x0; a < x1 - 0.001F; a = Math.min(x1, (float) Math.floor(a) + 1)) {
            float b = Math.min(x1, (float) Math.floor(a) + 1);
            for (float c = z0; c < z1 - 0.001F; c = Math.min(z1, (float) Math.floor(c) + 1)) {
                float d = Math.min(z1, (float) Math.floor(c) + 1);
                float u0 = frac(a), u1 = u0 + (b - a), v0 = frac(c), v1 = v0 + (d - c);
                if (bottom) {
                    int under = shade(argb, 0.6F);
                    vertex(v, pose, a, y0, c, l.sprite, u0, v0, under, lit);
                    vertex(v, pose, b, y0, c, l.sprite, u1, v0, under, lit);
                    vertex(v, pose, b, y0, d, l.sprite, u1, v1, under, lit);
                    vertex(v, pose, a, y0, d, l.sprite, u0, v1, under, lit);
                }
            }
        }
    }

    /** One side's column (from (xa, za) to (xb, zb)), cut into blocks up its height. */
    static void column(VertexConsumer v, PoseStack.Pose pose, Look l, float xa, float za, float xb, float zb, float y0, float y1, int argb, int lit) {
        float w = Math.abs(xb - xa) + Math.abs(zb - za);
        for (float a = y0; a < y1 - 0.001F; a = Math.min(y1, (float) Math.floor(a) + 1)) {
            float b = Math.min(y1, (float) Math.floor(a) + 1);
            float v0 = 1.0F - (b - (float) Math.floor(a)), v1 = 1.0F - (a - (float) Math.floor(a));
            vertex(v, pose, xa, b, za, l.sprite, 0.0F, v0, argb, lit);
            vertex(v, pose, xa, a, za, l.sprite, 0.0F, v1, argb, lit);
            vertex(v, pose, xb, a, zb, l.sprite, w, v1, argb, lit);
            vertex(v, pose, xb, b, zb, l.sprite, w, v0, argb, lit);
        }
    }

    static float wave(float x, float z, float t, float amount) {
        return amount * (float) (Math.sin(x * 2.3 + t * 2.1) * 0.6 + Math.sin(z * 1.9 - t * 1.7) * 0.4) - amount;
    }

    static float frac(float a) {
        return a - (float) Math.floor(a);
    }

    static int shade(int argb, float k) {
        int r = (int) (((argb >> 16) & 0xFF) * k), g = (int) (((argb >> 8) & 0xFF) * k), b = (int) ((argb & 0xFF) * k);
        return (argb & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    static void vertex(VertexConsumer v, PoseStack.Pose pose, float x, float y, float z, TextureAtlasSprite sprite, float u, float w,
                               int argb, int light) {
        v.addVertex(pose, x, y, z).setColor(argb).setUv(sprite.getU(Math.min(1.0F, u)), sprite.getV(Math.min(1.0F, w)))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    @Override
    public AABB getRenderBoundingBox(WhirlpoolBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(be.tank() > 0 ? be.tank() / 2.0 + 2.0 : 0.1); // (its labels float beside it)
    }

    @Override
    public boolean shouldRenderOffScreen(WhirlpoolBlockEntity be) {
        return be.tank() > 0;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
