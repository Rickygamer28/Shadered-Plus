package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A dark fountain (DarkFountainBlockEntity): made by cutting the ground open with the rift knife, closed the same way.
 * Nothing to stand on or bump into: only the darkness pouring up (client/DarkFountainRenderer).
 */
public class DarkFountainBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<DarkFountainBlock> CODEC = simpleCodec(DarkFountainBlock::new);

    /** How tall its column stands: 16, 32, 48 (as it always was) or 80 blocks. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty TALL =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("tall", 0, 3);
    /** How fast the darkness pours up it: slow, as ever, fast. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty SPEED =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("speed", 0, 2);
    /** Redstone: 0 not heeded, 1 a signal stops it (its column sinks back into the tear), 2 it runs only with a signal. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty REDSTONE =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("redstone", 0, 2);
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty POWERED =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;
    private static final float[] HEIGHTS = {16.0F, 32.0F, 48.0F, 80.0F};
    private static final float[] SPEEDS = {0.55F, 1.0F, 1.8F};

    public DarkFountainBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TALL, 2).setValue(SPEED, 1).setValue(REDSTONE, 0).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(TALL, SPEED, REDSTONE, POWERED);
    }

    /** Its column's full height (blocks). */
    public static float height(BlockState state) {
        return state.hasProperty(TALL) ? HEIGHTS[state.getValue(TALL)] : DarkFountainBlockEntity.HEIGHT;
    }

    /** How fast it pours (1: as ever). */
    public static float speed(BlockState state) {
        return state.hasProperty(SPEED) ? SPEEDS[state.getValue(SPEED)] : 1.0F;
    }

    /** Whether it's pouring now (its redstone heeded). */
    public static boolean running(BlockState state) {
        if (!state.hasProperty(REDSTONE)) return true;
        int r = state.getValue(REDSTONE);
        return r == 0 || (r == 1) != state.getValue(POWERED);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block block, BlockPos from, boolean moving) {
        boolean powered = level.hasNeighborSignal(pos);
        if (powered != state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, powered), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    // ---- its settings (sneak + right-click its tear with an empty hand) ----

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return java.util.List.of(TALL, SPEED, REDSTONE);
    }

    @Override
    public String settingsKey() {
        return "dark_fountain";
    }

    @Override
    public void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        level.setBlock(pos, changed.setValue(POWERED, level.hasNeighborSignal(pos)), net.minecraft.world.level.block.Block.UPDATE_ALL);
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                                   net.minecraft.world.phys.BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Block2.TEAR;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DarkFountainBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.DARK_FOUNTAIN.get(), DarkFountainBlockEntity::serverTick);
    }

    /** Sparks of light carried up the column, and ink splashing at its foot. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof DarkFountainBlockEntity be)) {
            return;
        }
        float height = running(state) ? be.column(level.getGameTime()) * height(state) : 0.0F;
        for (int i = 0; i < 3 && height > 2; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = DarkFountainBlockEntity.RADIUS * (0.9 + random.nextDouble() * 0.25);
            level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5 + Math.cos(a) * r, pos.getY() + random.nextDouble() * Math.min(height, 12),
                    pos.getZ() + 0.5 + Math.sin(a) * r, 0, 0.25 + random.nextDouble() * 0.3, 0);
        }
        if (be.tear(level.getGameTime()) > 0.3F) {
            for (int i = 0; i < 2; i++) {
                double a = random.nextDouble() * Math.PI * 2;
                level.addParticle(ParticleTypes.SQUID_INK, pos.getX() + 0.5 + Math.cos(a) * 1.3, pos.getY() + 0.1, pos.getZ() + 0.5 + Math.sin(a) * 1.3,
                        Math.cos(a) * 0.05, 0.12 + random.nextDouble() * 0.1, Math.sin(a) * 0.05);
            }
        }
    }

    /** (its outline: the tear on the ground, so the knife can find it) */
    private static final class Block2 {
        static final VoxelShape TEAR = net.minecraft.world.level.block.Block.box(0, 0, 0, 16, 2, 16);
    }
}
