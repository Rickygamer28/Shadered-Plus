package com.example.skyblocks;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** A rubber duck: it floats and bobs (on a wave pool, rides its waves); right-click it and it squeaks; sneak: pick it up. */
public class RubberDuckEntity extends FloatingToy implements BattableToy {
    /** Client: when it was last squeezed (its squash, and a little spin). */
    public long squeezedAt = Long.MIN_VALUE;

    public RubberDuckEntity(EntityType<? extends RubberDuckEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected ItemStack item() {
        return new ItemStack(ModItems.RUBBER_DUCK.get());
    }

    @Override
    public double floatHeight() {
        return -0.06;
    }

    @Override
    public double waveCarry() {
        return 0.8;
    }

    /** A cat's paw: it skids off, squeaking. */
    @Override
    public void bat(double x, double y, double z) {
        setDeltaMovement(getDeltaMovement().add(x, y, z));
        hasImpulse = true;
        playSound(SoundEvents.CHICKEN_HURT, 0.35F, 1.9F + random.nextFloat() * 0.2F);
        level().broadcastEntityEvent(this, (byte) 60);
    }

    @Override
    public boolean still() {
        return getDeltaMovement().horizontalDistanceSqr() < 0.0004 && onGround();
    }

    @Override
    protected double groundSlide() {
        return 0.8; // (smooth rubber: it skids a little way)
    }

    @Override
    public void tick() {
        super.tick();
        // (skidding along the ground: spinning round as it goes)
        if (onGround() && !isInWater()) {
            double sp = getDeltaMovement().horizontalDistance();
            if (sp > 0.02) setYRot(getYRot() + (float) (sp * 55.0));
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            if (!level().isClientSide) {
                if (!player.getInventory().add(item())) spawnAtLocation(item());
                playSound(SoundEvents.ITEM_PICKUP, 0.3F, 1.3F);
                discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (level().isClientSide) {
            squeezedAt = level().getGameTime();
        } else {
            playSound(SoundEvents.CHICKEN_HURT, 0.5F, 1.9F + random.nextFloat() * 0.2F); // (squeak)
            level().broadcastEntityEvent(this, (byte) 60);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 60) squeezedAt = level().getGameTime(); // (squeezed: for everyone near)
        else super.handleEntityEvent(id);
    }
}
