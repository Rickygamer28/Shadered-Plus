package com.example.skyblocks.client;

import com.example.skyblocks.EnergyCellBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * Inside an energy cell's glass (EnergyCellBlock): its four glass sides, drawn by shaders/core/energy_cell - the energy a
 * glowing liquid up to how full it is (its surface rippling, a bright band at it, swirling veins and bubbles rising in it),
 * empty glass over it lit by its glow. How full eases to what it is, so filling and draining run smoothly.
 */
public class EnergyCellRenderer implements BlockEntityRenderer<EnergyCellBlockEntity> {
    static ShaderInstance shader;
    private static final float LO = 1.0F / 16, HI = 15.0F / 16, Y0 = 2.0F / 16, Y1 = 14.0F / 16;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerCellShader(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "energy_cell"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL,
                    s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType GLASS = create("skyblocks_energy_cell", DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS, 1024, false, true,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public EnergyCellRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(EnergyCellBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getLevel() instanceof ClientLevel level) || shader == null) return;
        if (!EntitySightCulling.inView(new AABB(be.getBlockPos()))) return;
        float want = be.fill();
        be.shownFill = be.shownFill < 0 ? want : be.shownFill + (want - be.shownFill) * 0.06F;
        int packed = LevelRenderer.getLightColor(level, be.getBlockPos());
        float day = Math.max(0.0F, (level.getSkyDarken(partialTick) - 0.2F) / 0.8F);
        float l = Math.max(LightTexture.block(packed), LightTexture.sky(packed) * day) / 15.0F;
        int lit = Mth.clamp(Math.round((0.15F + 0.85F * l) * 255), 0, 255);
        int fill = Mth.clamp(Math.round(be.shownFill * 255), 0, 255);
        Matrix4f m = new Matrix4f(poseStack.last().pose());
        Runnable draw = () -> ElevatorRenderer.drawNow(Types.GLASS, vc -> {
            // round the four sides (uv x runs on round them, 0 .. 4: its ripples and swirls go round unbroken)
            side(vc, m, lit, fill, 0, new float[] {LO, LO}, new float[] {HI, LO}, 0, 0, -1);
            side(vc, m, lit, fill, 1, new float[] {HI, LO}, new float[] {HI, HI}, 1, 0, 0);
            side(vc, m, lit, fill, 2, new float[] {HI, HI}, new float[] {LO, HI}, 0, 0, 1);
            side(vc, m, lit, fill, 3, new float[] {LO, HI}, new float[] {LO, LO}, -1, 0, 0);
        });
        if (!LatePass.later(src -> draw.run())) {
            draw.run();
        }
    }

    /** One glass side, from corner a to corner b (x, z), seen from outside. */
    private static void side(VertexConsumer vc, Matrix4f m, int lit, int fill, int k, float[] a, float[] b, float nx, float ny, float nz) {
        vc.addVertex(m, a[0], Y0, a[1]).setUv(k, 0).setColor(lit, lit, lit, fill).setNormal(nx, ny, nz);
        vc.addVertex(m, a[0], Y1, a[1]).setUv(k, 1).setColor(lit, lit, lit, fill).setNormal(nx, ny, nz);
        vc.addVertex(m, b[0], Y1, b[1]).setUv(k + 1, 1).setColor(lit, lit, lit, fill).setNormal(nx, ny, nz);
        vc.addVertex(m, b[0], Y0, b[1]).setUv(k + 1, 0).setColor(lit, lit, lit, fill).setNormal(nx, ny, nz);
    }
}
