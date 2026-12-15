package com.example.skyblocks.client;

import com.example.skyblocks.PortalDoorBlock;
import com.example.skyblocks.ShaderDoorBlock;
import com.example.skyblocks.ShaderDoorBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Shadered+'s doors (ShaderDoorBlock), drawn from the lower half: a swinging door's panel turning round its hinge, an
 * airlock's sliding in its frame, or a frame with something in it (shaders/core/door_fx for most of their looks; the
 * room window's shader for the elsewhere door's room, Shadered's skies for the sky door, the block atlas for the painted
 * and cat doors). Drawn in the door's own frame of reference: x across (your right as you look at its front, -0.5 ..
 * 0.5), y up (0 .. 2), z out of its front (-0.5 .. 0.5).
 */
public class ShaderDoorRenderer implements BlockEntityRenderer<ShaderDoorBlockEntity> {
    static ShaderInstance shader;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerDoors(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "door_fx"), DefaultVertexFormat.NEW_ENTITY, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        /** Opaque (bits cut out by the shader). */
        static final RenderType SOLID = create("skyblocks_door_fx", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 4096, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        /** See-through: fields, water. */
        static final RenderType CLEAR = create("skyblocks_door_fx_clear", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 4096, false, true,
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

    static final int FRAME = 0, STARFALL = 1, RIFT = 2, ENERGY = 3, WATERFALL = 4, DISCO = 5, ARCADE = 6, IRIS = 7, BLAST = 8, AIRLOCK = 9,
            PORTAL = 10, GLASS = 11, VINE = 12, LIGHT = 13, PAW = 14;
    /** Frame styles (door_fx mode 0's g). */
    static final float STEEL = 0.0F, HAZARD = 0.2F, STONE = 0.33F, RUNE = 0.45F, WOOD = 0.6F, BRASS = 0.9F;
    private static final float T = 3.0F / 16.0F, POST = 2.0F / 16.0F;

    public ShaderDoorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public AABB getRenderBoundingBox(ShaderDoorBlockEntity be) {
        BlockPos p = be.getBlockPos();
        return new AABB(p.getX() - 1, p.getY(), p.getZ() - 1, p.getX() + 2, p.getY() + 2, p.getZ() + 2);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public void render(ShaderDoorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || shader == null || !(state.getBlock() instanceof ShaderDoorBlock block)) {
            return;
        }
        ShaderDoorBlock.Kind kind = block.kind();
        boolean open = state.getValue(ShaderDoorBlock.OPEN);
        long tick = level.getGameTime();
        // how far open it's drawn: towards open or shut at its own pace
        long now = System.nanoTime();
        float target = open ? 1.0F : 0.0F;
        if (be.anim < 0.0F) {
            be.anim = target;
            be.wasOpen = open;
        } else {
            float dt = Mth.clamp((now - be.lastFrame) / 1.0e9F, 0.0F, 0.1F);
            float speed = switch (kind) {
                case AIRLOCK, ENERGY -> 3.2F;
                case WATERFALL, VINE -> 1.1F;
                case RIFT -> 1.4F;
                default -> 2.6F;
            };
            be.anim = be.anim < target ? Math.min(target, be.anim + dt * speed) : Math.max(target, be.anim - dt * speed);
        }
        be.lastFrame = now;
        if (open && !be.wasOpen) {
            be.openedAt = tick;
            opened(level, be, kind, state);
        }
        be.wasOpen = open;
        float a = be.anim;
        float ease = a * a * (3.0F - 2.0F * a);
        int since = (int) Mth.clamp(tick - be.openedAt + partialTick, 0, 10000);
        BlockPos pos = be.getBlockPos();
        float litLow = lit(level, pos), litHigh = lit(level, pos.above());
        Direction front = state.getValue(ShaderDoorBlock.FACING);
        boolean left = state.getValue(ShaderDoorBlock.HINGE) == DoorHingeSide.LEFT;
        int seed = (int) Math.floorMod(pos.asLong() * 31L, 1000L);

        pose.pushPose();
        pose.translate(0.5F, 0.0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        Ctx c = new Ctx(pose, buffers, litLow, litHigh, seed, Math.round(a * 1000), since, light);
        switch (kind.motion) {
            case SWING -> swing(c, be, kind, state, left, ease, level, pos, front, partialTick);
            case SLIDE -> {
                frameAround(c, HAZARD);
                float w0 = -0.5F + POST, w1 = 0.5F - POST, w = w1 - w0, slide = ease * w * 0.5F;
                float status = open ? 1.0F : 0.0F;
                pose.pushPose();
                pose.translate(-slide, 0.0F, 0.0F);
                box(c, w0, w0 + w * 0.56F, 0.0F, 2.0F - POST, 2.0F / 16.0F, AIRLOCK, STEEL, status, 0.0F, c.seed, 0.0F, 0.56F, false);
                pose.popPose();
                pose.pushPose();
                pose.translate(slide, 0.0F, 0.0F);
                box(c, w0 + w * 0.44F, w1, 0.0F, 2.0F - POST, 2.0F / 16.0F, AIRLOCK, STEEL, status, 1.0F, c.seed, 0.44F, 1.0F, false);
                pose.popPose();
            }
            case FIELD -> field(c, be, kind, open, a, level, pos, front, partialTick);
        }
        pose.popPose();
    }

    /** How lit a spot is (0 .. 1), as a block there would be. */
    static float lit(Level level, BlockPos pos) {
        int packed = LevelRenderer.getLightColor(level, pos);
        float sky = LightTexture.sky(packed) * Math.max(0.12F, 1.0F - level.getSkyDarken() / 11.0F);
        return Mth.clamp(Math.max(LightTexture.block(packed), sky) / 15.0F, 0.07F, 1.0F);
    }

    /** What's being drawn into, and the door's own numbers. */
    record Ctx(PoseStack pose, MultiBufferSource buffers, float litLow, float litHigh, int seed, int open, int since, int light) {
        float lit(float y) {
            return Mth.lerp(Mth.clamp(y / 2.0F, 0.0F, 1.0F), litLow, litHigh);
        }
    }

    // ---- a swinging door ----

    private void swing(Ctx c, ShaderDoorBlockEntity be, ShaderDoorBlock.Kind kind, BlockState state, boolean left, float ease, Level level, BlockPos pos,
                       Direction front, float partialTick) {
        PoseStack pose = c.pose;
        float s = left ? 1.0F : -1.0F;
        float hx = left ? -0.5F : 0.5F;
        float len = 1.0F - T / 2.0F;
        pose.pushPose();
        pose.translate(hx + s * T / 2.0F, 0.0F, 0.5F - T / 2.0F);
        pose.mulPose(Axis.YP.rotationDegrees(s * 90.0F * ease));
        // the panel from the hinge out along x (s), its faces at z +- T/2; drawn as if from x0 (its left edge as you look at it) to x1
        float x0 = left ? 0.0F : -len, x1 = left ? len : 0.0F;
        switch (kind) {
            case STARFALL -> box(c, x0, x1, 0.0F, 2.0F, T, STARFALL, WOOD, 0.0F, 0.0F);
            case DISCO -> {
                MusicReactor.tick();
                box(c, x0, x1, 0.0F, 2.0F, T, DISCO, STEEL, MusicReactor.bass(), MusicReactor.music());
            }
            case ARCADE -> {
                box(c, x0, x1, 0.0F, 2.0F, T, ARCADE, STEEL, 0.0F, 0.0F);
                if (be.locked()) { // (a little red lamp: locked to its cabinets' champions)
                    float mx = (x0 + x1) / 2.0F;
                    lamp(c, mx - 0.05F, mx + 0.05F, 1.82F, 1.9F, T / 2.0F + 0.002F, 1.0F, 0.0F);
                    lamp(c, mx - 0.05F, mx + 0.05F, 1.82F, 1.9F, -T / 2.0F - 0.002F, 1.0F, 0.0F);
                }
            }
            case PORTAL -> box(c, x0, x1, 0.0F, 2.0F, T, PORTAL, STONE, 0.0F, 0.0F,
                    state.getValue(PortalDoorBlock.COLOR).getId());
            case ELSEWHERE -> {
                box(c, x0, x1, 0.0F, 2.0F, T, GLASS, WOOD, 0.0F, 0.0F);
                if (ease < 0.01F) {
                    room(c, x0, x1, level, pos, front, partialTick);
                }
            }
            case SKY, PAINTED -> {
                SkyblockType sky = be.sky();
                BlockState look = be.look();
                if (kind == ShaderDoorBlock.Kind.SKY && sky == null) {
                    sky = defaultSky();
                }
                if (sky != null) {
                    float b = 0.1F;
                    box(c, x0, x1, 0.0F, 2.0F, T, FRAME, kind == ShaderDoorBlock.Kind.SKY ? BRASS : WOOD, 0.0F, 0.0F);
                    skyFaces(c, x0 + b, x1 - b, b, 2.0F - b, T / 2.0F + 0.003F, sky);
                } else {
                    blockPanel(c, x0, x1, look == null ? Blocks.BIRCH_PLANKS.defaultBlockState() : look, level, pos);
                }
            }
            case CAT -> {
                catPanel(c, be, x0, x1, level);
                float mx = (x0 + x1) / 2.0F;
                decal(c, mx - 0.13F, mx + 0.13F, 1.42F, 1.75F, T / 2.0F + 0.004F, PAW, 0.0F, 0.0F);
                decal(c, mx + 0.13F, mx - 0.13F, 1.42F, 1.75F, -T / 2.0F - 0.004F, PAW, 0.0F, 0.0F);
            }
            default -> box(c, x0, x1, 0.0F, 2.0F, T, FRAME, WOOD, 0.0F, 0.0F);
        }
        if (kind != ShaderDoorBlock.Kind.ARCADE && kind != ShaderDoorBlock.Kind.DISCO) {
            // its handle: a brass knob on each side, at the side away from its hinge
            float kx = left ? x1 - 0.13F : x0 + 0.13F;
            box(c, kx - 0.035F, kx + 0.035F, 0.93F, 1.05F, T + 0.09F, FRAME, BRASS, 0.0F, 0.0F);
            box(c, kx - 0.06F, kx + 0.06F, 0.955F, 1.025F, T + 0.11F, FRAME, BRASS, 0.0F, 0.0F);
        }
        pose.popPose();
    }

    // ---- a frame with something in it ----

    private void field(Ctx c, ShaderDoorBlockEntity be, ShaderDoorBlock.Kind kind, boolean open, float a, Level level, BlockPos pos, Direction front,
                       float partialTick) {
        float in0 = -0.5F + POST, in1 = 0.5F - POST, top = 2.0F - POST;
        switch (kind) {
            case RIFT -> {
                frameAround(c, RUNE);
                if (a < 0.999F) {
                    fieldQuad(c, Types.CLEAR, in0, in1, 0.0F, top, RIFT, 0.0F, 0.0F, 1.0F);
                }
            }
            case ENERGY -> {
                frameAround(c, STEEL);
                // (its emitters glowing along the posts while it's on)
                lamp(c, in0 - 0.02F, in0, 0.1F, top - 0.1F, POST + 0.001F, 1.0F - a, 0.52F);
                lamp(c, in1, in1 + 0.02F, 0.1F, top - 0.1F, POST + 0.001F, 1.0F - a, 0.52F);
                if (a < 0.999F) {
                    fieldQuad(c, Types.CLEAR, in0, in1, 0.0F, top, ENERGY, 0.35F, 0.85F, 1.0F);
                }
            }
            case WATERFALL -> {
                frameAround(c, STONE);
                if (a < 0.999F) {
                    fieldQuad(c, Types.CLEAR, in0, in1, 0.0F, top, WATERFALL, 0.0F, 0.0F, 1.0F);
                    if (!open && level.random.nextInt(4) == 0) {
                        Vec3 w = world(pos, front, level.random.nextFloat() - 0.5F, 0.05F, (level.random.nextFloat() - 0.5F) * 0.2F);
                        level.addParticle(ParticleTypes.SPLASH, w.x, w.y, w.z, 0.0, 0.05, 0.0);
                    }
                }
            }
            case VINE -> {
                box(c, -0.5F, 0.5F, top, 2.0F, POST * 2.0F, FRAME, WOOD, 0.0F, 0.0F);
                vines(c, be, a, level, pos, front, partialTick);
            }
            default -> {}
        }
    }

    /** A spot in the door's frame of reference, in the world. */
    private static Vec3 world(BlockPos pos, Direction front, float x, float y, float z) {
        Direction right = front.getCounterClockWise();
        return new Vec3(pos.getX() + 0.5 + right.getStepX() * x + front.getStepX() * z, pos.getY() + y,
                pos.getZ() + 0.5 + right.getStepZ() * x + front.getStepZ() * z);
    }

    /** The door's posts and lintel. */
    private void frameAround(Ctx c, float style) {
        float d = 2.0F / 16.0F * 2.0F;
        box(c, -0.5F, -0.5F + POST, 0.0F, 2.0F, d, FRAME, style, 0.0F, 0.0F);
        box(c, 0.5F - POST, 0.5F, 0.0F, 2.0F, d, FRAME, style, 0.0F, 0.0F);
        box(c, -0.5F + POST, 0.5F - POST, 2.0F - POST, 2.0F, d, FRAME, style, 0.0F, 0.0F);
    }

    /** The vine curtain: strands from the lintel, parting round whoever's walking through, tied back to the sides when it's open. */
    private void vines(Ctx c, ShaderDoorBlockEntity be, float a, Level level, BlockPos pos, Direction front, float partialTick) {
        Direction right = front.getCounterClockWise();
        // who's near it, in its own frame of reference (x across, from y0 to y1, z out)
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(1.2, 0.5, 1.2).expandTowards(0, 1, 0));
        float[][] bodies = new float[near.size()][];
        for (int i = 0; i < near.size(); i++) {
            LivingEntity e = near.get(i);
            Vec3 at = e.getPosition(partialTick).subtract(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            float ex = (float) (at.x * right.getStepX() + at.z * right.getStepZ());
            float ez = (float) (at.x * front.getStepX() + at.z * front.getStepZ());
            bodies[i] = new float[] {ex, (float) at.y, (float) at.y + e.getBbHeight(), ez, e.getBbWidth() * 0.5F + 0.18F};
        }
        VertexConsumer vc = c.buffers.getBuffer(Types.SOLID);
        PoseStack.Pose m = c.pose.last();
        int strands = 9, segs = 10;
        float top = 2.0F - POST, w = 0.075F;
        for (int s = 0; s < strands; s++) {
            float x = -0.5F + POST + (s + 0.5F) / strands * (1.0F - 2.0F * POST);
            float len = top - 0.04F - 0.18F * (float) Math.abs(Math.sin(s * 2.3F + c.seed));
            float sway = Mth.sin((level.getGameTime() + partialTick) * 0.05F + s * 1.7F) * 0.015F;
            float[] xs = new float[segs + 1];
            float[] ys = new float[segs + 1];
            for (int k = 0; k <= segs; k++) {
                float y = top - len * k / segs;
                float hang = (float) k / segs; // (how free it is: 0 at the lintel, 1 at its end)
                float px = x + sway * hang;
                // parted round anyone walking through
                for (float[] b : bodies) {
                    if (y > b[1] - 0.1F && y < b[2] + 0.1F && Math.abs(b[3]) < 0.7F) {
                        float dx = px - b[0];
                        float reach = b[4];
                        if (Math.abs(dx) < reach) {
                            px = b[0] + Math.signum(dx == 0.0F ? 1.0F : dx) * reach * Mth.lerp(hang, 0.5F, 1.0F);
                        }
                    }
                }
                // tied back: gathered to its side, held at 0.8 up
                float side = Math.signum(x) * 0.43F;
                float tie = a * (y < 0.8F ? Mth.clamp(1.0F - (0.8F - y) * 1.2F, 0.3F, 1.0F) : Mth.clamp((top - y) / (top - 0.8F), 0.0F, 1.0F));
                px = Mth.lerp(tie, px, side + (x - side) * 0.12F);
                xs[k] = Mth.clamp(px, -0.5F + 0.04F, 0.5F - 0.04F);
                ys[k] = y;
            }
            for (int k = 0; k < segs; k++) {
                float v0 = (top - ys[k]) / 1.0F, v1 = (top - ys[k + 1]) / 1.0F;
                fx(vc, m, xs[k] - w, ys[k], 0.0F, 0.0F, v0, c.lit(ys[k]), 0, 0, 1, VINE, c.seed + s, c.open, c.since, 0, 0, 1);
                fx(vc, m, xs[k] + w, ys[k], 0.0F, 1.0F, v0, c.lit(ys[k]), 0, 0, 1, VINE, c.seed + s, c.open, c.since, 0, 0, 1);
                fx(vc, m, xs[k + 1] + w, ys[k + 1], 0.0F, 1.0F, v1, c.lit(ys[k + 1]), 0, 0, 1, VINE, c.seed + s, c.open, c.since, 0, 0, 1);
                fx(vc, m, xs[k + 1] - w, ys[k + 1], 0.0F, 0.0F, v1, c.lit(ys[k + 1]), 0, 0, 1, VINE, c.seed + s, c.open, c.since, 0, 0, 1);
            }
        }
    }

    // ---- pieces ----

    static void fx(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, float lit, float g, float b, float a, int mode,
                   int seed, int open, int since, float nx, float ny, float nz) {
        vc.addVertex(p, x, y, z).setColor(lit, g, b, a).setUv(u, v).setUv1(mode, seed).setUv2(open, since).setNormal(p, nx, ny, nz);
    }

    /** A box: its faces (z +- depth/2) in this look (uv across 0 .. 1 from its left, as you look at its front, and up), its sides in the frame's. */
    static void box(Ctx c, float x0, float x1, float y0, float y1, float depth, int mode, float frameStyle, float g, float b) {
        box(c, x0, x1, y0, y1, depth, mode, frameStyle, g, b, c.seed);
    }

    static void box(Ctx c, float x0, float x1, float y0, float y1, float depth, int mode, float frameStyle, float g, float b, int seed) {
        box(c, x0, x1, y0, y1, depth, mode, frameStyle, g, b, seed, 0.0F, 1.0F, true);
    }

    /** A box whose faces' u runs from u0 to u1 (its back mirrored, so it's the same way round from behind, or not). */
    static void box(Ctx c, float x0, float x1, float y0, float y1, float depth, int mode, float frameStyle, float g, float b, int seed, float ua, float ub,
                    boolean mirror) {
        VertexConsumer vc = c.buffers.getBuffer(Types.SOLID);
        PoseStack.Pose p = c.pose.last();
        float h = depth / 2.0F;
        float l0 = c.lit(y0), l1 = c.lit(y1);
        float g0 = mode == FRAME ? frameStyle : g;
        int o = c.open, t = c.since;
        // front (z +h): u from x0; back (z -h): mirrored, so it's the same way round from behind
        float bx0 = mirror ? 1 - ua : ua, bx1 = mirror ? 1 - ub : ub;
        fx(vc, p, x0, y0, h, ua, y0, l0, g0, b, 1, mode, seed, o, t, 0, 0, 1);
        fx(vc, p, x1, y0, h, ub, y0, l0, g0, b, 1, mode, seed, o, t, 0, 0, 1);
        fx(vc, p, x1, y1, h, ub, y1, l1, g0, b, 1, mode, seed, o, t, 0, 0, 1);
        fx(vc, p, x0, y1, h, ua, y1, l1, g0, b, 1, mode, seed, o, t, 0, 0, 1);
        fx(vc, p, x1, y0, -h, bx1, y0, l0, g0, b, 1, mode, seed, o, t, 0, 0, -1);
        fx(vc, p, x0, y0, -h, bx0, y0, l0, g0, b, 1, mode, seed, o, t, 0, 0, -1);
        fx(vc, p, x0, y1, -h, bx0, y1, l1, g0, b, 1, mode, seed, o, t, 0, 0, -1);
        fx(vc, p, x1, y1, -h, bx1, y1, l1, g0, b, 1, mode, seed, o, t, 0, 0, -1);
        // its sides, top and bottom (the frame's look; uv in blocks along them)
        int f = FRAME;
        float fs = frameStyle;
        fx(vc, p, x0, y0, -h, 0, y0, l0, fs, 0, 1, f, seed, o, t, -1, 0, 0);
        fx(vc, p, x0, y0, h, depth, y0, l0, fs, 0, 1, f, seed, o, t, -1, 0, 0);
        fx(vc, p, x0, y1, h, depth, y1, l1, fs, 0, 1, f, seed, o, t, -1, 0, 0);
        fx(vc, p, x0, y1, -h, 0, y1, l1, fs, 0, 1, f, seed, o, t, -1, 0, 0);
        fx(vc, p, x1, y0, h, 0, y0, l0, fs, 0, 1, f, seed, o, t, 1, 0, 0);
        fx(vc, p, x1, y0, -h, depth, y0, l0, fs, 0, 1, f, seed, o, t, 1, 0, 0);
        fx(vc, p, x1, y1, -h, depth, y1, l1, fs, 0, 1, f, seed, o, t, 1, 0, 0);
        fx(vc, p, x1, y1, h, 0, y1, l1, fs, 0, 1, f, seed, o, t, 1, 0, 0);
        fx(vc, p, x0, y1, -h, x0, 0, l1, fs, 0, 1, f, seed, o, t, 0, 1, 0);
        fx(vc, p, x0, y1, h, x0, depth, l1, fs, 0, 1, f, seed, o, t, 0, 1, 0);
        fx(vc, p, x1, y1, h, x1, depth, l1, fs, 0, 1, f, seed, o, t, 0, 1, 0);
        fx(vc, p, x1, y1, -h, x1, 0, l1, fs, 0, 1, f, seed, o, t, 0, 1, 0);
        fx(vc, p, x0, y0, h, x0, 0, l0, fs, 0, 1, f, seed, o, t, 0, -1, 0);
        fx(vc, p, x0, y0, -h, x0, depth, l0, fs, 0, 1, f, seed, o, t, 0, -1, 0);
        fx(vc, p, x1, y0, -h, x1, depth, l0, fs, 0, 1, f, seed, o, t, 0, -1, 0);
        fx(vc, p, x1, y0, h, x1, 0, l0, fs, 0, 1, f, seed, o, t, 0, -1, 0);
    }

    /** A flat thing across the doorway (z 0), both ways round: uv across 0 .. 1, up 0 .. 2. */
    private static void fieldQuad(Ctx c, RenderType type, float x0, float x1, float y0, float y1, int mode, float g, float b, float a) {
        VertexConsumer vc = c.buffers.getBuffer(type);
        PoseStack.Pose p = c.pose.last();
        float sy = 2.0F / (y1 - y0);
        fx(vc, p, x0, y0, 0, 0, 0, c.lit(y0), g, b, a, mode, c.seed, c.open, c.since, 0, 0, 1);
        fx(vc, p, x1, y0, 0, 1, 0, c.lit(y0), g, b, a, mode, c.seed, c.open, c.since, 0, 0, 1);
        fx(vc, p, x1, y1, 0, 1, (y1 - y0) * sy, c.lit(y1), g, b, a, mode, c.seed, c.open, c.since, 0, 0, 1);
        fx(vc, p, x0, y1, 0, 0, (y1 - y0) * sy, c.lit(y1), g, b, a, mode, c.seed, c.open, c.since, 0, 0, 1);
    }

    /** A little lamp on a face (z, facing out of it), lit this much (0 .. 1), its colour a hue (0 .. 1). */
    static void lamp(Ctx c, float x0, float x1, float y0, float y1, float z, float on, float hue) {
        VertexConsumer vc = c.buffers.getBuffer(Types.SOLID);
        PoseStack.Pose p = c.pose.last();
        float nz = z >= 0 ? 1 : -1;
        fx(vc, p, x0, y0, z, 0, 0, c.lit(y0), on, hue, 1, LIGHT, c.seed, c.open, c.since, 0, 0, nz);
        fx(vc, p, x1, y0, z, 1, 0, c.lit(y0), on, hue, 1, LIGHT, c.seed, c.open, c.since, 0, 0, nz);
        fx(vc, p, x1, y1, z, 1, 1, c.lit(y1), on, hue, 1, LIGHT, c.seed, c.open, c.since, 0, 0, nz);
        fx(vc, p, x0, y1, z, 0, 1, c.lit(y1), on, hue, 1, LIGHT, c.seed, c.open, c.since, 0, 0, nz);
    }

    /** A flat thing on a face (z, facing out of it): uv 0 .. 1 over it. */
    static void decal(Ctx c, float x0, float x1, float y0, float y1, float z, int mode, float g, float b) {
        VertexConsumer vc = c.buffers.getBuffer(Types.SOLID);
        PoseStack.Pose p = c.pose.last();
        float nz = z >= 0 ? 1 : -1;
        float ua = nz > 0 ? 0 : 1, ub = 1 - ua;
        fx(vc, p, x0, y0, z, ua, 0, c.lit(y0), g, b, 1, mode, c.seed, c.open, c.since, 0, 0, nz);
        fx(vc, p, x1, y0, z, ub, 0, c.lit(y0), g, b, 1, mode, c.seed, c.open, c.since, 0, 0, nz);
        fx(vc, p, x1, y1, z, ub, 1, c.lit(y1), g, b, 1, mode, c.seed, c.open, c.since, 0, 0, nz);
        fx(vc, p, x0, y1, z, ua, 1, c.lit(y1), g, b, 1, mode, c.seed, c.open, c.since, 0, 0, nz);
    }

    /** A sky on both faces of the panel (inside its border). */
    private static void skyFaces(Ctx c, float x0, float x1, float y0, float y1, float z, SkyblockType sky) {
        Matrix4f m = c.pose.last().pose();
        float[] quads = new float[2 * 2 * 4 * 5];
        int n = 0;
        for (float zz : new float[] {z, -z}) {
            n = SkyQuads.quad(quads, n, at(m, x0, y0, zz), at(m, x1, y0, zz), at(m, x1, y1, zz), at(m, x0, y1, zz));
        }
        SkyQuads.draw(sky, quads, n, c.buffers);
    }

    private static float[] at(Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformPosition(x, y, z, new Vector3f());
        return new float[] {v.x, v.y, v.z};
    }

    static SkyblockType defaultSky() {
        try {
            return SkyblockType.valueOf("SKYBLOCKS_NEBULA");
        } catch (IllegalArgumentException e) {
            return SkyblockType.values()[0];
        }
    }

    /** The painted door: a block's picture (its particle picture) on its faces, a square a block. */
    private static void blockPanel(Ctx c, float x0, float x1, BlockState look, Level level, BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        TextureAtlasSprite sprite = mc.getBlockRenderer().getBlockModel(look).getParticleIcon(ModelData.EMPTY);
        int tint = mc.getBlockColors().getColor(look, level, pos, 0);
        int r = tint == -1 ? 255 : tint >> 16 & 255, g = tint == -1 ? 255 : tint >> 8 & 255, b = tint == -1 ? 255 : tint & 255;
        VertexConsumer vc = c.buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        PoseStack.Pose p = c.pose.last();
        float h = T / 2.0F;
        for (int half = 0; half < 2; half++) {
            float y0 = half, y1 = half + 1;
            int light = c.light;
            spriteQuad(vc, p, sprite, x0, y0, h, x1, y1, h, 0, 0, 1, r, g, b, light, false);
            spriteQuad(vc, p, sprite, x1, y0, -h, x0, y1, -h, 0, 0, -1, r, g, b, light, false);
        }
        // its sunk panels: the same picture, darker, inside a border
        int dr = r * 3 / 4, dg = g * 3 / 4, db = b * 3 / 4;
        float m = 0.14F;
        float[][] panels = {{0.12F, 0.92F}, {1.08F, 1.88F}};
        for (float[] pn : panels) {
            spriteQuad(vc, p, sprite, x0 + m, pn[0], h + 0.002F, x1 - m, pn[1], h + 0.002F, 0, 0, 1, dr, dg, db, c.light, false);
            spriteQuad(vc, p, sprite, x1 - m, pn[0], -h - 0.002F, x0 + m, pn[1], -h - 0.002F, 0, 0, -1, dr, dg, db, c.light, false);
        }
        // its edges, the same picture
        spriteEdge(vc, p, sprite, x0, x1, h, r, g, b, c.light);
    }

    /** A quad of a sprite from (xa, ya, za) to (xb, yb, zb) - flat in z - facing (nx, ny, nz); u across from xa. */
    private static void spriteQuad(VertexConsumer vc, PoseStack.Pose p, TextureAtlasSprite s, float xa, float ya, float za, float xb, float yb, float zb,
                                   float nx, float ny, float nz, int r, int g, int b, int light, boolean flipV) {
        float u0 = s.getU0(), u1 = s.getU1(), v0 = flipV ? s.getV0() : s.getV1(), v1 = flipV ? s.getV1() : s.getV0();
        put(vc, p, xa, ya, za, u0, v0, nx, ny, nz, r, g, b, light);
        put(vc, p, xb, ya, zb, u1, v0, nx, ny, nz, r, g, b, light);
        put(vc, p, xb, yb, zb, u1, v1, nx, ny, nz, r, g, b, light);
        put(vc, p, xa, yb, za, u0, v1, nx, ny, nz, r, g, b, light);
    }

    private static void spriteEdge(VertexConsumer vc, PoseStack.Pose p, TextureAtlasSprite s, float x0, float x1, float h, int r, int g, int b, int light) {
        float u0 = s.getU0(), u1 = s.getU(0.2F), v0 = s.getV0(), v1 = s.getV1();
        for (float x : new float[] {x0, x1}) {
            float n = x == x0 ? -1 : 1;
            for (int half = 0; half < 2; half++) {
                put(vc, p, x, half, -h, u0, v1, n, 0, 0, r, g, b, light);
                put(vc, p, x, half, h, u1, v1, n, 0, 0, r, g, b, light);
                put(vc, p, x, half + 1, h, u1, v0, n, 0, 0, r, g, b, light);
                put(vc, p, x, half + 1, -h, u0, v0, n, 0, 0, r, g, b, light);
            }
        }
        for (float y : new float[] {0.0F, 2.0F}) {
            put(vc, p, x0, y, -h, u0, v0, 0, y == 0 ? -1 : 1, 0, r, g, b, light);
            put(vc, p, x1, y, -h, s.getU1(), v0, 0, y == 0 ? -1 : 1, 0, r, g, b, light);
            put(vc, p, x1, y, h, s.getU1(), s.getV(0.2F), 0, y == 0 ? -1 : 1, 0, r, g, b, light);
            put(vc, p, x0, y, h, u0, s.getV(0.2F), 0, y == 0 ? -1 : 1, 0, r, g, b, light);
        }
    }

    private static void put(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, float nx, float ny, float nz, int r, int g, int b,
                            int light) {
        vc.addVertex(p, x, y, z).setColor(r, g, b, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    private static TextureAtlasSprite sprite(String name) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.withDefaultNamespace(name));
    }

    /** The cat door: a spruce door with a little flap at its foot, swinging as a cat comes through. */
    private static void catPanel(Ctx c, ShaderDoorBlockEntity be, float x0, float x1, Level level) {
        VertexConsumer vc = c.buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        PoseStack.Pose p = c.pose.last();
        float h = T / 2.0F;
        TextureAtlasSprite bottom = sprite("block/spruce_door_bottom"), top = sprite("block/spruce_door_top"), flap = sprite("block/stripped_spruce_log");
        int light = c.light;
        spriteQuad(vc, p, bottom, x0, 0, h, x1, 1, h, 0, 0, 1, 255, 255, 255, light, false);
        spriteQuad(vc, p, top, x0, 1, h, x1, 2, h, 0, 0, 1, 255, 255, 255, light, false);
        spriteQuad(vc, p, bottom, x1, 0, -h, x0, 1, -h, 0, 0, -1, 255, 255, 255, light, false);
        spriteQuad(vc, p, top, x1, 1, -h, x0, 2, -h, 0, 0, -1, 255, 255, 255, light, false);
        spriteEdge(vc, p, sprite("block/spruce_planks"), x0, x1, h, 200, 200, 200, light);
        // the flap: its dark opening, and the flap hanging in it from its top edge, swung by a cat going through
        float mx = (x0 + x1) / 2.0F, fw = 0.2F, fy0 = 0.06F, fy1 = 0.42F;
        float ago = (level.getGameTime() - be.flapAt) / 20.0F;
        float swing = ago < 1.5F ? Mth.sin(ago * 9.0F) * 55.0F * (1.0F - ago / 1.5F) : 0.0F;
        TextureAtlasSprite dark = sprite("block/black_concrete");
        for (float face : new float[] {1.0F, -1.0F}) {
            float z = face * (h + 0.002F);
            spriteQuad(vc, p, dark, face > 0 ? mx - fw - 0.02F : mx + fw + 0.02F, fy0 - 0.02F, z, face > 0 ? mx + fw + 0.02F : mx - fw - 0.02F, fy1 + 0.02F, z, 0, 0, face,
                    255, 255, 255, light, false);
        }
        c.pose.pushPose();
        c.pose.translate(0.0F, fy1, 0.0F);
        c.pose.mulPose(Axis.XP.rotationDegrees(swing));
        PoseStack.Pose fp = c.pose.last();
        for (float face : new float[] {1.0F, -1.0F}) {
            float z = face * (h + 0.006F);
            spriteQuad(vc, fp, flap, face > 0 ? mx - fw : mx + fw, fy0 - fy1, z, face > 0 ? mx + fw : mx - fw, 0.0F, z, 0, 0, face, 230, 210, 190, light, false);
        }
        c.pose.popPose();
    }

    /** The elsewhere door's room behind its glass (the room window's shader, a door's way: no frame, no bars). */
    private static void room(Ctx c, float x0, float x1, Level level, BlockPos pos, Direction front, float partialTick) {
        if (RoomWindowRenderer.shader == null) {
            return;
        }
        int hash = (int) (Mth.getSeed(pos) >>> 7);
        int seed = Math.floorMod(hash, 251);
        int room = 1 + Math.floorMod(hash >>> 9, com.example.skyblocks.RoomWindowBlock.ROOMS);
        float time = level.getTimeOfDay(partialTick);
        float day = Mth.clamp(Mth.cos(time * Mth.TWO_PI) * 2.2F + 0.45F, 0.0F, 1.0F) * (1.0F - level.getRainLevel(partialTick) * 0.35F);
        boolean lights = day < 0.55F;
        int b = (front.get2DDataValue() & 3) | (lights ? 4 : 0);
        int a = Math.round(day * 255);
        VertexConsumer vc = c.buffers.getBuffer(RoomWindowRenderer.Types.GLASS);
        Matrix4f m = c.pose.last().pose();
        float z = T / 2.0F + 0.0015F, in = 0.1F;
        // (the door's face is 0.8 of the room's units to a block: its 2 blocks the room's whole height, standing on its floor)
        float[][] corners = {{x0 + in, in}, {x1 - in, in}, {x1 - in, 2.0F - in}, {x0 + in, 2.0F - in}};
        float w = x1 - x0;
        for (float[] k : corners) {
            float u = (k[0] - x0) / w, v = k[1];
            vc.addVertex(m, k[0], k[1], z).setColor(seed, room + 16, b, a).setUv(0.1F + 0.8F * u, -0.35F + 0.8F * v);
        }
    }

    // ---- when it opens ----

    private static void opened(Level level, ShaderDoorBlockEntity be, ShaderDoorBlock.Kind kind, BlockState state) {
        BlockPos pos = be.getBlockPos();
        Direction front = state.getValue(ShaderDoorBlock.FACING);
        switch (kind) {
            case SKY -> {
                for (int i = 0; i < 16; i++) {
                    Vec3 w = world(pos, front, level.random.nextFloat() - 0.5F, level.random.nextFloat() * 2.0F, 0.4F);
                    level.addParticle(ParticleTypes.END_ROD, w.x, w.y, w.z, front.getStepX() * 0.05 + (level.random.nextDouble() - 0.5) * 0.04,
                            (level.random.nextDouble() - 0.3) * 0.04, front.getStepZ() * 0.05 + (level.random.nextDouble() - 0.5) * 0.04);
                }
            }
            case RIFT -> {
                for (int i = 0; i < 24; i++) {
                    Vec3 w = world(pos, front, (level.random.nextFloat() - 0.5F) * 0.3F, 0.3F + level.random.nextFloat() * 1.4F, 0.0F);
                    level.addParticle(ParticleTypes.REVERSE_PORTAL, w.x, w.y, w.z, (level.random.nextDouble() - 0.5) * 0.1, 0.0, (level.random.nextDouble() - 0.5) * 0.1);
                }
            }
            case DISCO -> {
                for (int i = 0; i < 10; i++) {
                    Vec3 w = world(pos, front, level.random.nextFloat() - 0.5F, 1.0F + level.random.nextFloat(), 0.5F);
                    level.addParticle(ParticleTypes.NOTE, w.x, w.y, w.z, level.random.nextDouble(), 0.0, 0.0);
                }
            }
            default -> {}
        }
    }
}
