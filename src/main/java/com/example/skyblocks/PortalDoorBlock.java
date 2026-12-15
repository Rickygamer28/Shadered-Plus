package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import com.example.skyblocks.compat.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * The portal door: a door whose doorway, open, is a portal (PortalMirrors) - linked to the nearest other open portal
 * door or portal mirror of its colour: look through it and you see what's in front of the other, walk through and you
 * come out there. Shut, it's only a door. A dye: its colour (both halves).
 */
public class PortalDoorBlock extends ShaderDoorBlock {
    public static final net.minecraft.world.level.block.state.properties.EnumProperty<DyeColor> COLOR = PortalMirrorBlock.COLOR;

    public PortalDoorBlock(Properties properties) {
        super(properties, Kind.PORTAL);
        registerDefaultState(defaultBlockState().setValue(COLOR, DyeColor.PURPLE));
    }


    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(COLOR);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context);
    }

    @Override
    public BlockState updateShape(BlockState state, net.minecraft.core.Direction direction, BlockState neighbor, net.minecraft.world.level.LevelAccessor level,
                                     BlockPos pos, BlockPos neighborPos) {
        BlockState s = super.updateShape(state, direction, neighbor, level, pos, neighborPos);
        if (s.is(this) && direction.getAxis() == net.minecraft.core.Direction.Axis.Y && neighbor.is(this)) {
            s = s.setValue(COLOR, neighbor.getValue(COLOR)); // (both halves one colour)
        }
        return s;
    }

    /** Open, it's a portal: the portals round it found again (and shut, it's not one any more). */
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (level instanceof ServerLevel server && old != state) {
            PortalMirrors.Registry.of(server).refresh(server, pos);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        super.onRemove(state, level, pos, now, moving);
        if (level instanceof ServerLevel server && !now.is(this)) {
            PortalMirrors.Registry.of(server).refresh(server, pos);
        }
    }

    protected ItemInteractionResult useItemOn121(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof DyeItem dye) || state.getValue(COLOR) == dye.getDyeColor()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            BlockPos lower = lower(pos, state);
            for (BlockPos p : new BlockPos[] {lower, lower.above()}) {
                BlockState s = level.getBlockState(p);
                if (s.is(this)) {
                    level.setBlock(p, s.setValue(COLOR, dye.getDyeColor()), Block.UPDATE_ALL);
                }
            }
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.6F, 1.4F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Whether this state is part of a portal now (open). */
    public static boolean portalNow(BlockState state) {
        return state.getValue(OPEN) && state.hasProperty(HALF) && (state.getValue(HALF) == DoubleBlockHalf.LOWER || state.getValue(HALF) == DoubleBlockHalf.UPPER);
    }

    /** 1.20.1: one use() - an item first (useItemOn121), then the empty-hand use (useWithoutItem121), as 1.21 does. */
    @Override
    public net.minecraft.world.InteractionResult use(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        com.example.skyblocks.compat.ItemInteractionResult r = useItemOn121(player.getItemInHand(hand), state, level, pos, player, hand, hit);
        if (r != com.example.skyblocks.compat.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            return r.result();
        }
        return net.minecraft.world.InteractionResult.PASS;
    }
}
