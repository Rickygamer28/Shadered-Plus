package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A turntable: put a burned record on it and it plays - its platter turning, its arm on the record, the cover on a
 * stand behind. Right-click: the next track (an album), or pause and play (a song). Sneak and right-click: the record
 * taken off.
 */
public class TurntableBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<TurntableBlock> CODEC = simpleCodec(TurntableBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** (A record changer: at a record's end, the next one from a record crate beside it - off, it plays through once and stops.) */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty CHANGER =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("changer");
    private static final VoxelShape SHAPE = Block.box(0.5, 0, 1.5, 15.5, 5, 14.5);
    private static final VoxelShape SHAPE_X = Block.box(1.5, 0, 0.5, 14.5, 5, 15.5);

    public TurntableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CHANGER, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CHANGER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SHAPE : SHAPE_X;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(CHANGER);
    }

    @Override
    public String settingsKey() {
        return "turntable";
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.CLOCK)) {
            if (level.isClientSide) {
                com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!stack.is(ModItems.BURNED_RECORD.get()) || !(level.getBlockEntity(pos) instanceof TurntableBlockEntity tt)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!tt.record().isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; // (one on it already: taken off first)
        }
        if (!level.isClientSide) {
            tt.setRecord(stack.copyWithCount(1), player.getGameProfile().getName());
            if (!player.getAbilities().instabuild) stack.shrink(1);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.8F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof TurntableBlockEntity tt) || tt.record().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) {
                ItemStack off = tt.record();
                tt.setRecord(ItemStack.EMPTY, "");
                if (!player.getInventory().add(off)) player.drop(off, false);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 0.8F);
            } else {
                ModComponents.Burned b = tt.record().get(ModComponents.RECORD.get());
                if (b != null && b.tracks().size() > 1) {
                    tt.goTo(tt.item(), tt.item() + 1);
                    player.displayClientMessage(Component.translatable("message.skyblocks.turntable.next"), true);
                } else {
                    tt.play(tt.paused());
                    player.displayClientMessage(Component.translatable(tt.paused() ? "message.skyblocks.turntable.paused" : "message.skyblocks.turntable.playing"), true);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof TurntableBlockEntity tt && !tt.record().isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, tt.record());
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TurntableBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.turntable").withStyle(ChatFormatting.GRAY));
    }
}
