package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.WaveMachineBlockEntity;
import com.example.skyblocks.WavePool;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The wave machine's pool: its surface drawn rolling (WavePool's waves, three steps to a block), over the still water -
 * shaders/core/wave_pool shading it: the water's colour, the sky in it at a slant, the sun's glint, foam on the crests.
 */
public class WaveMachineRenderer implements BlockEntityRenderer<WaveMachineBlockEntity> {
    static ShaderInstance shader;
    private static final int STEPS = 3;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "wave_pool"), DefaultVertexFormat.NEW_ENTITY, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType WATER = create("skyblocks_wave_pool", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 65536, false, true,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTexturingState(new TexturingStateShard("skyblocks_wave_pool_time", () -> {
                            if (shader != null) {
                                shader.safeGetUniform("WaveTime").set(LavaLampRenderer.seconds());
                                var level = Minecraft.getInstance().level;
                                float day = level == null ? 1.0F : (level.getSkyDarken(1.0F) - 0.2F) / 0.8F;
                                shader.safeGetUniform("Daylight").set(Math.max(0.0F, Math.min(1.0F, day)));
                            }
                        }, () -> {}))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(true));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public WaveMachineRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(WaveMachineBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null || shader == null) return;
        if (com.example.skyblocks.client.iris.IrisDefer.defer(be, partialTick, pose, buffers)) return;
        WavePool.Surface s = be.surface();
        if (s == null) return;
        WavePool.Waves w = be.running() ? be.waves() : new WavePool.Waves(0.0F, 1.0F, 6.0F, 0.0F, 0.0F, 0.0F);
        Direction f = be.facing();
        BlockPos o = be.getBlockPos();
        double t = level.getGameTime() + partialTick;
        // (not drawn when every chunk section under it is hidden from you: behind walls)
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return;
        int chosen = WavePool.COLOURS[Math.min(be.colour(), WavePool.COLOURS.length - 1)];
        int tint = chosen >= 0 ? chosen : net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level,
                new BlockPos(s.minX() + s.sizeX() / 2, s.y(), s.minZ() + s.sizeZ() / 2));
        float tr = (tint >> 16 & 255) / 255.0F, tg = (tint >> 8 & 255) / 255.0F, tb = (tint & 255) / 255.0F;
        var client = Minecraft.getInstance().level; // (the sky's darkness: once a frame, not a block)
        float day = client == null ? 1.0F : Math.max(0.12F, Math.min(1.0F, (client.getSkyDarken(1.0F) - 0.2F) / 0.8F));
        // its waves worked out on the graphics card when they can be (WavePoolGpu); here, on the CPU, when not
        if (WavePoolGpu.draw(be, level, s, w, f, o, t, pose.last().pose(), tr, tg, tb, day)) return;
        // the heights, on a grid three to a block over the pool's box (only where there's pool)
        int gx = s.sizeX() * STEPS + 1, gz = s.sizeZ() * STEPS + 1;
        int n = gx * gz;
        if (h.length < n) { // (kept from frame to frame: no new arrays each one)
            h = new float[n];
            foam = new float[n];
            nrm = new float[n * 3];
            extra = new int[n];
        }
        float big = Math.max(0.02F, w.height());
        boolean foamy = w.foam() > 0.0F && w.height() >= 0.08F;
        for (int i = 0; i < gx; i++) {
            for (int j = 0; j < gz; j++) {
                double x = s.minX() + (double) i / STEPS, z = s.minZ() + (double) j / STEPS;
                float calm = WavePool.calm(s, x, z);
                float hh = w.height(o, f, x, z, t, calm);
                h[i + j * gx] = hh;
                foam[i + j * gx] = 0.0F;
                if (!foamy) continue;
                float fo = w.crest(o, f, x, z, t) * (0.25F + 0.75F * calm);
                if (calm < 0.6F) fo = Math.max(fo, (0.6F - calm) * 2.4F * hh / big); // (breaking at the walls)
                foam[i + j * gx] = fo * (0.35F + 0.9F * w.foam());
            }
        }
        // each point's slope (from its neighbours on the grid), foam and height for the shader: worked out once, not
        // once for each of the up to four squares it's a corner of
        float step = 2.0F / STEPS;
        for (int i = 0; i < gx; i++) {
            for (int j = 0; j < gz; j++) {
                int k = i + j * gx;
                float hx0 = h[Math.max(i - 1, 0) + j * gx], hx1 = h[Math.min(i + 1, gx - 1) + j * gx];
                float hz0 = h[i + Math.max(j - 1, 0) * gx], hz1 = h[i + Math.min(j + 1, gz - 1) * gx];
                float nx = (hx0 - hx1) / step, nz = (hz0 - hz1) / step;
                float len = (float) Math.sqrt(nx * nx + 1.0F + nz * nz);
                nrm[k * 3] = nx / len;
                nrm[k * 3 + 1] = 1.0F / len;
                nrm[k * 3 + 2] = nz / len;
                int fo = Math.round(Math.min(1.0F, foam[k]) * 255.0F);
                int hi = Math.round(Math.min(1.0F, h[k] / 0.34F) * 255.0F);
                extra[k] = (fo & 0xFFFF) | (hi & 0xFFFF) << 16; // (as the overlay's two numbers)
            }
        }
        VertexConsumer vc = buffers.getBuffer(Types.WATER);
        PoseStack.Pose last = pose.last();
        Matrix4f m = last.pose();
        float base = s.y() + 0.889F + 0.015F - o.getY(); // (just over the still water's top)
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        Vector3f p = new Vector3f();
        for (int ci = 0; ci < s.sizeX(); ci++) {
            for (int cj = 0; cj < s.sizeZ(); cj++) {
                int wx = s.minX() + ci, wz = s.minZ() + cj;
                if (!s.has(wx, wz)) continue;
                int packed = LevelRenderer.getLightColor(level, at.set(wx, s.y() + 1, wz));
                float bright = brightness(packed, day);
                // (the colour as the game packs it from four fractions)
                int colour = (int) (bright * 255.0F) << 24 | (int) (tr * 255.0F) << 16 | (int) (tg * 255.0F) << 8 | (int) (tb * 255.0F);
                for (int a = 0; a < STEPS; a++) {
                    for (int b = 0; b < STEPS; b++) {
                        int i0 = ci * STEPS + a, j0 = cj * STEPS + b;
                        // (a quad: its four corners, wound the same way round)
                        corner(vc, m, p, s, gx, i0, j0, o, base, colour);
                        corner(vc, m, p, s, gx, i0, j0 + 1, o, base, colour);
                        corner(vc, m, p, s, gx, i0 + 1, j0 + 1, o, base, colour);
                        corner(vc, m, p, s, gx, i0 + 1, j0, o, base, colour);
                    }
                }
            }
        }
    }

    /** The grid's heights, foam, slopes (three each) and foam-and-height numbers: kept from frame to frame. */
    private static float[] h = new float[0], foam = new float[0], nrm = new float[0];
    private static int[] extra = new int[0];

    /** A corner: the whole vertex in one call (the game's buffer writes it straight into memory - the same vertex). */
    private static void corner(VertexConsumer vc, Matrix4f m, Vector3f p, WavePool.Surface s, int gx, int i, int j, BlockPos o,
                               float base, int colour) {
        int k = i + j * gx;
        float wx = s.minX() + (float) i / STEPS, wz = s.minZ() + (float) j / STEPS;
        m.transformPosition(wx - o.getX(), base + h[k], wz - o.getZ(), p);
        vc.addVertex(p.x, p.y, p.z, colour, wx % 256.0F, wz % 256.0F, extra[k], LightTexture.FULL_BRIGHT, nrm[k * 3], nrm[k * 3 + 1], nrm[k * 3 + 2]);
    }

    /** How lit it is (0 .. 1): its block light, or the sky's by day. */
    private static float brightness(int packed, float day) {
        float block = (packed & 0xFFFF) / 16 / 15.0F, sky = (packed >> 16 & 0xFFFF) / 16 / 15.0F;
        return Math.max(0.08F, Math.max(block * 0.9F, sky * day));
    }

    @Override
    public AABB getRenderBoundingBox(WaveMachineBlockEntity be) {
        WavePool.Surface s = be.surface();
        BlockPos p = be.getBlockPos();
        if (s == null) return new AABB(p).inflate(1.0);
        return new AABB(Math.min(s.minX(), p.getX()) - 1, s.y() - 1, Math.min(s.minZ(), p.getZ()) - 1, Math.max(s.minX() + s.sizeX(), p.getX() + 1) + 1,
                s.y() + 3, Math.max(s.minZ() + s.sizeZ(), p.getZ() + 1) + 1);
    }

    @Override
    public boolean shouldRenderOffScreen(WaveMachineBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
