package com.example.skyblocks;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A tripod's camera (TripodBlock): which camera, which way it points, its self-timer (3, 5 or 10 seconds) and, counting
 * down, when it goes off and for whom. Going off, the one who started it is told to take the picture from the camera's
 * place (TripodPayloads.Shoot, client/CameraClient) - it's printed for them as from this tripod (PhotoPayloads).
 */
public class TripodBlockEntity extends BlockEntity {
    /** How near the one who started it must be (blocks): their client draws the world from here. */
    public static final double REACH = 64.0;
    public static final int[] TIMERS = {3, 5, 10};
    /** The camera's middle above the block's bottom (its lens a little in front: eye()). */
    public static final float HEAD_Y = 1.12F;

    private ItemStack camera = ItemStack.EMPTY;
    private float yaw, pitch;
    private int seconds = 5;
    /** Game time it goes off (-1: not counting). */
    private long fireAt = -1;
    @Nullable
    private UUID starter;
    /** Who it last went off for, and when (their picture is printed once, if it comes soon). */
    @Nullable
    private UUID firedFor;
    private long firedAt;

    public TripodBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TRIPOD.get(), pos, state);
    }

    public ItemStack camera() {
        return camera;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    public int seconds() {
        return seconds;
    }

    public long fireAt() {
        return fireAt;
    }

    public boolean counting() {
        return fireAt >= 0;
    }

    public int filter() {
        return PhotoFilters.clamp(camera.getOrDefault(ModComponents.CAMERA_FILTER.get(), 0));
    }

    /** Where the picture's taken from: the lens, in front of the camera's middle. */
    public Vec3 eye() {
        Vec3 look = Vec3.directionFromRotation(pitch, yaw);
        return Vec3.atBottomCenterOf(worldPosition).add(0, HEAD_Y, 0).add(look.scale(0.32));
    }

    public void mount(ItemStack camera, float yaw, float pitch) {
        this.camera = camera;
        this.yaw = Mth.wrapDegrees(yaw);
        this.pitch = Mth.clamp(pitch, -80.0F, 80.0F);
        changed();
    }

    public ItemStack unmount() {
        ItemStack out = camera;
        camera = ItemStack.EMPTY;
        fireAt = -1;
        changed();
        return out;
    }

    public void turn(float degrees) {
        yaw = Mth.wrapDegrees(yaw + degrees);
        changed();
    }

    public void tilt(float degrees) {
        pitch = Mth.clamp(pitch + degrees, -80.0F, 80.0F);
        changed();
    }

    public void setSeconds(int seconds) {
        for (int t : TIMERS) {
            if (t == seconds) {
                this.seconds = seconds;
                changed();
            }
        }
    }

    public void start(ServerPlayer by) {
        starter = by.getUUID();
        fireAt = level.getGameTime() + seconds * 20L;
        changed();
    }

    public void cancel() {
        fireAt = -1;
        changed();
    }

    /** Whether it's just gone off for this player (and their picture's not in yet). */
    public boolean firedFor(ServerPlayer p) {
        return p.getUUID().equals(firedFor) && level.getGameTime() - firedAt < 200;
    }

    /** Their picture's in: no second print from the same go. */
    public void printed() {
        firedFor = null;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TripodBlockEntity be) {
        if (be.fireAt < 0) {
            return;
        }
        long left = be.fireAt - level.getGameTime();
        if (left <= 0) {
            be.fire((ServerLevel) level);
            return;
        }
        // a beep a second, then quicker for the last one
        if (left % 20 == 0 || (left < 20 && left % 5 == 0)) {
            float pitch = left < 20 ? 2.0F : 1.4F;
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.6F, pitch);
        }
    }

    private void fire(ServerLevel level) {
        fireAt = -1;
        level.playSound(null, worldPosition, SoundEvents.SPYGLASS_STOP_USING, SoundSource.BLOCKS, 1.0F, 1.8F);
        ServerPlayer p = starter == null ? null : level.getServer().getPlayerList().getPlayer(starter);
        if (p != null && p.level() == level && !camera.isEmpty() && worldPosition.distToCenterSqr(p.position()) <= REACH * REACH) {
            firedFor = p.getUUID();
            firedAt = level.getGameTime();
            Vec3 eye = eye();
            PacketDistributor.sendToPlayer(p, new TripodPayloads.Shoot(worldPosition, eye.x, eye.y, eye.z, yaw, pitch, filter()));
        }
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!camera.isEmpty()) {
            tag.put("camera", camera.save(registries));
        }
        tag.putFloat("yaw", yaw);
        tag.putFloat("pitch", pitch);
        tag.putInt("seconds", seconds);
        tag.putLong("fireAt", fireAt);
        if (starter != null) {
            tag.putUUID("starter", starter);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        camera = tag.contains("camera") ? ItemStack.parseOptional(registries, tag.getCompound("camera")) : ItemStack.EMPTY;
        yaw = tag.getFloat("yaw");
        pitch = tag.getFloat("pitch");
        seconds = tag.contains("seconds") ? tag.getInt("seconds") : 5;
        fireAt = tag.contains("fireAt") ? tag.getLong("fireAt") : -1;
        starter = tag.hasUUID("starter") ? tag.getUUID("starter") : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
