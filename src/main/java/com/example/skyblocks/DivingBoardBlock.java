package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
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
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A diving board: two blocks long, its stand at the pool's edge (FOOT) and its springy board out over the water
 * (HEAD), the way you faced placing it. Land on its end and it throws you up and out, higher each bounce (jump as you
 * land); sneak and it doesn't. The board flexes as it throws (client/DivingBoardRenderer).
 */
public class DivingBoardBlock extends BaseEntityBlock {
    public static final MapCodec<DivingBoardBlock> CODEC = simpleCodec(DivingBoardBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<BedPart> PART = BlockStateProperties.BED_PART;
    /** The board's top (in the block, sixteenths). */
    public static final double TOP = 9.0;
    private static final VoxelShape[] FOOT = new VoxelShape[4], HEAD = new VoxelShape[4];

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            // (as if facing north - out over the water to the north - turned)
            FOOT[d.get2DDataValue()] = Shapes.or(turn(d, 2, 0, 7, 14, 7.5, 15), turn(d, 3, 7.5, 0, 13, TOP, 16));
            HEAD[d.get2DDataValue()] = turn(d, 3, 7.5, 1, 13, TOP, 16);
        }
    }

    /** A box given as if facing north, turned to face d. */
    private static VoxelShape turn(Direction d, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (d) {
            case SOUTH -> box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case WEST -> box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            case EAST -> box(16 - z1, y0, x0, 16 - z0, y1, x1);
            default -> box(x0, y0, z0, x1, y1, z1);
        };
    }

    public DivingBoardBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, BedPart.FOOT));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int i = state.getValue(FACING).get2DDataValue();
        return state.getValue(PART) == BedPart.FOOT ? FOOT[i] : HEAD[i];
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection();
        BlockPos tip = context.getClickedPos().relative(facing);
        Level level = context.getLevel();
        return level.getBlockState(tip).canBeReplaced(context) && level.getWorldBorder().isWithinBounds(tip)
                ? defaultBlockState().setValue(FACING, facing) : null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            level.setBlock(pos.relative(state.getValue(FACING)), state.setValue(PART, BedPart.HEAD), Block.UPDATE_ALL);
        }
    }

    /** The other half, where it is. */
    private static Direction toOther(BlockState state) {
        return state.getValue(PART) == BedPart.FOOT ? state.getValue(FACING) : state.getValue(FACING).getOpposite();
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        if (dir == toOther(state)) {
            return next.is(this) && next.getValue(PART) != state.getValue(PART) ? state : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, dir, next, level, pos, nextPos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(PART) == BedPart.HEAD) {
            BlockPos foot = pos.relative(toOther(state));
            if (level.getBlockState(foot).is(this)) level.setBlock(foot, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    // ---- the spring ----

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity e, float fallDistance) {
        if (state.getValue(PART) != BedPart.HEAD || e.isSuppressingBounce()) {
            super.fallOn(level, state, pos, e, fallDistance);
            return;
        }
        e.causeFallDamage(fallDistance, 0.0F, level.damageSources().fall()); // (a springboard: no hurt landing on it)
        if (!level.isClientSide && fallDistance > 0.3F) {
            // (the board flexing, as hard as it was landed on - told to everyone near; a springy thud)
            BlockPos foot = pos.relative(toOther(state));
            level.blockEvent(foot, this, 1, Math.min(100, Math.round(fallDistance * 25)));
            level.playSound(null, pos, SoundEvents.SLIME_BLOCK_FALL, SoundSource.BLOCKS, 0.6F, 0.7F);
            level.playSound(null, pos, SoundEvents.WOOD_STEP, SoundSource.BLOCKS, 0.7F, 0.8F);
        }
    }

    @Override
    public void updateEntityAfterFallOn(BlockGetter level, Entity e) {
        BlockState state = level.getBlockState(e.getOnPos());
        Vec3 v = e.getDeltaMovement();
        if (!state.is(this) || state.getValue(PART) != BedPart.HEAD || e.isSuppressingBounce() || v.y > -0.2
                || !(e instanceof LivingEntity || e instanceof ItemEntity)) {
            super.updateEntityAfterFallOn(level, e);
            return;
        }
        // (a player's own movement is theirs: thrown on their own client; anything else on the server)
        boolean mine = e instanceof Player p ? e.level().isClientSide && p.isLocalPlayer() : !e.level().isClientSide;
        if (!mine) {
            super.updateEntityAfterFallOn(level, e);
            return;
        }
        double up = Math.min(1.25, -v.y * 0.85 + 0.42);
        Direction out = state.getValue(FACING);
        e.setDeltaMovement(v.x + out.getStepX() * 0.12, up, v.z + out.getStepZ() * 0.12);
        e.hasImpulse = true;
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id == 1 && level.getBlockEntity(pos) instanceof SimpleRenderedBlockEntity be) {
            be.clientB = level.getGameTime(); // (when it was landed on: the board flexes)
            be.clientA = param / 100.0F; // (how hard)
            return true;
        }
        return super.triggerEvent(state, level, pos, id, param);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(PART) == BedPart.FOOT ? new SimpleRenderedBlockEntity(ModBlockEntities.DIVING_BOARD.get(), pos, state) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.diving_board").withStyle(ChatFormatting.GRAY));
    }
}
