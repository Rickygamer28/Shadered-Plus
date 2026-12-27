package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Where someone sits in a gaming chair: an unseen seat they ride, gone the moment they get up (or the chair does).
 * Getting up: sneak, as from anything ridden - stood back up beside the chair, in front of it.
 */
public class ChairSeatEntity extends Entity {
    public ChairSeatEntity(EntityType<? extends ChairSeatEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** Whether someone already sits in the chair here. */
    public static boolean taken(Level level, BlockPos pos) {
        return !level.getEntitiesOfClass(ChairSeatEntity.class, new AABB(pos), s -> s.isVehicle()).isEmpty();
    }

    public static void sit(Level level, BlockPos pos, Direction facing, Player player) {
        ChairSeatEntity s = new ChairSeatEntity(ModEntities.CHAIR_SEAT.get(), level);
        s.setPos(pos.getX() + 0.5, pos.getY() + SEAT_Y, pos.getZ() + 0.5);
        s.setYRot(facing.toYRot());
        level.addFreshEntity(s);
        player.startRiding(s, true);
        player.setYRot(facing.toYRot());
        player.setYHeadRot(facing.toYRot());
        GamingChairBlock.setOccupied(level, pos, true); // (its seat now turns with them)
    }

    /** The seat's own height (blocks above the chair's block): its riders' hips on the cushion. */
    public static final double SEAT_Y = GamingChairBlock.SEAT - 0.18;

    /** The chair it's in. */
    public BlockPos chair() {
        return BlockPos.containing(getX(), getY() - SEAT_Y + 0.01, getZ());
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && (!isVehicle() || !(level().getBlockState(chair()).getBlock() instanceof GamingChairBlock))) {
            GamingChairBlock.setOccupied(level(), chair(), false); // (its seat back as it stands)
            ejectPassengers();
            discard();
        }
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return Vec3.ZERO;
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        // (stood up in front of the chair - or on it, if that's blocked)
        BlockPos at = chair();
        BlockState st = level().getBlockState(at);
        if (st.getBlock() instanceof GamingChairBlock) {
            BlockPos front = at.relative(st.getValue(GamingChairBlock.FACING));
            if (level().getBlockState(front).getCollisionShape(level(), front).isEmpty()
                    && level().getBlockState(front.above()).getCollisionShape(level(), front.above()).isEmpty()) {
                return Vec3.atBottomCenterOf(front);
            }
        }
        return new Vec3(getX(), at.getY() + 1.0, getZ());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean shouldBeSaved() {
        return false; // (nobody's sitting after a reload)
    }

    @Override
    public boolean isPickable() {
        return false;
    }
}
