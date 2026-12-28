package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** An open cardboard box. If it fits, it sits: a cat companion climbs in now and then, only its head showing. */
public class CardboardBoxBlock extends Block {
    public static final MapCodec<CardboardBoxBlock> CODEC = simpleCodec(CardboardBoxBlock::new);
    private static final VoxelShape OUTLINE = Block.box(2, 0, 2, 14, 7, 14);
    private static final VoxelShape COLLISION = Shapes.or(Block.box(2, 0, 2, 14, 1, 14), Block.box(2, 0, 2, 14, 7, 3), Block.box(2, 0, 13, 14, 7, 14),
            Block.box(2, 0, 3, 3, 7, 13), Block.box(13, 0, 3, 14, 7, 13));

    /** A peephole cut in one side (shears; paper patches it): a cat inside peeks out through it. */
    public enum Hole implements net.minecraft.util.StringRepresentable {
        NONE("none", null), NORTH("north", Direction.NORTH), EAST("east", Direction.EAST), SOUTH("south", Direction.SOUTH), WEST("west", Direction.WEST);

        private final String name;
        @org.jetbrains.annotations.Nullable
        public final Direction side;

        Hole(String name, @org.jetbrains.annotations.Nullable Direction side) {
            this.name = name;
            this.side = side;
        }

        @Override
        public String getSerializedName() {
            return name;
        }

        static Hole of(Direction d) {
            return switch (d) {
                case EAST -> EAST;
                case SOUTH -> SOUTH;
                case WEST -> WEST;
                default -> NORTH;
            };
        }
    }

    public static final net.minecraft.world.level.block.state.properties.EnumProperty<Hole> HOLE =
            net.minecraft.world.level.block.state.properties.EnumProperty.create("hole", Hole.class);

    public CardboardBoxBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HOLE, Hole.NONE));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HOLE);
    }

    /** The side its peephole's in, or null. */
    @org.jetbrains.annotations.Nullable
    public static Direction hole(BlockState state) {
        return state.getBlock() instanceof CardboardBoxBlock && state.hasProperty(HOLE) ? state.getValue(HOLE).side : null;
    }

    /** Shears: a peephole in the side you're at (moved there, if it had one). Paper: the hole patched. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                                  net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        boolean shears = stack.getItem() instanceof net.minecraft.world.item.ShearsItem, paper = stack.is(net.minecraft.world.item.Items.PAPER);
        if (!(shears || paper) || paper && state.getValue(HOLE) == Hole.NONE) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        Direction side = hit.getDirection().getAxis().isHorizontal() ? hit.getDirection() : player.getDirection().getOpposite();
        Hole next = shears ? Hole.of(side) : Hole.NONE;
        if (next == state.getValue(HOLE)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(HOLE, next), Block.UPDATE_ALL);
            level.playSound(null, pos, shears ? net.minecraft.sounds.SoundEvents.SHEEP_SHEAR : net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN,
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.2F);
            if (shears) stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            else stack.consume(1, player);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COLLISION;
    }

    /** Where a cat sits inside the box at pos. */
    static Vec3 inside(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5, pos.getY() + 1 / 16.0, pos.getZ() + 0.5);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return Block.canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        return dir == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, next, level, pos, nextPos);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.cardboard_box").withStyle(ChatFormatting.GRAY));
    }
}
