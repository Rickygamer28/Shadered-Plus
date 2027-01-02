package com.example.skyblocks;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A surfboard: right-click to stand on it (sneak to step off). On a wave machine's pool the waves carry it along - far
 * harder than a boat - and it turns to the way its rider looks, carving across the wave; on still water it drifts.
 */
public class SurfboardEntity extends FloatingToy {
    public SurfboardEntity(EntityType<? extends SurfboardEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected ItemStack item() {
        return new ItemStack(ModItems.SURFBOARD.get());
    }

    @Override
    public double floatHeight() {
        return -0.02;
    }

    @Override
    public double waveCarry() {
        return 2.6;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive() || isVehicle()) return InteractionResult.PASS;
        if (!level().isClientSide) player.startRiding(this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty();
    }

    /** Stood on, not sat in. */
    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float scale) {
        return new Vec3(0.0, 0.1, 0.0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        Entity rider = getFirstPassenger();
        if (rider != null) {
            // (the board turning to its rider's look, and what speed it has along the water turning with it: carving)
            float want = rider.getYRot();
            float turn = net.minecraft.util.Mth.wrapDegrees(want - getYRot());
            setYRot(getYRot() + net.minecraft.util.Mth.clamp(turn, -6.0F, 6.0F));
            Vec3 v = getDeltaMovement();
            // (paddled along with forward held, on still water: slowly)
            if (rider instanceof Player p && p.zza > 0 && !onWave() && !Double.isNaN(surface())) {
                double yaw0 = Math.toRadians(getYRot());
                double sp = Math.sqrt(v.x * v.x + v.z * v.z);
                if (sp < 0.12) v = v.add(-Math.sin(yaw0) * 0.008, 0, Math.cos(yaw0) * 0.008);
                setDeltaMovement(v);
            }
            double speed = Math.sqrt(v.x * v.x + v.z * v.z);
            if (speed > 0.02) {
                double yaw = Math.toRadians(getYRot());
                double fx = -Math.sin(yaw), fz = Math.cos(yaw);
                double k = onWave() ? 0.25 : 0.08;
                double nx = v.x * (1 - k) + fx * speed * k, nz = v.z * (1 - k) + fz * speed * k;
                double len = Math.sqrt(nx * nx + nz * nz);
                if (len > 1.0e-4) setDeltaMovement(nx / len * speed, v.y, nz / len * speed);
            }
        }
    }
}
