package com.example.skyblocks.client;

import net.minecraft.util.Mth;

import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.StageBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A stage: bulbs along its outer edges, chasing round (faster and brighter with the music); when a song starts, smoke
 * billows off its edges for a moment.
 */
public class StageRenderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
    private static final BlockState WARM = Blocks.YELLOW_CONCRETE.defaultBlockState(), WHITE = Blocks.WHITE_CONCRETE.defaultBlockState(),
            OFF = Blocks.GRAY_CONCRETE.defaultBlockState();
    private static float lastMusic;
    private static long smokeUntil, checkedAt = -1, blastAt = -100;
    private static float lastBass;
    /** (The render test: the bass as if heard; -1 as heard.) */
    public static float testBass = -1;
    private static final BlockState[] DYED = new BlockState[16];
    /** The curtains: how far open (0 closed .. 1), opening while music plays and closing when it stops; when that was worked out. */
    private static float curtainOpen;
    private static long openedAt = System.nanoTime();
    /** (The render test: the curtains held this far open; -1 as the music has them.) */
    public static float testCurtain = -1;
    /** A song ended (this game time): confetti cannons off the stage's front corners; how long music had been playing, quiet. */
    private static long endedAt = -100, playingFor, quietFor;
    /** (The render test: fire the confetti cannons at this game time.) */
    public static long testConfettiAt = -1;
    private static final net.minecraft.resources.ResourceLocation CURTAIN = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
            com.example.skyblocks.SkyBlocksMod.MOD_ID, "textures/block/stage_curtain.png"),
            VALANCE = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "textures/block/stage_valance.png");
    /** How high the curtains hang from (blocks over the stage's top), how far in from its front edge. */
    private static final float CURTAIN_H = 3.0F, CURTAIN_IN = 0.1F;
    /** Each stage block's place along its front edge (left, right: how many more stage blocks there), looked at each second. */
    private static final java.util.Map<SimpleRenderedBlockEntity, long[]> EDGES = new java.util.WeakHashMap<>();

    static {
        for (net.minecraft.world.item.DyeColor c : net.minecraft.world.item.DyeColor.values()) {
            DYED[c.getId()] = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                    net.minecraft.resources.ResourceLocation.withDefaultNamespace(c.getName() + "_concrete")).defaultBlockState();
        }
    }

    public StageRenderer(BlockEntityRendererProvider.Context context) {}

    /** (once a tick, for every stage: has a song just started?) */
    private static void listen(ClientLevel level) {
        long now = level.getGameTime();
        if (now == checkedAt) return;
        checkedAt = now;
        MusicReactor.tick();
        float music = MusicReactor.music();
        if (lastMusic < 0.05F && music > 0.15F) {
            smokeUntil = now + 40;
        }
        lastMusic = music;
        // (a song's end: after some music, a second of quiet - confetti)
        if (music > 0.15F) {
            playingFor++;
            quietFor = 0;
        } else if (music < 0.04F) {
            quietFor++;
            if (quietFor == 20 && playingFor > 100) {
                endedAt = now;
            }
            if (quietFor >= 20) playingFor = 0;
        }
        if (testConfettiAt >= 0 && now == testConfettiAt) endedAt = now;
        // (a hard beat: the bass jumping up past three quarters - at most every half second)
        float bass = testBass >= 0 ? testBass : MusicReactor.bass();
        if (bass > 0.75F && lastBass <= 0.5F && now - blastAt > 10) {
            blastAt = now;
        }
        lastBass = bass;
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.1);
        return curtainFront(be.getBlockState()) == null ? box : box.expandTowards(0.0, CURTAIN_H + 0.5, 0.0); // (its curtains up over it)
    }

    @org.jetbrains.annotations.Nullable
    private static Direction curtainFront(BlockState s) {
        int c = s.hasProperty(StageBlock.CURTAIN) ? s.getValue(StageBlock.CURTAIN) : 0;
        return c == 0 ? null : Direction.from2DDataValue(c - 1);
    }

    @Override
    public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getLevel() instanceof ClientLevel level)) {
            return;
        }
        listen(level);
        easeCurtains();
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls - all of it, light and all: nothing to see)
        BlockPos pos = be.getBlockPos();
        BlockState stage = be.getBlockState();
        Direction front = curtainFront(stage);
        if (front != null && !(level.getBlockState(pos.relative(front)).getBlock() instanceof StageBlock)) {
            curtain(be, level, pos, front, poseStack, buffers);
        }
        confetti(be, level, pos, front);
        int dyed = stage.hasProperty(StageBlock.BULBS) ? stage.getValue(StageBlock.BULBS) : 16;
        BlockState warm = dyed >= 16 ? WARM : DYED[dyed]; // (dyed: that colour and white, by turns)
        boolean pyro = stage.hasProperty(StageBlock.PYRO) && stage.getValue(StageBlock.PYRO);
        float t = (level.getGameTime() + partialTick) / 20.0F;
        float beat = MusicReactor.bass();
        float speed = 4.0F + MusicReactor.music() * 10.0F;
        int index = (pos.getX() + pos.getZ()) * 4; // (bulb numbering running on round the stage)
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(pos.relative(d)).getBlock() instanceof StageBlock) {
                continue; // (an inside edge: no bulbs)
            }
            for (int i = 0; i < 4; i++) {
                // (on the side's face, standing out from it a little, halfway up)
                float along = 2.0F + i * 4.0F, out = 0.7F;
                float x, z;
                switch (d) {
                    case NORTH -> { x = along; z = -out / 2; }
                    case SOUTH -> { x = 16 - along; z = 16 + out / 2; }
                    case WEST -> { x = -out / 2; z = 16 - along; }
                    default -> { x = 16 + out / 2; z = along; }
                }
                boolean on = ((int) (t * speed) + index + i) % 3 != 0 || beat > 0.6F;
                BlockState bulb = on ? ((index + i) % 2 == 0 ? warm : WHITE) : OFF;
                float r = 0.7F;
                BlockSkin.box(bulb, level, pos, poseStack, buffers, on ? LightTexture.FULL_BRIGHT : light, overlay,
                        x - (d.getAxis() == Direction.Axis.X ? out / 2 : r), 3.3F, z - (d.getAxis() == Direction.Axis.Z ? out / 2 : r),
                        x + (d.getAxis() == Direction.Axis.X ? out / 2 : r), 4.7F, z + (d.getAxis() == Direction.Axis.Z ? out / 2 : r));
            }
        }
        // pyro: on the hardest beats, sparks shooting up off its outer edges (and a whoosh now and then)
        if (pyro && level.getGameTime() == blastAt && be.clientBlast != blastAt && !Minecraft.getInstance().isPaused()) {
            be.clientBlast = blastAt;
            boolean any = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(pos.relative(d)).getBlock() instanceof StageBlock || level.random.nextInt(2) != 0) continue;
                any = true;
                double px = pos.getX() + 0.5 + d.getStepX() * 0.55 + (level.random.nextDouble() - 0.5) * (d.getStepX() == 0 ? 0.8 : 0.05);
                double pz = pos.getZ() + 0.5 + d.getStepZ() * 0.55 + (level.random.nextDouble() - 0.5) * (d.getStepZ() == 0 ? 0.8 : 0.05);
                for (int k = 0; k < 7; k++) {
                    level.addParticle(ParticleTypes.FIREWORK, px, pos.getY() + 0.5, pz, (level.random.nextDouble() - 0.5) * 0.06,
                            0.32 + level.random.nextDouble() * 0.22, (level.random.nextDouble() - 0.5) * 0.06);
                }
                level.addParticle(ParticleTypes.FLAME, px, pos.getY() + 0.55, pz, 0.0, 0.12, 0.0);
            }
            if (any && Math.floorMod(pos.getX() + pos.getZ(), 4) == 0) {
                level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_LAUNCH,
                        net.minecraft.sounds.SoundSource.BLOCKS, 0.35F, 1.3F + level.random.nextFloat() * 0.3F, false);
            }
        }
        // the smoke when a song starts: off the stage's outer edges
        smoke(be, level, pos);
    }

    private static void smoke(SimpleRenderedBlockEntity be, ClientLevel level, BlockPos pos) {
        long now = level.getGameTime();
        if (now < smokeUntil && now != be.clientTick && !Minecraft.getInstance().isPaused()) {
            be.clientTick = now;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(pos.relative(d)).getBlock() instanceof StageBlock || level.random.nextInt(3) != 0) continue;
                double px = pos.getX() + 0.5 + d.getStepX() * 0.55 + (level.random.nextDouble() - 0.5) * (d.getStepX() == 0 ? 0.9 : 0.1);
                double pz = pos.getZ() + 0.5 + d.getStepZ() * 0.55 + (level.random.nextDouble() - 0.5) * (d.getStepZ() == 0 ? 0.9 : 0.1);
                level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, px, pos.getY() + 0.5, pz, d.getStepX() * 0.03, 0.01, d.getStepZ() * 0.03);
                level.addParticle(ParticleTypes.CLOUD, px, pos.getY() + 0.4, pz, d.getStepX() * 0.06, 0.0, d.getStepZ() * 0.06);
            }
        }
    }

    // ---- curtains: along the stage's front, open while music plays, drawn closed when it stops ----

    private static void easeCurtains() {
        long now = System.nanoTime();
        float dt = Math.min(0.25F, (now - openedAt) / 1.0e9F);
        if (dt <= 0.0F) return;
        openedAt = now;
        float target = MusicReactor.music() > 0.05F ? 1.0F : 0.0F;
        float step = dt / 2.2F; // (about two seconds to open or close)
        curtainOpen = curtainOpen < target ? Math.min(target, curtainOpen + step) : Math.max(target, curtainOpen - step);
    }

    /** This block's place along the stage's front edge: how many stage blocks to its left, to its right (looked at each second). */
    private static long[] edge(SimpleRenderedBlockEntity be, ClientLevel level, BlockPos pos, Direction front) {
        long now = level.getGameTime();
        long[] e = EDGES.get(be);
        if (e == null || now - e[0] >= 20 || now < e[0] || e[3] != front.ordinal()) {
            Direction left = front.getClockWise();
            int l = 0, r = 0;
            while (l < 64 && onEdge(level, pos.relative(left, l + 1), front)) l++;
            while (r < 64 && onEdge(level, pos.relative(left.getOpposite(), r + 1), front)) r++;
            e = new long[] {now, l, r, front.ordinal()};
            EDGES.put(be, e);
        }
        return e;
    }

    private static boolean onEdge(ClientLevel level, BlockPos p, Direction front) {
        return level.getBlockState(p).getBlock() instanceof StageBlock && !(level.getBlockState(p.relative(front)).getBlock() instanceof StageBlock);
    }

    private static void curtain(SimpleRenderedBlockEntity be, ClientLevel level, BlockPos pos, Direction front, PoseStack poseStack, MultiBufferSource buffers) {
        long[] e = edge(be, level, pos, front);
        float width = e[1] + e[2] + 1, at = e[1]; // (this block: from `at` to `at + 1` along the whole front, from its left end)
        float open = testCurtain >= 0 ? testCurtain : curtainOpen;
        float eased = open * open * (3.0F - 2.0F * open);
        float half = width / 2.0F, bunch = 1.0F - 0.84F * eased; // (each half gathered towards its end as they open)
        float leftTo = half * bunch, rightFrom = width - half * bunch;
        int lit = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos.above());
        poseStack.pushPose();
        // (into the front's frame: x along the front from its left end, z in from the front edge, y up from the stage's top)
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-front.toYRot()));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        // (after turning: +z is the front; the block's left edge, looking at the stage from the front, is x = 0)
        var pose = poseStack.last();
        com.mojang.blaze3d.vertex.VertexConsumer cloth = buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(CURTAIN));
        float z = 1.0F - CURTAIN_IN;
        // the left half (gathered to the left end), the right (to the right end)
        drape(cloth, pose, at, Math.max(at, 0.0F), Math.min(at + 1.0F, leftTo), 0.0F, bunch, z, lit);
        drape(cloth, pose, at, Math.max(at, rightFrom), Math.min(at + 1.0F, width), width, bunch, z, lit);
        // the valance along the top: always there, a gold fringe along its bottom
        com.mojang.blaze3d.vertex.VertexConsumer top = buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(VALANCE));
        float y0 = CURTAIN_H - 0.45F, y1 = CURTAIN_H + 0.05F, zt = z + 0.06F;
        quad(top, pose, 1.0F, y0, zt, 0.0F, y1, zt, 0.0F, 1.0F, 0.0F, 1.0F, 1.0F, lit, 0, 0, 1);
        quad(top, pose, 0.0F, y1, zt, 1.0F, y1, zt - 0.08F, 0.0F, 0.0F, 1.0F, 0.2F, 0.8F, lit, 0, 1, 0);
        poseStack.popPose();
    }

    /**
     * A curtain's cloth over this block, from s0 to s1 along the front (from its left end), gathered towards `end` by
     * `bunch` (1 hanging flat out, less bunched up): folds, deeper and closer together the more it's gathered, a soft sway.
     */
    private static void drape(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose pose, float at, float s0, float s1, float end, float bunch,
                              float z, int lit) {
        if (s1 - s0 < 0.001F) return;
        int strips = Math.max(1, (int) Math.ceil((s1 - s0) * 10.0F));
        float amp = 0.05F + 0.11F * (1.0F - bunch), sway = (float) Math.sin(System.nanoTime() / 1.0e9 * 0.9 + at) * 0.015F;
        float y0 = 0.0F, y1 = CURTAIN_H - 0.4F;
        for (int k = 0; k < strips; k++) {
            float a = s0 + (s1 - s0) * k / strips, b = s0 + (s1 - s0) * (k + 1) / strips;
            // (the cloth's own place: as it hangs flat out, gathered up by `bunch` towards its end)
            float ca = Math.abs(a - end) / bunch, cb = Math.abs(b - end) / bunch;
            float pa = ca * Mth.TWO_PI * 1.6F, pb = cb * Mth.TWO_PI * 1.6F;
            float za = z + amp * Mth.sin(pa), zb = z + amp * Mth.sin(pb);
            float sa = 0.62F + 0.38F * Mth.cos(pa), sb = 0.62F + 0.38F * Mth.cos(pb); // (the folds' shading: dark in their hollows)
            // (x: the place in the block - its left end, looking from the front, at x = 0)
            float xa = a - at, xb = b - at;
            putCloth(vc, pose, xa, y0, za + sway, ca * 0.5F, 1.0F, sa, lit);
            putCloth(vc, pose, xb, y0, zb + sway, cb * 0.5F, 1.0F, sb, lit);
            putCloth(vc, pose, xb, y1, zb, cb * 0.5F, 0.0F, sb, lit);
            putCloth(vc, pose, xa, y1, za, ca * 0.5F, 0.0F, sa, lit);
        }
    }

    private static void putCloth(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v, float shade, int lit) {
        int c = (int) (shade * 255);
        vc.addVertex(pose, x, y, z).setColor(c, c, c, 255).setUv(u, v * 3.0F).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .setLight(lit).setNormal(pose, 0, 0, 1);
    }

    private static void quad(com.mojang.blaze3d.vertex.VertexConsumer vc, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1,
                             float u0, float v0, float u1, float v1, float shade, int lit, float nx, float ny, float nz) {
        int c = (int) (shade * 255), ov = net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
        // (x0, y0, z0 one corner, x1, y1, z1 the other: along x, then up y - or in z for a flat top)
        boolean flat = y0 == y1 || Math.abs(y1 - y0) < 1e-4 || ny > 0.5F;
        float[][] p = flat ? new float[][] {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z1}, {x0, y1, z1}}
                : new float[][] {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z1}, {x0, y1, z1}};
        float[][] uv = {{u0, v1}, {u1, v1}, {u1, v0}, {u0, v0}};
        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose, p[i][0], p[i][1], p[i][2]).setColor(c, c, c, 255).setUv(uv[i][0], uv[i][1]).setOverlay(ov).setLight(lit).setNormal(pose, nx, ny, nz);
        }
    }

    // ---- confetti cannons: off the stage's front corners as a song ends (with no curtains: every outer corner) ----

    private static void confetti(SimpleRenderedBlockEntity be, ClientLevel level, BlockPos pos, @org.jetbrains.annotations.Nullable Direction front) {
        long now = level.getGameTime();
        if (now != endedAt || be.clientConfetti == endedAt || Minecraft.getInstance().isPaused()) return;
        be.clientConfetti = endedAt;
        boolean fired = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            Direction side = d.getClockWise();
            boolean outA = !(level.getBlockState(pos.relative(d)).getBlock() instanceof StageBlock);
            boolean outB = !(level.getBlockState(pos.relative(side)).getBlock() instanceof StageBlock);
            if (!outA || !outB || front != null && d != front && side != front) continue;
            // (a corner: thrown up and out over the crowd, in a burst of every colour)
            double cx = pos.getX() + 0.5 + (d.getStepX() + side.getStepX()) * 0.45, cz = pos.getZ() + 0.5 + (d.getStepZ() + side.getStepZ()) * 0.45;
            double ox = (front != null ? front.getStepX() : d.getStepX() + side.getStepX()) * 0.12, oz = (front != null ? front.getStepZ() : d.getStepZ() + side.getStepZ()) * 0.12;
            for (int k = 0; k < 40; k++) {
                var r = level.random;
                level.addParticle(com.example.skyblocks.ModParticles.CONFETTI.get(), cx, pos.getY() + 0.6, cz,
                        ox + (r.nextDouble() - 0.5) * 0.12, 0.35 + r.nextDouble() * 0.25, oz + (r.nextDouble() - 0.5) * 0.12);
            }
            level.addParticle(ParticleTypes.POOF, cx, pos.getY() + 0.6, cz, 0.0, 0.05, 0.0);
            fired = true;
        }
        if (fired) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_BLAST,
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.1F, false);
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_TWINKLE,
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.2F, false);
        }
    }
}
