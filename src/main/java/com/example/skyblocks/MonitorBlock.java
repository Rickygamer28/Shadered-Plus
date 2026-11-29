package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * A gaming monitor: a television shaped as a PC monitor - its screen raised on a neck from a base, so it stands on a
 * desk. Monitors side by side make one wide (or curved) screen, each on its own stand; one put on top of another has no
 * stand (STAND false) and its screen fills its block, joining the one below.
 */
public class MonitorBlock extends TelevisionBlock {
    public static final MapCodec<MonitorBlock> MONITOR_CODEC = simpleCodec(MonitorBlock::new);
    public static final BooleanProperty STAND = BooleanProperty.create("stand");
    /** How high a standing monitor's screen starts (its stand below it), in blocks. */
    public static final float LIFT = 4.0F / 16;

    public MonitorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(STAND, true));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return MONITOR_CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(STAND);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState st = super.getStateForPlacement(context);
        return st == null ? null : withStand(st, context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        BlockState st = super.updateShape(state, dir, other, level, pos, otherPos);
        return st.is(this) && dir == Direction.DOWN ? withStand(st, level, pos) : st;
    }

    /** With its stand unless it sits on a monitor facing the same way (then it's part of the screen below). */
    private BlockState withStand(BlockState st, BlockGetter level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        boolean onMonitor = below.is(this) && below.getValue(FACING) == st.getValue(FACING);
        return st.setValue(STAND, !onMonitor);
    }

    /** How high the screen of a wall of these starts: above the stands, if its bottom row has them. */
    public static float lift(BlockState bottom) {
        return bottom.getBlock() instanceof MonitorBlock && bottom.getValue(STAND) ? LIFT : 0;
    }
}
