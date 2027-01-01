package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SpotlightBlockEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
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

/**
 * The spotlight: its lamp turning smoothly to the nearest player in reach (a slow sweep with nobody near) - or, aimed,
 * the way it was aimed (while being aimed, where the player's looking: SpotlightAim) - a soft cone
 * of light to where it lands and a pool of light there - brighter in a fog machine's fog, pulsing a little with music.
 */
public class SpotlightRenderer implements BlockEntityRenderer<SpotlightBlockEntity> {
    static ShaderInstance shader;
    private static final double REACH = 24.0;
    private static final BlockState HOUSING = Blocks.BLACK_CONCRETE.defaultBlockState(), LENS = Blocks.SEA_LANTERN.defaultBlockState();
    /** A beam light's: a white body, a light grey rim, a plain white lens. */
    private static final BlockState SMALL_BODY = Blocks.WHITE_CONCRETE.defaultBlockState(), SMALL_RIM = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(),
            SMALL_LENS = Blocks.WHITE_CONCRETE.defaultBlockState();

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void registerSpotlightShader(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "spotlight_beam"), DefaultVertexFormat.POSITION_TEX_COLOR, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType CONE = create("skyblocks_spotlight", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1024,
                false, true, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY) // (adding light - see spotlight_beam.fsh)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public SpotlightRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SpotlightBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls - all of it, light and all: nothing to see)
        if (!(be.getLevel() instanceof ClientLevel level)) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        net.minecraft.core.Direction mount = be.getBlockState().hasProperty(com.example.skyblocks.SpotlightBlock.FACING)
                ? be.getBlockState().getValue(com.example.skyblocks.SpotlightBlock.FACING) : net.minecraft.core.Direction.UP;
        // (the lamp's pivot: 3 pixels out from the middle, the way its stand points - a beam light's, 4.5 pixels out from what it's on)
        boolean small = be.getBlockState().getBlock() instanceof com.example.skyblocks.BeamLightBlock;
        float reach = small ? -3.5F / 16 : 3.0F / 16;
        float ox = 0.5F + mount.getStepX() * reach, oy = 0.5F + mount.getStepY() * reach, oz = 0.5F + mount.getStepZ() * reach;
        Vec3 lamp = new Vec3(pos.getX() + ox, pos.getY() + oy, pos.getZ() + oz);
        float t = (level.getGameTime() + partialTick) / 20.0F;
        float wantYaw, wantPitch, speed = 1.0F;
        if (SpotlightAim.aimingAt(pos)) {
            float[] way = SpotlightAim.towards(lamp, SpotlightAim.target(partialTick));
            wantYaw = way[0];
            wantPitch = way[1];
            speed = 3.0F; // (keeping up with where you look)
        } else if (be.aimed()) {
            wantYaw = be.aimYaw();
            wantPitch = be.aimPitch();
        } else if (small) {
            // (a beam light never aimed: straight out from what it's on, or level)
            wantYaw = mount.getAxis().isHorizontal() ? (float) Mth.atan2(mount.getStepX(), mount.getStepZ()) : 0.0F;
            wantPitch = mount == net.minecraft.core.Direction.UP ? 0.0F : mount == net.minecraft.core.Direction.DOWN ? -0.6F : 0.0F;
        } else {
            // what it follows: the nearest player in reach - else a slow sweep
            Player target = null;
            double best = REACH * REACH;
            for (Player p : level.players()) {
                double d = p.distanceToSqr(lamp);
                if (d < best && !p.isSpectator()) {
                    best = d;
                    target = p;
                }
            }
            if (target != null) {
                Vec3 at = target.getPosition(partialTick).add(0, 0.9, 0).subtract(lamp);
                wantYaw = (float) Mth.atan2(at.x, at.z);
                wantPitch = (float) Mth.atan2(at.y, Math.sqrt(at.x * at.x + at.z * at.z));
            } else if (music() > 0.05F) {
                // nobody near but music playing: swaying side to side in time with it, nodding a little - next spotlights
                // along swaying the other way, as a pair
                long tick = System.nanoTime();
                float swayDt = be.swayedAt == 0 ? 0.0F : Math.min(0.2F, (tick - be.swayedAt) / 1.0e9F);
                be.swayedAt = tick;
                be.swayPhase += swayDt * (2.2F + 4.0F * bass());
                float side = ((pos.getX() + pos.getZ()) & 1) == 0 ? 1.0F : -1.0F;
                float base = mount.getAxis().isHorizontal() ? (float) Mth.atan2(-mount.getStepX(), -mount.getStepZ()) : (Math.floorMod(pos.hashCode(), 628) / 100.0F);
                wantYaw = base + side * 0.6F * Mth.sin(be.swayPhase);
                wantPitch = (mount == net.minecraft.core.Direction.UP ? 0.45F : mount == net.minecraft.core.Direction.DOWN ? -0.9F : -0.35F)
                        + 0.12F * Mth.sin(be.swayPhase * 2.0F);
                speed = 2.0F;
            } else {
                wantYaw = t * 0.4F;
                wantPitch = mount == net.minecraft.core.Direction.UP ? 0.5F : mount == net.minecraft.core.Direction.DOWN ? -0.9F : -0.35F;
            }
        }
        // (turning smoothly, at most so fast)
        long now = System.nanoTime();
        float dt = be.turnedAt == 0 ? 1.0F : Math.min(0.2F, (now - be.turnedAt) / 1.0e9F);
        be.turnedAt = now;
        float dy = Mth.wrapDegrees((wantYaw - be.yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
        be.yaw += Mth.clamp(dy, -3.0F * speed * dt, 3.0F * speed * dt);
        be.pitch += Mth.clamp(wantPitch - be.pitch, -2.0F * speed * dt, 2.0F * speed * dt);

        // the lamp's housing, turned that way (on the stand of its model)
        poseStack.pushPose();
        poseStack.translate(ox, oy, oz);
        poseStack.mulPose(Axis.YP.rotation(be.yaw));
        poseStack.mulPose(Axis.XP.rotation(-be.pitch));
        poseStack.translate(-0.5F, -11.0F / 16, -0.5F);
        if (small) {
            // a small white torch-like lamp: its body, a rim round its front, the lens
            BlockSkin.box(SMALL_BODY, level, pos, poseStack, buffers, light, overlay, 7.0F, 10.0F, 6.0F, 9.0F, 12.0F, 10.6F);
            BlockSkin.box(SMALL_RIM, level, pos, poseStack, buffers, light, overlay, 6.6F, 9.6F, 10.6F, 9.4F, 12.4F, 11.4F);
            BlockSkin.box(be.on() ? SMALL_LENS : SMALL_RIM, level, pos, poseStack, buffers, be.on() ? LightTexture.FULL_BRIGHT : light, overlay,
                    7.2F, 10.2F, 11.3F, 8.8F, 11.8F, 11.55F);
        } else {
            BlockSkin.box(HOUSING, level, pos, poseStack, buffers, light, overlay, 5.5F, 8.5F, 5.0F, 10.5F, 13.5F, 11.5F);
            BlockSkin.box(HOUSING, level, pos, poseStack, buffers, light, overlay, 5.0F, 8.0F, 11.5F, 11.0F, 14.0F, 12.5F);
            BlockSkin.box(be.on() ? LENS : HOUSING, level, pos, poseStack, buffers, be.on() ? LightTexture.FULL_BRIGHT : light, overlay,
                    6.0F, 9.0F, 12.4F, 10.0F, 13.0F, 12.8F);
        }
        poseStack.popPose();
        if (!be.on()) {
            return;
        }

        // the cone and the pool of light, after Shadered's sky blocks and models (as the lasers)
        Vec3 dir = new Vec3(Math.sin(be.yaw) * Math.cos(be.pitch), Math.sin(be.pitch), Math.cos(be.yaw) * Math.cos(be.pitch));
        Vec3 from = lamp.add(dir.scale(small ? 0.3 : 0.8));
        BlockHitResult hit = level.clip(new ClipContext(from, from.add(dir.scale(REACH)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
        Vec3 to = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : from.add(dir.scale(REACH));
        if (hit.getType() == HitResult.Type.BLOCK && level.getBlockState(hit.getBlockPos()).getBlock() instanceof com.example.skyblocks.PrismBlock) {
            PrismRenderer.shone(hit.getBlockPos(), dir, be.colour(), level.getGameTime()); // (a prism in the beam: it makes a rainbow of it)
        }
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        int c = be.colour();
        boolean fog = com.example.skyblocks.FogMachineBlockEntity.fogNear(pos, 24.0);
        MusicReactor.tick();
        float strength = small ? (fog ? 0.9F : 0.5F) : (fog ? 0.75F : 0.28F) * (0.85F + MusicReactor.bass() * 0.3F);
        if (be.strobe()) {
            strength *= strobe(be, level);
            if (strength < 0.01F) return;
        }
        float len = (float) to.distanceTo(from);
        // (a beam light's: thin, hardly spreading)
        float widen = be.width() == 0 ? 0.5F : be.width() == 2 ? 1.7F : 1.0F; // (its beam: narrow, as ever, wide)
        float endR = small ? 0.05F + len * 0.012F : 0.25F + len * 0.09F * widen;
        List<float[]> verts = new ArrayList<>();
        ribbon(verts, pos, from, to, cam, small ? 0.03F : 0.12F, endR, c, strength);
        if (hit.getType() == HitResult.Type.BLOCK) {
            spot(verts, pos, to.add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.02)), hit.getDirection(), endR, c, Math.min(1.0F, strength * 1.6F),
                    small ? 0 : be.pattern(), t * 0.35F);
        }
        Matrix4f m = new Matrix4f(poseStack.last().pose());
        java.util.function.Consumer<MultiBufferSource.BufferSource> draw = source -> {
            VertexConsumer out = source.getBuffer(Types.CONE);
            for (float[] p : verts) {
                out.addVertex(m, p[0], p[1], p[2]).setUv(p[3], p[4]).setColor((int) p[5], (int) p[6], (int) p[7], (int) p[8]);
            }
            source.endBatch(Types.CONE);
        };
        if (shader != null && !LatePass.later(draw)) {
            draw.accept(DrawNow.now(buffers));
        }
    }

    // ---- strobe and sway: the music ----

    /** (The render test: the music as if heard, 0 .. 1 - below 0, as heard; and a beat's flash at this game time.) */
    static float testMusic = -1.0F;
    static long testFlashAt = -1;
    private static float lastBass;
    private static long beatAt = Long.MIN_VALUE, listenedAt = Long.MIN_VALUE;

    static float music() {
        return testMusic >= 0.0F ? testMusic : MusicReactor.music();
    }

    static float bass() {
        return testMusic >= 0.0F ? testMusic : MusicReactor.bass();
    }

    /** How bright a strobing light is now: a flash on each hard beat (the bass leaping up), dim between; no music, steady. */
    private static float strobe(SpotlightBlockEntity be, ClientLevel level) {
        long now = System.nanoTime();
        if (now - listenedAt > 10_000_000L) { // (the beat looked for at most every hundredth of a second, for every spotlight)
            listenedAt = now;
            float b = bass();
            if (b > 0.7F && lastBass <= 0.5F || testFlashAt >= 0 && level.getGameTime() == testFlashAt) beatAt = now;
            lastBass = b;
        }
        if (music() <= 0.05F && !(testFlashAt >= 0)) {
            return 1.0F; // (no music: its beam shining steadily, no flashing)
        }
        float since = (now - beatAt) / 1.0e9F;
        return 0.08F + 2.4F * (float) Math.exp(-since / 0.07F);
    }

    /** Where a spotlight's lamp turns about (3 pixels out from the block's middle, the way its stand points). */
    public static Vec3 pivot(SpotlightBlockEntity be) {
        net.minecraft.core.Direction mount = be.getBlockState().hasProperty(com.example.skyblocks.SpotlightBlock.FACING)
                ? be.getBlockState().getValue(com.example.skyblocks.SpotlightBlock.FACING) : net.minecraft.core.Direction.UP;
        BlockPos pos = be.getBlockPos();
        double out = be.getBlockState().getBlock() instanceof com.example.skyblocks.BeamLightBlock ? -3.5 / 16 : 3.0 / 16;
        return new Vec3(pos.getX() + 0.5 + mount.getStepX() * out, pos.getY() + 0.5 + mount.getStepY() * out, pos.getZ() + 0.5 + mount.getStepZ() * out);
    }

    /** A strip from a to b facing the camera, widening from r0 to r1. */
    private static void ribbon(List<float[]> out, BlockPos pos, Vec3 a, Vec3 b, Vec3 cam, float r0, float r1, int c, float strength) {
        Vec3 d = b.subtract(a);
        Vec3 sa = d.cross(cam.subtract(a)).normalize(), sb = d.cross(cam.subtract(b)).normalize();
        put(out, pos, a.subtract(sa.scale(r0)), 0, -1, c, strength);
        put(out, pos, a.add(sa.scale(r0)), 0, 1, c, strength);
        put(out, pos, b.add(sb.scale(r1)), 1, 1, c, strength);
        put(out, pos, b.subtract(sb.scale(r1)), 1, -1, c, strength);
    }

    /**
     * The pool of light, flat on the face it lands on; with a pattern (u + 10 for each: see spotlight_beam.fsh), turning
     * slowly ({@code turn} radians).
     */
    private static void spot(List<float[]> out, BlockPos pos, Vec3 p, net.minecraft.core.Direction face, float r, int c, float strength, int pattern,
                             float turn) {
        Vec3 n = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 u = Math.abs(n.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 v = n.cross(u).normalize();
        u = v.cross(n).normalize();
        if (pattern != 0) { // (the pattern turning)
            Vec3 u2 = u.scale(Math.cos(turn)).add(v.scale(Math.sin(turn))), v2 = v.scale(Math.cos(turn)).subtract(u.scale(Math.sin(turn)));
            u = u2;
            v = v2;
        }
        float k = pattern * 10.0F;
        put(out, pos, p.subtract(u.scale(r)).subtract(v.scale(r)), 2 + k, -1, c, strength);
        put(out, pos, p.add(u.scale(r)).subtract(v.scale(r)), 4 + k, -1, c, strength);
        put(out, pos, p.add(u.scale(r)).add(v.scale(r)), 4 + k, 1, c, strength);
        put(out, pos, p.subtract(u.scale(r)).add(v.scale(r)), 2 + k, 1, c, strength);
    }

    private static void put(List<float[]> out, BlockPos pos, Vec3 p, float u, float v, int c, float strength) {
        out.add(new float[] {(float) (p.x - pos.getX()), (float) (p.y - pos.getY()), (float) (p.z - pos.getZ()), u, v,
                (c >> 16) & 255, (c >> 8) & 255, c & 255, Mth.clamp(strength, 0.0F, 1.0F) * 255});
    }

    @Override
    public boolean shouldRenderOffScreen(SpotlightBlockEntity be) {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(SpotlightBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(REACH);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
