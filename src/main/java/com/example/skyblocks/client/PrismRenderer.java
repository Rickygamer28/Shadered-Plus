package com.example.skyblocks.client;

import com.example.skyblocks.PrismBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The prism: a clear crystal floating over its stand, turning slowly (shaders/core/prism_crystal: light off its faces
 * and bent through it, split into its colours), and what light does going through it, as a prism splits it: a white
 * beam in, and out the far side a fan of colours, red to violet, spreading as it goes - a sheet of colours through the
 * air and a rainbow where it lands on the floor or a wall (shaders/core/prism_light). Which way it goes follows where
 * the light comes from: a spotlight or beam light shone on it (SpotlightRenderer tells it), a lamp near it (anything
 * giving off light, in sight of it), or the sun - by day, not in rain, where it can reach it (through glass too);
 * whichever's strongest. As the crystal turns, the fan goes slowly round the light's way. Cut as a diamond instead, it
 * throws sparkles of colour all round, twinkling as it turns; as a crystal ball, a bright spot with a rainbow ring round
 * it (PrismBlock.CUT).
 * <p>
 * Kept cheap: the lamp near it looked for again only when a block near it changes (and every five seconds, to be sure),
 * skipping the parts of the world round it with nothing that gives off light; where its light lands traced at most once
 * a tick, and only when the crystal's turned, the light's moved or a block near it changed; the sun on it checked twice
 * a second.
 */
public class PrismRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    static ShaderInstance crystalShader, lightShader;
    /** The crystal's middle (from the block's corner) and the box round it (half sizes). */
    private static final float CY = 0.55F, HX = 0.22F, HY = 0.29F;
    /** How far its light reaches (blocks); one turn takes this long (ticks). */
    private static final int REACH = 14, TURN_TICKS = 2400;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerPrismShaders(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "prism_crystal"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    s -> crystalShader = s);
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "prism_light"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    s -> lightShader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType CRYSTAL = create("skyblocks_prism_crystal", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> crystalShader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        /** The light it throws: added onto what it falls on (and, faintly, the air). */
        static final RenderType LIGHT = create("skyblocks_prism_light", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 8192, false, true,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> lightShader))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY) // (adding light - see prism_light.fsh)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    /** Spotlight beams shone on prisms lately: which way it was going, its colour, and when. */
    private record Beam(Vec3 dir, int colour, long at) {}

    private static final Map<BlockPos, Beam> BEAMS = new HashMap<>();

    /** A spotlight's beam has hit the prism at pos (its direction, its colour). */
    public static void shone(BlockPos pos, Vec3 dir, int colour, long gameTime) {
        BEAMS.put(pos.immutable(), new Beam(dir.normalize(), colour & 0xFFFFFF, gameTime));
        if (BEAMS.size() > 64) {
            BEAMS.entrySet().removeIf(e -> gameTime - e.getValue().at() > 40);
        }
    }

    /**
     * Per prism: the lamp it last found near it (and when, and the blocks changed by then), how it was turned when it
     * stopped turning, the sun on it (when checked), and where its light last landed (each ray's way, its end, the face
     * it landed on - null: nothing in reach - traced for which light, turn and cut, when).
     */
    private static final class State {
        long lookedAt = -1000L; // (not looked yet; not Long.MIN_VALUE - now minus that overflows)
        long lampChanges;
        Vec3 lamp;
        float lampStrength;
        boolean wasTurning = true;
        float stoppedAt = Float.NaN;
        long sunAt = -1000L;
        boolean sunOn;
        Vec3 sunFrom;
        float sunAngle = Float.NaN;
        long tracedAt = -1000L, rayChanges;
        Vec3 tracedIn;
        float tracedTurn = Float.NaN;
        int tracedCut = -1;
        Vec3[] way, end;
        Direction[] face;
    }

    // ---- blocks changed lately (client), so prisms know when to look again ----
    private static final int CHANGES = 256;
    private static final long[] CHANGED = new long[CHANGES];
    private static long changes;

    /** A block changed on the client (MirrorRenderer passes them all on). */
    public static void blockChanged(BlockPos pos) {
        CHANGED[(int) (changes % CHANGES)] = pos.asLong();
        changes++;
    }

    /** Whether a block within r of pos (sideways; down 5, up 6 more) changed after the count since. */
    private static boolean changedNear(BlockPos pos, long since, int r) {
        if (changes - since > CHANGES) {
            return true;
        }
        for (long i = since; i < changes; i++) {
            long p = CHANGED[(int) (i % CHANGES)];
            if (Math.abs(BlockPos.getX(p) - pos.getX()) <= r && Math.abs(BlockPos.getZ(p) - pos.getZ()) <= r
                    && BlockPos.getY(p) - pos.getY() >= -r - 5 && BlockPos.getY(p) - pos.getY() <= r + 6) {
                return true;
            }
        }
        return false;
    }

    private static final Map<SimpleRenderedBlockEntity, State> STATES = new WeakHashMap<>();

    public PrismRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || crystalShader == null || !(state.getBlock() instanceof PrismBlock)) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        // (it and all the rainbows it could throw hidden behind walls: nothing to see)
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(pos).inflate(REACH))) return;
        State s = STATES.computeIfAbsent(be, k -> new State());
        long now = level.getGameTime();
        float time = now + partialTick;
        long seed = pos.asLong() * 0x9E3779B97F4A7C15L;

        // how it's turned: slowly round, or held where it was when it was stopped
        boolean turning = !state.hasProperty(PrismBlock.TURNING) || state.getValue(PrismBlock.TURNING);
        float running = (float) ((time % TURN_TICKS) / TURN_TICKS * Math.PI * 2.0) + (seed >>> 40 & 1023) / 163.0F;
        if (!turning && s.wasTurning) {
            s.stoppedAt = running;
        }
        s.wasTurning = turning;
        float turn = turning ? running : Float.isNaN(s.stoppedAt) ? (seed >>> 40 & 1023) / 163.0F : s.stoppedAt;
        float bob = 0.012F * Mth.sin(time * 0.06F);
        Vec3 middle = new Vec3(pos.getX() + 0.5, pos.getY() + CY + bob, pos.getZ() + 0.5);

        // the light going in (which way it's travelling), its strength and colour
        Vec3 in = null;
        float strength = 0.0F;
        int tint = 0xFFFFFF;
        Beam beam = BEAMS.get(pos);
        if (beam != null && now - beam.at() <= 3) {
            in = beam.dir();
            strength = 1.0F;
            tint = beam.colour();
        }
        if (now - s.lookedAt >= 100 || now < s.lookedAt || changedNear(pos, s.lampChanges, 8)) {
            findLamp(level, pos, middle, s);
            s.lookedAt = now;
        }
        s.lampChanges = changes; // (none near it since: nothing to look at again for)
        // (where the light comes from, for its beam in: a spotlight draws its own)
        Vec3 source = null;
        boolean sunIn = false;
        if (s.lamp != null && s.lampStrength > strength) {
            in = middle.subtract(s.lamp).normalize();
            strength = s.lampStrength;
            tint = 0xFFFFFF;
            source = s.lamp;
        }
        if (now - s.sunAt >= 10 || now < s.sunAt) { // (the sun moves slowly: twice a second's enough)
            s.sunOn = sunlit(level, pos, partialTick);
            s.sunAt = now;
            s.sunFrom = null;
        }
        float sun = s.sunOn ? 0.8F * (1.0F - level.getRainLevel(partialTick)) : 0.0F;
        if (sun > strength) {
            in = sunDirection(level, partialTick).scale(-1);
            strength = sun;
            tint = 0xFFFFFF;
            // (the sunbeam in: from as far up towards the sun as there's open air, at most 6 blocks)
            if (s.sunFrom == null) {
                Vec3 up = middle.subtract(in.scale(6));
                BlockHitResult roof = level.clip(new ClipContext(middle.subtract(in.scale(0.4)), up, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                        CollisionContext.empty()));
                s.sunFrom = (roof.getType() == HitResult.Type.BLOCK ? roof.getLocation() : up).subtract(middle);
            }
            source = middle.add(s.sunFrom);
            sunIn = true; // (a sunbeam: faint)
        }
        if (strength <= 0.02F) {
            in = null;
            strength = 0.0F;
        }

        // the crystal
        int packed = LevelRendererLight.at(level, pos);
        float bright = Math.max(LightTexture.block(packed), LightTexture.sky(packed) * Math.max(0.0F, ((level instanceof net.minecraft.client.multiplayer.ClientLevel cl ? cl.getSkyDarken(partialTick) : 1.0F) - 0.2F) / 0.8F)) / 15.0F;
        Vec3 toLight = in == null ? new Vec3(0.3, 0.9, 0.3).normalize() : in.scale(-1);
        Matrix4f m = new Matrix4f(poseStack.last().pose());
        int cut = state.hasProperty(PrismBlock.CUT) ? state.getValue(PrismBlock.CUT) : 0;
        float fb = bob, fs = strength, fbright = bright, fturn = turn + cut * 100.0F; // (its cut, for the shader)
        Vec3 fl = toLight;
        // the light thrown out, worked out now (where each rainbow lands)
        List<float[]> verts = new ArrayList<>();
        if (in != null && Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(middle) < 64 * 64) {
            trace(level, pos, middle, in, turn, cut, now, s);
            if (cut == 1) {
                sparkle(pos, middle, in, source, sunIn ? 0.3F : 1.0F, turn, strength, tint, time, seed, s, verts);
            } else if (cut == 2) {
                ring(pos, middle, in, source, sunIn ? 0.3F : 1.0F, strength, tint, s, verts);
            } else {
                cast(pos, middle, in, source, sunIn ? 0.3F : 1.0F, turn, strength, tint, time, s, verts);
            }
        }
        Runnable draw = () -> {
            ElevatorRenderer.drawNow(Types.CRYSTAL, vc -> box(vc, m, fb, fl, fs, fbright, fturn));
            if (!verts.isEmpty() && lightShader != null) {
                ElevatorRenderer.drawNow(Types.LIGHT, vc -> {
                    for (float[] p : verts) {
                        vc.addVertex(m, p[0], p[1], p[2]).setUv(p[3], p[4]).setColor((int) p[5], (int) p[6], (int) p[7], (int) p[8]);
                    }
                });
            }
        };
        if (!LatePass.later(src -> draw.run())) {
            draw.run();
        }
    }

    /** The box round the crystal (only its faces towards the eye), each corner carrying what the shader needs. */
    private static void box(VertexConsumer vc, Matrix4f m, float bob, Vec3 toLight, float strength, float bright, float turn) {
        Vector3f centre = m.transformPosition(0.5F, CY + bob, 0.5F, new Vector3f());
        float ex = -centre.x, ey = -centre.y, ez = -centre.z;
        int r = Mth.clamp(Math.round((float) (toLight.x * 0.5 + 0.5) * 255), 0, 255), g = Mth.clamp(Math.round((float) (toLight.y * 0.5 + 0.5) * 255), 0, 255),
                b = Mth.clamp(Math.round((float) (toLight.z * 0.5 + 0.5) * 255), 0, 255), a = Mth.clamp(Math.round(strength * 255), 0, 255);
        int[][] faces = {{0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 6, 7, 5}};
        float[] towards = {-ex - HX, ex - HX, -ey - HY, ey - HY, -ez - HX, ez - HX};
        float frac = Mth.clamp(bright, 0.0F, 1.0F) * 0.9F;
        for (int f = 0; f < 6; f++) {
            if (towards[f] > 0) {
                continue;
            }
            for (int c : faces[f]) {
                float x = ((c & 1) * 2 - 1) * HX, y = (((c >> 1) & 1) * 2 - 1) * HY, z = (((c >> 2) & 1) * 2 - 1) * HX;
                vc.addVertex(m, 0.5F + x, CY + bob + y, 0.5F + z).setColor(r, g, b, a).setUv(c + frac, turn);
            }
        }
    }

    /** How far the light's turned going through (radians), how wide the colours fan out, how thick the fan is. */
    private static final float BEND = 0.6F, FAN = 0.30F, THICK = 0.035F;
    private static final int BANDS = 16;

    /** How many rays a diamond throws (its sparkles), and round a crystal ball's ring; how wide the ring opens (radians). */
    private static final int SPARKS = 28, RING = 32;
    private static final float CONE = 0.3F;

    /**
     * Where its light lands: each ray followed from the crystal to what it reaches - for its cut, the light's way and how
     * it's turned - kept in s. Traced again at most once a tick, and only when the crystal's turned, the light's moved, its
     * cut's changed or a block near it has (and once a second, to be sure).
     */
    private static void trace(Level level, BlockPos pos, Vec3 middle, Vec3 in, float turn, int cut, long now, State s) {
        boolean same = s.tracedCut == cut && s.tracedIn != null && s.tracedIn.dot(in) > 0.999999 && now - s.tracedAt < 20 && now >= s.tracedAt
                && (cut == 2 || Math.abs(s.tracedTurn - turn) < 1e-5F); // (a crystal ball's ring the same however it's turned)
        if (same && !changedNear(pos, s.rayChanges, REACH + 1) || now == s.tracedAt && s.tracedCut == cut && s.tracedIn != null) {
            s.rayChanges = changes;
            return;
        }
        Vec3[] ways = new Vec3[cut == 1 ? SPARKS : cut == 2 ? RING + 1 : BANDS + 1];
        Vec3 from;
        if (cut == 1) {
            // (a diamond: its rays every way out of it - set for this prism - going round as it turns, leaning away from the light)
            long seed = pos.asLong() * 0x9E3779B97F4A7C15L;
            float spin = turn * 3.0F;
            for (int k = 0; k < SPARKS; k++) {
                long h = seed ^ (k * 0xBF58476D1CE4E5B9L);
                h = (h ^ (h >>> 31)) * 0x94D049BB133111EBL;
                double y = ((h >>> 11) & 0xFFFF) / 65535.0 * 1.6 - 0.8, a = ((h >>> 30) & 0xFFFF) / 65535.0 * Math.PI * 2 + spin, r = Math.sqrt(1 - y * y);
                ways[k] = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r).add(in.scale(0.7)).normalize();
            }
            from = middle;
        } else if (cut == 2) {
            // (a crystal ball: straight through, and a cone of rays round that - its ring)
            Vec3 e1 = Math.abs(in.y) < 0.9 ? in.cross(new Vec3(0, 1, 0)).normalize() : in.cross(new Vec3(1, 0, 0)).normalize();
            ways[RING] = in;
            for (int k = 0; k < RING; k++) {
                ways[k] = rotate(rotate(in, e1, CONE), in, (float) (k * Math.PI * 2 / RING));
            }
            from = middle.add(in.scale(0.17));
        } else {
            Vec3 axis = axis(in, turn);
            for (int k = 0; k <= BANDS; k++) {
                ways[k] = rotate(in, axis, BEND + ((float) k / BANDS - 0.5F) * FAN);
            }
            from = middle.add(rotate(in, axis, BEND).scale(0.16));
        }
        Vec3[] ends = new Vec3[ways.length];
        Direction[] faces = new Direction[ways.length];
        for (int k = 0; k < ways.length; k++) {
            Vec3 start = from.add(ways[k].scale(cut == 1 ? 0.2 : 0.05));
            BlockHitResult hit = level.clip(new ClipContext(start, start.add(ways[k].scale(REACH)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                    CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) {
                // (its own stand in the way: on past it)
                Vec3 past = hit.getLocation().add(ways[k].scale(0.02));
                hit = level.clip(new ClipContext(past, start.add(ways[k].scale(REACH)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                        CollisionContext.empty()));
            }
            boolean landed = hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(pos);
            faces[k] = landed ? hit.getDirection() : null;
            ends[k] = landed ? hit.getLocation() : start.add(ways[k].scale(REACH));
        }
        s.way = ways;
        s.end = ends;
        s.face = faces;
        s.tracedIn = in;
        s.tracedTurn = turn;
        s.tracedCut = cut;
        s.tracedAt = now;
        s.rayChanges = changes;
    }

    /** The axis a column's light is turned round: across the light's way, going round as the crystal turns. */
    private static Vec3 axis(Vec3 in, float turn) {
        Vec3 e1 = Math.abs(in.y) < 0.9 ? in.cross(new Vec3(0, 1, 0)).normalize() : in.cross(new Vec3(1, 0, 0)).normalize();
        Vec3 e2 = in.cross(e1).normalize();
        return e1.scale(Math.cos(turn)).add(e2.scale(Math.sin(turn)));
    }

    /** The white beam in, to the crystal's near side (from a lamp or the sun - a spotlight draws its own). */
    private static void beamIn(BlockPos pos, Vec3 middle, Vec3 in, Vec3 source, float beamIn, float strength, int tint, Vec3 cam, List<float[]> out) {
        if (source == null) {
            return;
        }
        int cr = tint >> 16 & 255, cg = tint >> 8 & 255, cb = tint & 255;
        Vec3 into = middle.subtract(in.scale(0.16));
        Vec3 side = in.cross(cam.subtract(into));
        if (side.lengthSqr() > 1e-8) {
            side = side.normalize();
            float a = strength * 0.55F * beamIn;
            put(out, pos, source.subtract(side.scale(0.045)), -1, -1, cr, cg, cb, a * 0.3F);
            put(out, pos, source.add(side.scale(0.045)), -1, 1, cr, cg, cb, a * 0.3F);
            put(out, pos, into.add(side.scale(0.035)), -1, 1, cr, cg, cb, a);
            put(out, pos, into.subtract(side.scale(0.035)), -1, -1, cr, cg, cb, a);
        }
    }

    /**
     * Light through the crystal as a prism splits it: a white beam in (from a lamp or the sun - a spotlight draws its
     * own), and out the far side one fan of colours, turned from the light's way (red the least, violet the most) and
     * spreading as it goes: a sheet of colours in the air, a soft glow round each band, and a rainbow where it lands.
     * Which way it's turned goes round the light's way as the crystal turns. Each band's own way followed to where it
     * lands (trace), so the rainbow lies on whatever it reaches - the floor, a wall, round a corner, part on each.
     */
    private static void cast(BlockPos pos, Vec3 middle, Vec3 in, Vec3 source, float beamIn, float turn, float strength, int tint,
                             float time, State s, List<float[]> out) {
        Vec3 axis = axis(in, s.tracedTurn);
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int cr = tint >> 16 & 255, cg = tint >> 8 & 255, cb = tint & 255;
        float shimmer = 0.94F + 0.06F * Mth.sin(time * 0.15F);
        beamIn(pos, middle, in, source, beamIn, strength, tint, cam, out);

        Vec3 exit = middle.add(rotate(in, axis, BEND).scale(0.16));
        Vec3[] end = s.end;
        Direction[] face = s.face;
        // (the beam's width as it leaves: the colours start out together)
        float start = 0.05F;
        for (int k = 0; k < BANDS; k++) {
            float h0 = (float) k / BANDS, h1 = (float) (k + 1) / BANDS, hm = (h0 + h1) * 0.5F;
            // (the reds and violets at the very ends fade out)
            float edge = Mth.clamp(Math.min(hm, 1.0F - hm) * BANDS * 0.7F, 0.0F, 1.0F);
            float bright = strength * shimmer * edge;
            Vec3 a0 = exit.add(rotate(in, axis, BEND).cross(axis).scale((h0 - 0.5F) * start)), a1 = exit.add(rotate(in, axis, BEND).cross(axis).scale((h1 - 0.5F) * start));
            float d0 = (float) end[k].distanceTo(exit), d1 = (float) end[k + 1].distanceTo(exit);
            // the sheet of colours through the air: bright out of the crystal, fading as it goes
            float far = bright * 0.12F / (1.0F + (d0 + d1) * 0.05F);
            put(out, pos, a0, h0, 0, cr, cg, cb, bright * 0.75F);
            put(out, pos, a1, h1, 0, cr, cg, cb, bright * 0.75F);
            put(out, pos, end[k + 1], h1, 0, cr, cg, cb, far);
            put(out, pos, end[k], h0, 0, cr, cg, cb, far);
            // a soft glow round the band, facing the eye (so the fan shows from any side)
            Vec3 mid = end[k].add(end[k + 1]).scale(0.5);
            Vec3 dir = mid.subtract(exit);
            Vec3 side = dir.cross(cam.subtract(exit));
            if (side.lengthSqr() > 1e-8) {
                side = side.normalize();
                float w = (float) Math.max(end[k].distanceTo(end[k + 1]) * 0.8, 0.03) + (d0 + d1) * 0.5F * THICK;
                float glow = bright * 0.16F;
                put(out, pos, exit.subtract(side.scale(0.02)), hm, -1, cr, cg, cb, glow * 2.0F);
                put(out, pos, exit.add(side.scale(0.02)), hm, 1, cr, cg, cb, glow * 2.0F);
                put(out, pos, mid.add(side.scale(w)), hm, 1, cr, cg, cb, glow * 0.25F);
                put(out, pos, mid.subtract(side.scale(w)), hm, -1, cr, cg, cb, glow * 0.25F);
            }
            // where it lands: the band's stretch of the rainbow on what it reached (both edges on the same flat face)
            if (face[k] != null && face[k + 1] != null && face[k] == face[k + 1] && end[k].distanceTo(end[k + 1]) < 2.0) {
                Vec3 n = Vec3.atLowerCornerOf(face[k].getNormal());
                Vec3 v = axis.subtract(n.scale(axis.dot(n)));
                if (v.lengthSqr() < 1e-6) {
                    v = n.cross(end[k + 1].subtract(end[k]));
                }
                if (v.lengthSqr() > 1e-8) {
                    v = v.normalize();
                    float t0 = 0.05F + d0 * THICK, t1 = 0.05F + d1 * THICK;
                    float land = Mth.clamp(bright * 1.4F / (1.0F + (d0 + d1) * 0.04F), 0.0F, 1.0F);
                    Vec3 p0 = end[k].add(n.scale(0.012)), p1 = end[k + 1].add(n.scale(0.012));
                    put(out, pos, p0.subtract(v.scale(t0)), h0, -1, cr, cg, cb, land);
                    put(out, pos, p1.subtract(v.scale(t1)), h1, -1, cr, cg, cb, land);
                    put(out, pos, p1.add(v.scale(t1)), h1, 1, cr, cg, cb, land);
                    put(out, pos, p0.add(v.scale(t0)), h0, 1, cr, cg, cb, land);
                }
            }
        }
    }

    /**
     * A diamond's light: sparkles of colour scattered over everything round it - each a little star of its own colour
     * where its ray lands, twinkling as the diamond turns, a faint thread of colour through the air to it.
     */
    private static void sparkle(BlockPos pos, Vec3 middle, Vec3 in, Vec3 source, float beamIn, float turn, float strength, int tint,
                                float time, long seed, State s, List<float[]> out) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        beamIn(pos, middle, in, source, beamIn, strength, tint, cam, out);
        float[] c = new float[3];
        for (int k = 0; k < SPARKS; k++) {
            float hue = ((seed >>> (k % 40)) & 255) / 255.0F * 0.35F + (k * 0.618034F % 1.0F) * 0.65F;
            float tw = Mth.sin(time * 0.21F + k * 2.4F + turn * 28.0F) * 0.5F + 0.5F;
            tw = 0.25F + 0.75F * tw * tw * tw;
            Vec3 end = s.end[k];
            float d = (float) end.distanceTo(middle);
            float bright = strength * tw / (1.0F + d * 0.08F);
            spectrum(hue, tint, c);
            int r = Math.round(c[0] * 255), g = Math.round(c[1] * 255), b = Math.round(c[2] * 255);
            // (its thread through the air)
            Vec3 side = s.way[k].cross(cam.subtract(middle));
            if (side.lengthSqr() > 1e-8) {
                side = side.normalize();
                float w = 0.008F + d * 0.004F;
                put(out, pos, middle.subtract(side.scale(0.006)), hue, -1, tint >> 16 & 255, tint >> 8 & 255, tint & 255, bright * 0.22F);
                put(out, pos, middle.add(side.scale(0.006)), hue, 1, tint >> 16 & 255, tint >> 8 & 255, tint & 255, bright * 0.22F);
                put(out, pos, end.add(side.scale(w)), hue, 1, tint >> 16 & 255, tint >> 8 & 255, tint & 255, bright * 0.05F);
                put(out, pos, end.subtract(side.scale(w)), hue, -1, tint >> 16 & 255, tint >> 8 & 255, tint & 255, bright * 0.05F);
            }
            // (where it lands: a little star)
            if (s.face[k] != null) {
                spot(out, pos, end, s.face[k], 0.09F + d * 0.012F, r, g, b, Mth.clamp(bright * 2.4F, 0.0F, 1.0F));
            }
        }
    }

    /** A crystal ball's light: a bright spot straight through it, and round it a rainbow ring - red outside, violet in. */
    private static void ring(BlockPos pos, Vec3 middle, Vec3 in, Vec3 source, float beamIn, float strength, int tint, State s, List<float[]> out) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        beamIn(pos, middle, in, source, beamIn, strength, tint, cam, out);
        int cr = tint >> 16 & 255, cg = tint >> 8 & 255, cb = tint & 255;
        Vec3 exit = middle.add(in.scale(0.17));
        Vec3 centre = s.end[RING];
        float dc = (float) centre.distanceTo(exit);
        // (a faint cone of light out to the ring)
        Vec3 side = in.cross(cam.subtract(exit));
        if (side.lengthSqr() > 1e-8) {
            side = side.normalize();
            float w = dc * (float) Math.tan(CONE);
            put(out, pos, exit.subtract(side.scale(0.03)), -1, -1, cr, cg, cb, strength * 0.12F);
            put(out, pos, exit.add(side.scale(0.03)), -1, 1, cr, cg, cb, strength * 0.12F);
            put(out, pos, centre.add(side.scale(w)), -1, 1, cr, cg, cb, strength * 0.03F);
            put(out, pos, centre.subtract(side.scale(w)), -1, -1, cr, cg, cb, strength * 0.03F);
        }
        if (s.face[RING] != null) {
            spot(out, pos, centre, s.face[RING], 0.07F + dc * 0.01F, cr, cg, cb, Mth.clamp(strength * 1.1F / (1.0F + dc * 0.05F), 0.0F, 1.0F));
        }
        for (int k = 0; k < RING; k++) {
            int j = (k + 1) % RING;
            Direction f = s.face[k];
            if (f == null || f != s.face[j] || s.end[k].distanceTo(s.end[j]) > 2.0) {
                continue;
            }
            Vec3 n = Vec3.atLowerCornerOf(f.getNormal());
            float d0 = (float) s.end[k].distanceTo(exit), d1 = (float) s.end[j].distanceTo(exit);
            float land = Mth.clamp(strength * 1.2F / (1.0F + (d0 + d1) * 0.04F), 0.0F, 1.0F);
            Vec3 p0 = s.end[k].add(n.scale(0.012)), p1 = s.end[j].add(n.scale(0.012));
            Vec3 o0 = outward(p0, centre, n), o1 = outward(p1, centre, n);
            float t0 = 0.05F + d0 * 0.022F, t1 = 0.05F + d1 * 0.022F;
            put(out, pos, p0.subtract(o0.scale(t0)), 1, -1, cr, cg, cb, land);
            put(out, pos, p0.add(o0.scale(t0)), 0, 1, cr, cg, cb, land);
            put(out, pos, p1.add(o1.scale(t1)), 0, 1, cr, cg, cb, land);
            put(out, pos, p1.subtract(o1.scale(t1)), 1, -1, cr, cg, cb, land);
        }
    }

    /** Out from the ring's middle along the face it lies on (unit). */
    private static Vec3 outward(Vec3 p, Vec3 centre, Vec3 n) {
        Vec3 o = p.subtract(centre);
        o = o.subtract(n.scale(o.dot(n)));
        return o.lengthSqr() > 1e-8 ? o.normalize() : n.cross(new Vec3(0, 1, 0)).lengthSqr() > 1e-6 ? n.cross(new Vec3(0, 1, 0)).normalize() : new Vec3(1, 0, 0);
    }

    /** A little round spot of light (its colour, its size) lying on a face. */
    private static void spot(List<float[]> out, BlockPos pos, Vec3 at, Direction face, float size, int r, int g, int b, float a) {
        Vec3 n = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 u = Math.abs(n.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 v = n.cross(u);
        Vec3 c = at.add(n.scale(0.013));
        put(out, pos, c.subtract(u.scale(size)).subtract(v.scale(size)), 1.5F, -1, r, g, b, a);
        put(out, pos, c.add(u.scale(size)).subtract(v.scale(size)), 3.5F, -1, r, g, b, a);
        put(out, pos, c.add(u.scale(size)).add(v.scale(size)), 3.5F, 1, r, g, b, a);
        put(out, pos, c.subtract(u.scale(size)).add(v.scale(size)), 1.5F, 1, r, g, b, a);
    }

    /** A colour of the spectrum (0 red .. 1 violet) as prism_light.fsh makes it, leaning to a coloured light's colour (into c). */
    private static void spectrum(float h, int tint, float[] c) {
        h = Mth.clamp(h, 0.0F, 1.0F) * 0.83F;
        c[0] = Mth.clamp(Math.abs(h * 6.0F - 3.0F) - 1.0F, 0.0F, 1.0F);
        c[1] = Mth.clamp(2.0F - Math.abs(h * 6.0F - 2.0F), 0.0F, 1.0F);
        c[2] = Mth.clamp(2.0F - Math.abs(h * 6.0F - 4.0F), 0.0F, 1.0F);
        float dim = 1.0F - 0.3F * Mth.clamp((h - 0.7F) / 0.13F, 0.0F, 1.0F);
        int r = tint >> 16 & 255, g = tint >> 8 & 255, b = tint & 255;
        boolean white = r + g + b >= 3 * 251;
        for (int j = 0; j < 3; j++) {
            float t = (j == 0 ? r : j == 1 ? g : b) / 255.0F;
            c[j] = Math.min(1.0F, c[j] * dim * (white ? 1.0F : t * 1.6F));
        }
    }

    private static void put(List<float[]> out, BlockPos pos, Vec3 p, float u, float v, int r, int g, int b, float a) {
        out.add(new float[] {(float) (p.x - pos.getX()), (float) (p.y - pos.getY()), (float) (p.z - pos.getZ()), u, v, r, g, b,
                Mth.clamp(a, 0.0F, 1.0F) * 255});
    }

    /** Whether a block could give off light (its usual light, or its own way of working it out where it is). */
    private static boolean mayGlow(BlockState st) {
        return st.getLightEmission() > 0 || OWN_LIGHT.computeIfAbsent(st.getBlock(), PrismRenderer::ownLight);
    }

    private static final Map<net.minecraft.world.level.block.Block, Boolean> OWN_LIGHT = new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean ownLight(net.minecraft.world.level.block.Block block) {
        try {
            return !block.getClass().getMethod("getLightEmission", BlockState.class, net.minecraft.world.level.BlockGetter.class, BlockPos.class)
                    .getDeclaringClass().isInterface();
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true; // (can't tell: it might)
        }
    }

    /**
     * The brightest lamp in sight within 7 blocks (anything giving off light 8 or more), and how strong it is here. The
     * parts of the world round it (16-block chunk sections) with nothing in them that gives off light skipped.
     */
    private static void findLamp(Level level, BlockPos pos, Vec3 middle, State s) {
        s.lamp = null;
        s.lampStrength = 0.0F;
        int x0 = (pos.getX() - 7) >> 4, y0 = (pos.getY() - 4) >> 4, z0 = (pos.getZ() - 7) >> 4;
        boolean[] skip = new boolean[2 * 2 * 2];
        for (int i = 0; i < 8; i++) {
            int sx = x0 + (i & 1), sy = y0 + (i >> 1 & 1), sz = z0 + (i >> 2 & 1);
            net.minecraft.world.level.chunk.ChunkAccess chunk = level.getChunk(sx, sz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false);
            int index = level.getSectionIndexFromSectionY(sy);
            if (chunk == null) {
                skip[i] = true; // (not there: nothing there to see)
            } else if (index >= 0 && index < chunk.getSections().length) {
                net.minecraft.world.level.chunk.LevelChunkSection section = chunk.getSections()[index];
                skip[i] = section == null || section.hasOnlyAir() || !section.maybeHas(PrismRenderer::mayGlow);
            } else {
                skip[i] = true;
            }
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dy = -4; dy <= 5; dy++) {
            for (int dx = -7; dx <= 7; dx++) {
                for (int dz = -7; dz <= 7; dz++) {
                    p.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    if (skip[((p.getX() >> 4) - x0) | ((p.getY() >> 4) - y0) << 1 | ((p.getZ() >> 4) - z0) << 2]) {
                        continue;
                    }
                    BlockState st = level.getBlockState(p);
                    int glow = st.isAir() ? 0 : st.getLightEmission(level, p);
                    if (glow < 8) {
                        continue;
                    }
                    Vec3 lamp = Vec3.atCenterOf(p);
                    float dist = (float) lamp.distanceTo(middle);
                    float strength = glow / 15.0F * Mth.clamp(1.15F - dist / 8.0F, 0.0F, 1.0F) * 0.9F;
                    if (strength <= s.lampStrength) {
                        continue;
                    }
                    // (in sight: nothing solid between them)
                    BlockHitResult hit = level.clip(new ClipContext(middle, lamp, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
                    if (hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(p) && !hit.getBlockPos().equals(pos)) {
                        continue;
                    }
                    s.lamp = lamp;
                    s.lampStrength = strength;
                }
            }
        }
    }

    /** Where the sun is (a unit vector, towards it). */
    private static Vec3 sunDirection(Level level, float partialTick) {
        float a = level.getSunAngle(partialTick);
        return new Vec3(-Math.sin(a), Math.cos(a), 0).normalize();
    }

    /** Whether the sun's on the prism: day, up, and nothing that stops light between them (glass doesn't). */
    private static boolean sunlit(Level level, BlockPos pos, float partialTick) {
        if (!level.dimensionType().hasSkyLight() || level.isRaining() && level.getRainLevel(partialTick) > 0.6F) {
            return false;
        }
        Vec3 sun = sunDirection(level, partialTick);
        if (sun.y < 0.08) {
            return false;
        }
        Vec3 from = Vec3.atCenterOf(pos).add(0, 0.05, 0);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        BlockPos last = pos;
        for (float d = 0.6F; d < 48.0F; d += 0.4F) {
            Vec3 p = from.add(sun.scale(d));
            at.set(p.x, p.y, p.z);
            if (at.equals(last)) {
                continue;
            }
            last = at.immutable();
            if (!level.isLoaded(at) || at.getY() >= level.getMaxBuildHeight()) {
                return true;
            }
            BlockState st = level.getBlockState(at);
            if (!st.isAir() && st.getLightBlock(level, at) >= 15) {
                return false;
            }
        }
        return true;
    }

    /** v turned by angle (radians) round the unit axis k. */
    private static Vec3 rotate(Vec3 v, Vec3 k, float angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return v.scale(c).add(k.cross(v).scale(s)).add(k.scale(k.dot(v) * (1 - c)));
    }

    /** (The light round a block, packed as the light map wants it.) */
    private static final class LevelRendererLight {
        static int at(Level level, BlockPos pos) {
            return net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos);
        }
    }

    @Override
    public AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(REACH);
    }

    @Override
    public boolean shouldRenderOffScreen(SimpleRenderedBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
