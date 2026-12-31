package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * An updraft vent: a floor grate with a fan turning under it, blowing a column of air straight up (UpdraftVentBlockEntity,
 * client/UpdraftVentRenderer) - step into it and you float up it, hovering at its top; crouch to sink. Right-click: how
 * high it blows (HEIGHT: 4, 8, 12 or 16 blocks, stopped by anything solid). A redstone signal turns it off.
 */
public class UpdraftVentBlock extends BaseEntityBlock {
    public static final MapCodec<UpdraftVentBlock> CODEC = simpleCodec(UpdraftVentBlock::new);
    public static final IntegerProperty HEIGHT = IntegerProperty.create("height", 0, 3);
    public static final BooleanProperty POWERED = BooleanProperty.create("powered");

    public UpdraftVentBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(HEIGHT, 1).setValue(POWERED, false));
    }

    /** How high a vent blows (blocks), as set. */
    public static int reach(BlockState state) {
        return 4 + 4 * state.getValue(HEIGHT);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HEIGHT, POWERED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(POWERED, ctx.getLevel().hasNeighborSignal(ctx.getClickedPos()));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        boolean p = level.hasNeighborSignal(pos);
        if (p != state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, p), Block.UPDATE_ALL);
            level.playSound(null, pos, p ? SoundEvents.BEACON_DEACTIVATE : SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.4F, 1.8F);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        int h = (state.getValue(HEIGHT) + 1) % 4;
        if (!level.isClientSide) {
            BlockState now = state.setValue(HEIGHT, h);
            level.setBlock(pos, now, Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.4F, 0.8F + h * 0.2F);
            player.displayClientMessage(Component.translatable("message.skyblocks.updraft_vent.height", reach(now)), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new UpdraftVentBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ModBlockEntities.UPDRAFT_VENT.get(), level.isClientSide ? UpdraftVentBlockEntity::clientTick : UpdraftVentBlockEntity::serverTick);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.updraft_vent").withStyle(ChatFormatting.GRAY));
    }
}
