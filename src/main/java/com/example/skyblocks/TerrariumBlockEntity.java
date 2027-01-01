package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A terrarium: its geckos' skin (kept); on the client, its geckos (where they are, where they're going, what they're
 * doing) and a cricket let in. A two-block tank's geckos live in its left half's.
 */
public class TerrariumBlockEntity extends BlockEntity {
    /** Client only: one gecko - in pixels of the block, its heading (radians), where it's off to, a pause, its tongue. */
    public static final class Gecko {
        public float x, z, yaw, tx, tz, walked;
        public int pause, tongue;
        public boolean hunting, asleep;
        public float px, pz, pyaw, pwalked; // (last tick's, to draw between)
        /** On the glass: 0 not, 1 going up, 2 clinging, 3 coming down; how long it clings; heading for the glass. */
        public int stage, cling;
        public boolean toWall;
        /** On the glass: how far it's reared up onto it (0 .. 1), how much higher it's gone (pixels), and last tick's; how high
         * it'll go; the way it faces the glass; how far its belly is from it there; how it's turned on it (radians). */
        public float climb, height, pclimb, pheight, top, face, reach, wallYaw;
        /** Lunging at a cricket (ticks left), how far its tongue shoots; its own clock's offset. */
        public int lunge;
        public float snap, seed;
        /** How much it's walking, low and stalking, curled asleep (0 .. 1, eased) - and last tick's. */
        public float move, pmove, crouch, pcrouch, sleep, psleep;
        /** (Drawn: its pose's bones - client/TerrariumRenderer.) */
        public Object rig;
        /** Its size (1 grown; a hatchling's smaller, growing), and whether it's been put in its tank yet. */
        public float size = 1;
        public boolean ready;
    }

    public final Gecko[] geckos = {new Gecko(), new Gecko(), new Gecko(), new Gecko()};

    /** Eggs: a pair's clutch laid in the sand (when, and where - pixels; laidAt -1: none), hatching after HATCH ticks. */
    public static final int HATCH = 36000, GROW = 72000, MAX_YOUNG = 2;
    public long laidAt = -1;
    public float eggX, eggZ;
    /** Its young: when each hatched (the game's time), growing up over GROW ticks. */
    public long[] young = new long[0];

    /** How big a hatchling is, so long after it hatched (0.45 .. 1). */
    public static float size(long hatched, long now) {
        return net.minecraft.util.Mth.clampedLerp(0.45F, 1.0F, (now - hatched) / (float) GROW);
    }

    /** In the pond scene's pool (its model's 3 .. 9, turned as its model is - pixels of the block). */
    public static boolean inPool(BlockState s, float x, float z) {
        if (s.getValue(TerrariumBlock.SCENE) != 2) return false;
        int turns = s.getValue(TerrariumBlock.PAIR) == TerrariumBlock.Pair.NONE ? 0 : switch (s.getValue(TerrariumBlock.FACING)) {
            case WEST -> 1;
            case NORTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
        for (int k = turns; k > 0; k--) { // (back into the model's own frame)
            float nx = z, nz = 16 - x;
            x = nx;
            z = nz;
        }
        return x > 2.5F && x < 9.5F && z > 2.5F && z < 9.5F;
    }

    /** A clutch laid, at x, z (pixels). */
    public void lay(long now, float x, float z) {
        laidAt = now;
        eggX = x;
        eggZ = z;
        changed();
    }

    /** The eggs hatched: a hatchling (or two, room allowing) where they were. */
    public void hatch(long now) {
        int room = MAX_YOUNG - young.length;
        if (room > 0) {
            int born = Math.min(room, 2);
            long[] more = java.util.Arrays.copyOf(young, young.length + born);
            for (int i = young.length; i < more.length; i++) more[i] = now;
            young = more;
        }
        laidAt = -1;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** Client only: a cricket let in (a spider eye) - where it is (pixels), its hop, till it's caught. */
    public boolean cricket;
    public float cx, cz, cy, cpx, cpz, cpy, cvx, cvz, cvy;
    public int hopIn;

    /** Its geckos' skin (TerrariumBlock: 0 house gecko, 1 leopard, 2 crested, 3 tokay, 4 albino); -1 its scene's own. */
    private int skin = -1;

    public int skin() {
        return skin;
    }

    public void setSkin(int skin) {
        this.skin = skin;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** How many geckos it has: a two-block tank's two (in its left half), a one-block tank's one. */
    public int count() {
        BlockState s = getBlockState();
        if (!s.hasProperty(TerrariumBlock.PAIR)) return 1;
        return switch (s.getValue(TerrariumBlock.PAIR)) {
            case LEFT -> 2 + Math.min(MAX_YOUNG, young.length);
            case RIGHT -> 0;
            default -> 1;
        };
    }

    public void letInCricket() {
        cricket = true;
        cx = cpx = 8;
        cz = cpz = 8;
        cy = cpy = 9; // (dropped in through the mesh)
        cvx = cvz = cvy = 0;
        hopIn = 6; // (a hop as soon as it lands)
    }
    public long tickedAt = -1;

    public TerrariumBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TERRARIUM.get(), pos, state);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        skin = tag.contains("skin") ? tag.getInt("skin") : -1;
        laidAt = tag.contains("laid_at") ? tag.getLong("laid_at") : -1;
        eggX = tag.getFloat("egg_x");
        eggZ = tag.getFloat("egg_z");
        young = tag.contains("young") ? tag.getLongArray("young") : new long[0];
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (skin >= 0) tag.putInt("skin", skin);
        if (laidAt >= 0) tag.putLong("laid_at", laidAt);
        if (laidAt >= 0 || young.length > 0) { // (where its eggs were: its hatchlings start there)
            tag.putFloat("egg_x", eggX);
            tag.putFloat("egg_z", eggZ);
        }
        if (young.length > 0) tag.putLongArray("young", young);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
}
