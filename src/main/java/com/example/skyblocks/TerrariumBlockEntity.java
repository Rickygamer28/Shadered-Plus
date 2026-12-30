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
    }

    public final Gecko[] geckos = {new Gecko(), new Gecko()};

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
            case LEFT -> 2;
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
    public boolean placed;

    public TerrariumBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TERRARIUM.get(), pos, state);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        skin = tag.contains("skin") ? tag.getInt("skin") : -1;
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (skin >= 0) tag.putInt("skin", skin);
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
