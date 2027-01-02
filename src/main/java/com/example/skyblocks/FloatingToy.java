package com.example.skyblocks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

/**
 * Something that floats on water (the rubber duck, the surfboard): bobbing at the surface, drifting slowly, resting on
 * the ground out of water. On a wave machine's pool it rides the waves instead (WaveMachineBlockEntity lifts it with
 * them and carries it along: rodeWave). Hit it to take it back as an item.
 */
public abstract class FloatingToy extends Entity {
    /** Till when a wave machine is carrying it (game time): its own floating then left to the waves. */
    private long onWave = Long.MIN_VALUE;

    protected FloatingToy(EntityType<?> type, Level level) {
        super(type, level);
    }

    /** It, as an item again. */
    protected abstract ItemStack item();

    /** How high it sits on the water (blocks over the surface - below 0: sunk in a little). */
    public abstract double floatHeight();

    /** How hard a wave machine's waves carry it (1: as a boat). */
    public abstract double waveCarry();

    /** A wave machine lifting it with its waves now. */
    public void rodeWave(long now) {
        onWave = now + 2;
    }

    public boolean onWave() {
        return level().getGameTime() <= onWave;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    /** (Where it last looked for the water's top, when, and what it found - looked for again as it moves on.) */
    private long surfaceAt = Long.MIN_VALUE, surfaceWhen = Long.MIN_VALUE;
    private double surfaceY = Double.NaN;

    /** The water's surface where it is (y), or NaN: no water here. */
    protected double surface() {
        long here = blockPosition().asLong(), now = level().getGameTime();
        // (the same block as last time, not long since: the same water - poured in or out, it's seen within a second)
        if (here == surfaceAt && now - surfaceWhen < 20 && now >= surfaceWhen) return surfaceY;
        surfaceAt = here;
        surfaceWhen = now;
        surfaceY = Double.NaN;
        for (int dy = 1; dy >= -1; dy--) {
            var p = blockPosition().above(dy);
            FluidState f = level().getFluidState(p);
            if (f.is(FluidTags.WATER) && !level().getFluidState(p.above()).is(FluidTags.WATER)) {
                surfaceY = p.getY() + f.getHeight(level(), p);
                break;
            }
        }
        return surfaceY;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        drift();
        if (getY() < level().getMinBuildHeight() - 32) discard();
    }

    /** (Server) how it moves this tick: on a wave, floating, or on the ground. */
    protected void drift() {
        Vec3 v = getDeltaMovement();
        double top = surface();
        boolean wet = !Double.isNaN(top) && getY() < top + 0.5;
        if (onWave()) {
            // (the wave machine set its rise and fall, and its carry: just moved as it says, slowing a little)
            move(MoverType.SELF, v);
            setDeltaMovement(v.x * 0.95, v.y * 0.9, v.z * 0.95);
        } else if (wet) {
            // floating: drawn to sit at the surface, bobbing a little; drifting, slowing
            double want = top + floatHeight() + Math.sin(tickCount * 0.12 + getId()) * 0.012;
            double vy = (v.y + (want - getY()) * 0.12) * 0.75;
            move(MoverType.SELF, new Vec3(v.x, vy, v.z));
            setDeltaMovement(v.x * 0.92, vy, v.z * 0.92);
        } else {
            move(MoverType.SELF, v.add(0, -0.04, 0));
            Vec3 now = getDeltaMovement();
            double slow = onGround() ? groundSlide() : 0.98;
            setDeltaMovement(now.x * slow, (now.y - 0.04) * 0.98, now.z * slow);
        }
    }

    /** How much of its speed it keeps a tick sliding on the ground. */
    protected double groundSlide() {
        return 0.6;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && !isRemoved()) {
            if (!(source.getEntity() instanceof Player p && p.isCreative())) spawnAtLocation(item());
            discard();
        }
        return true;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    /** Put down where looked at: on water (its surface) or on top of a block. */
    public static boolean place(Level level, Player player, InteractionHand hand, FloatingToy toy) {
        var hit = player.pick(player.blockInteractionRange(), 1.0F, true);
        if (!(hit instanceof net.minecraft.world.phys.BlockHitResult b) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return false;
        Vec3 at = b.getLocation();
        if (!level.getFluidState(b.getBlockPos()).is(FluidTags.WATER) && b.getDirection() != net.minecraft.core.Direction.UP) {
            at = at.add(Vec3.atLowerCornerOf(b.getDirection().getNormal()).scale(0.3));
        }
        toy.moveTo(at.x, at.y, at.z, player.getYRot(), 0.0F);
        if (!level.noCollision(toy, toy.getBoundingBox())) return false;
        if (!level.isClientSide) level.addFreshEntity(toy);
        return true;
    }
}
