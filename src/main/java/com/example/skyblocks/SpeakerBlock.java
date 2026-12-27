package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import org.jetbrains.annotations.Nullable;

/**
 * A speaker: its cone thumps with the bass of the music playing nearby (client/SpeakerRenderer), and it carries the
 * music's reaction further: a speaker within 24 blocks of a playing jukebox makes everything near the speaker react
 * as if the jukebox were there.
 */
public class SpeakerBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<SpeakerBlock> CODEC = simpleCodec(SpeakerBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** How loud it plays what it carries: quiet, normal, loud. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty VOLUME =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("volume", 0, 2);
    /** How far its sound carries: 8, 16 or 24 blocks. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty REACH =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("reach", 0, 2);
    private static final float[] GAIN = {0.45F, 1.0F, 1.6F};

    /** Its sound's loudness (times the screen's). */
    public static float gain(BlockState state) {
        return state.hasProperty(VOLUME) ? GAIN[state.getValue(VOLUME)] : 1.0F;
    }

    /** How far its sound carries (blocks). */
    public static float reach(BlockState state) {
        return state.hasProperty(REACH) ? 8.0F * (state.getValue(REACH) + 1) : 24.0F;
    }

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(VOLUME, REACH);
    }

    @Override
    public String settingsKey() {
        return "speaker";
    }

    public SpeakerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(VOLUME, 1).setValue(REACH, 2));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, VOLUME, REACH);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** Right-click with a dye: the light's colour (ends RGB mode). */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, net.minecraft.world.level.Level level,
                                                                  BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                                  net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.DyeItem dye) || !(level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            speaker.setColour(dye.getDyeColor().getTextureDiffuseColor());
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.DYE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Right-click with an empty hand: its settings (volume, reach). Sneak + right-click: RGB mode on / off. */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
                                                                   net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            if (level.isClientSide) com.example.skyblocks.client.ClientAccess.openSettings(pos);
            return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker)) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            speaker.setRgb(!speaker.rgb());
            player.displayClientMessage(Component.translatable(speaker.rgb() ? "message.skyblocks.speaker_rgb_on" : "message.skyblocks.speaker_rgb_off")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BIT.value(), net.minecraft.sounds.SoundSource.BLOCKS, 0.6F,
                    speaker.rgb() ? 1.4F : 0.8F);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SpeakerBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.speaker").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.speaker_colour").withStyle(ChatFormatting.GRAY));
    }
}
