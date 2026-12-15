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
import net.minecraft.util.RandomSource;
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

    static final int FRAME = 0, STARFALL = 1, RIFT = 2, ENERGY = 3, WATERFALL = 4, DISCO = 5, ARCADE = 6, IRIS = 7, BLAST = 8,
            AIR = 9, PORTAL = 10, RIM = 11, VINE = 12, LIGHT = 13, CAT = 14, SPRING = 15, AURA = 16, HAZE = 17, RING_HAZE = 18;
    /** Frame styles (door_fx mode 0's g). */
    static final float STEEL = 0.0F, HAZARD = 0.2F, STONE = 0.33F, RUNE = 0.45F, WOOD = 0.6F, BRASS = 0.9F;
    private static final float T = 3.0F / 16.0F, POST = 2.0F / 16.0F;

    public ShaderDoorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public AABB getRenderBoundingBox(ShaderDoorBlockEntity be) {
        BlockPos p = be.getBlockPos();
        if (!be.fitted()) {
            return new AABB(p.getX() - 1, p.getY(), p.getZ() - 1, p.getX() + 2, p.getY() + 2, p.getZ() + 2);
        }
        // (the whole hole: as far as it reaches either way, every way round)
        int r = Math.max(Math.abs(be.fitX()), Math.abs(be.fitX() + be.fitW() - 1)) + 1;
        return new AABB(p.getX() - r, p.getY() + be.fitY(), p.getZ() - r, p.getX() + 1 + r, p.getY() + be.fitY() + be.fitH(), p.getZ() + 1 + r);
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
        int since = (int) Mth.clamp(tick - be.openedAt + partialTick, 0, 250);
        BlockPos pos = be.getBlockPos();
        Direction right = state.getValue(ShaderDoorBlock.FACING).getCounterClockWise();
        int fw = be.fitW(), fh = be.fitH(), fxo = be.fitX(), fyo = be.fitY();
        boolean fill = be.fitted();
        float litLow = lit(level, pos.relative(right, fxo + fw / 2).above(fyo)), litHigh = lit(level, pos.relative(right, fxo + fw / 2).above(fyo + fh - 1));
        Direction front = state.getValue(ShaderDoorBlock.FACING);
        boolean left = state.getValue(ShaderDoorBlock.HINGE) == DoorHingeSide.LEFT;
        int seed = (int) Math.floorMod(pos.asLong() * 31L, 1000L);

        pose.pushPose();
        pose.translate(0.5F, 0.0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        Ctx c = new Ctx(pose, buffers, litLow, litHigh, seed, Math.round(a * 1000), pack(since, fw, fh, fill), light, -0.5F + fxo, fyo, fw, fh, be.fitMask(),
                fill);
        effect(c, be, kind, state, open, a, ease, level, pos, front, partialTick);
        pose.popPose();
    }

    /** How lit a spot is (0 .. 1), as a block there would be. */
    static float lit(Level level, BlockPos pos) {
        int packed = LevelRenderer.getLightColor(level, pos);
        float sky = LightTexture.sky(packed) * Math.max(0.12F, 1.0F - level.getSkyDarken() / 11.0F);
        return Mth.clamp(Math.max(LightTexture.block(packed), sky) / 15.0F, 0.07F, 1.0F);
    }

    /** What's being drawn into, and the door's own numbers. */
    /**
     * What it's drawn with: its pose, how lit it is at its foot and its top, its seed, how far open (0 .. 1000), ticks since it
     * opened and the hole's size, packed (see pack), and the hole: its bottom left (x across as you look at its front, y up, in
     * the door's own frame), its size in blocks, which of its blocks are in it (bit x + 8 y), and whether it fills one (in a
     * wall) or stands by itself (1 by 2).
     */
    record Ctx(PoseStack pose, MultiBufferSource buffers, float litLow, float litHigh, int seed, int open, int since, int light, float x0, float y0, int w,
               int h, long mask, boolean fill) {
        Ctx(PoseStack pose, MultiBufferSource buffers, float litLow, float litHigh, int seed, int open, int since, int light) {
            this(pose, buffers, litLow, litHigh, seed, open, pack(since, 1, 2, false), light, -0.5F, 0.0F, 1, 2, 1L | 1L << 8, false);
        }

        float lit(float y) {
            return Mth.lerp(Mth.clamp((y - y0) / h, 0.0F, 1.0F), litLow, litHigh);
        }

        boolean has(int i, int j) {
            return i >= 0 && j >= 0 && i < w && j < h && (mask >>> (i + 8 * j) & 1L) != 0;
        }

        float cx() {
            return x0 + w / 2.0F;
        }

        float cy() {
            return y0 + h / 2.0F;
        }
    }

    /** door_fx's UV2.y: ticks since it opened (0 .. 250), and its hole's size and whether it fills one. */
    static int pack(int since, int w, int h, boolean fill) {
        return Mth.clamp(since, 0, 250) + 251 * ((w - 1) + 8 * (h - 1) + (fill ? 64 : 0));
    }

    // ---- each door: something hanging in the air ----

    private void effect(Ctx c, ShaderDoorBlockEntity be, ShaderDoorBlock.Kind kind, BlockState state, boolean open, float a, float ease, Level level,
                        BlockPos pos, Direction front, float partialTick) {
        float t = level.getGameTime() + partialTick;
        float bob = c.fill ? 0.0F : Mth.sin(t * 0.05F + c.seed) * 0.015F;
        RandomSource r = level.random;
        switch (kind) {
            case SKY -> skyVeil(c, be, ease, bob);
            case RIFT -> {
                if (c.fill) {
                    cells(c, Types.CLEAR, 0.0F, RIFT, 0.0F, 0.0F, 1.0F, c.seed);
                } else {
                    fieldQuad(c, Types.CLEAR, -0.5F, 0.5F, 0.0F, 2.0F, 0.0F, RIFT, 0.0F, 0.0F, 1.0F);
                }
                if (a < 0.999F && r.nextInt(6) == 0) {
                    Vec3 w = world(pos, front, c.cx() + (r.nextFloat() - 0.5F) * 0.4F * c.w, c.y0 + (0.2F + r.nextFloat() * 0.6F) * c.h, 0.0F);
                    level.addParticle(ParticleTypes.REVERSE_PORTAL, w.x, w.y, w.z, 0.0, 0.0, 0.0);
                }
            }
            case STARFALL -> {
                if (c.fill) {
                    cells(c, Types.CLEAR, 0.0F, STARFALL, 0.0F, 0.0F, 1.0F, c.seed);
                } else {
                    fieldQuad(c, Types.CLEAR, -0.5F, 0.5F, bob, 2.0F + bob, 0.0F, STARFALL, 0.0F, 0.0F, 1.0F);
                }
            }
            case ELSEWHERE -> elsewhere(c, ease, level, pos, front, partialTick);
            case PORTAL -> {
                int dye = state.getValue(PortalDoorBlock.COLOR).getId();
                if (c.fill) {
                    cells(c, Types.CLEAR, 0.506F, PORTAL, 0.0F, 0.0F, 1.0F, dye);
                } else {
                    fieldQuad(c, Types.CLEAR, -0.5F, 0.5F, 0.0F, 2.0F, 0.506F, PORTAL, 0.0F, 0.0F, 1.0F, dye);
                }
            }
            case PAINTED -> hidden(c, be, ease, level, pos, front);
            case ENERGY -> {
                float on = 1.0F - a;
                float in = c.fill ? 0.1F : 0.08F;
                float l = c.x0 + in, rr = c.x0 + c.w - in, lo = c.y0 + (c.fill ? 0.1F : 0.1F), hi = c.y0 + c.h - 0.1F;
                for (float sx : new float[] {l, rr}) {
                    for (float y : new float[] {lo, hi}) {
                        crystal(c, sx, y + bob, 0.07F, t * 2.0F + sx * 50.0F, 0.52F, 0.3F + 0.7F * on);
                    }
                }
                if (a < 0.999F) {
                    if (c.fill) {
                        cells(c, Types.CLEAR, 0.0F, ENERGY, 0.35F, 0.85F, 1.0F, c.seed);
                    } else {
                        fieldQuad(c, Types.CLEAR, -0.42F, 0.42F, 0.1F, 1.9F, 0.0F, ENERGY, 0.35F, 0.85F, 1.0F);
                    }
                }
            }
            case AIRLOCK -> {
                if (a < 0.999F) {
                    cells(c, Types.CLEAR, 0.0F, AIR, 0.0F, 0.0F, 1.0F, c.seed);
                    if (r.nextInt(5) == 0) {
                        Vec3 w = world(pos, front, c.x0 + r.nextFloat() * c.w, c.y0 + 0.05F, (r.nextFloat() - 0.5F) * 0.3F);
                        level.addParticle(ParticleTypes.CLOUD, w.x, w.y, w.z, 0.0, 0.01, 0.0);
                    }
                }
            }
            case DISCO -> disco(c, ease, t);
            case CAT -> {
                if (c.fill) {
                    cells(c, Types.CLEAR, 0.0F, CAT, 0.0F, 0.0F, 1.0F, c.seed);
                } else {
                    fieldQuad(c, Types.CLEAR, -0.5F, 0.5F, bob, 2.0F + bob, 0.0F, CAT, 0.0F, 0.0F, 1.0F);
                }
            }
            case ARCADE -> {
                if (c.fill) {
                    cells(c, Types.CLEAR, 0.0F, ARCADE, be.locked() ? 1.0F : 0.0F, 0.0F, 1.0F, c.seed);
                } else {
                    fieldQuad(c, Types.CLEAR, -0.5F, 0.5F, bob, 2.0F + bob, 0.0F, ARCADE, be.locked() ? 1.0F : 0.0F, 0.0F, 1.0F);
                }
            }
            case WATERFALL -> {
                if (a < 0.999F) {
                    cells(c, Types.CLEAR, 0.0F, WATERFALL, 0.0F, 0.0F, 1.0F, c.seed);
                    if (!c.fill) {
                        disc(c, 0.0F, 1.93F, 0.27F, 0.01F, SPRING);
                    }
                    if (!open && r.nextInt(Math.max(1, 4 / c.w)) == 0) {
                        Vec3 w = world(pos, front, c.x0 + 0.1F + r.nextFloat() * (c.w - 0.2F), c.y0 + 0.05F, (r.nextFloat() - 0.5F) * 0.2F);
                        level.addParticle(ParticleTypes.SPLASH, w.x, w.y, w.z, 0.0, 0.05, 0.0);
                    }
                }
            }
            case VINE -> {
                if (c.fill) {
                    cells(c, Types.CLEAR, -0.01F, HAZE, 0.35F, 0.33F, 1.0F, c.seed);
                } else {
                    root(c, t);
                }
                vines(c, be, a, level, pos, front, partialTick);
            }
        }
    }

    /** A quad over each block of the hole (z out of it), in this look: uv in blocks, from the hole's bottom left. */
    static void cells(Ctx c, RenderType type, float z, int mode, float g, float b, float a, int seed) {
        VertexConsumer vc = c.buffers.getBuffer(type);
        PoseStack.Pose p = c.pose.last();
        for (int j = 0; j < c.h; j++) {
            for (int i = 0; i < c.w; i++) {
                if (!c.has(i, j)) {
                    continue;
                }
                float x = c.x0 + i, y = c.y0 + j;
                float l0 = c.lit(y), l1 = c.lit(y + 1);
                fx(vc, p, x, y, z, i, j, l0, g, b, a, mode, seed, c.open, c.since, 0, 0, 1);
                fx(vc, p, x + 1, y, z, i + 1, j, l0, g, b, a, mode, seed, c.open, c.since, 0, 0, 1);
                fx(vc, p, x + 1, y + 1, z, i + 1, j + 1, l1, g, b, a, mode, seed, c.open, c.since, 0, 0, 1);
                fx(vc, p, x, y + 1, z, i, j + 1, l1, g, b, a, mode, seed, c.open, c.since, 0, 0, 1);
            }
        }
    }

    /** A spot in the door's frame of reference, in the world. */
    private static Vec3 world(BlockPos pos, Direction front, float x, float y, float z) {
        Direction right = front.getCounterClockWise();
        return new Vec3(pos.getX() + 0.5 + right.getStepX() * x + front.getStepX() * z, pos.getY() + y,
                pos.getZ() + 0.5 + right.getStepZ() * x + front.getStepZ() * z);
    }

    /** The sky veil: an arch of sky hanging in the air, a soft glow round it; opening, it shrinks away to nothing. */
    private static void skyVeil(Ctx c, ShaderDoorBlockEntity be, float ease, float bob) {
        SkyblockType sky = be.sky() != null ? be.sky() : defaultSky();
        float s = 1.0F - ease;
        if (s < 0.01F) {
            return;
        }
        Matrix4f m = c.pose.last().pose();
        if (c.fill) {
            // (in a hole: the whole of it, shrinking to its middle as it opens)
            float mx = c.cx(), my = c.cy();
            float[] q = new float[c.w * c.h * 2 * 4 * 5]; // (each quad both ways round)
            int n = 0;
            for (int j = 0; j < c.h; j++) {
                for (int i = 0; i < c.w; i++) {
                    if (c.has(i, j)) {
                        float xa = mx + (c.x0 + i - mx) * s, xb = mx + (c.x0 + i + 1 - mx) * s, ya = my + (c.y0 + j - my) * s, yb = my + (c.y0 + j + 1 - my) * s;
                        n = SkyQuads.quad(q, n, at(m, xa, ya, 0), at(m, xb, ya, 0), at(m, xb, yb, 0), at(m, xa, yb, 0));
                    }
                }
            }
            SkyQuads.draw(sky, q, n, c.buffers);
            return;
        }
        int strips = 18;
        float hw = 0.44F;
        float[] quads = new float[strips * 2 * 4 * 5];
        int n = 0;
        for (int i = 0; i < strips; i++) {
            float xa = -hw + 2 * hw * i / strips, xb = -hw + 2 * hw * (i + 1) / strips;
            float ya = archTop(xa, hw), yb = archTop(xb, hw);
            n = SkyQuads.quad(quads, n, at(m, xa * s, 1.0F + (0.04F - 1.0F) * s + bob, 0), at(m, xb * s, 1.0F + (0.04F - 1.0F) * s + bob, 0),
                    at(m, xb * s, 1.0F + (yb - 1.0F) * s + bob, 0), at(m, xa * s, 1.0F + (ya - 1.0F) * s + bob, 0));
        }
        SkyQuads.draw(sky, quads, n, c.buffers);
        // its glow, all round its edge
        VertexConsumer vc = c.buffers.getBuffer(Types.CLEAR);
        PoseStack.Pose p = c.pose.last();
        int steps = 40;
        float[][] pts = new float[steps + 1][];
        for (int i = 0; i <= steps; i++) {
            pts[i] = outline(i / (float) steps, hw);
        }
        float glow = 0.9F * s;
        for (int i = 0; i < steps; i++) {
            float[] a = pts[i], b = pts[i + 1];
            float nx0 = a[2], ny0 = a[3], nx1 = b[2], ny1 = b[3];
            float r = 0.16F;
            for (float z : new float[] {0.003F, -0.003F}) {
                fx(vc, p, a[0] * s, 1.0F + (a[1] - 1.0F) * s + bob, z, 0, 0, 1, glow, 0.72F, 1, AURA, c.seed, c.open, c.since, 0, 0, 1);
                fx(vc, p, b[0] * s, 1.0F + (b[1] - 1.0F) * s + bob, z, 0, 0, 1, glow, 0.72F, 1, AURA, c.seed, c.open, c.since, 0, 0, 1);
                fx(vc, p, (b[0] + nx1 * r) * s, 1.0F + (b[1] + ny1 * r - 1.0F) * s + bob, z, 1, 0, 1, glow, 0.72F, 1, AURA, c.seed, c.open, c.since, 0, 0, 1);
                fx(vc, p, (a[0] + nx0 * r) * s, 1.0F + (a[1] + ny0 * r - 1.0F) * s + bob, z, 1, 0, 1, glow, 0.72F, 1, AURA, c.seed, c.open, c.since, 0, 0, 1);
            }
        }
    }

    /** The top of the arch at x (half width hw): straight sides up to 1.5, a rounded top. */
    private static float archTop(float x, float hw) {
        float k = Math.min(1.0F, Math.abs(x) / hw);
        return 1.5F + 0.46F * (float) Math.sqrt(Math.max(0.0F, 1.0F - k * k));
    }

    /** A point round the arch's edge (k 0 .. 1: up its left side, over its top, down its right, along its foot): x, y and the way out. */
    private static float[] outline(float k, float hw) {
        float base = 0.04F;
        float side = 1.5F - base, top = (float) Math.PI * hw, foot = 2 * hw;
        float total = 2 * side + top + foot, d = k * total;
        if (d < side) {
            return new float[] {-hw, base + d, -1, 0};
        }
        d -= side;
        if (d < top) {
            float ang = (float) Math.PI - d / top * (float) Math.PI;
            float x = Mth.cos(ang) * hw, y = 1.5F + Mth.sin(ang) * 0.46F;
            float nx = Mth.cos(ang), ny = Mth.sin(ang);
            return new float[] {x, y, nx, ny};
        }
        d -= top;
        if (d < side) {
            return new float[] {hw, 1.5F - d, 1, 0};
        }
        d -= side;
        return new float[] {hw - d, base, 0, -1};
    }

    /** The elsewhere door: a hole in the air with a room seen through it, its edge shimmering; opening, it folds away to nothing. */
    private static void elsewhere(Ctx c, float ease, Level level, BlockPos pos, Direction front, float partialTick) {
        float s = 1.0F - ease;
        if (s < 0.01F) {
            return;
        }
        c.pose.pushPose();
        c.pose.translate(c.cx(), c.cy(), 0.0F);
        c.pose.scale(s, s, 1.0F);
        c.pose.translate(-c.cx(), -c.cy(), 0.0F);
        room(c, level, pos, front, partialTick);
        if (!c.fill) {
            fieldQuad(c, Types.CLEAR, -0.5F, 0.5F, 0.0F, 2.0F, 0.002F, RIM, 0.0F, 0.0F, 1.0F);
            fieldQuad(c, Types.CLEAR, -0.5F, 0.5F, 0.0F, 2.0F, -0.002F, RIM, 0.0F, 0.0F, 1.0F);
        }
        c.pose.popPose();
    }

    /** The hidden door: two blocks of whatever it's made to look like (or of a sky); opening, they sink into the ground. */
    private static void hidden(Ctx c, ShaderDoorBlockEntity be, float ease, Level level, BlockPos pos, Direction front) {
        float drop = ease * (c.h + 0.02F);
        if (drop >= c.h) {
            return;
        }
        SkyblockType sky = be.sky();
        BlockState look = be.look() == null ? Blocks.STONE_BRICKS.defaultBlockState() : be.look();
        Direction right = front.getCounterClockWise();
        int ox = Math.round(c.x0 + 0.5F), oy = Math.round(c.y0);
        for (int j = 0; j < c.h; j++) {
            if (j + 1 <= drop) {
                continue; // (sunk out of sight)
            }
            for (int i = 0; i < c.w; i++) {
                if (!c.has(i, j)) {
                    continue;
                }
                c.pose.pushPose();
                c.pose.translate(c.x0 + i, c.y0 + j - drop, -0.5F);
                if (sky != null) {
                    Matrix4f m = c.pose.last().pose();
                    float[] q = new float[5 * 2 * 4 * 5];
                    int n = 0;
                    float e = 0.001F;
                    n = SkyQuads.quad(q, n, at(m, -e, -e, -e), at(m, 1 + e, -e, -e), at(m, 1 + e, 1 + e, -e), at(m, -e, 1 + e, -e));
                    n = SkyQuads.quad(q, n, at(m, -e, -e, 1 + e), at(m, 1 + e, -e, 1 + e), at(m, 1 + e, 1 + e, 1 + e), at(m, -e, 1 + e, 1 + e));
                    n = SkyQuads.quad(q, n, at(m, -e, -e, -e), at(m, -e, -e, 1 + e), at(m, -e, 1 + e, 1 + e), at(m, -e, 1 + e, -e));
                    n = SkyQuads.quad(q, n, at(m, 1 + e, -e, -e), at(m, 1 + e, -e, 1 + e), at(m, 1 + e, 1 + e, 1 + e), at(m, 1 + e, 1 + e, -e));
                    n = SkyQuads.quad(q, n, at(m, -e, 1 + e, -e), at(m, 1 + e, 1 + e, -e), at(m, 1 + e, 1 + e, 1 + e), at(m, -e, 1 + e, 1 + e));
                    SkyQuads.draw(sky, q, n, c.buffers);
                } else {
                    int light = LevelRenderer.getLightColor(level, pos.relative(right, ox + i).above(oy + j));
                    Minecraft.getInstance().getBlockRenderer().renderSingleBlock(look, c.pose, c.buffers, light, OverlayTexture.NO_OVERLAY);
                }
                c.pose.popPose();
            }
        }
    }

    /** The disco door: a wall of floating glass cubes lit to the music; opening, they fly apart and shrink away. */
    private void disco(Ctx c, float ease, float t) {
        MusicReactor.tick();
        float bass = MusicReactor.bass(), loud = MusicReactor.music();
        // 3 to a block across and up (by itself: 3 by 6 in its 1 by 2), filling a hole edge to edge
        int cols = c.w * 3, rows = c.h * 3;
        float sx = (float) c.w / cols, sy = (float) c.h / rows;
        if (!c.fill) {
            rows = 6;
            sx = 0.3F;
            sy = 0.33F;
        }
        float half = c.fill ? Math.min(sx, sy) * 0.44F : 0.12F;
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                float x = c.fill ? c.x0 + (col + 0.5F) * sx : (col - 1) * 0.3F, y = c.fill ? c.y0 + (row + 0.5F) * sy : 0.18F + row * 0.33F;
                if (c.fill && !c.has((int) Math.floor(x - c.x0), (int) Math.floor(y - c.y0))) {
                    continue;
                }
                int id = row * cols + col;
                float wob = Mth.sin(t * 0.06F + id * 1.3F) * (c.fill ? 0.01F : 0.02F);
                float across = (x - c.cx()) / Math.max(0.5F, c.w / 2.0F);
                float dirx = Math.abs(across) < 0.2F ? (id % 2 == 0 ? -0.6F : 0.6F) : Math.signum(across) * (0.6F + Math.abs(across) * 0.5F);
                float diry = (y - c.cy()) / Math.max(1.0F, c.h / 2.0F) * 0.6F;
                float size = half * (1.0F - ease) + half * 0.17F * (1.0F + bass) * (1.0F - ease);
                if (size < 0.005F) {
                    continue;
                }
                c.pose.pushPose();
                c.pose.translate(x + dirx * ease * 0.9F, y + wob + diry * ease, 0.0F);
                c.pose.mulPose(Axis.YP.rotationDegrees((c.fill ? 0.0F : t * 1.5F + id * 20.0F) + ease * 180.0F));
                c.pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(t * 0.03F + id) * (c.fill ? 6.0F : 15.0F)));
                cube(c, size, DISCO, bass, loud, id);
                c.pose.popPose();
            }
        }
        if (c.fill && ease < 0.999F) {
            cells(c, Types.CLEAR, -0.17F, HAZE, 0.8F * (1.0F - ease), (t * 0.002F) % 1.0F, 1.0F, c.seed);
            cells(c, Types.CLEAR, 0.17F, HAZE, 0.5F * (1.0F - ease), (t * 0.002F + 0.5F) % 1.0F, 1.0F, c.seed + 7);
        }
    }

    /** A cube (half size h) round the origin, every face in this look (uv 0 .. 1 on each). */
    private static void cube(Ctx c, float h, int mode, float g, float b, int seed) {
        VertexConsumer vc = c.buffers.getBuffer(Types.SOLID);
        PoseStack.Pose p = c.pose.last();
        float l = c.lit(1.0F);
        float[][] f = {{0, 0, 1}, {0, 0, -1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
        for (float[] nn : f) {
            // two axes across the face
            float[] u = nn[1] != 0 ? new float[] {1, 0, 0} : new float[] {nn[2], 0, -nn[0]};
            float[] w = nn[1] != 0 ? new float[] {0, 0, nn[1]} : new float[] {0, 1, 0};
            float[][] k = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
            for (float[] kk : k) {
                float x = (nn[0] + u[0] * kk[0] + w[0] * kk[1]) * h, y = (nn[1] + u[1] * kk[0] + w[1] * kk[1]) * h, z = (nn[2] + u[2] * kk[0] + w[2] * kk[1]) * h;
                fx(vc, p, x, y, z, (kk[0] + 1) / 2, (kk[1] + 1) / 2, l, g, b, 1, mode, seed, c.open, c.since, nn[0], nn[1], nn[2]);
            }
        }
    }

    /** A little glowing crystal (an energy door's emitter): a turning cube standing on its point. */
    private static void crystal(Ctx c, float x, float y, float h, float spin, float hue, float on) {
        c.pose.pushPose();
        c.pose.translate(x, y, 0.0F);
        c.pose.mulPose(Axis.YP.rotationDegrees(spin));
        c.pose.mulPose(Axis.ZP.rotationDegrees(45.0F));
        c.pose.mulPose(Axis.XP.rotationDegrees(35.0F));
        cube(c, h, LIGHT, on, hue, 0);
        c.pose.popPose();
    }

    /** A disc facing out of the door (both ways), radius r, at (x, y). */
    private static void disc(Ctx c, float x, float y, float r, float z, int mode) {
        VertexConsumer vc = c.buffers.getBuffer(Types.CLEAR);
        PoseStack.Pose p = c.pose.last();
        float l = c.lit(y);
        for (float zz : new float[] {z, -z}) {
            fx(vc, p, x - r, y - r, zz, -1, -1, l, 0, 0, 1, mode, c.seed, c.open, c.since, 0, 0, 1);
            fx(vc, p, x + r, y - r, zz, 1, -1, l, 0, 0, 1, mode, c.seed, c.open, c.since, 0, 0, 1);
            fx(vc, p, x + r, y + r, zz, 1, 1, l, 0, 0, 1, mode, c.seed, c.open, c.since, 0, 0, 1);
            fx(vc, p, x - r, y + r, zz, -1, 1, l, 0, 0, 1, mode, c.seed, c.open, c.since, 0, 0, 1);
        }
    }

    /** The vine curtain's root: a gnarled branch hanging in the air, the vines growing from it. */
    private static void root(Ctx c, float t) {
        float[][] parts = {{-0.52F, -0.12F, 1.93F, 8.0F}, {-0.16F, 0.2F, 1.96F, -5.0F}, {0.16F, 0.52F, 1.92F, 10.0F}};
        for (float[] r : parts) {
            c.pose.pushPose();
            c.pose.translate((r[0] + r[1]) / 2.0F, r[2], 0.0F);
            c.pose.mulPose(Axis.ZP.rotationDegrees(r[3] + Mth.sin(t * 0.02F + r[0] * 5.0F) * 1.5F));
            float w = (r[1] - r[0]) / 2.0F + 0.03F;
            box(c, -w, w, -0.045F, 0.045F, 0.1F, FRAME, WOOD, 0.0F, 0.0F);
            c.pose.popPose();
        }
    }
    /** The vine curtain: strands from the lintel, parting round whoever's walking through, tied back to the sides when it's open. */
    private void vines(Ctx c, ShaderDoorBlockEntity be, float a, Level level, BlockPos pos, Direction front, float partialTick) {
        Direction right = front.getCounterClockWise();
        // who's near it, in its own frame of reference (x across, from y0 to y1, z out)
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(1.2 + c.w, 0.5, 1.2 + c.w).expandTowards(0, c.y0 + c.h - 1, 0)
                .expandTowards(0, c.y0, 0));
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
        int strands = 9 * c.w, segs = 5 + 5 * c.h / 2;
        float top = c.fill ? c.y0 + c.h - 0.02F : 1.92F, w = 0.075F, edge = c.fill ? 0.06F : POST;
        float l = c.x0, rgt = c.x0 + c.w, mid = c.cx(), halfW = c.w / 2.0F;
        for (int s = 0; s < strands; s++) {
            float x = l + edge + (s + 0.5F) / strands * (c.w - 2.0F * edge);
            float len = top - c.y0 - 0.04F - 0.18F * (float) Math.abs(Math.sin(s * 2.3F + c.seed));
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
                float side = mid + Math.signum(x - mid) * (halfW - 0.07F);
                float tieAt = c.y0 + 0.8F;
                float tie = a * (y < tieAt ? Mth.clamp(1.0F - (tieAt - y) * 1.2F, 0.3F, 1.0F) : Mth.clamp((top - y) / (top - tieAt), 0.0F, 1.0F));
                px = Mth.lerp(tie, px, side + (x - side) * 0.12F);
                xs[k] = Mth.clamp(px, l + 0.04F, rgt - 0.04F);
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
    private static void fieldQuad(Ctx c, RenderType type, float x0, float x1, float y0, float y1, float z, int mode, float g, float b, float a) {
        fieldQuad(c, type, x0, x1, y0, y1, z, mode, g, b, a, c.seed);
    }

    private static void fieldQuad(Ctx c, RenderType type, float x0, float x1, float y0, float y1, float z, int mode, float g, float b, float a, int seed) {
        VertexConsumer vc = c.buffers.getBuffer(type);
        PoseStack.Pose p = c.pose.last();
        fx(vc, p, x0, y0, z, 0, 0, c.lit(y0), g, b, a, mode, seed, c.open, c.since, 0, 0, 1);
        fx(vc, p, x1, y0, z, 1, 0, c.lit(y0), g, b, a, mode, seed, c.open, c.since, 0, 0, 1);
        fx(vc, p, x1, y1, z, 1, 2, c.lit(y1), g, b, a, mode, seed, c.open, c.since, 0, 0, 1);
        fx(vc, p, x0, y1, z, 0, 2, c.lit(y1), g, b, a, mode, seed, c.open, c.since, 0, 0, 1);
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

    /** The elsewhere door's room (the room window's shader, a door's way: no frame, no bars), in its hole: inset 0.1 all round. */
    private static void room(Ctx c, Level level, BlockPos pos, Direction front, float partialTick) {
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
        // (the room's face 0.8 of its units to a block of a 1 by 2 door: its whole height, standing on its floor - stretched to fill a
        // bigger hole, each of its blocks a quad of its own)
        float in = c.fill ? 0.0F : 0.1F;
        for (int j = 0; j < c.h; j++) {
            for (int i = 0; i < c.w; i++) {
                if (!c.has(i, j)) {
                    continue;
                }
                float xa = Math.max(c.x0 + i, c.x0 + in), xb = Math.min(c.x0 + i + 1, c.x0 + c.w - in);
                float ya = Math.max(c.y0 + j, c.y0 + in), yb = Math.min(c.y0 + j + 1, c.y0 + c.h - in);
                float[][] corners = {{xa, ya}, {xb, ya}, {xb, yb}, {xa, yb}};
                for (float[] k : corners) {
                    float u = (k[0] - c.x0) / c.w, v = (k[1] - c.y0) / c.h * 2.0F;
                    vc.addVertex(m, k[0], k[1], 0.0F).setColor(seed, room + 16, b, a).setUv(0.1F + 0.8F * u, -0.35F + 0.8F * v);
                }
            }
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
