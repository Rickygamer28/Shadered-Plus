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
 * A solar collector at work: how strongly the sun shines on it (worked out the same on both sides - the server to make
 * energy, the client to show it), its store, and the energy handed on to what's beside it. Client: its panel's tilt,
 * easing after the sun.
 */
public class SolarCollectorBlockEntity extends BlockEntity {
    /** Energy a tick in full noon sun; what it can hold; how fast it hands it on. */
    public static final int PEAK = 100, CAPACITY = 20_000, OUT = 400;
    private int energy, rate;
    private final EnergyPush push = new EnergyPush();
    public float tilt = -1.2F, oTilt = -1.2F;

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

    /** How strongly the sun shines on it now (0 .. 1): its height, the weather, open sky over it. */
    public static float sunPower(Level level, BlockPos pos, float partial) {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling() || !level.canSeeSky(pos.above())) return 0.0F;
        float h = Mth.cos(sunFromNoon(level, partial));
        if (h <= 0.0F) return 0.0F;
        float weather = 1.0F - 0.6F * level.getRainLevel(partial) - 0.25F * level.getThunderLevel(partial);
        return (float) Math.pow(h, 0.7) * Math.max(0.0F, weather);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SolarCollectorBlockEntity be) {
        if ((level.getGameTime() + pos.hashCode()) % 20 == 0) { // (the sun moves slowly: looked at once a second)
            be.rate = Math.round(PEAK * sunPower(level, pos, 1.0F));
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

    public static void clientTick(Level level, BlockPos pos, BlockState state, SolarCollectorBlockEntity be) {
        be.oTilt = be.tilt;
        float a = sunFromNoon(level, 1.0F);
        // facing the sun while it's up (as far as it tilts); after sunset turning back east, ready for the morning
        float want = Math.abs(a) < Math.PI / 2 + 0.15 ? Mth.clamp(a, -1.2F, 1.2F) : -1.2F;
        float step = Math.abs(a) < Math.PI / 2 + 0.15 ? 0.08F : 0.01F;
        be.tilt += Mth.clamp(want - be.tilt, -step, step);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) { // (straight at the sun from the start)
            float a = sunFromNoon(level, 1.0F);
            tilt = oTilt = Math.abs(a) < Math.PI / 2 + 0.15 ? Mth.clamp(a, -1.2F, 1.2F) : -1.2F;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("energy", energy);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy = Mth.clamp(tag.getInt("energy"), 0, CAPACITY);
    }
}
