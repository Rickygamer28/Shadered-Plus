package com.example.skyblocks.client;

import com.example.skyblocks.AuroraCurtainBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/**
 * The Aurora Curtain's light (shaders/core/aurora_curtain): a sheet hanging from the rail down to the floor (or 8
 * blocks), folded in slow waves - the waves worked out from the world's position along it, so curtains side by side
 * hang as one - its upper colour at the top fading into its lower colour at the bottom.
 */
public class AuroraCurtainRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    private static final float TOP = 14.0F / 16.0F;
    private static final int ACROSS = 8, MAX = 8;

    public AuroraCurtainRenderer(BlockEntityRendererProvider.Context context) {}

    /** How far each hangs, and when that was last looked at (once a second is plenty) - by block. */
    private static final java.util.Map<Long, long[]> LENGTHS = new java.util.HashMap<>();

    /** How far it hangs (kept a second). */
    private static int length(Level level, BlockPos pos) {
        long now = level.getGameTime();
        long[] c = LENGTHS.get(pos.asLong());
        if (c != null && now >= c[1] && now - c[1] < 20) {
            return (int) c[0];
        }
        int n = measure(level, pos);
        if (LENGTHS.size() > 1024) LENGTHS.clear();
        LENGTHS.put(pos.asLong(), new long[] {n, now});
        return n;
    }

    /** How far it hangs: down to the first block in the way (at most MAX). */
    private static int measure(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos p = pos.mutable();
        for (int i = 1; i <= MAX; i++) {
            p.setY(pos.getY() - i);
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !s.getCollisionShape(level, p).isEmpty()) {
                return i;
            }
        }
        return MAX;
    }

    private static float wave(float along, float down, float t) {
        float deep = 0.35F + 0.65F * Math.min(down / 3.0F, 1.0F);
        return (0.16F * Mth.sin(along * 1.3F + t * 0.035F) + 0.06F * Mth.sin(along * 3.1F - t * 0.06F + down * 0.7F)) * deep * (1.0F + 0.5F * beatShown);
    }

    /** Its sway's speed (AuroraCurtainBlock.SPEED): slowly, as ever, briskly. */
    private static final float[] SPEEDS = {0.5F, 1.0F, 1.9F};
    /** The music near, eased (MusicReactor, a television's): its folds sway wider and it glows brighter. */
    private static float beatShown;
    private static long beatAt;
    /** (The render test: the music, 0 .. 1, or -1.) */
    public static float testBeat = -1.0F;

    private static void beat(Level level) {
        long at = System.nanoTime();
        if (at - beatAt < 8_000_000L) { // (once a frame or so, for all of them)
            return;
        }
        float now;
        if (testBeat >= 0.0F) {
            now = testBeat;
        } else {
            MusicReactor.tick();
            now = Math.min(MusicReactor.bass() * 1.4F, 1.0F);
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.gameRenderer != null) {
                now = Math.max(now, Math.max(0.0F, com.example.skyblocks.client.tv.TvPlayers.beatNear(mc.gameRenderer.getMainCamera().getPosition(), 24)));
            }
        }
        float dt = beatAt == 0L ? 1.0F : Math.min((at - beatAt) / 1.0e9F, 0.25F);
        beatAt = at;
        beatShown += (Math.min(now, 1.0F) - beatShown) * Math.min(1.0F, dt * (now > beatShown ? 12.0F : 3.0F));
        if (FxShaders.aurora != null) {
            FxShaders.aurora.safeGetUniform("AuroraBeat").set(beatShown);
        }
    }

    /** How much of it shows now (AuroraCurtainBlock.NIGHT: by day, faded out where daylight reaches it). */
    private static float shown(Level level, BlockPos pos, BlockState state, float partialTick) {
        if (!state.getValue(AuroraCurtainBlock.NIGHT)) {
            return 1.0F;
        }
        float dark = level instanceof net.minecraft.client.multiplayer.ClientLevel cl ? cl.getSkyDarken(partialTick) : 1.0F;
        float day = Mth.clamp((dark - 0.35F) / 0.45F, 0.0F, 1.0F);
        float sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos) / 15.0F;
        return 1.0F - day * sky;
    }

    /** A sparkle drifting off its lower edge (from AuroraCurtainBlock.animateTick). */
    public static void sparkle(Level level, BlockPos pos, BlockState state, net.minecraft.util.RandomSource random) {
        if (!state.hasProperty(AuroraCurtainBlock.AXIS) || shown(level, pos, state, 1.0F) < 0.3F) {
            return;
        }
        float hang = length(level, pos) - 1 + TOP;
        boolean alongX = state.getValue(AuroraCurtainBlock.AXIS) == Direction.Axis.X;
        float s = random.nextFloat();
        float along = (alongX ? pos.getX() : pos.getZ()) + s;
        float t = (level.getGameTime() % 240000L) * SPEEDS[state.getValue(AuroraCurtainBlock.SPEED)];
        float off = wave(along, hang, t);
        double x = pos.getX() + (alongX ? s : 0.5F + off), z = pos.getZ() + (alongX ? 0.5F + off : s), y = pos.getY() + TOP - hang + 0.1;
        int c = state.getValue(AuroraCurtainBlock.BOTTOM).getFireworkColor();
        if (state.hasProperty(AuroraCurtainBlock.RAINBOW) && state.getValue(AuroraCurtainBlock.RAINBOW)) { // (its colour just there)
            float hue = along * 0.06F - hang * 0.045F + t * 0.0006F;
            c = Mth.hsvToRgb(hue - Mth.floor(hue), 0.75F, 1.0F);
        }
        level.addParticle(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f((c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F,
                (c & 255) / 255.0F), 0.55F), x, y, z, 0.0, 0.02, 0.0);
    }

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || FxShaders.aurora == null || !state.hasProperty(AuroraCurtainBlock.AXIS)) {
            return;
        }
        beat(level);
        float t = ((level.getGameTime() % 240000L) + partialTick) * (state.hasProperty(AuroraCurtainBlock.SPEED) ? SPEEDS[state.getValue(AuroraCurtainBlock.SPEED)] : 1.0F);
        float shown = shown(level, be.getBlockPos(), state, partialTick);
        if (shown <= 0.01F) {
            return;
        }
        boolean alongX = state.getValue(AuroraCurtainBlock.AXIS) == Direction.Axis.X;
        float hang = length(level, be.getBlockPos()) - 1 + TOP;
        BlockPos at = be.getBlockPos(); // (behind walls: not drawn - a box round it as far down as it hangs)
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(at.getX() - 0.4, at.getY() + TOP - hang - 0.1, at.getZ() - 0.4, at.getX() + 1.4, at.getY() + 1, at.getZ() + 1.4))) {
            return;
        }
        int bottom = dim(state.getValue(AuroraCurtainBlock.BOTTOM).getFireworkColor(), shown), top = dim(state.getValue(AuroraCurtainBlock.TOP).getFireworkColor(), shown);
        int a = Mth.clamp(Math.round(hang / 16.0F * 255.0F), 1, 255);
        int rows = Math.max(2, Math.round(hang * 2));
        float base = alongX ? be.getBlockPos().getX() : be.getBlockPos().getZ();
        // (shimmering through every colour instead: by how far along and down, slowly turning - neighbours as one)
        boolean rainbow = state.hasProperty(AuroraCurtainBlock.RAINBOW) && state.getValue(AuroraCurtainBlock.RAINBOW);
        rainbowShown = rainbow ? shown : -1.0F;
        Matrix4f m = ps.last().pose();
        VertexConsumer vc = buffers.getBuffer(com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse() ? FxShaders.Types.AURORA_PACK : FxShaders.Types.AURORA);
        for (int i = 0; i < ACROSS; i++) {
            float s0 = i / (float) ACROSS, s1 = (i + 1) / (float) ACROSS;
            for (int j = 0; j < rows; j++) {
                float d0 = hang * j / rows, d1 = hang * (j + 1) / rows;
                vertex(vc, m, alongX, s0, d0, base, t, hang, top, bottom, a);
                vertex(vc, m, alongX, s1, d0, base, t, hang, top, bottom, a);
                vertex(vc, m, alongX, s1, d1, base, t, hang, top, bottom, a);
                vertex(vc, m, alongX, s0, d1, base, t, hang, top, bottom, a);
            }
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, boolean alongX, float s, float down, float base, float t, float hang, int top, int bottom, int a) {
        float along = base + s;
        float off = wave(along, down, t);
        float y = TOP - down;
        float k = down / hang;
        if (rainbowShown >= 0.0F) {
            float hue = along * 0.06F - down * 0.045F + t * 0.0006F;
            int c = dim(Mth.hsvToRgb(hue - Mth.floor(hue), 0.75F, 1.0F), rainbowShown);
            top = c;
            bottom = c;
        }
        int r = Math.round(Mth.lerp(k, top >> 16 & 255, bottom >> 16 & 255)), g = Math.round(Mth.lerp(k, top >> 8 & 255, bottom >> 8 & 255)),
                b = Math.round(Mth.lerp(k, top & 255, bottom & 255));
        float x = alongX ? s : 0.5F + off, z = alongX ? 0.5F + off : s;
        vc.addVertex(m, x, y, z).setUv(along, down).setColor(r, g, b, a);
    }

    /** Drawing a rainbow curtain: how much it's shown (its colour per vertex), else -1. */
    private static float rainbowShown = -1.0F;

    /** A colour, dimmer (it's drawn adding light: dimmer is fainter). */
    private static int dim(int rgb, float k) {
        if (k >= 1.0F) return rgb;
        return Math.round((rgb >> 16 & 255) * k) << 16 | Math.round((rgb >> 8 & 255) * k) << 8 | Math.round((rgb & 255) * k);
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.4, 0.0, 0.4).expandTowards(0, -MAX, 0);
    }
}
