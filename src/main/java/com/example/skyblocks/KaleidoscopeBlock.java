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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * A kaleidoscope: a brass-framed block with a window on every side, coloured glass turning inside
 * (client/KaleidoscopeRenderer). Right-click: its symmetry; sneak + right-click: its colours; a redstone signal stops it.
 */
public class KaleidoscopeBlock extends BaseEntityBlock {
    public static final MapCodec<KaleidoscopeBlock> CODEC = simpleCodec(KaleidoscopeBlock::new);

    public KaleidoscopeBlock(Properties properties) {
        super(properties);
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
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof KaleidoscopeBlockEntity be) {
            if (player.isShiftKeyDown()) {
                be.cyclePalette();
                player.displayClientMessage(Component.translatable("message.skyblocks.kaleidoscope.palette",
                        Component.translatable("message.skyblocks.kaleidoscope.palette." + KaleidoscopeBlockEntity.PALETTES[be.palette()]))
                        .withStyle(ChatFormatting.GOLD), true);
            } else {
                be.cycleSymmetry();
                player.displayClientMessage(Component.translatable("message.skyblocks.kaleidoscope.symmetry",
                        KaleidoscopeBlockEntity.FOLDS[be.symmetry()]).withStyle(ChatFormatting.GOLD), true);
            }
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 0.8F + 0.1F * be.symmetry());
            // (the kaleidoscopes joined to it: one big one, all the same)
            for (BlockPos p : joined(level, pos)) {
                if (!p.equals(pos) && level.getBlockEntity(p) instanceof KaleidoscopeBlockEntity other) {
                    other.copyFrom(be);
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The kaleidoscopes joined to this one (touching, any way), it included. */
    public static java.util.Set<BlockPos> joined(Level level, BlockPos start) {
        java.util.Set<BlockPos> found = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        found.add(start.immutable());
        queue.add(start.immutable());
        while (!queue.isEmpty() && found.size() < 1024) {
            BlockPos p = queue.poll();
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                BlockPos n = p.relative(d);
                if (!found.contains(n) && level.getBlockState(n).getBlock() instanceof KaleidoscopeBlock) {
                    found.add(n);
                    queue.add(n);
                }
            }
        }
        return found;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof KaleidoscopeBlockEntity be && !old.is(this)) {
            // put against another: joins it (its settings, turning with it)
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                if (level.getBlockEntity(pos.relative(d)) instanceof KaleidoscopeBlockEntity other) {
                    be.copyFrom(other);
                    return;
                }
            }
            be.setPowered(level.hasNeighborSignal(pos));
        }
    }

    /** A clock: how fast it (and all joined to it) turns - slowly, as ever, quickly. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                  net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(net.minecraft.world.item.Items.CLOCK) || !(level.getBlockEntity(pos) instanceof KaleidoscopeBlockEntity be)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            int speed = (be.speed() + 1) % 3;
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>(java.util.List.of(pos));
            java.util.Set<BlockPos> seen = new java.util.HashSet<>(todo);
            while (!todo.isEmpty() && seen.size() < 512) {
                BlockPos p = todo.poll();
                if (level.getBlockEntity(p) instanceof KaleidoscopeBlockEntity k) k.setSpeed(speed);
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                    BlockPos n = p.relative(d);
                    if (!seen.contains(n) && level.getBlockState(n).getBlock() instanceof KaleidoscopeBlock) {
                        seen.add(n);
                        todo.add(n);
                    }
                }
            }
            player.displayClientMessage(Component.translatable("message.skyblocks.kaleidoscope.speed." + speed).withStyle(ChatFormatting.GOLD), true);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.4F);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof KaleidoscopeBlockEntity be) {
            be.setPowered(level.hasNeighborSignal(pos));
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new KaleidoscopeBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.kaleidoscope").withStyle(ChatFormatting.GRAY));
    }
}
