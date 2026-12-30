package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A cat's food bowl. Fill it with fish (up to four): a cat companion eats from it by itself when it's hungry or hurt.
 * Right-click with a dye to recolour it (it keeps its colour when broken).
 */
public class CatBowlBlock extends Block {
    public static final MapCodec<CatBowlBlock> CODEC = simpleCodec(CatBowlBlock::new);
    public static final IntegerProperty FOOD = IntegerProperty.create("food", 0, 4);
    public static final EnumProperty<DyeColor> COLOR = CatBedBlock.COLOR;
    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 3, 12), DOUBLE = Block.box(0, 0, 4, 16, 3, 12);
    /** Its water dish (beside the bowl, to the east): how much water's in it - 0 none (no dish), 1-3. */
    public static final IntegerProperty WATER = IntegerProperty.create("water", 0, 3);

    public CatBowlBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FOOD, 0).setValue(COLOR, DyeColor.LIGHT_BLUE).setValue(WATER, 0));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FOOD, COLOR, WATER);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(WATER) > 0 ? DOUBLE : SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return Block.canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        return dir == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, next, level, pos, nextPos);
    }

    /** Fish a cat eats. */
    /** What a hopper or a pipe fills the bowl through: fish go in, one each, while there's room; nothing comes out. */
    public static net.neoforged.neoforge.items.IItemHandler filler(Level level, BlockPos pos) {
        return new net.neoforged.neoforge.items.IItemHandler() {
            @Override
            public int getSlots() {
                return 1;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                BlockState st = level.getBlockState(pos);
                if (stack.isEmpty() || !food(stack) || !(st.getBlock() instanceof CatBowlBlock) || st.getValue(FOOD) >= 4) return stack;
                if (!simulate) {
                    level.setBlock(pos, st.setValue(FOOD, st.getValue(FOOD) + 1), Block.UPDATE_ALL);
                    level.playSound(null, pos, net.minecraft.sounds.SoundEvents.FISH_SWIM, net.minecraft.sounds.SoundSource.BLOCKS, 0.3F, 1.4F);
                }
                return stack.copyWithCount(stack.getCount() - 1);
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return 1;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return food(stack);
            }
        };
    }

    public static boolean food(ItemStack stack) {
        return stack.is(ItemTags.CAT_FOOD) || stack.is(Items.COOKED_COD) || stack.is(Items.COOKED_SALMON) || stack.is(Items.TROPICAL_FISH);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                              BlockHitResult hit) {
        if (stack.getItem() instanceof DyeItem dye && state.getValue(COLOR) != dye.getDyeColor()) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(COLOR, dye.getDyeColor()), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                stack.consume(1, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // water (a bucket fills it, a bottle a third): its water dish beside the bowl
        boolean bucket = stack.is(Items.WATER_BUCKET), bottle = stack.is(Items.POTION)
                && stack.getOrDefault(net.minecraft.core.component.DataComponents.POTION_CONTENTS, net.minecraft.world.item.alchemy.PotionContents.EMPTY)
                .is(net.minecraft.world.item.alchemy.Potions.WATER);
        if (bucket || bottle) {
            if (state.getValue(WATER) >= 3) {
                return ItemInteractionResult.FAIL;
            }
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(WATER, bucket ? 3 : state.getValue(WATER) + 1), Block.UPDATE_ALL);
                level.playSound(null, pos, bucket ? SoundEvents.BUCKET_EMPTY : SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.8F, 1.2F);
                if (!player.getAbilities().instabuild) {
                    player.setItemInHand(hand, net.minecraft.world.item.ItemUtils.createFilledResult(stack, player,
                            new ItemStack(bucket ? Items.BUCKET : Items.GLASS_BOTTLE)));
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (food(stack)) {
            if (state.getValue(FOOD) >= 4) {
                return ItemInteractionResult.FAIL;
            }
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(FOOD, state.getValue(FOOD) + 1), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.FISH_SWIM, SoundSource.BLOCKS, 0.6F, 1.4F);
                stack.consume(1, player);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    /** A cat's eaten a serving: one less in the bowl. */
    static void eaten(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CatBowlBlock && state.getValue(FOOD) > 0) {
            level.setBlock(pos, state.setValue(FOOD, state.getValue(FOOD) - 1), Block.UPDATE_ALL);
        }
    }

    /** A cat's had a drink: a little less water (the dish stays, empty, at 1 - its last drink leaves it at 0 and it's gone). */
    static void drank(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof CatBowlBlock && state.getValue(WATER) > 0) {
            level.setBlock(pos, state.setValue(WATER, state.getValue(WATER) - 1), Block.UPDATE_ALL);
        }
    }

    /** Where its water is (the dish's middle, on the surface). */
    static net.minecraft.world.phys.Vec3 water(BlockPos pos) {
        return new net.minecraft.world.phys.Vec3(pos.getX() + 12.0 / 16, pos.getY() + 1.6 / 16, pos.getZ() + 0.5);
    }

    /** Ripples and drops as a cat laps at its water. */
    static void lapping(ServerLevel level, BlockPos pos) {
        var w = water(pos);
        level.sendParticles(ParticleTypes.SPLASH, w.x, w.y + 0.02, w.z, 2, 0.06, 0.0, 0.06, 0.0);
    }

    /** Crumbs while a cat eats. */
    static void crumbs(ServerLevel level, BlockPos pos) {
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.COD)), pos.getX() + 0.5, pos.getY() + 0.2,
                pos.getZ() + 0.5, 3, 0.1, 0.05, 0.1, 0.05);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.cat_bowl").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.dye").withStyle(ChatFormatting.DARK_GRAY));
    }
}
