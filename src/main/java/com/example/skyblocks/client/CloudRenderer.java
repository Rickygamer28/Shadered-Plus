package com.example.skyblocks.client;

import com.example.skyblocks.CloudBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * A cloud block (CloudBlock): only its faces that aren't against another cloud, each drawn three times, a little further
 * out each time - wisps of fluff cut out of each by noise over the world (shaders/core/cloud_fx), so the faces of a heap of
 * clouds join into one soft cloud with no block edges. Lit by the light at each face, gold at sunset, grey in rain; a storm
 * cloud flashing.
 */
public class CloudRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    static ShaderInstance shader;
    /** How far out each shell is (blocks). */
    private static final float SHELL = 0.075F;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerClouds(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "cloud_fx"), DefaultVertexFormat.NEW_ENTITY, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType CLOUD = create("skyblocks_cloud", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 8192, false, true,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public CloudRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(3 * SHELL);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    private static boolean cloud(Level level, BlockPos p) {
        return level.getBlockState(p).getBlock() instanceof CloudBlock;
    }

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || shader == null || !(state.getBlock() instanceof CloudBlock block)) {
            return;
        }
        if (com.example.skyblocks.client.iris.IrisDefer.defer(be, partialTick, pose, buffers)) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        float[] sunrise = level instanceof net.minecraft.client.multiplayer.ClientLevel cl ? cl.effects().getSunriseColor(level.getTimeOfDay(partialTick), partialTick) : null;
        float sunset = sunrise == null ? 0.0F : Mth.clamp(sunrise[3], 0.0F, 1.0F);
        float rain = Mth.clamp(level.getRainLevel(partialTick) + 0.5F * level.getThunderLevel(partialTick), 0.0F, 1.0F);
        float flash = block.kind() == CloudBlock.Kind.STORM && state.getValue(CloudBlock.FLASH) ? 1.0F : 0.0F;
        int kind = block.kind().ordinal();
        // (how much daylight: 1 at noon .. 0 at night - this game's own sky, not the server's)
        float day = level instanceof net.minecraft.client.multiplayer.ClientLevel cl2 ? Mth.clamp((cl2.getSkyDarken(partialTick) - 0.2F) / 0.8F, 0.0F, 1.0F) : 1.0F;
        VertexConsumer vc = buffers.getBuffer(Types.CLOUD);
        PoseStack.Pose p = pose.last();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (Direction d : Direction.values()) {
            if (cloud(level, m.setWithOffset(pos, d))) {
                continue; // (against another cloud: inside the cloud)
            }
            float lit = lit(level, m, day);
            // the face's two directions across it, and whether the cloud goes on past each of its four edges
            Direction du = d.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
            Direction dv = d.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
            boolean uMinus = cloud(level, m.setWithOffset(pos, du.getOpposite())), uPlus = cloud(level, m.setWithOffset(pos, du));
            boolean vMinus = cloud(level, m.setWithOffset(pos, dv.getOpposite())), vPlus = cloud(level, m.setWithOffset(pos, dv));
            // the face in 4 by 4 pieces: each corner told how far it is from an edge where the cloud ends (0 there), so the
            // fluff thins out towards its outside edges - a rounded, wispy outline, not a block's
            for (int shell = 0; shell < 3; shell++) {
                float o = shell * SHELL;
                float u0 = uMinus ? 0.0F : -o, u1 = uPlus ? 1.0F : 1.0F + o, v0 = vMinus ? 0.0F : -o, v1 = vPlus ? 1.0F : 1.0F + o;
                for (int i = 0; i < 4; i++) {
                    for (int j = 0; j < 4; j++) {
                        float[][] corners = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}};
                        for (float[] g : corners) {
                            float cu = Mth.lerp(g[0] / 4.0F, u0, u1), cv = Mth.lerp(g[1] / 4.0F, v0, v1);
                            float edge = 1.0F;
                            if (!uMinus) edge = Math.min(edge, (cu - u0) * 2.5F);
                            if (!uPlus) edge = Math.min(edge, (u1 - cu) * 2.5F);
                            if (!vMinus) edge = Math.min(edge, (cv - v0) * 2.5F);
                            if (!vPlus) edge = Math.min(edge, (v1 - cv) * 2.5F);
                            edge = Mth.clamp(edge, 0.0F, 1.0F);
                            float x = 0.5F + d.getStepX() * (0.5F + o) + du.getStepX() * (cu - 0.5F) + dv.getStepX() * (cv - 0.5F);
                            float y = 0.5F + d.getStepY() * (0.5F + o) + du.getStepY() * (cu - 0.5F) + dv.getStepY() * (cv - 0.5F);
                            float z = 0.5F + d.getStepZ() * (0.5F + o) + du.getStepZ() * (cu - 0.5F) + dv.getStepZ() * (cv - 0.5F);
                            vc.addVertex(p, x, y, z).setColor(lit, sunset, rain, edge)
                                    .setUv(pos.getX() + x, pos.getZ() + z)
                                    .setUv1(kind + (flash > 0 ? 4 : 0), shell)
                                    .setUv2(Math.round((pos.getY() + y) * 64.0F), 0)
                                    .setNormal(p, d.getStepX(), d.getStepY(), d.getStepZ());
                        }
                    }
                }
            }
        }
    }

    /** How lit a spot is (0.07 .. 1): its sky light (darker at night) or its block light. */
    private static float lit(Level level, BlockPos pos, float day) {
        int packed = LevelRenderer.getLightColor(level, pos);
        float sky = LightTexture.sky(packed) * Math.max(0.1F, day);
        return Mth.clamp(Math.max(LightTexture.block(packed), sky) / 15.0F, 0.07F, 1.0F);
    }
}
