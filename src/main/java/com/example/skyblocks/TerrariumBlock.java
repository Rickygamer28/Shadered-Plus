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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A pet terrarium: a glass tank with a little desert (sand, rocks, a cactus) or jungle (moss, a branch, leaves, a water
 * dish) and two geckos living in it - wandering, stopping to look round, flicking their tongues (client/TerrariumRenderer).
 * Right-click: the other scene. Tanks side by side join into one bigger tank.
 */
public class TerrariumBlock extends BaseEntityBlock {
    public static final MapCodec<TerrariumBlock> CODEC = simpleCodec(TerrariumBlock::new);
    /** Its scene: 0 desert, 1 jungle, 2 a mossy rainforest corner with a little pool. */
    public static final IntegerProperty SCENE = IntegerProperty.create("scene", 0, 2);
    /** A two-block tank's halves (left and right, looking at its front): its scenery one long scene; NONE a one-block tank (as they were). */
    public enum Pair implements net.minecraft.util.StringRepresentable {
        NONE, LEFT, RIGHT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final net.minecraft.world.level.block.state.properties.EnumProperty<Pair> PAIR =
            net.minecraft.world.level.block.state.properties.EnumProperty.create("pair", Pair.class);
    /** Which way its front faces (a two-block tank's scenery is turned to it). */
    public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
    /** Misted (a water bottle): drops on its glass, its plants fresher, its geckos licking the drops - for two minutes. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty MISTED =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("misted");
    /** How long misting lasts (ticks). */
    public static final int MIST_TICKS = 2400;

    /** The other half of a two-block tank (null: a one-block tank). */
    @Nullable
    public static BlockPos partner(BlockState state, BlockPos pos) {
        if (!state.hasProperty(PAIR)) return null;
        net.minecraft.core.Direction right = state.getValue(FACING).getCounterClockWise();
        return switch (state.getValue(PAIR)) {
            case LEFT -> pos.relative(right);
            case RIGHT -> pos.relative(right.getOpposite());
            default -> null;
        };
    }

    /** A spider eye: a cricket let in for its geckos to hunt (event 1, on the client). A water bottle: misted. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                  net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.POTION) && stack.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                net.minecraft.world.item.alchemy.PotionContents.EMPTY).is(net.minecraft.world.item.alchemy.Potions.WATER)) {
            if (!level.isClientSide) {
                mist(level, pos, state);
                level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.4F, 1.9F);
                level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.6F, 1.3F);
                if (!player.getAbilities().instabuild) {
                    player.setItemInHand(hand, net.minecraft.world.item.ItemUtils.createFilledResult(stack, player,
                            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE)));
                }
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // a dye: its geckos' skin (brown or grey a house gecko, yellow a leopard gecko, orange a crested, blue a tokay, white an albino)
        if (stack.getItem() instanceof net.minecraft.world.item.DyeItem dye && skinOf(dye.getDyeColor()) >= 0
                && level.getBlockEntity(mainOf(state, pos)) instanceof TerrariumBlockEntity tank) {
            if (!level.isClientSide) {
                tank.setSkin(skinOf(dye.getDyeColor()));
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.2F);
                player.displayClientMessage(Component.translatable("message.skyblocks.terrarium.skin." + tank.skin()), true);
                stack.consume(1, player);
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!stack.is(net.minecraft.world.item.Items.SPIDER_EYE)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            BlockPos main = mainOf(state, pos);
            level.blockEvent(main, this, 1, 0);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.SILVERFISH_STEP, net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 1.8F);
            stack.consume(1, player);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The geckos a dye gives (-1: none): 0 a house gecko, 1 leopard, 2 crested, 3 tokay, 4 albino. */
    public static int skinOf(net.minecraft.world.item.DyeColor dye) {
        return switch (dye) {
            case BROWN, GRAY, LIGHT_GRAY -> 0;
            case YELLOW -> 1;
            case ORANGE -> 2;
            case BLUE, LIGHT_BLUE -> 3;
            case WHITE, PINK -> 4;
            default -> -1;
        };
    }

    /** The half with its geckos (a two-block tank's left; a one-block tank itself). */
    public static BlockPos mainOf(BlockState state, BlockPos pos) {
        return state.hasProperty(PAIR) && state.getValue(PAIR) == Pair.RIGHT ? partner(state, pos) : pos;
    }

    /** Misted: the whole joined tank, for two minutes (a puff of mist in each block). */
    private void mist(Level level, BlockPos pos, BlockState state) {
        java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        todo.add(pos);
        seen.add(pos);
        while (!todo.isEmpty() && seen.size() < 64) {
            BlockPos p = todo.poll();
            BlockState s = level.getBlockState(p);
            level.setBlock(p, s.setValue(MISTED, true), Block.UPDATE_ALL);
            level.scheduleTick(p, this, MIST_TICKS);
            level.blockEvent(p, this, 2, 0);
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos n = p.relative(d);
                if (s.getValue(side(d)) && !seen.contains(n) && level.getBlockState(n).getBlock() instanceof TerrariumBlock) {
                    seen.add(n);
                    todo.add(n);
                }
            }
        }
    }

    /** Its misting over. */
    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (state.getValue(MISTED)) level.setBlock(pos, state.setValue(MISTED, false), Block.UPDATE_ALL);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(PAIR) == Pair.LEFT; // (a pair's tank: its geckos lay eggs)
    }

    /**
     * A pair of geckos: now and then a clutch of eggs in the sand, hatching a day and a half later into little ones that
     * grow up over three days - two at most (a tank holds four).
     */
    @Override
    protected void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof TerrariumBlockEntity be)) return;
        long now = level.getGameTime();
        if (be.laidAt >= 0) {
            if (now - be.laidAt >= TerrariumBlockEntity.HATCH || now < be.laidAt) be.hatch(now);
        } else if (be.young.length < TerrariumBlockEntity.MAX_YOUNG && random.nextInt(30) == 0) {
            for (int tries = 0; tries < 8; tries++) {
                float x = 5.5F + random.nextFloat() * 5.0F, z = 5.5F + random.nextFloat() * 5.0F;
                if (!TerrariumBlockEntity.inPool(state, x, z)) {
                    be.lay(now, x, z);
                    break;
                }
            }
        }
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id == 1) {
            if (level.isClientSide && level.getBlockEntity(pos) instanceof TerrariumBlockEntity be) be.letInCricket();
            return true;
        }
        if (id == 2) { // (misted: a puff of fine spray under its lid, settling)
            if (level.isClientSide) {
                var r = level.random;
                for (int i = 0; i < 14; i++) {
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, pos.getX() + 0.15 + r.nextDouble() * 0.7, pos.getY() + 0.7 + r.nextDouble() * 0.15,
                            pos.getZ() + 0.15 + r.nextDouble() * 0.7, (r.nextDouble() - 0.5) * 0.01, -0.008, (r.nextDouble() - 0.5) * 0.01);
                    if (i % 2 == 0) level.addParticle(net.minecraft.core.particles.ParticleTypes.FALLING_WATER, pos.getX() + 0.15 + r.nextDouble() * 0.7,
                            pos.getY() + 0.8, pos.getZ() + 0.15 + r.nextDouble() * 0.7, 0, 0, 0);
                }
            }
            return true;
        }
        return super.triggerEvent(state, level, pos, id, param);
    }
    /** Joined to the tank on that side: one bigger tank (no glass between, the geckos free to wander across). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty NORTH = net.minecraft.world.level.block.state.properties.BlockStateProperties.NORTH,
            SOUTH = net.minecraft.world.level.block.state.properties.BlockStateProperties.SOUTH,
            EAST = net.minecraft.world.level.block.state.properties.BlockStateProperties.EAST,
            WEST = net.minecraft.world.level.block.state.properties.BlockStateProperties.WEST;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

    public TerrariumBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SCENE, 0).setValue(NORTH, false).setValue(SOUTH, false)
                .setValue(EAST, false).setValue(WEST, false).setValue(PAIR, Pair.NONE).setValue(FACING, net.minecraft.core.Direction.SOUTH)
                .setValue(MISTED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SCENE, NORTH, SOUTH, EAST, WEST, PAIR, FACING, MISTED);
    }

    public static net.minecraft.world.level.block.state.properties.BooleanProperty side(net.minecraft.core.Direction d) {
        return switch (d) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            default -> WEST;
        };
    }

    private BlockState join(BlockState state, net.minecraft.world.level.LevelAccessor level, BlockPos pos) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            state = state.setValue(side(d), level.getBlockState(pos.relative(d)).getBlock() instanceof TerrariumBlock);
        }
        return state;
    }

    /** Placed: a two-block tank, its left half here and its right beside it (to your right, looking at its front) - room for both, or not at all. */
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        net.minecraft.core.Direction facing = context.getHorizontalDirection().getOpposite();
        BlockPos right = context.getClickedPos().relative(facing.getCounterClockWise());
        if (!context.getLevel().getBlockState(right).canBeReplaced(context) || !context.getLevel().getWorldBorder().isWithinBounds(right)) {
            return null;
        }
        BlockState s = defaultBlockState().setValue(FACING, facing).setValue(PAIR, Pair.LEFT);
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) { // (the scene of a tank it joins)
            BlockState n = context.getLevel().getBlockState(context.getClickedPos().relative(d));
            if (n.getBlock() instanceof TerrariumBlock) {
                s = s.setValue(SCENE, n.getValue(SCENE));
                break;
            }
        }
        return join(s, context.getLevel(), context.getClickedPos());
    }

    /** Its right half, placed beside it. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        BlockPos right = partner(state, pos);
        if (!level.isClientSide && right != null) {
            level.setBlock(right, join(state.setValue(PAIR, Pair.RIGHT), level, right), Block.UPDATE_ALL);
            level.setBlock(pos, join(level.getBlockState(pos), level, pos), Block.UPDATE_ALL);
        }
    }

    /** Broken by a player: its other half goes with it (one terrarium dropped). */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos other = partner(state, pos);
        if (!level.isClientSide && other != null) {
            BlockState o = level.getBlockState(other);
            if (o.getBlock() == this && o.getValue(PAIR) != Pair.NONE && o.getValue(PAIR) != state.getValue(PAIR)) {
                level.setBlock(other, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, 2001, other, Block.getId(o));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.core.Direction dir, BlockState next, net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        if (!dir.getAxis().isHorizontal()) return state;
        // (its other half gone some other way - an explosion, say: a one-block tank now)
        BlockPos other = partner(state, pos);
        if (other != null && other.equals(nextPos) && !(next.getBlock() == this && next.getValue(PAIR) != Pair.NONE && next.getValue(PAIR) != state.getValue(PAIR))) {
            state = state.setValue(PAIR, Pair.NONE);
        }
        return join(state, level, pos);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            int scene = (state.getValue(SCENE) + 1) % 3; // (desert, jungle, pond, and round again)
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            java.util.Set<BlockPos> seen = new java.util.HashSet<>();
            todo.add(pos);
            seen.add(pos);
            while (!todo.isEmpty() && seen.size() < 256) { // (the whole joined tank)
                BlockPos p = todo.poll();
                level.setBlock(p, level.getBlockState(p).setValue(SCENE, scene), Block.UPDATE_ALL);
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                    BlockPos n = p.relative(d);
                    if (!seen.contains(n) && level.getBlockState(n).getBlock() instanceof TerrariumBlock) {
                        seen.add(n);
                        todo.add(n);
                    }
                }
            }
            level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.7F, 1.2F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TerrariumBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.terrarium").withStyle(ChatFormatting.GRAY));
    }
}
