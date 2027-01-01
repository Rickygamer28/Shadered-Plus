package com.example.skyblocks;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * A photo booth at work (PhotoBoothBlock): for whoever started it, four shots three seconds apart, each taken from its
 * lens looking out over its front (TripodPayloads.Shoot, parts 0 .. 3: their client makes the four into one strip and
 * sends it, printed as from here - PhotoPayloads). Stopped if they walk off. Its clients know when each shot is, for its
 * lamps and flash (client/PhotoBoothRenderer).
 */
public class PhotoBoothBlockEntity extends BlockEntity implements PhotoSource {
    public static final int SHOTS = 4, APART = 60;
    /** Game time the session began (-1: not going), who for; who it last went off for, and when. */
    private long startedAt = -1;
    @Nullable
    private UUID user;
    @Nullable
    private UUID firedFor;
    private long firedAt;

    public PhotoBoothBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PHOTO_BOOTH.get(), pos, state);
    }

    public long startedAt() {
        return startedAt;
    }

    /** (Client) When its last session ended (its last shot's flash fading after it). */
    public long endedAt = Long.MIN_VALUE / 2;

    /** Where its shots are taken from: its lens, in the front of its upper half. */
    public Vec3 eye() {
        Direction f = getBlockState().getValue(PhotoBoothBlock.FACING);
        return Vec3.atBottomCenterOf(worldPosition).add(0, 1.45, 0).add(f.getStepX() * 0.52, 0, f.getStepZ() * 0.52);
    }

    public void start(ServerPlayer p) {
        if (startedAt >= 0) {
            p.displayClientMessage(Component.translatable("message.skyblocks.photo_booth.busy").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
            return;
        }
        if (!p.getAbilities().instabuild && !p.getInventory().contains(new ItemStack(Items.PAPER))) {
            p.displayClientMessage(Component.translatable("message.skyblocks.camera.paper").withStyle(net.minecraft.ChatFormatting.RED), true);
            return;
        }
        user = p.getUUID();
        startedAt = level.getGameTime();
        p.displayClientMessage(Component.translatable("message.skyblocks.photo_booth.smile").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
        changed();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PhotoBoothBlockEntity be) {
        if (be.startedAt < 0) return;
        long t = level.getGameTime() - be.startedAt;
        ServerPlayer p = be.user == null ? null : level.getServer().getPlayerList().getPlayer(be.user);
        if (p == null || p.level() != level || p.distanceToSqr(Vec3.atCenterOf(pos)) > 7 * 7 || t > APART * SHOTS + 40) { // (walked off: stopped)
            be.startedAt = -1;
            be.changed();
            return;
        }
        int k = (int) (t / APART);
        long into = t % APART;
        if (k < SHOTS && into == APART - 1) { // a shot
            Vec3 eye = be.eye();
            Direction f = state.getValue(PhotoBoothBlock.FACING);
            be.firedFor = p.getUUID();
            be.firedAt = level.getGameTime();
            level.playSound(null, pos, SoundEvents.SPYGLASS_STOP_USING, SoundSource.BLOCKS, 1.0F, 1.9F);
            PacketDistributor.sendToPlayer(p, new TripodPayloads.Shoot(pos, eye.x, eye.y, eye.z, f.toYRot(), -3.0F, PhotoFilters.NONE, PhotoShapes.STRIP, k));
            if (k == SHOTS - 1) {
                be.startedAt = -1;
                be.changed();
            }
        } else if (k < SHOTS && (into == APART - 41 || into == APART - 21)) { // (a beep a second before each)
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.6F, 1.4F);
        }
    }

    @Override
    public boolean firedFor(ServerPlayer p) {
        return p.getUUID().equals(firedFor) && level.getGameTime() - firedAt < 200;
    }

    @Override
    public void printed() {
        firedFor = null;
        level.playSound(null, worldPosition, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.BLOCKS, 1.0F, 0.9F);
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("started", startedAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        long was = startedAt;
        startedAt = tag.contains("started") ? tag.getLong("started") : -1;
        if (level != null && level.isClientSide && was >= 0 && startedAt < 0) endedAt = level.getGameTime();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("started", startedAt);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
