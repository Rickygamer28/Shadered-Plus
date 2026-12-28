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
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A ferrofluid display: a dish of glossy black magnetic fluid that rises into spikes - with a redstone signal (the
 * stronger, the taller), or with music playing nearby (the bass in the middle, the treble round the edge) - and settles
 * back into a gently heaving pool (client/FerrofluidRenderer). Glowstone dust: the shape it rises into - a honeycomb
 * of spikes, a crown, one tall spike, or rippling waves.
 */
public class FerrofluidBlock extends BaseEntityBlock {
    public static final MapCodec<FerrofluidBlock> CODEC = simpleCodec(FerrofluidBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(3, 0, 3, 13, 2.5, 13), Block.box(1.5, 2.5, 1.5, 14.5, 5, 14.5));

    /** The shape it rises into: 0 a honeycomb of spikes, 1 a crown (two rings), 2 one tall spike, 3 rippling waves. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty PATTERN =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("pattern", 0, 3);

    public FerrofluidBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PATTERN, 0));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PATTERN);
    }

    /** Glowstone dust: the next shape. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (!stack.is(net.minecraft.world.item.Items.GLOWSTONE_DUST)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        int next = (state.getValue(PATTERN) + 1) % 4;
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(PATTERN, next), Block.UPDATE_ALL);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.HONEY_BLOCK_SLIDE, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 0.7F + next * 0.15F);
        } else {
            player.displayClientMessage(Component.translatable("message.skyblocks.ferrofluid." + next), true);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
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
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.FERROFLUID.get(), pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.ferrofluid").withStyle(ChatFormatting.GRAY));
    }
}
