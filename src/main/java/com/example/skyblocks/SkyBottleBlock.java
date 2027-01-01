package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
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
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A bottle of sky: a glass bottle filled at a sky liquid (client/SkyBottleRenderer shows its sky inside), a little lamp.
 * Placed under something it hangs from a short chain; else it stands.
 */
public class SkyBottleBlock extends BaseEntityBlock {
    public static final MapCodec<SkyBottleBlock> CODEC = simpleCodec(SkyBottleBlock::new);
    public static final BooleanProperty HANGING = BooleanProperty.create("hanging");
    private static final VoxelShape STANDING = Block.box(5, 0, 5, 11, 11, 11), HUNG = Block.box(5, 2, 5, 11, 16, 11);

    public SkyBottleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HANGING, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HANGING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        boolean under = context.getClickedFace() == Direction.DOWN;
        BlockState s = defaultBlockState().setValue(HANGING, under);
        if (canSurvive(s, context.getLevel(), context.getClickedPos())) return s;
        s = s.setValue(HANGING, !under);
        return canSurvive(s, context.getLevel(), context.getClickedPos()) ? s : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction to = state.getValue(HANGING) ? Direction.UP : Direction.DOWN;
        return Block.canSupportCenter(level, pos.relative(to), to.getOpposite());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        Direction to = state.getValue(HANGING) ? Direction.UP : Direction.DOWN;
        return dir == to && !canSurvive(state, level, pos) ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, next, level, pos, nextPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(HANGING) ? HUNG : STANDING;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SkyBottleBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
        var sky = SkyGlow.sky(stack.get(ModComponents.SKY_BOTTLE.get()));
        if (sky != null) tooltip.add(Component.translatable(sky.getTranslationKey()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.skyblocks.sky_bottle").withStyle(ChatFormatting.GRAY));
    }
}
