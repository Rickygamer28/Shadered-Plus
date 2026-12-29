package com.example.skyblocks.client;

import com.example.skyblocks.GlowColourBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * The wall fire's glass front: one quad over the opening, the flames drawn in shaders/core/wall_fire. Its texture
 * coordinates: across, the world position along the strip (so side-by-side fires make one long flame); up, the height
 * in the block. The vertex colour carries the flame colour, its alpha on / off.
 */
public class WallFireRenderer implements BlockEntityRenderer<GlowColourBlockEntity> {
    static ShaderInstance shader;
    static ShaderInstance blendShader;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws java.io.IOException {
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "wall_fire"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> shader = s);
            // the same shader for the see-through flames, with its blending in its json (Minecraft applies a shader's
            // own blending when it is used - none listed = blending off, depending on what was drawn just before)
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "wall_fire_blend"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> blendShader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType FIRE = create("skyblocks_wall_fire", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096,
                false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTexturingState(new TexturingStateShard("skyblocks_wall_fire_time", () -> {
                            if (shader != null) {
                                shader.safeGetUniform("FireTime").set(LavaLampRenderer.seconds());
                                shader.safeGetUniform("ItemMode").set(0.0F);
                                MusicReactor.tick();
                                shader.safeGetUniform("Boost").set(Math.min(MusicReactor.bass() * 1.2F, 1.0F));
                            }
                        }, () -> {}))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .setCullState(CULL)
                        .createCompositeState(false));
        /** Free flames (the hearth): see-through round the flames, drawn after the solid blocks. */
        static final RenderType FREE = create("skyblocks_hearth_fire", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096,
                false, true, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> blendShader))
                        .setTexturingState(new TexturingStateShard("skyblocks_hearth_fire_time", () -> {
                            if (blendShader != null) {
                                blendShader.safeGetUniform("FireTime").set(LavaLampRenderer.seconds());
                                blendShader.safeGetUniform("ItemMode").set(0.0F);
                                blendShader.safeGetUniform("Boost").set(Math.min(MusicReactor.bass() * 1.2F, 1.0F));
                            }
                        }, () -> {}))
                        .setTransparencyState(new TransparencyStateShard("skyblocks_premultiplied", () -> {
                            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                            com.mojang.blaze3d.systems.RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                        }, () -> {
                            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
                            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                        }))
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        /** The fire tornado as an item: drawn at once with its own matrix (see drawTornadoItem). */
        static final RenderType ITEM = create("skyblocks_fire_item", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256,
                false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> blendShader))
                        .setTexturingState(new TexturingStateShard("skyblocks_fire_item", () -> {
                            if (blendShader != null) {
                                blendShader.safeGetUniform("FireTime").set(LavaLampRenderer.seconds());
                                blendShader.safeGetUniform("Boost").set(0.0F);
                                blendShader.safeGetUniform("ItemMode").set(1.0F);
                                blendShader.safeGetUniform("LampInv").set(ITEM_INV);
                            }
                        }, () -> {}))
                        .setTransparencyState(new TransparencyStateShard("skyblocks_premultiplied_item", () -> {
                            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
                            com.mojang.blaze3d.systems.RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                        }, () -> {
                            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
                            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                        }))
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public WallFireRenderer(BlockEntityRendererProvider.Context context) {}

    static final Matrix4f ITEM_INV = new Matrix4f();

    /** How lit the fire looks now: easing towards on / off (about a second to catch, a bit less to die down). */
    private static float litShown(GlowColourBlockEntity be, boolean lit) {
        long now = System.nanoTime();
        if (be.shownLit < 0.0F) {
            be.shownLit = lit ? 1.0F : 0.0F;
        } else {
            float dt = Math.min((now - be.shownLitTime) / 1.0e9F, 0.25F);
            be.shownLit = lit ? Math.min(be.shownLit + dt / 1.1F, 1.0F) : Math.max(be.shownLit - dt / 0.8F, 0.0F);
        }
        be.shownLitTime = now;
        return be.shownLit;
    }

    /** The tornado's box of fire (block units), each vertex with its corner (the shader works out where it is). */
    private static void tornadoBox(VertexConsumer vc, Matrix4f m, int r, int g, int b, float lit) {
        float x0 = 2.0F / 16.0F, y0 = 3.3F / 16.0F, z0 = 2.0F / 16.0F, x1 = 14.0F / 16.0F, y1 = 29.0F / 16.0F, z1 = 14.0F / 16.0F;
        int[][] faces = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}, {2, 6, 7, 3}, {0, 1, 5, 4}};
        for (int[] f : faces) {
            for (int k : f) {
                vc.addVertex(m, (k & 1) != 0 ? x1 : x0, (k & 2) != 0 ? y1 : y0, (k & 4) != 0 ? z1 : z0)
                        .setColor(r, g, b, 32 + 16).setUv(k, 320.0F + lit); // (+ how lit, 0..1)
            }
        }
    }

    /** The fire tornado as an item: its whirl of fire, drawn now with this item's matrix. */
    static void drawTornadoItem(PoseStack poseStack, MultiBufferSource buffers, int colour) {
        if (shader == null) {
            return;
        }
        Matrix4f m = poseStack.last().pose();
        ITEM_INV.set(m).invert();
        buffers = DrawNow.into(buffers); // (Iris's: drawn later, together - this one drawn now, with its own matrix)
        tornadoBox(buffers.getBuffer(Types.ITEM), m, (colour >> 16) & 255, (colour >> 8) & 255, colour & 255, 1.0F);
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch(Types.ITEM);
        }
    }

    /** A quad facing -z (north) from xa (its left as seen from the north) to xb; uv across sa..sb, up = the height + flags. */
    private static void quad(RenderType type, MultiBufferSource buffers, Matrix4f m, float xa, float xb, float y0, float y1, float z,
                             float sa, float sb, float flags, int r, int g, int b, int a) {
        VertexConsumer vc = buffers.getBuffer(type);
        vc.addVertex(m, xa, y0, z).setColor(r, g, b, a).setUv(sa, y0 + flags);
        vc.addVertex(m, xb, y0, z).setColor(r, g, b, a).setUv(sb, y0 + flags);
        vc.addVertex(m, xb, y1, z).setColor(r, g, b, a).setUv(sb, y1 + flags);
        vc.addVertex(m, xa, y1, z).setColor(r, g, b, a).setUv(sa, y1 + flags);
    }


    /** A light's reach flickering as firelight does: a slow wander and a quick flutter, each fire its own. */
    static float flicker(net.minecraft.world.level.block.entity.BlockEntity be, float reach) {
        float t = LavaLampRenderer.seconds() + (be.getBlockPos().hashCode() & 255) * 0.37F;
        return reach * (0.88F + 0.08F * net.minecraft.util.Mth.sin(t * 2.3F) + 0.04F * net.minecraft.util.Mth.sin(t * 11.7F + 1.3F));
    }

    public net.minecraft.world.phys.AABB getRenderBoundingBox(GlowColourBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(1.0);
    }

    /**
     * The fire tornado's embers: glowing sparks flung out of the top of the whirl and spiralling up over it, more and faster with
     * music - a few each tick, each starting round the column a little further on, so they rise in spirals.
     */
    private static void embers(GlowColourBlockEntity be, float lit, int colour) {
        var level = be.getLevel();
        if (level == null || lit < 0.3F || net.minecraft.client.Minecraft.getInstance().isPaused()) {
            return;
        }
        long now = level.getGameTime();
        if (EMBERS_AT.getOrDefault(be.getBlockPos(), -1L) == now) {
            return; // (once a tick)
        }
        EMBERS_AT.put(be.getBlockPos().immutable(), now);
        if (EMBERS_AT.size() > 256) EMBERS_AT.clear();
        MusicReactor.tick();
        float music = MusicReactor.music();
        int n = (level.random.nextFloat() < 0.6F ? 1 : 0) + (music > 0.2F && level.random.nextFloat() < music ? 1 : 0);
        var p = be.getBlockPos();
        for (int i = 0; i < n; i++) {
            double a = now * 0.9 + i * Math.PI + level.random.nextDouble() * 0.6;
            // (out of the top of its glass case, where the whirl comes out)
            double rad = 0.12 + level.random.nextDouble() * 0.16, y = 2.02 + level.random.nextDouble() * 0.12;
            double cx = Math.cos(a), cz = Math.sin(a);
            double spin = 0.06 + 0.06 * music;
            // (out from the column a little, round it, and up)
            level.addParticle(level.random.nextInt(4) == 0 ? net.minecraft.core.particles.ParticleTypes.LAVA : net.minecraft.core.particles.ParticleTypes.SMALL_FLAME,
                    p.getX() + 0.5 + cx * rad, p.getY() + y, p.getZ() + 0.5 + cz * rad,
                    -cz * spin + cx * 0.02, 0.05 + 0.04 * music + level.random.nextDouble() * 0.03, cx * spin + cz * 0.02);
        }
    }

    private static final java.util.Map<net.minecraft.core.BlockPos, Long> EMBERS_AT = new java.util.HashMap<>();

    /**
     * What's roasting over the hearth's fire (BrickHearthBlockEntity): on an iron spit across its opening, turning
     * slowly, lit by the flames.
     */
    private static void roasting(com.example.skyblocks.BrickHearthBlockEntity hearth, BlockState state, PoseStack poseStack, MultiBufferSource buffers,
                                 int light, int overlay) {
        boolean any = false;
        for (int i = 0; i < com.example.skyblocks.BrickHearthBlockEntity.SLOTS; i++) any |= !hearth.roasting(i).isEmpty();
        if (!any || !(hearth.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel level)) {
            return;
        }
        Direction facing = state.getValue(com.example.skyblocks.BrickHearthBlock.FACING);
        boolean lit = state.getValue(com.example.skyblocks.BrickHearthBlock.LIT);
        int glow = lit ? net.minecraft.client.renderer.LightTexture.pack(14, net.minecraft.client.renderer.LightTexture.sky(light)) : light;
        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case EAST -> -90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        }));
        poseStack.translate(-0.5, 0.0, -0.5);
        // the spit: across the opening, over the logs, resting in the hearth's sides
        com.example.skyblocks.client.BlockSkin.box(net.minecraft.world.level.block.Blocks.IRON_BLOCK.defaultBlockState(), level, hearth.getBlockPos(), poseStack,
                buffers, light, overlay, 5.0F, 11.6F, 6.4F, 27.0F, 12.4F, 7.2F);
        float turn = (float) ((level.getGameTime() % 72000L) * 1.5);
        for (int i = 0; i < com.example.skyblocks.BrickHearthBlockEntity.SLOTS; i++) {
            net.minecraft.world.item.ItemStack food = hearth.roasting(i);
            if (food.isEmpty()) continue;
            poseStack.pushPose();
            poseStack.translate(1.0 + (i - 1.5) * 0.27, 12.0 / 16.0, 6.8 / 16.0);
            poseStack.mulPose(Axis.XP.rotationDegrees(turn + i * 47.0F)); // (turning on the spit)
            poseStack.scale(0.32F, 0.32F, 0.32F);
            net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(food, net.minecraft.world.item.ItemDisplayContext.FIXED, glow,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, poseStack, buffers, level, i);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    @Override
    public void render(GlowColourBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (shader == null || !EntitySightCulling.inView(getRenderBoundingBox(be))) {
            return; // (or hidden behind walls: its fire, all of it)
        }
        int c = GlowColourBlockEntity.shown(be, LavaLampRenderer.seconds(), false);
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        Matrix4f m;
        if (state.getBlock() instanceof com.example.skyblocks.FireTornadoBlock) {
            // the whirl's box inside the case (and its glass, drawn even when off)
            m = poseStack.last().pose();
            float litNow = litShown(be, state.getValue(com.example.skyblocks.LavaLampBlock.LIT));
            tornadoBox(buffers.getBuffer(Types.FREE), m, r, g, b, litNow);
            embers(be, litNow, c);
            if (litNow > 0.05F) { // (its firelight on the room, flickering)
                ShaderLightRenderer.add(poseStack, 0.5F, 1.0F, 0.5F, flicker(be, 5.0F * litNow), LavaLampRenderer.soft(c));
            }
            return;
        }
        if (!state.hasProperty(com.example.skyblocks.BrickHearthBlock.FACING)
                || state.getValue(com.example.skyblocks.BrickHearthBlock.LEFT)
                || state.getValue(com.example.skyblocks.BrickHearthBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) {
            return; // (the hearth: only its main block draws the fire)
        }
        float lit = litShown(be, state.getValue(com.example.skyblocks.BrickHearthBlock.LIT));
        if (be instanceof com.example.skyblocks.BrickHearthBlockEntity hearth) {
            roasting(hearth, state, poseStack, buffers, light, overlay);
        }
        if (lit <= 0.0F) {
            return;
        }
        float k = 4.0F * Math.round(lit * 63.0F); // (how lit, in 63ths, carried in uv.x as 4 * that)
        // roaring up (blaze powder): in 7ths, carried in uv.y's code (+ 2 a step); what's left of its logs in alpha's lowest bits
        float flare = 0.0F;
        int logs = state.hasProperty(com.example.skyblocks.BrickHearthBlock.LOGS) ? state.getValue(com.example.skyblocks.BrickHearthBlock.LOGS) : 3;
        if (be instanceof com.example.skyblocks.BrickHearthBlockEntity hearth && be.getLevel() != null) {
            float age = (be.getLevel().getGameTime() - hearth.flareAt + partialTick) / 20.0F;
            flare = age < 0.0F ? 0.0F : age < 0.4F ? age / 0.4F : age < 4.0F ? 1.0F : Math.max(0.0F, 1.0F - (age - 4.0F) / 1.5F);
        }
        int flareStep = Math.round(flare * 7.0F);
        Direction facing = state.getValue(com.example.skyblocks.BrickHearthBlock.FACING);
        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case EAST -> -90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 90.0F;
            default -> 0.0F;
        }));
        poseStack.translate(-0.5, 0.0, -0.5);
        m = poseStack.last().pose();
        // the shader's frame: alpha = facing * 64 + on * 32 + 16; uv = (across the hearth, height in the block + 10)
        int fi = switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        // the opening: the flames are marched behind it, among the logs
        quad(Types.FREE, buffers, m, 26.0F / 16.0F, 6.0F / 16.0F, 4.2F / 16.0F, 21.7F / 16.0F, 4.6F / 16.0F,
                k + 26.0F / 16.0F, k + 6.0F / 16.0F, 10.0F * (1 + 2 * flareStep), r, g, b, fi * 64 + 32 + 16 + logs);
        // its firelight on the room, flickering - flaring with it, lower as its logs burn down
        ShaderLightRenderer.add(poseStack, 1.0F, 0.5F, 0.2F, flicker(be, (5.5F + 3.0F * flare) * lit * (0.6F + 0.4F * logs / 3.0F)), LavaLampRenderer.soft(c));
        poseStack.popPose();
    }
}
