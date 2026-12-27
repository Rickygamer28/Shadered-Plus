package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A pull-down projector screen: a roller case high on a wall (a row of them side by side is one wider screen, up to
 * 12). When a playing Projector throws its picture onto the wall under it, its white screen rolls down - the picture
 * then fitted onto it, black-edged, as in a cinema - and rolls back up when the projector stops (client/ProjectorScreenRenderer).
 */
public class ProjectorScreenBlock extends BaseEntityBlock {
    public static final MapCodec<ProjectorScreenBlock> CODEC = simpleCodec(ProjectorScreenBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final int MAX_W = 12;
    /** The case, against the wall behind it (the model's facing north: its back at the south side). */
    private static final VoxelShape[] SHAPES = {
            Block.box(0, 12, 12, 16, 16, 16), // north
            Block.box(0, 12, 0, 16, 16, 4), // south
            Block.box(12, 12, 0, 16, 16, 16), // west
            Block.box(0, 12, 0, 4, 16, 16)}; // east

    public ProjectorScreenBlock(Properties properties) {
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
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SHAPES[1];
            case WEST -> SHAPES[2];
            case EAST -> SHAPES[3];
            default -> SHAPES[0];
        };
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // (against the side of another one: the way it faces - the row goes on; against a wall: facing out of it)
        Direction face = context.getClickedFace();
        BlockState against = context.getLevel().getBlockState(context.getClickedPos().relative(face.getOpposite()));
        if (against.is(this)) {
            return defaultBlockState().setValue(FACING, against.getValue(FACING));
        }
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite());
    }

    /** As you look at it, to your right. */
    public static Direction right(Direction facing) {
        return facing.getCounterClockWise();
    }

    /** Whether this is the first of its row (its left end, as you look at it): the one that draws the screen. */
    public static boolean isAnchor(BlockGetter level, BlockPos pos, Direction facing) {
        BlockState left = level.getBlockState(pos.relative(right(facing).getOpposite()));
        return !(left.getBlock() instanceof ProjectorScreenBlock && left.getValue(FACING) == facing);
    }

    /** How many in its row, from this one rightwards (up to MAX_W). */
    public static int width(BlockGetter level, BlockPos pos, Direction facing) {
        int w = 1;
        while (w < MAX_W) {
            BlockState s = level.getBlockState(pos.relative(right(facing), w));
            if (!(s.getBlock() instanceof ProjectorScreenBlock) || s.getValue(FACING) != facing) break;
            w++;
        }
        return w;
    }

    /** How far down its screen reaches when down (blocks): 16:9 to its width. */
    public static float drop(int width) {
        return Math.max(1.0F, width * 9 / 16.0F);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ProjectorScreenBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.projector_screen").withStyle(ChatFormatting.GRAY));
    }
}
