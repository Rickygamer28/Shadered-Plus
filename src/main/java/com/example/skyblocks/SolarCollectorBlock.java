package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A solar collector: a bloom of eight solar petals round a glowing core on a post - opening at sunrise, following the sun
 * across the sky, folding up into a bud at night (client/SolarCollectorRenderer, drawn by shaders/core/solar_panel),
 * making energy from sunlight (SolarCollectorBlockEntity): the most at noon, less in rain, none at night or under a roof.
 * It gives it to what's beside it; power cores can draw from it. Right-click: what it's making now.
 */
public class SolarCollectorBlock extends BaseEntityBlock {
    public static final MapCodec<SolarCollectorBlock> CODEC = simpleCodec(SolarCollectorBlock::new);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(3, 0, 3, 13, 2.5, 13), Block.box(6, 2.5, 6, 10, 13.5, 10), Block.box(1, 13.5, 1, 15, 16, 15));

    public SolarCollectorBlock(Properties props) {
        super(props);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                  net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(ModItems.SUN_LENS.get()) || !(level.getBlockEntity(pos) instanceof SolarCollectorBlockEntity be) || be.lens()) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) { // (a sun lens fitted over its core: twice the energy)
            be.setLens(true);
            stack.consume(1, player);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.2F);
            player.displayClientMessage(Component.translatable("message.skyblocks.solar_collector.lens"), true);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof SolarCollectorBlockEntity be) {
            if (player.isShiftKeyDown() && be.lens()) { // (its lens taken out again)
                be.setLens(false);
                if (!player.getInventory().add(new ItemStack(ModItems.SUN_LENS.get()))) player.drop(new ItemStack(ModItems.SUN_LENS.get()), false);
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_HIT, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.9F);
                return InteractionResult.SUCCESS;
            }
            int lit = be.litPrisms(level, 1.0F).size();
            player.displayClientMessage(Component.translatable("message.skyblocks.solar_collector", be.rate(), String.format("%,d", be.stored()),
                    Math.round(100 * SolarCollectorBlockEntity.PER_NEIGHBOUR * Math.min(be.neighbours, SolarCollectorBlockEntity.MOST_NEIGHBOURS)), lit,
                    Component.translatable(be.lens() ? "options.on" : "options.off")), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof SolarCollectorBlockEntity be && be.lens()) {
            Block.popResource(level, pos, new ItemStack(ModItems.SUN_LENS.get())); // (its lens, back)
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SolarCollectorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.SOLAR_COLLECTOR.get(), level.isClientSide ? SolarCollectorBlockEntity::clientTick : SolarCollectorBlockEntity::serverTick);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.solar_collector", SolarCollectorBlockEntity.PEAK).withStyle(ChatFormatting.GRAY));
    }
}
