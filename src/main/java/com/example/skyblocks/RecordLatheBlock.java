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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A record lathe: put a blank record on its platter, right-click to choose what to cut (a link, or a song found), and
 * it cuts it - the platter turning, the cutting head crossing the record, shavings curling off it, the sound's wave on
 * its little screen. Ten seconds later, take the record off. Sneak and right-click: whatever's on it taken off.
 */
public class RecordLatheBlock extends BaseEntityBlock {
    /** (A picture disc's blank: white.) */
    public static final int PICTURE_BLANK = 0xF2F2F2;
    public static final MapCodec<RecordLatheBlock> CODEC = simpleCodec(RecordLatheBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape[] SHAPES = new VoxelShape[4];

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            VoxelShape body = Block.box(0.8, 0, 1.8, 15.2, 6.5, 14.2);
            VoxelShape screen = switch (d) {
                case NORTH -> Block.box(0.8, 6, 11.8, 4.6, 12, 13.4);
                case SOUTH -> Block.box(11.4, 6, 2.6, 15.2, 12, 4.2);
                case EAST -> Block.box(2.6, 6, 0.8, 4.2, 12, 4.6);
                default -> Block.box(11.8, 6, 11.4, 13.4, 12, 15.2);
            };
            SHAPES[d.get2DDataValue()] = Shapes.or(body, screen);
        }
    }

    public RecordLatheBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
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
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.RECORD_LATHE.get(), RecordLatheBlockEntity::tick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof RecordLatheBlockEntity lathe)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // a dye, a blank on it: the record will be cut on vinyl of that colour
        if (stack.getItem() instanceof net.minecraft.world.item.DyeItem dye && lathe.record().is(ModItems.BLANK_RECORD.get()) && !lathe.cutting()) {
            if (!level.isClientSide) {
                ItemStack blank = lathe.record().copy();
                blank.set(ModComponents.VINYL.get(), dye.getDyeColor().getTextureDiffuseColor() & 0xFFFFFF);
                lathe.setRecord(blank);
                if (!player.getAbilities().instabuild) stack.shrink(1);
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // paper, a blank on it: a picture disc - its cover printed across the whole record, under clear vinyl
        if (stack.is(net.minecraft.world.item.Items.PAPER) && lathe.record().is(ModItems.BLANK_RECORD.get()) && !lathe.cutting()
                && !Boolean.TRUE.equals(lathe.record().get(ModComponents.PICTURE.get()))) {
            if (!level.isClientSide) {
                ItemStack blank = lathe.record().copy();
                blank.set(ModComponents.PICTURE.get(), true);
                blank.set(ModComponents.VINYL.get(), PICTURE_BLANK); // (clear vinyl over white paper, till it's cut)
                lathe.setRecord(blank);
                if (!player.getAbilities().instabuild) stack.shrink(1);
                level.playSound(null, pos, SoundEvents.VILLAGER_WORK_CARTOGRAPHER, SoundSource.BLOCKS, 1.0F, 1.1F);
                player.displayClientMessage(Component.translatable("message.skyblocks.record_lathe.picture"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // a blank, a cut record on it: a copy cut (the same music, the same cover) - the original handed back
        if (stack.is(ModItems.BLANK_RECORD.get()) && lathe.record().is(ModItems.BURNED_RECORD.get()) && !lathe.cutting()) {
            ModComponents.Burned what = lathe.record().get(ModComponents.RECORD.get());
            if (what == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!level.isClientSide) {
                ItemStack original = lathe.record();
                lathe.setRecord(stack.copyWithCount(1));
                if (!player.getAbilities().instabuild) stack.shrink(1);
                if (!player.getInventory().add(original)) player.drop(original, false);
                lathe.start(what);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.8F);
                player.displayClientMessage(Component.translatable("message.skyblocks.record_lathe.copying"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // a cut record on the empty lathe: there to be copied
        if (stack.is(ModItems.BURNED_RECORD.get()) && lathe.record().isEmpty() && stack.has(ModComponents.RECORD.get())) {
            if (!level.isClientSide) {
                lathe.setRecord(stack.copyWithCount(1));
                if (!player.getAbilities().instabuild) stack.shrink(1);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.8F);
                player.displayClientMessage(Component.translatable("message.skyblocks.record_lathe.to_copy"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!stack.is(ModItems.BLANK_RECORD.get()) || !lathe.record().isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            lathe.setRecord(stack.copyWithCount(1));
            if (!player.getAbilities().instabuild) stack.shrink(1);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.8F);
            player.displayClientMessage(Component.literal("Right-click the lathe to choose what to cut"), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof RecordLatheBlockEntity lathe) || lathe.record().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (lathe.cutting()) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("Cutting... " + Math.round(lathe.progress(0) * 100) + "%"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        boolean blank = lathe.record().is(ModItems.BLANK_RECORD.get());
        if (blank && !player.isShiftKeyDown()) {
            if (level.isClientSide) com.example.skyblocks.client.ClientAccess.openLathe(pos); // (client-only screen, never loaded on a server)
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            ItemStack off = lathe.record();
            lathe.setRecord(ItemStack.EMPTY);
            if (!player.getInventory().add(off)) player.drop(off, false);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.8F, 0.9F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof RecordLatheBlockEntity lathe && !lathe.record().isEmpty()) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, lathe.record());
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RecordLatheBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.record_lathe").withStyle(ChatFormatting.GRAY));
    }
}
