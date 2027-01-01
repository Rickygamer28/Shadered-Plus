package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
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
 * The jellyfish tank: a tall water column (2 blocks) with glowing jellyfish drifting and pulsing in it, bubbles rising.
 * Same controls as the lava lamps: right-click its light on / off (the jellyfish still glow a little in the dark);
 * a dye: their colour; sneak + right-click: RGB. Drawn by client/JellyTankRenderer (shaders/core/jelly_tank).
 */
public class JellyfishTankBlock extends BigLavaLampBlock {
    public static final MapCodec<JellyfishTankBlock> CODEC = simpleCodec(JellyfishTankBlock::new);
    private static final VoxelShape SHAPE = Block.box(1.0, 0.0, 1.0, 15.0, 16.0, 15.0);
    /** Which jellyfish (kept on the lower half): moon jellies, lion's manes, comb jellies - glowstone dust for the next. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty KIND =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("kind", 0, 3);

    public JellyfishTankBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(KIND);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                  net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.DRIED_KELP)) {
            // dried kelp: food sprinkled in - they gather up at the top for it, glowing brighter a while
            BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
            if (!level.getBlockState(lower).is(this)) {
                return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide) {
                if (!player.getAbilities().instabuild) stack.shrink(1);
                level.playSound(null, lower, SoundEvents.FISH_SWIM, SoundSource.BLOCKS, 0.6F, 1.4F);
                level.blockEvent(lower, this, FEED, level.random.nextInt(1024));
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!stack.is(net.minecraft.world.item.Items.GLOWSTONE_DUST)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
        BlockState base = level.getBlockState(lower);
        if (!base.is(this)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) { // (the next kind - the dust isn't used up)
            int next = (base.getValue(KIND) + 1) % 4;
            level.setBlock(lower, base.setValue(KIND, next), Block.UPDATE_ALL);
            level.playSound(null, lower, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 0.8F + 0.25F * next);
            player.displayClientMessage(Component.translatable("message.skyblocks.jellyfish_kind." + next), true);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** (A block event: fed - its food sprinkled in, the param a seed.) */
    public static final int FEED = 5;

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id == FEED) {
            if (level.isClientSide) com.example.skyblocks.client.ClientAccess.feedJellies(pos, param); // (client-only class)
            return true;
        }
        return super.triggerEvent(state, level, pos, id, param);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(HALF) == DoubleBlockHalf.LOWER && random.nextInt(40) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT,
                    SoundSource.BLOCKS, 0.25F, 0.9F + random.nextFloat() * 0.2F, false);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? GlowColourBlockEntity.jellyTank(pos, state) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.jellyfish_tank").withStyle(ChatFormatting.GRAY));
    }
}
