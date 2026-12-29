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
import org.jetbrains.annotations.Nullable;

/**
 * A high-score trophy: a gold cup on a stand, its plaque engraved with who, which arcade game, what score
 * (client/TrophyRenderer). Claimed at an arcade cabinet by whoever holds a game's best score.
 */
public class TrophyBlock extends BaseEntityBlock {
    public static final MapCodec<TrophyBlock> CODEC = simpleCodec(TrophyBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 14, 13);

    public TrophyBlock(Properties properties) {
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
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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
    /** Right-clicked: a fanfare and a burst of confetti over it - a winner's moment, again. */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
                                                                   net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TrophyBlockEntity be && level.getGameTime() - be.cheeredAt >= 40) {
            be.cheeredAt = level.getGameTime();
            celebrate((net.minecraft.server.level.ServerLevel) level, pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5, 0.8F);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A celebration: a fanfare, and confetti thrown up all round from here, fluttering down (a trophy cheered, or claimed). */
    public static void celebrate(net.minecraft.server.level.ServerLevel level, double x, double y, double z, float loud) {
        level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, net.minecraft.sounds.SoundSource.BLOCKS, loud, 1.0F);
        level.playSound(null, x, y, z, net.minecraft.sounds.SoundEvents.FIREWORK_ROCKET_TWINKLE, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F * loud, 1.2F);
        var r = level.random;
        for (int i = 0; i < 36; i++) {
            double a = r.nextDouble() * Math.PI * 2.0, out = 0.03 + r.nextDouble() * 0.05;
            // (count 0: the numbers are its own speed - thrown up and out, each its own way, a block or two)
            level.sendParticles(ModParticles.CONFETTI.get(), x, y, z, 0, Math.cos(a) * out, 0.12 + r.nextDouble() * 0.1, Math.sin(a) * out, 1.0);
        }
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TrophyBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ModComponents.Trophy t = stack.get(ModComponents.TROPHY.get());
        if (t != null) {
            tooltip.add(Component.literal(t.name()).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("tooltip.skyblocks.trophy.score", t.game(), t.score()).withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.skyblocks.trophy").withStyle(ChatFormatting.GRAY));
        }
    }
}
