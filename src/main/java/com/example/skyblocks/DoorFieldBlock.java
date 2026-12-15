package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The rest of a door that's stretched to fill the hole it was put in: one of these in each of the hole's other blocks. It's
 * nothing to look at by itself (the door draws its effect across the whole hole); it gets in the way as the door does, and
 * passes on to the door whatever's done to it - using it, breaking it, powering it, walking into it.
 */
public class DoorFieldBlock extends BaseEntityBlock {
    public enum Solid implements StringRepresentable {
        /** A thin wall down its middle, shut. */
        SLAB,
        /** A whole block, shut (the hidden door). */
        FULL,
        /** Never (water, vines). */
        NONE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final EnumProperty<Solid> SOLID = EnumProperty.create("solid", Solid.class);
    private static final VoxelShape SLAB_Z = box(0, 0, 6.5, 16, 16, 9.5), SLAB_X = box(6.5, 0, 0, 9.5, 16, 16);

    public DoorFieldBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(SOLID, Solid.SLAB));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(DoorFieldBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN, SOLID);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DoorFieldBlockEntity(pos, state);
    }

    /** The door this is part of (its bottom half), or null if it's gone. */
    @Nullable
    static BlockPos door(BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof DoorFieldBlockEntity field && field.door() != null) {
            BlockPos d = field.door();
            BlockState s = level.getBlockState(d);
            if (s.getBlock() instanceof ShaderDoorBlock && s.getValue(ShaderDoorBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) {
                return d;
            }
        }
        return null;
    }

    // ---- shapes ----

    private static VoxelShape slab(BlockState state) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SLAB_Z : SLAB_X;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(SOLID) == Solid.FULL && !state.getValue(OPEN) ? Shapes.block() : slab(state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(OPEN)) {
            return Shapes.empty();
        }
        return switch (state.getValue(SOLID)) {
            case SLAB -> slab(state);
            case FULL -> Shapes.block();
            case NONE -> Shapes.empty();
        };
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return type != PathComputationType.WATER && (state.getValue(OPEN) || state.getValue(SOLID) == Solid.NONE);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    // ---- passed on to the door ----

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos d = door(level, pos);
        return d == null ? InteractionResult.PASS : level.getBlockState(d).useWithoutItem(level, player, hit.withPosition(d));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos d = door(level, pos);
        return d == null ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION : level.getBlockState(d).useItemOn(stack, level, player, hand, hit.withPosition(d));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        BlockPos d = door(level, pos);
        if (d != null && level.getBlockState(d).getBlock() instanceof ShaderDoorBlock door) {
            door.checkPower(level, d);
        }
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        BlockPos d = door(level, pos);
        if (d != null && level.getBlockState(d).getBlock() instanceof ShaderDoorBlock door) {
            door.inside(state, level, pos, entity);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos d = level.isClientSide ? null : door(level, pos);
        if (d != null && player.isCreative()) {
            // (broken in creative: the door goes, nothing dropped)
            BlockState door = level.getBlockState(d);
            level.setBlock(d, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            level.levelEvent(player, 2001, d, Block.getId(door));
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** Gone (broken, blown up): the whole door goes, dropping itself. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!level.isClientSide && !now.is(this)) {
            BlockPos d = door(level, pos);
            if (d != null) {
                level.destroyBlock(d, true);
            }
        }
        super.onRemove(state, level, pos, now, moving);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        BlockPos d = door(level, pos);
        return d == null ? ItemStack.EMPTY : new ItemStack(level.getBlockState(d).getBlock());
    }
}
