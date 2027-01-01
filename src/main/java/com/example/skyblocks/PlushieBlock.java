package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A plushie (cat, slimes, frog): sits facing you; right-click to squeeze it - a squeak and a heart. */
public class PlushieBlock extends HorizontalDirectionalBlock implements net.minecraft.world.item.Equipable {
    public static final MapCodec<PlushieBlock> CODEC = simpleCodec(PlushieBlock::new);
    private static final VoxelShape SHAPE = Block.box(3.5, 0, 3.5, 12.5, 11, 13);

    /** Squeezed: 0 as it sits, 1 squashed down, 2 springing back up (a little taller, a moment) - then as it was. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty SQUISH =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("squish", 0, 2);

    public PlushieBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SQUISH, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SQUISH);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            level.addParticle(ParticleTypes.HEART, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 0, 0.05, 0);
        } else {
            level.setBlock(pos, state.setValue(SQUISH, 1), Block.UPDATE_CLIENTS); // (squashed down...)
            level.scheduleTick(pos, this, 3);
            level.playSound(null, pos, SoundEvents.WOOL_HIT, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.5F, 1.6F + level.random.nextFloat() * 0.4F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** (...springing back up, a little taller for a moment, then as it sat) */
    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        int s = state.getValue(SQUISH);
        if (s == 0) return;
        level.setBlock(pos, state.setValue(SQUISH, s == 1 ? 2 : 0), Block.UPDATE_CLIENTS);
        if (s == 1) level.scheduleTick(pos, this, 3);
    }

    /** Worn on your head (the helmet slot), as a hat. */
    @Override
    public net.minecraft.world.entity.EquipmentSlot getEquipmentSlot() {
        return net.minecraft.world.entity.EquipmentSlot.HEAD;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.plushie").withStyle(ChatFormatting.GRAY));
    }
}
