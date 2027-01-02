package com.example.skyblocks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * An air mattress: right-click it to lie back on it (sneak to get off), drifting about the pool; a wave machine's waves
 * rock it and carry it along. Hold forward to paddle slowly the way you face. Dye it any colour.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID)
public class AirMattressEntity extends FloatingToy {
    private static final EntityDataAccessor<Integer> COLOUR = SynchedEntityData.defineId(AirMattressEntity.class, EntityDataSerializers.INT);
    /** As it comes: sky blue. */
    public static final int BLUE = 0x4FB4E6;
    /** How far from its middle its rider's feet are (their head on its pillow). */
    public static final double FEET = 0.88;

    public AirMattressEntity(EntityType<? extends AirMattressEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOUR, -1);
    }

    public int colour() {
        int c = entityData.get(COLOUR);
        return c < 0 ? BLUE : c;
    }

    public void setColour(int c) {
        entityData.set(COLOUR, c == -1 ? -1 : c & 0xFFFFFF); // (-1: as it comes; a dye's colour comes with its alpha on, below 0)
    }

    @Override
    protected ItemStack item() {
        ItemStack stack = new ItemStack(ModItems.AIR_MATTRESS.get());
        int c = entityData.get(COLOUR);
        if (c >= 0) stack.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(c, true));
        return stack;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("colour")) setColour(tag.getInt("colour"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        int c = entityData.get(COLOUR);
        if (c >= 0) tag.putInt("colour", c);
    }

    @Override
    public double floatHeight() {
        return -0.05;
    }

    @Override
    public double waveCarry() {
        return 1.5;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof net.minecraft.world.item.DyeItem dye) {
            if (!level().isClientSide) {
                setColour(dye.getDyeColor().getTextureDiffuseColor());
                playSound(net.minecraft.sounds.SoundEvents.DYE_USE, 1.0F, 1.0F);
                held.consume(1, player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (player.isSecondaryUseActive() || isVehicle()) return InteractionResult.PASS;
        if (!level().isClientSide) player.startRiding(this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty();
    }

    @Override
    public boolean shouldRiderSit() {
        return false; // (lying back on it - see onTick)
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity entity, EntityDimensions dimensions, float scale) {
        // (their feet towards its foot end, so they lie along it, their head on its pillow at its front)
        return new Vec3(0.0, 0.26, FEET); // (+z here comes out behind it, turned with it)
    }

    @Override
    public void tick() {
        super.tick();
        Entity rider = getFirstPassenger();
        if (rider instanceof Player p) p.setForcedPose(Pose.SLEEPING); // (lying back - either side, as their pose is worked out on both)
        if (level().isClientSide || rider == null) return;
        // (paddled along slowly with forward held, on still water - turning the way they face)
        if (rider instanceof Player p && p.zza > 0 && !onWave() && !Double.isNaN(surface())) {
            setYRot(getYRot() + Mth.clamp(Mth.wrapDegrees(p.getYRot() - getYRot()), -2.5F, 2.5F));
            double yaw = Math.toRadians(getYRot());
            Vec3 v = getDeltaMovement();
            if (v.horizontalDistance() < 0.08) setDeltaMovement(v.add(-Math.sin(yaw) * 0.005, 0, Math.cos(yaw) * 0.005));
        }
    }

    /** Off it (or it's gone): up again. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (p.getForcedPose() == Pose.SLEEPING && !(p.getVehicle() instanceof AirMattressEntity)) p.setForcedPose(null);
    }
}
