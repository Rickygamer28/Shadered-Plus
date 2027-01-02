package com.example.skyblocks;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A beach ball: light, bouncy. Hit it and it flies off the way you look; walk into it and it's bumped along; it bounces
 * off the ground and walls, floats on water (a wave machine's waves carry it) and cats bat it about on the ground.
 * Sneak-right-click to pick it up.
 */
public class BeachBallEntity extends FloatingToy implements BattableToy {
    /** Client: how far it's rolled and about which axis (for its spin). */
    public float roll, rollO, axisX = 1.0F, axisZ;
    private int bumpWait;

    public BeachBallEntity(EntityType<? extends BeachBallEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected ItemStack item() {
        return new ItemStack(ModItems.BEACH_BALL.get());
    }

    @Override
    public double floatHeight() {
        return -0.12;
    }

    @Override
    public double waveCarry() {
        return 1.4;
    }

    @Override
    public void tick() {
        super.tick();
        if (bumpWait > 0) bumpWait--;
        if (level().isClientSide) {
            // (its spin: rolling along the way it goes - slower in the air, where it just turns over)
            double dx = getX() - xo, dz = getZ() - zo, d = Math.sqrt(dx * dx + dz * dz);
            rollO = roll;
            if (d > 1.0E-4) {
                roll += (float) (d / 0.25 * (onGround() || isInWater() ? 1.0 : 0.6));
                axisX = (float) (dz / d);
                axisZ = (float) (-dx / d);
            }
        }
    }

    @Override
    protected void drift() {
        double top = surface();
        if (onWave() || !Double.isNaN(top) && getY() < top + 0.2) {
            super.drift(); // (on the water: floating, bobbing, drifting)
            return;
        }
        Vec3 before = getDeltaMovement().add(0, -0.03, 0); // (light: it falls slowly)
        setDeltaMovement(before); // (its fall kept: what it hits takes from this)
        move(MoverType.SELF, before);
        Vec3 now = getDeltaMovement();
        if (horizontalCollision) {
            // (off a wall: back the other way)
            now = new Vec3(Math.abs(getX() - xo) < Math.abs(before.x) * 0.5 ? -before.x * 0.7 : now.x, now.y,
                    Math.abs(getZ() - zo) < Math.abs(before.z) * 0.5 ? -before.z * 0.7 : now.z);
        }
        if (verticalCollision && before.y < 0) {
            double up = -before.y * 0.72;
            now = new Vec3(now.x * 0.9, up > 0.06 ? up : 0, now.z * 0.9);
            if (up > 0.06) playSound(SoundEvents.SLIME_BLOCK_HIT, (float) Math.min(0.5, up * 1.5), 1.5F);
        } else if (verticalCollision && before.y > 0) {
            now = new Vec3(now.x, -before.y * 0.5, now.z); // (off a ceiling)
        }
        if (onGround()) now = new Vec3(now.x * 0.93, now.y, now.z * 0.93);
        setDeltaMovement(now.x * 0.99, now.y * 0.98, now.z * 0.99);
    }

    /** Hit: it flies off the way you look (it doesn't break). */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source)) return false;
        if (!level().isClientSide && source.getEntity() != null) {
            Entity by = source.getEntity();
            Vec3 look = by.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z);
            flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 0) : flat.normalize();
            double up = Math.max(0.35, look.y * 0.6 + 0.4);
            setDeltaMovement(flat.x * 0.55, up, flat.z * 0.55);
            hasImpulse = true;
            hurtMarked = true;
            playSound(SoundEvents.SLIME_BLOCK_HIT, 0.6F, 1.3F);
        }
        return true;
    }

    /** Walked into: bumped along, a little up. */
    @Override
    public void push(Entity other) {
        if (level().isClientSide || bumpWait > 0 || other instanceof BeachBallEntity || other.isPassengerOfSameVehicle(this)) return;
        Vec3 away = position().subtract(other.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1.0E-4) return;
        Vec3 dir = away.normalize();
        double speed = Math.max(0.18, other.getDeltaMovement().horizontalDistance() * 1.6);
        setDeltaMovement(getDeltaMovement().add(dir.x * speed, 0.18, dir.z * speed));
        hasImpulse = true;
        bumpWait = 6;
        playSound(SoundEvents.SLIME_BLOCK_STEP, 0.3F, 1.6F);
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    @Override
    public void bat(double x, double y, double z) {
        setDeltaMovement(getDeltaMovement().add(x * 1.2, y + 0.12, z * 1.2));
        hasImpulse = true;
        playSound(SoundEvents.SLIME_BLOCK_STEP, 0.3F, 1.7F);
    }

    @Override
    public boolean still() {
        return getDeltaMovement().horizontalDistanceSqr() < 0.0004 && onGround();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (!player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            if (!player.getInventory().add(item())) spawnAtLocation(item());
            playSound(SoundEvents.ITEM_PICKUP, 0.3F, 1.1F);
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}
