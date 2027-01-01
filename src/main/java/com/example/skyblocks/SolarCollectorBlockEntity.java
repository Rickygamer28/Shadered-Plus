package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * A solar collector at work: how strongly the sun shines on it - or the moon, a little, by night (worked out the same on
 * both sides - the server to make energy, the client to show it) - more for each collector round it (a field of them),
 * for each lit prism near it shining into it, twice with a sun lens in it; its store, and the energy handed on to what's
 * beside it. Client: its head's tilt and its petals' fold, easing after the sun or the moon.
 */
public class SolarCollectorBlockEntity extends BlockEntity {
    /** Energy a tick in full noon sun; what it can hold; how fast it hands it on. */
    public static final int PEAK = 300, CAPACITY = 60_000, OUT = 1_500;
    /** Its neighbours' bonus (each collector within 3 blocks, up to 8), a lit prism's (within 4 blocks, up to 2), moonlight's most. */
    public static final float PER_NEIGHBOUR = 0.05F, PER_PRISM = 0.25F, MOON = 0.2F;
    public static final int MOST_NEIGHBOURS = 8, MOST_PRISMS = 2;
    private int energy, rate;
    /** A sun lens fitted (twice the energy); collectors round it, and the prisms near it (each lamp-lit or not), when last looked (every 5 s). */
    private boolean lens;
    public int neighbours;
    public final java.util.List<BlockPos> prisms = new java.util.ArrayList<>();
    private final java.util.List<Boolean> lampLit = new java.util.ArrayList<>();
    private long lookedAt = Long.MIN_VALUE;
    private final EnergyPush push = new EnergyPush();
    public float tilt, oTilt;
    /** Client: how folded its petals are (0 open flat .. CLOSED a bud), a tick ago and now. */
    public float fold = CLOSED, oFold = CLOSED;
    public static final float CLOSED = 1.3F, MAX_TILT = 0.95F;

    public final IEnergyStorage handler = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            int got = Math.min(Math.max(0, amount), energy);
            if (!simulate && got > 0) {
                energy -= got;
                setChanged();
            }
            return got;
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return CAPACITY;
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    };

    public SolarCollectorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SOLAR_COLLECTOR.get(), pos, state);
    }

    public int rate() {
        return rate;
    }

    public int stored() {
        return energy;
    }

    /** The sun's angle from noon (radians, -pi .. pi: negative in the morning, the sun in the east). */
    public static float sunFromNoon(Level level, float partial) {
        float a = level.getSunAngle(partial);
        a = (float) Math.IEEEremainder(a, Math.PI * 2);
        return a;
    }

    public boolean lens() {
        return lens;
    }

    public void setLens(boolean lens) {
        this.lens = lens;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    private static float weather(Level level, float partial) {
        return Math.max(0.0F, 1.0F - 0.4F * level.getRainLevel(partial) - 0.25F * level.getThunderLevel(partial));
    }

    /**
     * How strongly the sky shines on it now (the sun: 0 .. 1, gently less towards the horizon; by night the moon: up to
     * a fifth, as full as it is): the weather, open sky over it.
     */
    public static float sunPower(Level level, BlockPos pos, float partial) {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling() || !level.canSeeSky(pos.above())) return 0.0F;
        float h = Mth.cos(sunFromNoon(level, partial));
        float sky = h > 0.0F ? (float) Math.pow(h, 0.35) : MOON * (float) Math.sqrt(-h) * level.getMoonBrightness();
        return sky * weather(level, partial);
    }

    /** Whether the prism at p is lit now: by a lamp by it (looked for every 5 s), or the sun on it. */
    private static boolean prismLit(Level level, BlockPos p, boolean lamp, float partial) {
        return lamp || Mth.cos(sunFromNoon(level, partial)) > 0.05F && level.canSeeSky(p.above()) && weather(level, partial) > 0.5F;
    }

    /** All it gets now, as a share of its peak: the sky, its lit prisms, its neighbours, its lens. */
    public float power(Level level, float partial) {
        float sky = sunPower(level, worldPosition, partial);
        int lit = 0;
        for (int i = 0; i < prisms.size() && lit < MOST_PRISMS; i++) {
            if (prismLit(level, prisms.get(i), lampLit.get(i), partial)) lit++;
        }
        return (sky + lit * PER_PRISM) * (1.0F + PER_NEIGHBOUR * Math.min(neighbours, MOST_NEIGHBOURS)) * (lens ? 2.0F : 1.0F);
    }

    /** The prisms shining into it now (for their beams). */
    public java.util.List<BlockPos> litPrisms(Level level, float partial) {
        java.util.List<BlockPos> out = new java.util.ArrayList<>();
        for (int i = 0; i < prisms.size() && out.size() < MOST_PRISMS; i++) {
            if (prismLit(level, prisms.get(i), lampLit.get(i), partial)) out.add(prisms.get(i));
        }
        return out;
    }

    /** Looks round it (every 5 s): the collectors within 3 blocks, the prisms within 4 (and whether a lamp lights each). */
    private void lookRound(Level level) {
        long now = level.getGameTime();
        if (lookedAt != Long.MIN_VALUE && now - lookedAt < 100 && now >= lookedAt) return;
        lookedAt = now;
        neighbours = 0;
        prisms.clear();
        lampLit.clear();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = -2; dy <= 3; dy++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    q.set(worldPosition.getX() + dx, worldPosition.getY() + dy, worldPosition.getZ() + dz);
                    BlockState st = level.getBlockState(q);
                    if (st.getBlock() instanceof SolarCollectorBlock && Math.abs(dx) <= 3 && Math.abs(dz) <= 3) {
                        neighbours++;
                    } else if (st.getBlock() instanceof PrismBlock && prisms.size() < 6) {
                        prisms.add(q.immutable());
                        lampLit.add(lampBy(level, q));
                    }
                }
            }
        }
    }

    /** Whether a bright light (a lamp, a torch's worth and more) is right by p. */
    private static boolean lampBy(Level level, BlockPos p) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -2, -2), p.offset(2, 2, 2))) {
            if (level.getBlockState(q).getLightEmission(level, q) >= 12 && !(level.getBlockState(q).getBlock() instanceof SolarCollectorBlock)) return true;
        }
        return false;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SolarCollectorBlockEntity be) {
        be.lookRound(level);
        if ((level.getGameTime() + pos.hashCode()) % 20 == 0) { // (the sun moves slowly: looked at once a second)
            be.rate = Math.round(PEAK * be.power(level, 1.0F));
        }
        int was = be.energy;
        be.energy = Math.min(CAPACITY, be.energy + be.rate);
        if (be.energy > 0) {
            be.push.give((ServerLevel) level, pos, 0b111111, OUT, new EnergyPush.Source() {
                @Override
                public int stored() {
                    return be.energy;
                }

                @Override
                public void drain(int fe) {
                    be.energy -= fe;
                }
            });
        }
        if (be.energy != was) be.setChanged();
    }

    /**
     * Where its head would turn to and how folded its petals would be now: facing the sun while it's up, open (half shut
     * in rain); by night half open towards the moon (shut in rain, or with no moon to see); a bud, upright, otherwise.
     */
    private static float[] wanted(Level level, BlockPos pos) {
        float a = sunFromNoon(level, 1.0F);
        boolean sky = level.dimensionType().hasSkyLight() && !level.dimensionType().hasCeiling() && level.canSeeSky(pos.above());
        boolean rain = level.getRainLevel(1.0F) > 0.5F;
        if (sky && Math.abs(a) < Math.PI / 2 + 0.1) return new float[] {Mth.clamp(a, -MAX_TILT, MAX_TILT), rain ? 0.55F : 0.0F};
        float moon = (float) Math.IEEEremainder(a + Math.PI, Math.PI * 2);
        if (sky && !rain && Math.abs(moon) < Math.PI / 2 - 0.1 && level.getMoonBrightness() > 0.1F) return new float[] {Mth.clamp(moon, -MAX_TILT, MAX_TILT), 0.7F};
        return new float[] {0.0F, CLOSED};
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, SolarCollectorBlockEntity be) {
        be.lookRound(level); // (its neighbours and prisms: for the prisms' beams into it)
        be.oTilt = be.tilt;
        be.oFold = be.fold;
        float[] w = wanted(level, pos);
        be.tilt += Mth.clamp(w[0] - be.tilt, -0.03F, 0.03F);
        be.fold += Mth.clamp(w[1] - be.fold, -0.02F, 0.02F); // (blooming open at dawn, closing at dusk, slowly)
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) { // (as it would be now, from the start)
            float[] w = wanted(level, worldPosition);
            tilt = oTilt = w[0];
            fold = oFold = w[1];
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("energy", energy);
        tag.putBoolean("lens", lens);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = Mth.clamp(tag.getInt("energy"), 0, CAPACITY);
        lens = tag.getBoolean("lens");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putBoolean("lens", lens);
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
}
