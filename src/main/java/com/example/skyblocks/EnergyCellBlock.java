package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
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
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * An energy cell: a battery in a glass case, the energy inside it a glowing liquid that fills it as it charges
 * (client/EnergyCellRenderer, drawn by shaders/core/energy_cell). Each side takes energy in (blue) or gives it out (orange):
 * right-click a side to switch it. A comparator reads how full it is; broken, it keeps its energy and its sides.
 */
public class EnergyCellBlock extends BaseEntityBlock {
    public static final MapCodec<EnergyCellBlock> CODEC = simpleCodec(EnergyCellBlock::new);
    /** Whether each side gives energy out (else it takes it in), by Direction's order. */
    public static final BooleanProperty[] OUT = {BooleanProperty.create("out_down"), BooleanProperty.create("out_up"), BooleanProperty.create("out_north"),
            BooleanProperty.create("out_south"), BooleanProperty.create("out_west"), BooleanProperty.create("out_east")};

    public EnergyCellBlock(Properties props) {
        super(props);
        BlockState s = stateDefinition.any();
        for (BooleanProperty p : OUT) s = s.setValue(p, false);
        registerDefaultState(s);
    }

    /** Its giving sides, a bit for each. */
    public static int outSides(BlockState state) {
        int m = 0;
        for (int i = 0; i < 6; i++) {
            if (state.getValue(OUT[i])) m |= 1 << i;
        }
        return m;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OUT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        Direction d = hit.getDirection();
        BooleanProperty p = OUT[d.ordinal()];
        boolean out = !state.getValue(p);
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(p, out), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.5F, out ? 0.7F : 0.55F);
            player.displayClientMessage(Component.translatable(out ? "message.skyblocks.energy_cell.out" : "message.skyblocks.energy_cell.in",
                    Component.translatable("direction.skyblocks." + d.getName())), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (!level.isClientSide && data != null && level.getBlockEntity(pos) instanceof EnergyCellBlockEntity be) {
            be.setEnergy(data.copyTag().getInt("energy")); // (what it held when it was broken)
        }
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof EnergyCellBlockEntity be) || be.stored() <= 0) return 0;
        return 1 + (int) ((long) be.stored() * 14 / EnergyCellBlockEntity.CAPACITY);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EnergyCellBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.ENERGY_CELL.get(), EnergyCellBlockEntity::serverTick);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        int e = data == null ? 0 : data.copyTag().getInt("energy");
        tooltip.add(Component.translatable("tooltip.skyblocks.energy_cell.stored", String.format("%,d", e), String.format("%,d", EnergyCellBlockEntity.CAPACITY))
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.skyblocks.energy_cell").withStyle(ChatFormatting.GRAY));
    }
}
