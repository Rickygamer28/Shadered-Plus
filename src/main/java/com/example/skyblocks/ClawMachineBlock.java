package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A claw machine, two blocks tall: a glass case of plushies (client/ClawMachineRenderer). Right-click with a gold
 * nugget to play (free in creative): steer the claw, drop it, and whatever it brings to the chute is yours.
 */
public class ClawMachineBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<ClawMachineBlock> CODEC = simpleCodec(ClawMachineBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    /** How firmly the claw holds: easy, normal, hard. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty GRIP =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("grip", 0, 2);
    /** What a go costs: free, one gold nugget, three. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty PRICE =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("price", 0, 2);
    private static final int[] NUGGETS = {0, 1, 3};

    /** How many gold nuggets a go costs here. */
    public static int price(BlockState state) {
        return state.hasProperty(PRICE) ? NUGGETS[state.getValue(PRICE)] : 1;
    }

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(GRIP, PRICE);
    }

    @Override
    public String settingsKey() {
        return "claw_machine";
    }

    /** Both halves set alike. */
    @Override
    public void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        BlockPos base = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        for (BlockPos p : new BlockPos[] {base, base.above()}) {
            BlockState s = level.getBlockState(p);
            if (s.is(this)) level.setBlock(p, s.setValue(GRIP, changed.getValue(GRIP)).setValue(PRICE, changed.getValue(PRICE)), Block.UPDATE_ALL);
        }
    }

    /** A prize won (event 1): its lights flash. */
    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id == 1) {
            if (level.isClientSide && level.getBlockEntity(pos) instanceof ClawMachineBlockEntity be) be.wonAt = level.getGameTime();
            return true;
        }
        return super.triggerEvent(state, level, pos, id, param);
    }
    private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 16.0, 15.0);

    public ClawMachineBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER).setValue(GRIP, 1).setValue(PRICE, 1));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF, GRIP, PRICE);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        return pos.getY() < level.getMaxBuildHeight() - 1 && level.getBlockState(pos.above()).canBeReplaced(context)
                ? defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()) : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (dir.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (dir == Direction.UP)
                && (!next.is(this) || next.getValue(HALF) == half)) {
            return Blocks.AIR.defaultBlockState(); // (the other half is gone)
        }
        return state;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockPos below = pos.below();
            if (level.getBlockState(below).is(this)) {
                if (player.isCreative()) {
                    level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                } else {
                    level.destroyBlock(below, true, player); // (the cabinet drops from its lower half)
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                  net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        boolean coin = stack.is(net.minecraft.world.item.Items.GOLD_NUGGET);
        int price = price(state);
        if (!coin && !player.getAbilities().instabuild || price == 0) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; // (free: played with any hand)
        }
        if (coin && stack.getCount() < price && !player.getAbilities().instabuild) { // (not enough for a go)
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.skyblocks.claw_coins", price), true);
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        BlockPos base = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openClawMachine(base);
        } else if (level.getBlockEntity(base) instanceof ClawMachineBlockEntity be) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(price);
            }
            be.addCredit(player);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.CHAIN_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.6F);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) { // (sneak: its settings - grip and price)
            if (level.isClientSide) com.example.skyblocks.client.ClientAccess.openSettings(pos);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (player.getAbilities().instabuild || price(state) == 0) { // (free in creative, or set free)
            BlockPos base = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
            if (level.isClientSide) {
                com.example.skyblocks.client.ClientAccess.openClawMachine(base);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            player.displayClientMessage(price(state) > 1 ? Component.translatable("message.skyblocks.claw_coins", price(state))
                    : Component.translatable("message.skyblocks.claw_coin"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new ClawMachineBlockEntity(pos, state) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.claw_machine").withStyle(ChatFormatting.GRAY));
    }
}
