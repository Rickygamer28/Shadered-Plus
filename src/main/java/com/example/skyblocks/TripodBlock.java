package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A camera tripod with a self-timer. Right-click it with a camera: the camera's put on it, pointing the way you're looking.
 * Then an empty hand: the timer starts (3, 5 or 10 seconds, beeping) - get in the picture; it's taken from the tripod and
 * printed for you (TripodBlockEntity). Sneak + empty hand: its settings (timer, turn and tilt it, take the camera back).
 */
public class TripodBlock extends BaseEntityBlock {
    public static final MapCodec<TripodBlock> CODEC = simpleCodec(TripodBlock::new);
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 15, 13);

    public TripodBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** A camera: put on it (if it hasn't one), pointing where you look. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                              BlockHitResult hit) {
        if (stack.getItem() instanceof AlbumItem && level.getBlockEntity(pos) instanceof TripodBlockEntity tb && tb.album().isEmpty()) { // (an album: for its time-lapse)
            if (!level.isClientSide) {
                tb.putAlbum(stack.copyWithCount(1));
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.BOOK_PUT, SoundSource.BLOCKS, 1.0F, 1.0F);
                player.displayClientMessage(TripodPayloads.message("album_in"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(stack.getItem() instanceof CameraItem) || !(level.getBlockEntity(pos) instanceof TripodBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!be.camera().isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            be.mount(stack.copyWithCount(1), player.getYRot(), player.getXRot());
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 1.2F);
            player.displayClientMessage(TripodPayloads.message("mounted"), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** An empty hand: the timer started (or stopped); sneaking, its settings. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof TripodBlockEntity be)) {
            return InteractionResult.PASS;
        }
        if (player.isSecondaryUseActive()) {
            if (level.isClientSide) {
                com.example.skyblocks.client.ClientAccess.openTripod(pos); // (client-only class)
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide && player instanceof ServerPlayer p) {
            startOrCancel(be, p);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The timer started for them (they need paper for the print), or stopped if it's counting. */
    static void startOrCancel(TripodBlockEntity be, ServerPlayer p) {
        if (be.counting()) {
            be.cancel();
            p.displayClientMessage(TripodPayloads.message("cancelled"), true);
            return;
        }
        if (be.camera().isEmpty()) {
            p.displayClientMessage(TripodPayloads.message("no_camera"), true);
            return;
        }
        if (!p.getAbilities().instabuild && !p.getInventory().contains(new ItemStack(Items.PAPER))) {
            p.displayClientMessage(TripodPayloads.message("paper"), true);
            return;
        }
        be.start(p);
        p.displayClientMessage(TripodPayloads.message("started", be.seconds()), true);
    }

    /** Its camera dropped with it. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && !level.isClientSide && level.getBlockEntity(pos) instanceof TripodBlockEntity be) {
            if (!be.camera().isEmpty()) Block.popResource(level, pos, be.unmount());
            if (!be.album().isEmpty()) Block.popResource(level, pos, be.takeAlbum()); // (and its album)
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext context, java.util.List<net.minecraft.network.chat.Component> tooltip,
                                net.minecraft.world.item.TooltipFlag flag) {
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.skyblocks.tripod").withStyle(net.minecraft.ChatFormatting.GRAY));
        tooltip.add(net.minecraft.network.chat.Component.translatable("tooltip.skyblocks.tripod.settings").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TripodBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.TRIPOD.get(), TripodBlockEntity::serverTick);
    }
}
