package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Wind chimes: metal tubes hanging from a ceiling (or from a little stand on the floor), rung by the wind - harder in
 * rain and storms - or playing any song: right-click to give them a link (YouTube, YouTube Music, Spotify, a sound file,
 * a MIDI file) and its notes are found and played on the tubes, for everyone near, in step (client/WindChimesScreen,
 * client/chimes). A redstone signal starts its song again.
 */
public class WindChimesBlock extends BaseEntityBlock {
    public static final int TUBES = 8;
    public static final BooleanProperty HANGING = BlockStateProperties.HANGING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    private static final VoxelShape HANG = box(3, 2, 3, 13, 16, 13), STAND = box(3, 0, 3, 13, 16, 13);

    public WindChimesBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HANGING, true).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(WindChimesBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HANGING, POWERED);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        // (under a ceiling it hangs; on the floor it stands on its hook)
        for (Direction d : ctx.getNearestLookingDirections()) {
            if (d.getAxis() != Direction.Axis.Y) continue;
            BlockState s = defaultBlockState().setValue(HANGING, d == Direction.UP);
            if (s.canSurvive(ctx.getLevel(), ctx.getClickedPos())) return s;
        }
        return null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction to = state.getValue(HANGING) ? Direction.UP : Direction.DOWN;
        BlockPos p = pos.relative(to);
        BlockState s = level.getBlockState(p);
        return state.getValue(HANGING) ? Block.canSupportCenter(level, p, Direction.DOWN) || s.is(Blocks.CHAIN) || s.getBlock() instanceof net.minecraft.world.level.block.FenceBlock
                : Block.canSupportCenter(level, p, Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return dir == (state.getValue(HANGING) ? Direction.UP : Direction.DOWN) && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, other, level, pos, otherPos);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(HANGING) ? HANG : STAND;
    }

    /** Punched: every tube rung in a sweep, swinging hard. */
    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        hit(level, pos, 100);
        super.attack(state, level, pos, player);
    }

    /** An arrow (a snowball, a trident...) striking them: rung the same. */
    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, net.minecraft.world.entity.projectile.Projectile projectile) {
        hit(level, hit.getBlockPos(), 118);
    }

    private void hit(Level level, BlockPos pos, int velocity) {
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof WindChimesBlockEntity be) || level.getGameTime() - be.lastHit < 8) return;
        be.lastHit = level.getGameTime();
        level.blockEvent(pos, this, 1, velocity);
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id == 1) {
            if (level.isClientSide) com.example.skyblocks.client.ClientAccess.chimesSweep(pos, param); // (client-only class, never loaded on a server)
            return true;
        }
        return super.triggerEvent(state, level, pos, id, param);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // (walked through - but an arrow strikes them)
        if (context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext e && e.getEntity() instanceof net.minecraft.world.entity.projectile.Projectile) {
            return getShape(state, level, pos, context);
        }
        return Shapes.empty();
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return true;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WindChimesBlockEntity(pos, state);
    }

    /** Bamboo, glass or a copper ingot: its tubes made of that - looking and sounding it (a hollow clonk, a bright ring, warm metal). */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                                  Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        int m = stack.is(net.minecraft.world.item.Items.BAMBOO) ? 1
                : stack.is(net.minecraft.world.item.Items.GLASS) || stack.is(net.minecraft.world.item.Items.GLASS_PANE) ? 2
                : stack.is(net.minecraft.world.item.Items.COPPER_INGOT) ? 0 : -1;
        if (m < 0 || !(level.getBlockEntity(pos) instanceof WindChimesBlockEntity chimes)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            chimes.setMaterial(m);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.wind_chimes.material." + m), true);
            level.playSound(null, pos, m == 1 ? net.minecraft.sounds.SoundEvents.BAMBOO_HIT : m == 2 ? net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME
                    : net.minecraft.sounds.SoundEvents.CHAIN_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.3F);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openWindChimes(pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A redstone signal coming on: its song again, from its start. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        boolean on = level.hasNeighborSignal(pos);
        if (on != state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, on), Block.UPDATE_CLIENTS);
            if (on && level.getBlockEntity(pos) instanceof WindChimesBlockEntity be && be.hasSong()) {
                be.play();
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.wind_chimes").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.wind_chimes.song").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.wind_chimes.material").withStyle(ChatFormatting.GRAY));
    }
}
