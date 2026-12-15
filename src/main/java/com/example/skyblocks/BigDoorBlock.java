package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A big door, 3 by 3 blocks (client/BigDoorRenderer draws it all, from its bottom middle block's entity): the blast
 * door (two heavy halves split corner to corner, sliding apart into its frame, warning lights going round, steam) and
 * the iris door (a round door whose blades turn open like a camera's shutter). Opened by hand or by a redstone signal
 * to any of its blocks. PART: where in it this block is, x + 3 y (x from the left as you look at its front, y up);
 * part 1 (the bottom middle, where it was placed) has its block entity, and drops it.
 */
public class BigDoorBlock extends BaseEntityBlock {
    public enum Kind { BLAST, IRIS }

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static final int BASE = 1;

    private final Kind kind;

    public BigDoorBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(PART, BASE).setValue(OPEN, false).setValue(POWERED, false));
    }

    public Kind kind() {
        return kind;
    }


    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, OPEN, POWERED);
    }

    /** Your right as you look at its front. */
    public static Direction right(Direction front) {
        return front.getCounterClockWise();
    }

    /** Where part p is, from its base block (part 1). */
    public static BlockPos at(BlockPos base, Direction front, int part) {
        return base.relative(right(front), part % 3 - 1).above(part / 3);
    }

    public static BlockPos base(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        return pos.relative(right(state.getValue(FACING)), 1 - part % 3).below(part / 3);
    }

    // ---- placing, and staying in one piece ----

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction front = context.getHorizontalDirection().getOpposite();
        BlockPos base = context.getClickedPos();
        Level level = context.getLevel();
        if (base.getY() + 2 >= level.getMaxBuildHeight()) {
            return null;
        }
        for (int p = 0; p < 9; p++) {
            BlockPos q = at(base, front, p);
            if (!level.getBlockState(q).canBeReplaced(context) || !level.getWorldBorder().isWithinBounds(q)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, front);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        Direction front = state.getValue(FACING);
        for (int p = 0; p < 9; p++) {
            if (p != BASE) {
                level.setBlock(at(pos, front, p), state.setValue(PART, p), Block.UPDATE_ALL);
            }
        }
    }

    /** The part a neighbour that way should be (or -1: not part of this door). */
    private static int partToward(BlockState state, Direction dir) {
        int part = state.getValue(PART), x = part % 3, y = part / 3;
        Direction right = right(state.getValue(FACING));
        if (dir == Direction.UP) return y < 2 ? part + 3 : -1;
        if (dir == Direction.DOWN) return y > 0 ? part - 3 : -1;
        if (dir == right) return x < 2 ? part + 1 : -1;
        if (dir == right.getOpposite()) return x > 0 ? part - 1 : -1;
        return -1;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        int want = partToward(state, direction);
        if (want >= 0) {
            if (!neighbor.is(this) || neighbor.getValue(PART) != want || neighbor.getValue(FACING) != state.getValue(FACING)) {
                return Blocks.AIR.defaultBlockState(); // (a piece of it gone: all of it goes)
            }
            if (neighbor.getValue(OPEN) != state.getValue(OPEN) || neighbor.getValue(POWERED) != state.getValue(POWERED)) {
                return state.setValue(OPEN, neighbor.getValue(OPEN)).setValue(POWERED, neighbor.getValue(POWERED)); // (opening: all of it)
            }
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(PART) != BASE) {
            BlockPos base = base(pos, state);
            BlockState b = level.getBlockState(base);
            if (b.is(this)) {
                level.setBlock(base, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    // ---- opening ----

    protected InteractionResult useWithoutItem121(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            set(level, pos, state, !state.getValue(OPEN), state.getValue(POWERED), player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (level.isClientSide || block == this) {
            return;
        }
        BlockPos base = base(pos, state);
        Direction front = state.getValue(FACING);
        boolean powered = false;
        for (int p = 0; p < 9 && !powered; p++) {
            powered = level.hasNeighborSignal(at(base, front, p));
        }
        if (powered != state.getValue(POWERED)) {
            set(level, pos, state, powered, powered, null);
        }
    }

    /** Opens or shuts it (this part; the rest follow in updateShape). */
    private void set(Level level, BlockPos pos, BlockState state, boolean open, boolean powered, @Nullable Player by) {
        boolean changed = open != state.getValue(OPEN);
        level.setBlock(pos, state.setValue(OPEN, open).setValue(POWERED, powered), Block.UPDATE_CLIENTS);
        if (!changed) {
            return;
        }
        BlockPos middle = base(pos, state).above();
        level.gameEvent(by, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, middle);
        if (kind == Kind.BLAST) {
            level.playSound(null, middle, open ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1.4F, 0.55F);
            level.playSound(null, middle, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.0F, 0.5F);
            level.playSound(null, middle, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.7F);
            if (level instanceof ServerLevel server) {
                Direction front = state.getValue(FACING);
                for (int side = -1; side <= 1; side += 2) {
                    server.sendParticles(ParticleTypes.CLOUD, middle.getX() + 0.5 + right(front).getStepX() * 1.3 * side + front.getStepX() * 0.4,
                            middle.getY() + 0.5 + side * 1.1, middle.getZ() + 0.5 + right(front).getStepZ() * 1.3 * side + front.getStepZ() * 0.4,
                            10, 0.25, 0.25, 0.25, 0.03);
                }
            }
        } else {
            level.playSound(null, middle, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.2F, 0.7F);
            level.playSound(null, middle, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.0F, 0.6F);
        }
    }

    // ---- shapes ----

    private static final VoxelShape SLAB_Z = box(0, 0, 6, 16, 16, 10), SLAB_X = box(6, 0, 0, 10, 16, 16);

    private VoxelShape slab(BlockState state) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SLAB_Z : SLAB_X;
    }

    /** Open: what's still in the way - nothing of the blast door; the iris door's corners (its round frame). */
    private VoxelShape solid(BlockState state) {
        if (!state.getValue(OPEN)) {
            return slab(state);
        }
        int part = state.getValue(PART);
        boolean corner = part == 0 || part == 2 || part == 6 || part == 8;
        return kind == Kind.IRIS && corner ? slab(state) : Shapes.empty();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape s = solid(state);
        if (!s.isEmpty() || state.getValue(PART) == 4) {
            return s;
        }
        // (open: its frame, to aim at)
        int part = state.getValue(PART), x = part % 3, y = part / 3;
        Direction right = right(state.getValue(FACING));
        boolean z = state.getValue(FACING).getAxis() == Direction.Axis.Z;
        VoxelShape frame = Shapes.empty();
        if (y == 0) frame = Shapes.or(frame, z ? box(0, 0, 6, 16, 2, 10) : box(6, 0, 0, 10, 2, 16));
        if (y == 2) frame = Shapes.or(frame, z ? box(0, 14, 6, 16, 16, 10) : box(6, 14, 0, 10, 16, 16));
        if (x == 0 || x == 2) {
            boolean low = (x == 0) == (right.getAxisDirection() == Direction.AxisDirection.POSITIVE); // (the left edge at the low coordinate?)
            frame = Shapes.or(frame, z ? (low ? box(0, 0, 6, 2, 16, 10) : box(14, 0, 6, 16, 16, 10)) : (low ? box(6, 0, 0, 10, 16, 2) : box(6, 0, 14, 10, 16, 16)));
        }
        return frame;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return solid(state);
    }

    @Override
    public boolean isPathfindable(BlockState state, net.minecraft.world.level.BlockGetter level121, BlockPos pos121, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return type != PathComputationType.WATER && state.getValue(OPEN);
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == BASE ? new SimpleRenderedBlockEntity(ModBlockEntities.BIG_DOOR.get(), pos, state) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.BlockGetter context, List<Component> tooltip, TooltipFlag flag) {
        String id = kind == Kind.BLAST ? "blast_door" : "iris_door";
        tooltip.add(Component.translatable("tooltip.skyblocks." + id).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.big_door.size").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** 1.20.1: one use() - an item first (useItemOn121), then the empty-hand use (useWithoutItem121), as 1.21 does. */
    @Override
    public net.minecraft.world.InteractionResult use(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        return hand == net.minecraft.world.InteractionHand.MAIN_HAND ? useWithoutItem121(state, level, pos, player, hit) : net.minecraft.world.InteractionResult.PASS;
    }
}
