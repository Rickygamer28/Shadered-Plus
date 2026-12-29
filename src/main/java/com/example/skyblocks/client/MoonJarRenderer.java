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
