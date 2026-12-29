package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * The fire tornado: a whirling column of real 3D flame in a tall glass case (2 blocks). Same controls as the lava
 * lamps (both halves work): right-click on / off; with a dye: the fire's colour; sneak + right-click: RGB. Drawn by
 * client/WallFireRenderer (shaders/core/wall_fire); taller with music.
 */
public class FireTornadoBlock extends BigLavaLampBlock implements BlockSettings {
    public static final MapCodec<FireTornadoBlock> CODEC = simpleCodec(FireTornadoBlock::new);
    private static final VoxelShape LOWER = Block.box(1.0, 0.0, 1.0, 15.0, 16.0, 15.0);
    private static final VoxelShape UPPER = Block.box(1.0, 0.0, 1.0, 15.0, 16.0, 15.0);

    /** (Whether a redstone signal reaches it: a new one switches it on or off.) */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty POWERED =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

    /** Its setting (a clock opens it): drawing dropped items near it into the whirl, where they spiral up and burn. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty PULL =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("pull");
    private static final double PULL_REACH = 4.0;

    public FireTornadoBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(POWERED, false).setValue(PULL, false));
    }

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return java.util.List.of(PULL);
    }

    @Override
    public String settingsKey() {
        return "fire_tornado";
    }

    /** Both halves alike. */
    @Override
    public void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        for (BlockPos p : new BlockPos[] {lower, lower.above()}) {
            BlockState o = level.getBlockState(p);
            if (o.is(this)) level.setBlock(p, o.setValue(PULL, changed.getValue(PULL)), Block.UPDATE_ALL);
        }
    }

    /** A clock: its settings. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                                  net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
                                                                  net.minecraft.world.phys.BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.CLOCK)) {
            if (level.isClientSide) {
                com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    /** Pulling (its setting, while it's lit - the server's): dropped items near drawn round and in, lifted up the whirl, burnt. */
    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                                                   net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide || state.getValue(HALF) != DoubleBlockHalf.LOWER) {
            return null;
        }
        return (l, p, s, be) -> {
            if (!s.getValue(PULL) || !s.getValue(LIT)) return;
            double cx = p.getX() + 0.5, cz = p.getZ() + 0.5;
            for (net.minecraft.world.entity.item.ItemEntity item : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(p).inflate(PULL_REACH, 1.0, PULL_REACH).expandTowards(0, 1, 0), e -> e.isAlive())) {
                double dx = cx - item.getX(), dz = cz - item.getZ();
                double d = Math.sqrt(dx * dx + dz * dz);
                double up = item.getY() - p.getY();
                if (d > PULL_REACH + 0.5) continue;
                if (d < 0.45 && up > 1.6 || item.isInLava() || up > 2.4) { // (burnt up in the whirl)
                    ((net.minecraft.server.level.ServerLevel) l).sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME, item.getX(), item.getY(), item.getZ(),
                            6, 0.08, 0.08, 0.08, 0.02);
                    ((net.minecraft.server.level.ServerLevel) l).sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, item.getX(), item.getY() + 0.1, item.getZ(),
                            3, 0.05, 0.05, 0.05, 0.01);
                    l.playSound(null, item.getX(), item.getY(), item.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.25F, 1.6F);
                    item.discard();
                    continue;
                }
                // round (spinning with the whirl) and in; close in, lifted up it
                double inward = d > 0.05 ? 0.06 / Math.max(0.6, d) : 0.0, round = 0.09;
                double vx = dx / Math.max(d, 1e-4) * inward - dz / Math.max(d, 1e-4) * round * Math.min(1.0, d);
                double vz = dz / Math.max(d, 1e-4) * inward + dx / Math.max(d, 1e-4) * round * Math.min(1.0, d);
                double vy = d < 0.9 ? 0.12 : item.getDeltaMovement().y;
                item.setDeltaMovement(vx, vy, vz);
                item.setNoGravity(d < 0.9);
                item.hurtMarked = true;
            }
        };
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED, PULL);
    }

    /** A redstone signal to either half (a new one): on or off, as a right-click. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        if (level.isClientSide) {
            return;
        }
        BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        BlockPos upper = lower.above();
        BlockState lo = level.getBlockState(lower), up = level.getBlockState(upper);
        if (!lo.is(this) || !up.is(this)) {
            return;
        }
        boolean powered = level.hasNeighborSignal(lower) || level.hasNeighborSignal(upper);
        if (powered == lo.getValue(POWERED)) {
            return;
        }
        boolean lit = powered ? !lo.getValue(LIT) : lo.getValue(LIT);
        level.setBlock(lower, lo.setValue(POWERED, powered).setValue(LIT, lit), Block.UPDATE_ALL);
        level.setBlock(upper, up.setValue(POWERED, powered).setValue(LIT, lit), Block.UPDATE_ALL);
        if (powered) {
            level.playSound(null, lower, lit ? SoundEvents.FIRECHARGE_USE : SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, lit ? 0.8F : 1.2F);
        }
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? LOWER : UPPER;
    }

    /** On / off with a whoosh (as well as the lamp's click). */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                                   net.minecraft.world.phys.BlockHitResult hit) {
        net.minecraft.world.InteractionResult result = super.useWithoutItem(state, level, pos, player, hit);
        if (!level.isClientSide && !player.isShiftKeyDown()) {
            boolean lit = state.getValue(LIT); // (as it was: now the other way)
            level.playSound(null, pos, lit ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.5F, lit ? 1.2F : 0.8F);
        }
        return result;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) && state.getValue(HALF) == DoubleBlockHalf.LOWER && random.nextInt(14) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS,
                    0.6F + random.nextFloat() * 0.3F, 0.7F + random.nextFloat() * 0.3F, false);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? GlowColourBlockEntity.fire(pos, state) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.fire_tornado").withStyle(ChatFormatting.GRAY));
    }
}
