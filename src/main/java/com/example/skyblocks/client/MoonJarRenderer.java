package com.example.skyblocks.client;

import com.example.skyblocks.MoonJarBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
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
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/** The moon in a moon jar (shaders/core/moon_orb): a little moon in its phase, bobbing gently, turned to face you. */
public class MoonJarRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    static ShaderInstance shader;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "moon_orb"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType ORB = create("skyblocks_moon_orb", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, true,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public MoonJarRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) {
            return; // (behind walls: none of it to be seen)
        }
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || shader == null || !state.hasProperty(MoonJarBlock.MOON) || !state.getValue(MoonJarBlock.MOON)) {
            return;
        }
        boolean blood = MoonJarBlock.bloodMoon(level); // (a blood moon: red all night, its light too)
        moonlitFlowers(be, level, blood);
        ShaderLightRenderer.add(pose, 0.5F, 0.35F, 0.5F, 9.0F, blood ? 0xFF5A3C : 0xDCE6FF); // (its light: a cool, pale white)
        float t = level.getGameTime() + partialTick;
        pose.pushPose();
        pose.translate(0.5F, 0.31F + 0.015F * Mth.sin(t * 0.05F), 0.5F);
        pose.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());
        float s = 0.3F;
        Matrix4f m = pose.last().pose();
        VertexConsumer vc = buffers.getBuffer(Types.ORB);
        int phase = level.getMoonPhase(), red = blood ? 255 : 0;
        vertex(vc, m, -s, -s, -1, -1, phase, red);
        vertex(vc, m, s, -s, 1, -1, phase, red);
        vertex(vc, m, s, s, 1, 1, phase, red);
        vertex(vc, m, -s, s, -1, 1, phase, red);
        pose.popPose();
    }

    /** Each jar's flowers round it (found every five seconds), and when its next mote of light rises. */
    private static final java.util.Map<SimpleRenderedBlockEntity, long[]> FLOWERS_AT = new java.util.WeakHashMap<>();
    private static final java.util.Map<SimpleRenderedBlockEntity, java.util.List<net.minecraft.core.BlockPos>> FLOWERS = new java.util.WeakHashMap<>();

    /**
     * Moonlit flowers: at night, the flowers within four blocks of a jar holding the moon have soft motes of its light
     * drifting up off their petals (a blood moon's, rose red).
     */
    private static void moonlitFlowers(SimpleRenderedBlockEntity be, Level level, boolean blood) {
        long day = level.getDayTime() % 24000L, now = level.getGameTime();
        if (day < 13000L || day > 23000L || level.dimensionType().hasFixedTime()) return;
        net.minecraft.core.BlockPos pos = be.getBlockPos();
        if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(pos.getCenter()) > 32 * 32) return; // (motes too small to see from further)
        long[] at = FLOWERS_AT.computeIfAbsent(be, k -> new long[] {Long.MIN_VALUE, 0});
        java.util.List<net.minecraft.core.BlockPos> flowers = FLOWERS.get(be);
        if (flowers == null || now - at[0] >= 100 || now < at[0]) {
            at[0] = now;
            flowers = new java.util.ArrayList<>();
            for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(pos.offset(-4, -2, -4), pos.offset(4, 2, 4))) {
                BlockState st = level.getBlockState(p);
                if (st.is(net.minecraft.tags.BlockTags.FLOWERS) && st.getCollisionShape(level, p).isEmpty()) flowers.add(p.immutable());
            }
            FLOWERS.put(be, flowers);
        }
        if (flowers.isEmpty() || now < at[1]) return;
        var random = level.random;
        at[1] = now + 3 + random.nextInt(Math.max(1, 24 / flowers.size()) + 3); // (a flower or two lit at a time: the more of them, the more often)
        net.minecraft.core.BlockPos f = flowers.get(random.nextInt(flowers.size()));
        double x = f.getX() + 0.3 + random.nextDouble() * 0.4, y = f.getY() + 0.45 + random.nextDouble() * 0.35, z = f.getZ() + 0.3 + random.nextDouble() * 0.4;
        org.joml.Vector3f c = blood ? new org.joml.Vector3f(1.0F, 0.45F, 0.42F) : new org.joml.Vector3f(0.82F, 0.88F, 1.0F);
        level.addParticle(new net.minecraft.core.particles.DustParticleOptions(c, 0.55F + random.nextFloat() * 0.25F), x, y, z, 0, 0.02, 0);
        if (random.nextInt(3) == 0) level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, x, y, z,
                (random.nextDouble() - 0.5) * 0.004, 0.012 + random.nextDouble() * 0.01, (random.nextDouble() - 0.5) * 0.004);
    }

    /** (red: a blood moon, carried in green) */
    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float u, float v, int phase, int red) {
        vc.addVertex(m, x, y, 0).setColor(phase & 7, red, 0, 255).setUv(u, v);
    }

    /** (drawn - and so its light given - whenever anything its light reaches is on screen, not only the block itself) */
    @Override
    public boolean shouldRenderOffScreen(SimpleRenderedBlockEntity be) {
        return true;
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(9.0);
    }
}
