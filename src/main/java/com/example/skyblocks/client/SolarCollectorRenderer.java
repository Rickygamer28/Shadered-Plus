package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SolarCollectorBlockEntity;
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
 * A solar collector's panel (SolarCollectorBlock), tilted after the sun: a thin box drawn by shaders/core/solar_panel -
 * its face the cells (deep blue, silver fingers and busbars, the sky and the sun's glint in them, a thin-film sheen, and
 * energy running down the busbars as strong as it's making), its back and edges brushed aluminium.
 */
public class SolarCollectorRenderer implements BlockEntityRenderer<SolarCollectorBlockEntity> {
    static ShaderInstance shader;
    /** Where it turns (block units: its hub), and its panel's half-width, half-length and half-thickness. */
    private static final float PIVOT = 13.0F / 16, HX = 0.48F, HZ = 0.48F, HT = 0.035F;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerSolarShader(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "solar_panel"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL,
                    s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType PANEL = create("skyblocks_solar_panel", DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL, VertexFormat.Mode.QUADS, 1024, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public SolarCollectorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SolarCollectorBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getLevel() instanceof ClientLevel level) || shader == null) return;
        if (!EntitySightCulling.inView(new AABB(be.getBlockPos()))) return;
        float tilt = Mth.lerp(partialTick, be.oTilt, be.tilt);
        float power = SolarCollectorBlockEntity.sunPower(level, be.getBlockPos(), partialTick);
        float a = SolarCollectorBlockEntity.sunFromNoon(level, partialTick);
        shader.safeGetUniform("SunDir").set(-Mth.sin(a), Mth.cos(a), 0.0F);
        int packed = LevelRenderer.getLightColor(level, be.getBlockPos());
        float day = Math.max(0.0F, (level.getSkyDarken(partialTick) - 0.2F) / 0.8F);
        float l = Math.max(LightTexture.block(packed), LightTexture.sky(packed) * Math.max(day, 0.25F)) / 15.0F;
        int lit = Mth.clamp(Math.round((0.15F + 0.85F * l) * 255), 0, 255);
        int pw = Mth.clamp(Math.round(power * 255), 0, 255);
        Matrix4f m = new Matrix4f(poseStack.last().pose());
        float cs = Mth.cos(tilt), sn = Mth.sin(tilt);
        Runnable draw = () -> ElevatorRenderer.drawNow(Types.PANEL, vc -> box(vc, m, cs, sn, lit, pw));
        if (!LatePass.later(src -> draw.run())) {
            draw.run();
        }
    }

    /** Its panel: local x across (tilting), y out of its face, z along; turned round the z axis by its tilt. */
    private static void box(VertexConsumer vc, Matrix4f m, float cs, float sn, int lit, int pw) {
        // face (the cells: uv 0..1), back and the four edges (aluminium: uv from 2)
        quad(vc, m, cs, sn, lit, pw, 0, 1, 0, new float[][] {{-HX, HT, -HZ}, {-HX, HT, HZ}, {HX, HT, HZ}, {HX, HT, -HZ}}, false);
        quad(vc, m, cs, sn, lit, pw, 0, -1, 0, new float[][] {{-HX, -HT, -HZ}, {HX, -HT, -HZ}, {HX, -HT, HZ}, {-HX, -HT, HZ}}, true);
        quad(vc, m, cs, sn, lit, pw, 1, 0, 0, new float[][] {{HX, -HT, -HZ}, {HX, HT, -HZ}, {HX, HT, HZ}, {HX, -HT, HZ}}, true);
        quad(vc, m, cs, sn, lit, pw, -1, 0, 0, new float[][] {{-HX, -HT, -HZ}, {-HX, -HT, HZ}, {-HX, HT, HZ}, {-HX, HT, -HZ}}, true);
        quad(vc, m, cs, sn, lit, pw, 0, 0, 1, new float[][] {{-HX, -HT, HZ}, {HX, -HT, HZ}, {HX, HT, HZ}, {-HX, HT, HZ}}, true);
        quad(vc, m, cs, sn, lit, pw, 0, 0, -1, new float[][] {{-HX, -HT, -HZ}, {-HX, HT, -HZ}, {HX, HT, -HZ}, {HX, -HT, -HZ}}, true);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float cs, float sn, int lit, int pw, float nx, float ny, float nz, float[][] c, boolean metal) {
        float wnx = nx * cs - ny * sn, wny = nx * sn + ny * cs;
        for (float[] p : c) {
            float x = p[0] * cs - p[1] * sn, y = p[0] * sn + p[1] * cs;
            float u = metal ? 2.0F + (p[0] + HX) / (2 * HX) + (p[1] + HT) : (p[0] + HX) / (2 * HX);
            float v = metal ? 2.0F + (p[2] + HZ) / (2 * HZ) : (p[2] + HZ) / (2 * HZ);
            vc.addVertex(m, 0.5F + x, PIVOT + y, 0.5F + p[2]).setUv(u, v).setColor(lit, lit, lit, pw).setNormal(wnx, wny, nz);
        }
    }

    @Override
    public AABB getRenderBoundingBox(SolarCollectorBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(0.1);
    }
}
