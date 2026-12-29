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
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A magma basin: a stone basin of slowly churning lava - dark crust plates drifting apart and crunching together,
 * glowing cracks between them, bubbles swelling and popping (client/MagmaBasinRenderer, shaders/core/magma_basin).
 * Basins side by side join into one pool. Hot to stand in; with a dye: the lava's colour.
 */
public class MagmaBasinBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<MagmaBasinBlock> CODEC = simpleCodec(MagmaBasinBlock::new);
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    /** The lava's surface, block units. */
    public static final float SURFACE = 12.0F / 16.0F;
    /** Things thrown in that can't be smelted: burnt away (or left floating). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty BURN =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("burn");
    /** Water next to it crusts its edge over into obsidian, as real lava. Off at first. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty CRUST =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("crust");
    /** (Whether a redstone signal reaches it: a new one - a pulse - and it erupts, spitting up glowing lava.) */
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(BURN, CRUST);
    }

    @Override
    public String settingsKey() {
        return "magma_basin";
    }

    /** A setting: for the whole joined pool. */
    @Override
    public void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
        seen.add(pos);
        todo.add(pos);
        while (!todo.isEmpty() && seen.size() < 1024) {
            BlockPos p = todo.poll();
            BlockState s = level.getBlockState(p);
            level.setBlock(p, s.setValue(BURN, changed.getValue(BURN)).setValue(CRUST, changed.getValue(CRUST)), Block.UPDATE_ALL);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = p.relative(d);
                if (!seen.contains(n) && level.getBlockState(n).is(this)) {
                    seen.add(n);
                    todo.add(n);
                }
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Crusting on: water touching it - its lava (this block of the pool) turns to obsidian, hissing. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        if (level.isClientSide) {
            return;
        }
        // a redstone pulse: it erupts (a new signal - lava spat up, for everyone near to see)
        boolean powered = level.hasNeighborSignal(pos);
        if (powered != state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_CLIENTS);
            if (powered) {
                level.blockEvent(pos, this, 1, 0);
                level.playSound(null, pos, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1.0F, 0.6F);
                level.playSound(null, pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.5F, 0.5F);
            }
            state = state.setValue(POWERED, powered);
        }
        if (!state.getValue(CRUST)) {
            return;
        }
        for (Direction d : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.UP}) {
            if (level.getFluidState(pos.relative(d)).is(net.minecraft.tags.FluidTags.WATER)) {
                level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState());
                level.levelEvent(1501, pos, 0); // (the lava fizzing)
                return;
            }
        }
    }

    /** Erupting (a redstone pulse), on the client: a fountain of glowing lava blobs arcing up and falling back, sparks and smoke. */
    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id == 1) {
            if (level.isClientSide) {
                double cx = pos.getX() + 0.5, cy = pos.getY() + SURFACE, cz = pos.getZ() + 0.5;
                var r = level.random;
                for (int i = 0; i < 26; i++) {
                    double a = r.nextDouble() * Math.PI * 2.0, out = 0.03 + r.nextDouble() * 0.09;
                    level.addParticle(ModParticles.LAVA_BLOB.get(), cx + (r.nextDouble() - 0.5) * 0.5, cy, cz + (r.nextDouble() - 0.5) * 0.5,
                            Math.cos(a) * out, 0.35 + r.nextDouble() * 0.35, Math.sin(a) * out);
                }
                for (int i = 0; i < 12; i++) {
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME, cx + (r.nextDouble() - 0.5) * 0.6, cy + 0.1, cz + (r.nextDouble() - 0.5) * 0.6,
                            (r.nextDouble() - 0.5) * 0.04, 0.12 + r.nextDouble() * 0.12, (r.nextDouble() - 0.5) * 0.04);
                    if (i % 3 == 0) level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA, cx, cy, cz, 0.0, 0.0, 0.0);
                }
                for (int i = 0; i < 2; i++) {
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, cx + (r.nextDouble() - 0.5) * 0.5, cy + 0.3, cz + (r.nextDouble() - 0.5) * 0.5,
                            0.0, 0.06, 0.0);
                }
            }
            return true;
        }
        return super.triggerEvent(state, level, pos, id, param);
    }

    /** (Server: what's thrown in, melting - looked at twice a second.) */
    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                                                         net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide ? null : (l, p, s, be) -> {
            if ((l.getGameTime() + p.hashCode()) % 10 == 0 && l instanceof net.minecraft.server.level.ServerLevel server) melt(server, p, s);
        };
    }

    /** Seconds something thrown in takes to melt. */
    private static final int MELT = 60;

    /**
     * Things thrown in: after three seconds in the lava, ores and raw metals come back out smelted and food cooked,
     * popping out over the rim (with the experience a furnace would give); anything else burnt away - or, with burning
     * off, left floating. Fire-proof things are left alone; what it's given back isn't taken again.
     */
    private static void melt(net.minecraft.server.level.ServerLevel level, BlockPos pos, BlockState state) {
        net.minecraft.world.phys.AABB in = new net.minecraft.world.phys.AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + SURFACE + 0.4, pos.getZ() + 1);
        for (net.minecraft.world.entity.item.ItemEntity item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, in, e -> e.isAlive())) {
            net.minecraft.nbt.CompoundTag data = item.getPersistentData();
            if (data.getBoolean("skyblocks_smelted") || item.getItem().has(net.minecraft.core.component.DataComponents.FIRE_RESISTANT)
                    || item.fireImmune()) {
                continue;
            }
            int t = data.getInt("skyblocks_melt") + 10;
            data.putInt("skyblocks_melt", t);
            if (t < MELT) {
                if (level.random.nextInt(3) == 0) level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, item.getX(), item.getY() + 0.1, item.getZ(), 2, 0.05, 0.02, 0.05, 0.01);
                continue;
            }
            ItemStack stack = item.getItem();
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(stack);
            var recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING, input, level);
            if (recipe.isPresent()) {
                ItemStack one = recipe.get().value().assemble(input, level.registryAccess());
                int total = one.getCount() * stack.getCount();
                Direction out = Direction.Plane.HORIZONTAL.getRandomDirection(level.random);
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    if (!level.getBlockState(pos.relative(d)).is(state.getBlock())) { out = d; break; } // (over the nearest rim)
                }
                while (total > 0) {
                    int n = Math.min(total, one.getMaxStackSize());
                    total -= n;
                    ItemStack made = one.copyWithCount(n);
                    // a hopper under it catches what's smelted (what it can't take pops out, as ever)
                    if (level.getBlockEntity(pos.below()) instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
                        made = net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, hopper, made, Direction.UP);
                        if (made.isEmpty()) continue;
                    }
                    net.minecraft.world.entity.item.ItemEntity done = new net.minecraft.world.entity.item.ItemEntity(level, item.getX(), pos.getY() + SURFACE + 0.2, item.getZ(),
                            made);
                    done.getPersistentData().putBoolean("skyblocks_smelted", true);
                    done.setDeltaMovement(out.getStepX() * 0.22 + (level.random.nextDouble() - 0.5) * 0.06, 0.42, out.getStepZ() * 0.22 + (level.random.nextDouble() - 0.5) * 0.06);
                    level.addFreshEntity(done);
                }
                float xp = recipe.get().value().getExperience() * stack.getCount();
                int orbs = (int) xp + (level.random.nextFloat() < xp - (int) xp ? 1 : 0);
                if (orbs > 0) net.minecraft.world.entity.ExperienceOrb.award(level, item.position(), orbs);
                item.discard();
                level.playSound(null, pos, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.8F, 1.3F);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.LAVA, item.getX(), item.getY() + 0.1, item.getZ(), 4, 0.1, 0.05, 0.1, 0.0);
            } else if (state.getValue(BURN)) {
                item.discard();
                level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.6F);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, item.getX(), item.getY() + 0.1, item.getZ(), 3, 0.08, 0.05, 0.08, 0.01);
            } else {
                // (left floating: not looked at again - or, a hopper under it, handed down to it)
                if (level.getBlockEntity(pos.below()) instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
                    ItemStack rest = net.minecraft.world.level.block.entity.HopperBlockEntity.addItem(null, hopper, stack.copy(), Direction.UP);
                    if (rest.isEmpty()) {
                        item.discard();
                        continue;
                    }
                    item.setItem(rest);
                }
                data.putBoolean("skyblocks_smelted", true);
            }
        }
    }
    private static final VoxelShape FLOOR = Block.box(0, 0, 0, 16, 11, 16);

    public MagmaBasinBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false).setValue(WEST, false)
                .setValue(BURN, true).setValue(CRUST, false).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, BURN, CRUST, POWERED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    private static BooleanProperty side(Direction dir) {
        return switch (dir) {
            case NORTH -> NORTH;
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            default -> WEST;
        };
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            state = state.setValue(side(dir), context.getLevel().getBlockState(context.getClickedPos().relative(dir)).is(this));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        return dir.getAxis().isHorizontal() ? state.setValue(side(dir), next.is(this)) : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeCache.get(state);
    }

    private final ShapeCache shapeCache = new ShapeCache(this::makeShape);

    private VoxelShape makeShape(BlockState state) {
        VoxelShape shape = FLOOR;
        if (!state.getValue(NORTH)) shape = Shapes.or(shape, Block.box(0, 0, 0, 16, 14, 2));
        if (!state.getValue(SOUTH)) shape = Shapes.or(shape, Block.box(0, 0, 14, 16, 14, 16));
        if (!state.getValue(WEST)) shape = Shapes.or(shape, Block.box(0, 0, 0, 2, 14, 16));
        if (!state.getValue(EAST)) shape = Shapes.or(shape, Block.box(14, 0, 0, 16, 14, 16));
        return shape;
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        // like a magma block: it burns what stands in it (not sneaking players, not the fire-proof)
        if (!entity.isSteppingCarefully() && entity instanceof LivingEntity && !entity.fireImmune()) {
            entity.hurt(level.damageSources().hotFloor(), 1.0F);
            entity.igniteForSeconds(3.0F);
        }
        super.stepOn(level, pos, state, entity);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double y = pos.getY() + SURFACE + 0.02;
        if (random.nextInt(14) == 0) { // (a bubble popping: a spark, sometimes a lava drop)
            double x = pos.getX() + 0.2 + random.nextDouble() * 0.6, z = pos.getZ() + 0.2 + random.nextDouble() * 0.6;
            level.addParticle(random.nextInt(3) == 0 ? ParticleTypes.LAVA : ParticleTypes.SMALL_FLAME, x, y, z, 0.0, 0.02, 0.0);
        }
        if (random.nextInt(6) == 0) {
            level.addParticle(ParticleTypes.SMOKE, pos.getX() + random.nextDouble(), y + 0.05, pos.getZ() + random.nextDouble(), 0.0, 0.015, 0.0);
        }
        if (random.nextInt(140) == 0) {
            level.playLocalSound(pos.getX() + 0.5, y, pos.getZ() + 0.5, SoundEvents.LAVA_AMBIENT, SoundSource.BLOCKS,
                    0.25F + random.nextFloat() * 0.2F, 0.9F + random.nextFloat() * 0.15F, false);
        }
        if (random.nextInt(60) == 0) {
            level.playLocalSound(pos.getX() + 0.5, y, pos.getZ() + 0.5, SoundEvents.LAVA_POP, SoundSource.BLOCKS,
                    0.2F + random.nextFloat() * 0.2F, 0.9F + random.nextFloat() * 0.15F, false);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof DyeItem dye) || !(level.getBlockEntity(pos) instanceof GlowColourBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            be.setColour(dye.getDyeColor().getTextureDiffuseColor());
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GlowColourBlockEntity.magmaBasin(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.magma_basin").withStyle(ChatFormatting.GRAY));
    }
}
