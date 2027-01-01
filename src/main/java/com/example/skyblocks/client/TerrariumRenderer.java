package com.example.skyblocks.client;

import com.example.skyblocks.TerrariumBlock;
import com.example.skyblocks.TerrariumBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/**
 * The terrarium's geckos (a two-block tank's two, a one-block tank's one; client/GeckoMesh, posed by GeckoRig, skins by
 * GeckoSkins): they wander to somewhere new, stop and look round, flick their tongues, and walk on - bodies bending,
 * legs stepping in diagonal pairs, tails waving; climb the glass and cling there a while (misted: licking up its drops);
 * stalk and snap up a cricket; curl up asleep at night. Misted, drops run down its glass.
 */
public class TerrariumRenderer implements BlockEntityRenderer<TerrariumBlockEntity> {
    private static final float FLOOR = 3.0F, MIN = 4.0F, MAX = 12.0F;
    /** The gecko model: pixels to one of its units (it's ~11 pixels long), its snout ahead of its middle and its tail tip behind (pixels). */
    private static final float SCALE = 117.0F, SNOUT = 4.5F, TAIL = 6.8F;
    /** Pixels walked a stride; its mouth (model units, its head's). */
    private static final float STRIDE = 3.0F, MOUTH_Y = 0.0052F, MOUTH_Z = 0.0352F;
    public TerrariumRenderer(BlockEntityRendererProvider.Context context) {}

    /** (Its textures, looked up once - again after a resource reload: the cricket's, white.) */
    private static TextureAtlasSprite[] sprites;

    public static void forgetSprites() {
        sprites = null;
    }

    private static TextureAtlasSprite[] sprites() {
        TextureAtlasSprite[] s = sprites;
        if (s == null) {
            var atlas = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
            s = new TextureAtlasSprite[] {atlas.apply(ResourceLocation.withDefaultNamespace("block/brown_terracotta")),
                    atlas.apply(ResourceLocation.withDefaultNamespace("block/white_concrete"))};
            sprites = s;
        }
        return s;
    }

    /** Where its geckos' middles may go: its own tank and, joined, the tanks next to it (pixels of its block). */
    private static float[] bounds(TerrariumBlockEntity be) {
        BlockState s = be.getBlockState();
        float x0 = s.getValue(TerrariumBlock.WEST) ? MIN - 16 : MIN, x1 = s.getValue(TerrariumBlock.EAST) ? MAX + 16 : MAX;
        float z0 = s.getValue(TerrariumBlock.NORTH) ? MIN - 16 : MIN, z1 = s.getValue(TerrariumBlock.SOUTH) ? MAX + 16 : MAX;
        return new float[] {x0, x1, z0, z1};
    }

    /** Inside its glass (its inner faces 2.5 pixels out from the bounds), with room to spare. */
    private static boolean inside(float[] b, float x, float z, float spare) {
        return x > b[0] - 2.5F + spare && x < b[1] + 2.5F - spare && z > b[2] - 2.5F + spare && z < b[3] + 2.5F - spare;
    }

    /** Its tail tip, with it facing yaw at x, z, inside the glass (size: a hatchling's smaller). */
    private static boolean tailIn(float[] b, float x, float z, float yaw, float size) {
        return inside(b, x - Mth.sin(yaw) * TAIL * size, z - Mth.cos(yaw) * TAIL * size, 0.4F);
    }

    /** Clear of the other geckos there (where they are and where they're off to) and of its eggs: room for it. */
    private static boolean roomAt(TerrariumBlockEntity be, TerrariumBlockEntity.Gecko g, float x, float z, int n) {
        for (int i = 0; i < n; i++) {
            TerrariumBlockEntity.Gecko o = be.geckos[i];
            if (o == g || !o.ready) continue;
            float gap = 3.0F * (g.size + o.size); // (their bodies' reach, both)
            if ((o.x - x) * (o.x - x) + (o.z - z) * (o.z - z) < gap * gap || (o.tx - x) * (o.tx - x) + (o.tz - z) * (o.tz - z) < gap * gap) return false;
        }
        return be.laidAt < 0 || (be.eggX - x) * (be.eggX - x) + (be.eggZ - z) * (be.eggZ - z) > 9.0F;
    }

    /** Its model's quarter turns (as its blockstate turns it: a two-block tank by its facing, a one-block tank not at all). */
    private static int turns(BlockState s) {
        if (s.getValue(TerrariumBlock.PAIR) == TerrariumBlock.Pair.NONE) return 0;
        return switch (s.getValue(TerrariumBlock.FACING)) {
            case WEST -> 1;
            case NORTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
    }

    /** In the pond scene's pool (TerrariumBlockEntity.inPool). */
    private static boolean inPool(BlockState s, float x, float z) {
        return TerrariumBlockEntity.inPool(s, x, z);
    }

    /** Night out there (its heat lamp low and red, its geckos curled up asleep) - unless a cricket's about. */
    static boolean night(ClientLevel level) {
        if (GroupEightTest.terrariumNight() != null) return GroupEightTest.terrariumNight();
        long t = level.getDayTime() % 24000;
        return t > 13000 && t < 23000;
    }

    /** The cricket: sitting a while, then a hop somewhere new (kept inside); the gecko nearest it stalking it, and snapping it up. */
    private static void cricket(TerrariumBlockEntity be, RandomSource r, float[] b, int n) {
        be.cpx = be.cx;
        be.cpz = be.cz;
        be.cpy = be.cy;
        if (be.cy > FLOOR || be.cvy > 0) { // (in the air)
            be.cvy -= 0.35F;
            be.cx = Mth.clamp(be.cx + be.cvx, b[0] - 1.5F, b[1] + 1.5F);
            be.cz = Mth.clamp(be.cz + be.cvz, b[2] - 1.5F, b[3] + 1.5F);
            be.cy = Math.max(FLOOR, be.cy + be.cvy);
            if (be.cy <= FLOOR) be.cvy = be.cvx = be.cvz = 0;
        } else if (--be.hopIn <= 0) {
            float a = r.nextFloat() * Mth.TWO_PI, s = 0.45F + r.nextFloat() * 0.35F;
            be.cvx = Mth.sin(a) * s;
            be.cvz = Mth.cos(a) * s;
            be.cvy = 1.6F;
            be.hopIn = 14 + r.nextInt(30);
        }
        TerrariumBlockEntity.Gecko hunter = null;
        float best = Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            TerrariumBlockEntity.Gecko g = be.geckos[i];
            if (g.stage != 0) continue; // (on the glass: coming down first)
            float d = (g.x - be.cx) * (g.x - be.cx) + (g.z - be.cz) * (g.z - be.cz);
            if (d < best) {
                best = d;
                hunter = g;
            }
        }
        if (hunter != null) {
            // (after it - but its snout kept off the glass)
            hunter.tx = Mth.clamp(be.cx, b[0] + 2.0F, b[1] - 2.0F);
            hunter.tz = Mth.clamp(be.cz, b[2] + 2.0F, b[3] - 2.0F);
            hunter.pause = 0;
            hunter.hunting = true;
            hunter.toWall = false;
            float want = (float) Mth.atan2(be.cx - hunter.x, be.cz - hunter.z);
            float turn = Mth.wrapDegrees((want - hunter.yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
            float reach = 6.8F * hunter.size;
            if (best < reach * reach && Math.abs(turn) < 0.3F && be.cy <= FLOOR + 0.5F) { // (in reach, facing it, it on the ground: snap)
                hunter.tongue = 6;
                hunter.lunge = 6;
                hunter.snap = Math.max(0.5F, Mth.sqrt(best) - SNOUT * hunter.size + 0.6F) / hunter.size; // (in its own size's pixels)
                hunter.pause = 50;
                hunter.hunting = false;
                be.cricket = false;
            }
        }
    }

    /** Somewhere on its glass to climb (a side of it not joined to another tank): where to stand, facing it. */
    private static boolean pickWall(TerrariumBlockEntity be, TerrariumBlockEntity.Gecko g, RandomSource r, float[] b, int count) {
        BlockState s = be.getBlockState();
        net.minecraft.core.Direction[] sides = new net.minecraft.core.Direction[4];
        int n = 0;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if (!s.getValue(TerrariumBlock.side(d))) sides[n++] = d;
        }
        for (int tries = 0; tries < 4 && n > 0; tries++) {
            net.minecraft.core.Direction d = sides[r.nextInt(n)];
            boolean alongX = d.getAxis() == net.minecraft.core.Direction.Axis.Z;
            float lo = (alongX ? b[0] : b[2]) - 2.5F + 5.5F, hi = (alongX ? b[1] : b[3]) + 2.5F - 5.5F; // (room for it, turned on the glass)
            float along = Mth.lerp(r.nextFloat(), lo, hi), stand = SNOUT * g.size + 0.3F;
            float x, z;
            switch (d) {
                case NORTH -> { x = along; z = b[2] - 2.5F + stand; g.face = Mth.PI; }
                case SOUTH -> { x = along; z = b[3] + 2.5F - stand; g.face = 0; }
                case WEST -> { x = b[0] - 2.5F + stand; z = along; g.face = -Mth.HALF_PI; }
                default -> { x = b[1] + 2.5F - stand; z = along; g.face = Mth.HALF_PI; }
            }
            if (inPool(s, x, z) || !roomAt(be, g, x, z, count)) continue;
            g.tx = x;
            g.tz = z;
            g.reach = stand - 0.25F;
            g.toWall = true;
            return true;
        }
        return false;
    }

    /** Somewhere new to walk to: its snout and tail kept off the glass, out of the pond's pool. */
    private static void pickSpot(TerrariumBlockEntity be, TerrariumBlockEntity.Gecko g, RandomSource r, float[] b, int count) {
        BlockState s = be.getBlockState();
        boolean misted = s.getValue(TerrariumBlock.MISTED);
        g.toWall = false;
        if (r.nextInt(misted ? 2 : 5) == 0 && pickWall(be, g, r, b, count)) return; // (misted: off to lick the drops off its glass)
        for (int tries = 0; tries < 8; tries++) {
            float x = Mth.lerp(r.nextFloat(), b[0] + 2.0F, b[1] - 2.0F), z = Mth.lerp(r.nextFloat(), b[2] + 2.0F, b[3] - 2.0F);
            float yaw = (float) Mth.atan2(x - g.x, z - g.z);
            if (inPool(s, x, z) || !tailIn(b, x, z, yaw, g.size) || !roomAt(be, g, x, z, count)) continue;
            g.tx = x;
            g.tz = z;
            return;
        }
        g.tx = g.x; // (nowhere good: stays put a bit longer)
        g.tz = g.z;
        g.pause = 10;
    }

    private static void tick(TerrariumBlockEntity be, RandomSource r, boolean night, long now) {
        float[] b = bounds(be);
        int n = be.count();
        for (int i = 2; i < n; i++) be.geckos[i].size = TerrariumBlockEntity.size(be.young[i - 2], now); // (hatchlings, growing)
        if (be.cricket) cricket(be, r, b, n);
        boolean asleep = night && !be.cricket, misted = be.getBlockState().getValue(TerrariumBlock.MISTED);
        for (int i = 0; i < n; i++) {
            TerrariumBlockEntity.Gecko g = be.geckos[i];
            if (g.ready) continue;
            g.ready = true;
            g.seed = r.nextFloat();
            if (i >= 2 && now - be.young[i - 2] < 200) { // (just hatched: out of its egg, where the clutch was)
                g.x = g.px = g.tx = Mth.clamp(be.eggX + (i - 2.5F) * 1.2F, b[0] + 2.0F, b[1] - 2.0F);
                g.z = g.pz = g.tz = Mth.clamp(be.eggZ, b[2] + 2.0F, b[3] - 2.0F);
                g.yaw = g.pyaw = r.nextFloat() * Mth.TWO_PI;
            } else {
                for (int tries = 0; tries < 12; tries++) {
                    g.x = g.px = g.tx = Mth.lerp(r.nextFloat(), b[0] + 2.0F, b[1] - 2.0F);
                    g.z = g.pz = g.tz = Mth.lerp(r.nextFloat(), b[2] + 2.0F, b[3] - 2.0F);
                    g.yaw = g.pyaw = r.nextFloat() * Mth.TWO_PI;
                    if (tailIn(b, g.x, g.z, g.yaw, g.size) && !inPool(be.getBlockState(), g.x, g.z) && (tries > 8 || roomAt(be, g, g.x, g.z, n))) break;
                }
            }
            g.pause = 20 + r.nextInt(40);
            g.sleep = g.psleep = asleep ? 1 : 0;
        }
        for (int i = 0; i < n; i++) {
            TerrariumBlockEntity.Gecko g = be.geckos[i];
            g.px = g.x;
            g.pz = g.z;
            g.pyaw = g.yaw;
            g.pwalked = g.walked;
            g.pclimb = g.climb;
            g.pheight = g.height;
            g.pmove = g.move;
            g.pcrouch = g.crouch;
            g.psleep = g.sleep;
            if (g.tongue > 0) g.tongue--;
            if (g.lunge > 0) g.lunge--;
            g.asleep = asleep && g.stage == 0;
            g.sleep = ease(g.sleep, g.asleep ? 1 : 0, 0.05F);
            g.crouch = ease(g.crouch, g.hunting ? 1 : 0, 0.1F);
            boolean moving = false;
            if (g.stage != 0) {
                moving = wall(g, r, asleep || be.cricket, misted);
            } else if (!g.asleep) { // (asleep: curled up where it is, till morning)
                if (!be.cricket) g.hunting = false;
                if (g.pause > 0) {
                    g.pause--;
                    if (r.nextInt(60) == 0) g.tongue = 6;
                    if (r.nextInt(40) == 0) { // (looking round - its tail kept off the glass)
                        float yaw = g.yaw + (r.nextFloat() - 0.5F) * 0.8F;
                        if (tailIn(b, g.x, g.z, yaw, g.size)) g.yaw = yaw;
                    }
                    if (g.pause == 0) pickSpot(be, g, r, b, n);
                } else {
                    float dx = g.tx - g.x, dz = g.tz - g.z;
                    float dist = Mth.sqrt(dx * dx + dz * dz);
                    if (dist < 0.3F) {
                        if (g.toWall) { // (there: turned to face its glass, then up)
                            float turn = Mth.wrapDegrees((g.face - g.yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
                            g.yaw += Mth.clamp(turn, -0.2F, 0.2F);
                            g.walked += 0.04F; // (little steps round)
                            moving = true;
                            if (Math.abs(turn) < 0.05F) {
                                g.yaw = g.face;
                                g.stage = 1;
                                g.wallYaw = (r.nextBoolean() ? 1 : -1) * (0.45F + r.nextFloat() * 0.35F);
                                g.top = r.nextFloat() * 1.2F;
                            }
                        } else {
                            g.pause = 30 + r.nextInt(90);
                        }
                    } else {
                        float want = (float) Mth.atan2(dx, dz);
                        float turn = Mth.wrapDegrees((want - g.yaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
                        g.yaw += Mth.clamp(turn, -0.25F, 0.25F);
                        moving = true;
                        if (Math.abs(turn) < 0.8F) {
                            float step = Math.min(dist, (g.hunting && dist < 6.0F ? 0.07F : 0.12F) * (0.55F + 0.45F * g.size)); // (creeping up on it, close; little legs slower)
                            g.x += Mth.sin(g.yaw) * step;
                            g.z += Mth.cos(g.yaw) * step;
                            g.walked += step;
                        } else {
                            g.walked += 0.04F; // (turning on the spot: little steps)
                        }
                    }
                }
            }
            g.move = ease(g.move, moving ? 1 : 0, 0.25F);
        }
    }

    /** On the glass: up it (rearing onto it, then a little higher), clinging a while - misted, licking its drops - and back down. Walking? */
    private static boolean wall(TerrariumBlockEntity.Gecko g, RandomSource r, boolean down, boolean misted) {
        if (down && g.stage != 3) g.stage = 3; // (night, or a cricket: down it comes)
        switch (g.stage) {
            case 1 -> {
                if (g.climb < 1) {
                    g.climb = Math.min(1, g.climb + 1 / 16.0F);
                    g.walked += 0.12F;
                } else if (g.height < g.top) {
                    g.height = Math.min(g.top, g.height + 0.06F);
                    g.walked += 0.06F;
                } else {
                    g.stage = 2;
                    g.cling = (misted ? 200 : 80) + r.nextInt(160);
                }
                return true;
            }
            case 2 -> {
                if (r.nextInt(misted ? 12 : 70) == 0) g.tongue = 6; // (licking the drops off it)
                if (--g.cling <= 0) g.stage = 3;
                return false;
            }
            default -> {
                if (g.height > 0) {
                    g.height = Math.max(0, g.height - 0.06F);
                    g.walked -= 0.06F;
                } else {
                    g.climb = Math.max(0, g.climb - 1 / 16.0F);
                    g.walked -= 0.12F;
                    if (g.climb <= 0) {
                        g.stage = 0;
                        g.toWall = false;
                        g.tx = g.x;
                        g.tz = g.z;
                        g.pause = 10 + r.nextInt(30);
                    }
                }
                return true;
            }
        }
    }

    private static float ease(float v, float to, float rate) {
        return v < to ? Math.min(to, v + rate) : Math.max(to, v - rate);
    }

    /** (One gecko's pose, drawn: what it's doing, its bones.) */
    private static final class Rig {
        final GeckoRig.State state = new GeckoRig.State();
        final Matrix4f[] out, local;
        final boolean[] done;

        Rig(int bones) {
            out = new Matrix4f[bones];
            local = new Matrix4f[bones];
            done = new boolean[bones];
            for (int i = 0; i < bones; i++) {
                out[i] = new Matrix4f();
                local[i] = new Matrix4f();
            }
        }
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(TerrariumBlockEntity be) {
        return new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(1.0, 0.0, 1.0);
    }

    @Override
    public void render(TerrariumBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!(be.getLevel() instanceof ClientLevel level) || !(be.getBlockState().getBlock() instanceof TerrariumBlock)) {
            return;
        }
        BlockState state = be.getBlockState();
        int n = be.count();
        long now = level.getGameTime();
        if (now != be.tickedAt && n > 0) {
            int steps = be.tickedAt < 0 ? 1 : (int) Math.min(5, now - be.tickedAt);
            be.tickedAt = now;
            boolean night = night(level);
            for (int i = 0; i < steps; i++) tick(be, level.random, night, now);
        }
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls: their lives go on, unseen)
        float t = now + partialTick;
        if (state.getValue(TerrariumBlock.MISTED)) drops(be, state, poseStack, buffers, t, light);
        if (n == 0) return; // (a two-block tank's right half: its geckos are its left's)
        if (night(level)) { // (its heat lamp low and red - turned with its model)
            poseStack.pushPose();
            poseStack.translate(0.5F, 0, 0.5F);
            poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F * turns(state)));
            poseStack.translate(-0.5F, 0, -0.5F);
            lamp(poseStack, buffers);
            poseStack.popPose();
        }
        GeckoMesh mesh = GeckoMesh.get();
        if (mesh != null) {
            int scene = state.getValue(TerrariumBlock.SCENE);
            ResourceLocation skin = GeckoSkins.texture(be.skin() >= 0 ? be.skin() : scene == 0 ? 1 : scene == 1 ? 2 : 0);
            for (int i = 0; i < n; i++) gecko(be.geckos[i], mesh, skin, partialTick, t, poseStack, buffers, light, overlay);
        }
        if (be.laidAt >= 0) eggs(be, poseStack, buffers, t, light, overlay);
        if (be.cricket) { // (the cricket: a little dark body, its long back legs folded up beside it)
            float x = Mth.lerp(partialTick, be.cpx, be.cx), y = Mth.lerp(partialTick, be.cpy, be.cy), z = Mth.lerp(partialTick, be.cpz, be.cz);
            TextureAtlasSprite brown = sprites()[0];
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
            poseStack.pushPose();
            poseStack.translate(x / 16.0F, y / 16.0F, z / 16.0F);
            poseStack.mulPose(Axis.YP.rotation((float) Mth.atan2(be.cvx, be.cvz)));
            PoseStack.Pose pose = poseStack.last();
            box(vc, pose, brown, -0.3F, 0.15F, -0.7F, 0.3F, 0.6F, 0.6F, 0xFFFFFF, light, overlay);
            box(vc, pose, brown, -0.25F, 0.2F, 0.6F, 0.25F, 0.55F, 0.9F, 0xFFFFFF, light, overlay);
            box(vc, pose, brown, -0.55F, 0.0F, -0.6F, -0.35F, 0.7F, 0.1F, 0xFFFFFF, light, overlay);
            box(vc, pose, brown, 0.35F, 0.0F, -0.6F, 0.55F, 0.7F, 0.1F, 0xFFFFFF, light, overlay);
            poseStack.popPose();
        }
    }

    /** Its clutch: two little eggs half in the sand - rocking now and then as they're about to hatch. */
    private static void eggs(TerrariumBlockEntity be, PoseStack poseStack, MultiBufferSource buffers, float t, int light, int overlay) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite white = sprites()[1];
        float due = (t - be.laidAt) / TerrariumBlockEntity.HATCH; // (0 laid .. 1 hatching)
        for (int k = 0; k < 2; k++) {
            float x = be.eggX + (k == 0 ? -0.75F : 0.65F), z = be.eggZ + (k == 0 ? 0 : 0.45F);
            float rock = due > 0.92F ? 14.0F * Mth.sin(t * 0.9F + k * 2.0F) * Math.max(0, Mth.sin(t * 0.05F + k)) : 0; // (something moving in there)
            poseStack.pushPose();
            poseStack.translate(x / 16.0F, (FLOOR - 0.15F) / 16.0F, z / 16.0F);
            poseStack.mulPose(Axis.YP.rotationDegrees(k == 0 ? 20 : -35));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rock));
            PoseStack.Pose p = poseStack.last();
            // (an oval of three boxes: its middle widest)
            box(vc, p, white, -0.42F, 0.0F, -0.62F, 0.42F, 0.75F, 0.62F, 0xF3ECD8, light, overlay);
            box(vc, p, white, -0.32F, 0.1F, -0.78F, 0.32F, 0.65F, 0.78F, 0xF1E9D2, light, overlay);
            box(vc, p, white, -0.3F, 0.75F, -0.45F, 0.3F, 0.92F, 0.45F, 0xF6F0DF, light, overlay);
            poseStack.popPose();
        }
    }

    /** One gecko: posed (GeckoRig), placed - on the floor, or reared up and turned on its glass - and drawn; its tongue. */
    private static void gecko(TerrariumBlockEntity.Gecko g, GeckoMesh mesh, ResourceLocation skin, float pt, float t, PoseStack poseStack,
            MultiBufferSource buffers, int light, int overlay) {
        Rig rig = g.rig instanceof Rig r && r.out.length == mesh.parent.length ? r : null;
        if (rig == null) g.rig = rig = new Rig(mesh.parent.length);
        GeckoRig.State st = rig.state;
        float move = Mth.lerp(pt, g.pmove, g.move), sleep = Mth.lerp(pt, g.psleep, g.sleep);
        st.cycle = Mth.lerp(pt, g.pwalked, g.walked) / (STRIDE * g.size);
        st.move = move;
        st.time = t / 20.0F + g.seed * 40.0F;
        st.seed = g.seed;
        st.sleep = sleep;
        st.crouch = Mth.lerp(pt, g.pcrouch, g.crouch);
        st.lunge = g.lunge > 0 ? Mth.sin((6 - g.lunge + pt) / 6.0F * Mth.PI) : 0;
        // (stood still: looking about, now and then - a slow wander of its gaze, with glances)
        st.look = (1 - move) * (1 - sleep) * (1 - st.crouch) * (24.0F * Mth.sin(st.time * 0.45F + g.seed * 9.0F) + 10.0F * Mth.sin(st.time * 1.3F + g.seed * 4.0F));
        GeckoRig.pose(mesh, st, rig.out, rig.local, rig.done);
        float x = Mth.lerp(pt, g.px, g.x), z = Mth.lerp(pt, g.pz, g.z);
        float yaw = g.pyaw + Mth.wrapDegrees((g.yaw - g.pyaw) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD * pt;
        float c = Mth.lerp(pt, g.pclimb, g.climb), h = Mth.lerp(pt, g.pheight, g.height);
        poseStack.pushPose();
        poseStack.translate(x / 16.0F, FLOOR / 16.0F, z / 16.0F);
        poseStack.mulPose(Axis.YP.rotation(yaw));
        if (c > 0) {
            // (rearing up onto the glass: its tail tip kept on the floor as it tips up, then turned on it and gone a little higher)
            float wy = g.wallYaw * Math.min(1, c * 2);
            float lift = Mth.sin(c * Mth.HALF_PI) * (TAIL * g.size * Mth.cos(wy) + 0.3F) + h;
            poseStack.translate(0, lift / 16.0F, g.reach * c * c / 16.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F * c));
            poseStack.mulPose(Axis.YP.rotation(wy));
        }
        float s = SCALE / 16.0F * g.size;
        poseStack.scale(s, s, s);
        mesh.render(poseStack.last(), buffers, rig.out, skin, light, overlay);
        if (g.tongue > 0) { // (its tongue, flicked out of its mouth - out to the cricket, snapping)
            Integer head = mesh.bones.get("head.002");
            if (head != null) {
                float out = Mth.sin((6 - g.tongue + pt) / 6.0F * Mth.PI);
                float len = Math.max(0, out) * (g.lunge > 0 ? g.snap : 1.6F);
                poseStack.mulPose(rig.out[head]);
                poseStack.translate(0, MOUTH_Y, MOUTH_Z);
                float k = 16.0F / SCALE; // (in pixels)
                VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
                poseStack.scale(k, k, k);
                box(vc, poseStack.last(), sprites()[1], -0.16F, -0.1F, 0, 0.16F, 0.1F, len, 0xE86A7E, light, overlay);
                box(vc, poseStack.last(), sprites()[1], -0.24F, -0.12F, len - 0.12F, 0.24F, 0.12F, len + 0.16F, 0xF07C90, light, overlay);
            }
        }
        poseStack.popPose();
    }

    /** Misted: drops on the inside of its glass (each side not joined to another tank) - running down in fits and starts, a wet trail behind. */
    private static void drops(TerrariumBlockEntity be, BlockState state, PoseStack poseStack, MultiBufferSource buffers, float t, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite white = sprites()[1];
        float u = white.getU(0.5F), v = white.getV(0.5F);
        PoseStack.Pose p = poseStack.last();
        long seed = be.getBlockPos().asLong() * 0x9E3779B97F4A7C15L;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if (state.getValue(TerrariumBlock.side(d))) continue;
            for (int i = 0; i < 7; i++) {
                long hsh = seed ^ (d.ordinal() * 0x632BE59BD9B4E019L) ^ (i * 0x85EBCA77C2B2AE63L);
                hsh ^= hsh >>> 29;
                hsh *= 0xBF58476D1CE4E5B9L;
                hsh ^= hsh >>> 32;
                int period = 90 + (int) ((hsh & 0xFFFF) % 80);
                float f = ((t + (hsh >>> 16 & 0xFFF)) % period) / period;
                float slide = f - Mth.sin(f * Mth.TWO_PI * 4) / (Mth.TWO_PI * 4) * 0.8F; // (in fits and starts)
                float along = 2.6F + (hsh >>> 28 & 0xFF) / 255.0F * 10.8F + ((i * 37) % 7 - 3) * 0.08F;
                float top = 12.6F - (hsh >>> 36 & 0xFF) / 255.0F * 2.5F;
                float y = top - slide * (top - 3.6F);
                float fade = Math.min(1, Math.min(f * 8, (1 - f) * 5));
                float size = 0.2F + (hsh >>> 44 & 0xF) / 15.0F * 0.16F;
                drop(vc, p, d, along, y, size, size * 1.3F, (int) (120 * fade), u, v, light);
                float trail = Math.min(top - y, 2.2F); // (its wet trail, fainter)
                if (trail > 0.2F) drop(vc, p, d, along, y + size * 0.6F + trail / 2, size * 0.45F, trail / 2, (int) (34 * fade), u, v, light);
            }
        }
    }

    /** A drop on the inside of the glass on side d: centred along it and at y (pixels), half its width and height. */
    private static void drop(VertexConsumer vc, PoseStack.Pose p, net.minecraft.core.Direction d, float along, float y, float hw, float hh, int alpha,
            float u, float v, int light) {
        if (alpha <= 0) return;
        float in = 1.5F + 0.03F; // (just inside its glass)
        float[][] c = new float[4][];
        float[] a = {-hw, hw, hw, -hw}, b = {-hh, -hh, hh, hh};
        for (int k = 0; k < 4; k++) {
            float w = along + a[k], yy = (y + b[k]) / 16.0F;
            c[k] = switch (d) {
                case NORTH -> new float[] {w / 16.0F, yy, in / 16.0F};
                case SOUTH -> new float[] {w / 16.0F, yy, (16 - in) / 16.0F};
                case WEST -> new float[] {in / 16.0F, yy, w / 16.0F};
                default -> new float[] {(16 - in) / 16.0F, yy, w / 16.0F};
            };
        }
        for (int k = 0; k < 4; k++) { // (lit as if from above, from either side of the glass: a bright bead, not a grey patch)
            vc.addVertex(p, c[k][0], c[k][1], c[k][2]).setColor(225, 240, 255, alpha).setUv(u, v)
                    .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
        }
    }

    /** Its heat lamp at night: glowing a low red, a faint red light falling from it. */
    private static void lamp(PoseStack poseStack, MultiBufferSource buffers) {
        TextureAtlasSprite white = sprites()[1];
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose p = poseStack.last();
        float x0 = 10.5F / 16, x1 = 13F / 16, z0 = 10.5F / 16, z1 = 13F / 16, y = 13.27F / 16, u = white.getU(0.5F), v = white.getV(0.5F);
        int full = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
        vc.addVertex(p, x0, y, z0).setColor(255, 70, 40, 255).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(full).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x1, y, z0).setColor(255, 70, 40, 255).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(full).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x1, y, z1).setColor(255, 70, 40, 255).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(full).setNormal(p, 0, -1, 0);
        vc.addVertex(p, x0, y, z1).setColor(255, 70, 40, 255).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(full).setNormal(p, 0, -1, 0);
        // (its light, falling and spreading onto the floor below - fading as it goes)
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        float fy = 3.05F / 16, fx0 = 7.5F / 16, fx1 = 15F / 16, fz0 = 7.5F / 16, fz1 = 15F / 16;
        float[][] top = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}}, bottom = {{fx0, fz0}, {fx1, fz0}, {fx1, fz1}, {fx0, fz1}};
        for (int k = 0; k < 4; k++) {
            int n = (k + 1) % 4;
            for (int side = 0; side < 2; side++) { // (both faces)
                int a = side == 0 ? k : n, b = side == 0 ? n : k;
                glow.addVertex(p.pose(), top[a][0], y, top[a][1]).setColor(0.32F, 0.07F, 0.03F, 1.0F);
                glow.addVertex(p.pose(), top[b][0], y, top[b][1]).setColor(0.32F, 0.07F, 0.03F, 1.0F);
                glow.addVertex(p.pose(), bottom[b][0], fy, bottom[b][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
                glow.addVertex(p.pose(), bottom[a][0], fy, bottom[a][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
            }
        }
        // (a red pool of light on the floor under it)
        float cx = 11.75F / 16, cz = 11.75F / 16;
        for (int k = 0; k < 4; k++) {
            int n = (k + 1) % 4;
            glow.addVertex(p.pose(), cx, fy, cz).setColor(0.22F, 0.05F, 0.02F, 1.0F);
            glow.addVertex(p.pose(), cx, fy, cz).setColor(0.22F, 0.05F, 0.02F, 1.0F);
            glow.addVertex(p.pose(), bottom[n][0], fy, bottom[n][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
            glow.addVertex(p.pose(), bottom[k][0], fy, bottom[k][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
            glow.addVertex(p.pose(), bottom[k][0], fy, bottom[k][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F); // (and seen from below)
            glow.addVertex(p.pose(), bottom[n][0], fy, bottom[n][1]).setColor(0.0F, 0.0F, 0.0F, 1.0F);
            glow.addVertex(p.pose(), cx, fy, cz).setColor(0.22F, 0.05F, 0.02F, 1.0F);
            glow.addVertex(p.pose(), cx, fy, cz).setColor(0.22F, 0.05F, 0.02F, 1.0F);
        }
    }

    /** A box (pixels) tinted rgb: white, its sprite's texture across each face (the cricket); else one flat colour (the tongue). */
    private static void box(VertexConsumer vc, PoseStack.Pose pose, TextureAtlasSprite sp, float x0, float y0, float z0, float x1, float y1, float z1,
            int rgb, int light, int overlay) {
        float a = x0 / 16, b = y0 / 16, c = z0 / 16, d = x1 / 16, e = y1 / 16, f = z1 / 16;
        boolean textured = rgb == 0xFFFFFF;
        float[] uv = textured ? new float[] {sp.getU0(), sp.getV0(), sp.getU1(), sp.getV1()}
                : new float[] {sp.getU(0.5F), sp.getV(0.5F), sp.getU(0.5F), sp.getV(0.5F)};
        quad(vc, pose, uv, rgb, light, overlay, 0, 1, 0, a, e, c, a, e, f, d, e, f, d, e, c);
        quad(vc, pose, uv, rgb, light, overlay, 0, -1, 0, a, b, f, a, b, c, d, b, c, d, b, f);
        quad(vc, pose, uv, rgb, light, overlay, 0, 0, -1, d, e, c, d, b, c, a, b, c, a, e, c);
        quad(vc, pose, uv, rgb, light, overlay, 0, 0, 1, a, e, f, a, b, f, d, b, f, d, e, f);
        quad(vc, pose, uv, rgb, light, overlay, -1, 0, 0, a, e, c, a, b, c, a, b, f, a, e, f);
        quad(vc, pose, uv, rgb, light, overlay, 1, 0, 0, d, e, f, d, b, f, d, b, c, d, e, c);
    }

    /** Four corners (top-left, bottom-left, bottom-right, top-right of the texture). */
    private static void quad(VertexConsumer vc, PoseStack.Pose pose, float[] t, int rgb, int light, int overlay, float nx, float ny, float nz, float... p) {
        float[][] uv = {{t[0], t[1]}, {t[0], t[3]}, {t[2], t[3]}, {t[2], t[1]}};
        float shade = ny > 0 ? 1.0F : ny < 0 ? 0.55F : nz != 0 ? 0.85F : 0.7F;
        int r = (int) ((rgb >> 16 & 255) * shade), g = (int) ((rgb >> 8 & 255) * shade), b = (int) ((rgb & 255) * shade);
        for (int i = 0; i < 4; i++) {
            vc.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(r, g, b, 255).setUv(uv[i][0], uv[i][1]).setOverlay(overlay).setLight(light)
                    .setNormal(pose, nx, ny, nz);
        }
    }
}
