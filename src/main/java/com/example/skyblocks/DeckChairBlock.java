package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A deck chair: a reclined lounger by the pool to sit back in; dye its fabric any colour. */
public class DeckChairBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<DeckChairBlock> CODEC = simpleCodec(DeckChairBlock::new);
    /** How high you sit in it (blocks over its block). */
    public static final double SEAT_Y = 5.0 / 16 - 0.18;
    private static final VoxelShape[] SHAPES = new VoxelShape[4];

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            // (the seat low, its back rising behind - the north-facing shape turned)
            VoxelShape seat = box(1, 0, 1, 15, 6, 15);
            VoxelShape back = switch (d) {
                case NORTH -> box(2, 6, 11, 14, 13, 16);
                case SOUTH -> box(2, 6, 0, 14, 13, 5);
                case WEST -> box(11, 6, 2, 16, 13, 14);
                default -> box(0, 6, 2, 5, 13, 14);
            };
            SHAPES[d.get2DDataValue()] = Shapes.or(seat, back);
        }
    }

    public DeckChairBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BeachColours.COLOR, DyeColor.LIGHT_BLUE));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BeachColours.COLOR);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return BeachColours.dye(stack, state, level, pos, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && !player.isPassenger() && !player.isShiftKeyDown() && !ChairSeatEntity.taken(level, pos)) {
            ChairSeatEntity.sit(level, pos, state.getValue(FACING), player, SEAT_Y);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.deck_chair").withStyle(ChatFormatting.GRAY));
    }
}
