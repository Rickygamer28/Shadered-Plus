package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A gaming chair: right-click to sit in it (facing the way it faces - put it down with your back to where its back
 * goes). Sitting in one, the keys at a Gaming Keyboard drive the nearest monitor (client/tv/ChairControls). Its colour
 * (crimson, cobalt, frost, toxic) changes with red, blue, white or lime dye.
 */
public class GamingChairBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<GamingChairBlock> CODEC = simpleCodec(GamingChairBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty COLOUR = IntegerProperty.create("colour", 0, 3);
    /** Someone sits in it: its seat and back are drawn by the seat (client/ChairSeatRenderer), turned the way they look. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty OCCUPIED =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.OCCUPIED;

    /** Sat in or got up from. */
    public static void setOccupied(Level level, BlockPos pos, boolean occupied) {
        BlockState st = level.getBlockState(pos);
        if (st.getBlock() instanceof GamingChairBlock && st.getValue(OCCUPIED) != occupied) {
            level.setBlock(pos, st.setValue(OCCUPIED, occupied), Block.UPDATE_CLIENTS);
        }
        if (occupied) level.scheduleTick(pos, st.getBlock(), 20);
    }

    /** Now and then while sat in: still is? (Nobody's after a reload - the seat isn't kept - so its seat comes back.) */
    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (!state.getValue(OCCUPIED)) return;
        if (ChairSeatEntity.taken(level, pos)) level.scheduleTick(pos, this, 20);
        else level.setBlock(pos, state.setValue(OCCUPIED, false), Block.UPDATE_CLIENTS);
    }
    /** How high its seat is (blocks): where a sitter sits. */
    public static final double SEAT = 9.0 / 16;
    private static final VoxelShape[] SHAPES = new VoxelShape[4];

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            // (seat and base; the back behind - to the south as it faces north)
            VoxelShape seat = Block.box(2, 0, 2, 14, 10, 14);
            VoxelShape back = switch (d) {
                case NORTH -> Block.box(2, 9, 12, 14, 16, 16);
                case SOUTH -> Block.box(2, 9, 0, 14, 16, 4);
                case EAST -> Block.box(0, 9, 2, 4, 16, 14);
                default -> Block.box(12, 9, 2, 16, 16, 14);
            };
            SHAPES[d.get2DDataValue()] = Shapes.or(seat, back);
        }
    }

    public GamingChairBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(COLOUR, 0).setValue(OCCUPIED, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, COLOUR, OCCUPIED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection()); // (facing as you are: you're behind it)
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof DyeItem dye) {
            int c = switch (dye.getDyeColor()) {
                case RED -> 0;
                case BLUE -> 1;
                case WHITE -> 2;
                case LIME, GREEN -> 3;
                default -> -1;
            };
            if (c < 0 || c == state.getValue(COLOUR)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!level.isClientSide) {
                level.setBlockAndUpdate(pos, state.setValue(COLOUR, c));
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                if (!player.getAbilities().instabuild) stack.shrink(1);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && !player.isPassenger() && !player.isShiftKeyDown()) {
            if (!ChairSeatEntity.taken(level, pos)) {
                ChairSeatEntity.sit(level, pos, state.getValue(FACING), player);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.gaming_chair").withStyle(ChatFormatting.GRAY));
    }
}
