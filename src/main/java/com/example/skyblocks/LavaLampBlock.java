package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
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
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A lava lamp: blobs of glowing wax rising, stretching, breaking up and sinking in a glass of liquid (drawn by
 * client/LavaLampRenderer and shaders/core/lava_lamp). Right-click: on / off (off, the wax settles at the bottom);
 * with a dye: the wax's colour; sneak + right-click: RGB (cycling through the rainbow).
 */
public class LavaLampBlock extends BaseEntityBlock {
    public static final MapCodec<LavaLampBlock> CODEC = simpleCodec(LavaLampBlock::new);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final VoxelShape SHAPE = Block.box(4.5, 0.0, 4.5, 11.5, 15.5, 11.5);

    public LavaLampBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, true));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.CLOCK) && !(this instanceof FireTornadoBlock) && level.getBlockEntity(pos) instanceof GlowColourBlockEntity lamp) {
            // a clock: its pace (lazy, as ever, lively)
            if (!level.isClientSide) {
                lamp.setSpeed(lamp.speed() + 1);
                player.displayClientMessage(Component.translatable("message.skyblocks.lava_lamp.speed." + lamp.speed()).withStyle(ChatFormatting.GOLD), true);
                level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5F, 0.8F + 0.25F * lamp.speed());
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(net.minecraft.world.item.Items.GLOWSTONE_DUST) && !(this instanceof FireTornadoBlock) && level.getBlockEntity(pos) instanceof GlowColourBlockEntity lamp) {
            // glowstone dust: a glitter lamp (sparkling flakes swirling in coloured liquid), or back to wax - the dust isn't used up
            if (!level.isClientSide) {
                lamp.setGlitter(!lamp.glitter());
                player.displayClientMessage(Component.translatable(lamp.glitter() ? "message.skyblocks.lava_lamp.glitter" : "message.skyblocks.lava_lamp.wax")
                        .withStyle(ChatFormatting.GOLD), true);
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, lamp.glitter() ? 1.6F : 0.9F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(stack.getItem() instanceof DyeItem dye) || !(level.getBlockEntity(pos) instanceof GlowColourBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        // (a lava lamp's top half of the glass: its second wax colour - two-colour wax; the same dye again, or its first
        //  colour, back to one colour)
        double hy = hit.getLocation().y - pos.getY();
        if (!(this instanceof FireTornadoBlock) && !(this instanceof JellyfishTankBlock) && hy > (this instanceof BigLavaLampBlock ? 1.08 : 0.56)) {
            if (!level.isClientSide) {
                int id = dye.getDyeColor().getId();
                boolean one = be.second() == id || !be.rgb() && be.colour() == dye.getDyeColor().getTextureDiffuseColor();
                be.setSecond(one ? -1 : id);
                if (!one && !player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                player.displayClientMessage(one ? Component.translatable("message.skyblocks.lava_lamp.one_colour")
                        : Component.translatable("message.skyblocks.lava_lamp.two_colour",
                        Component.translatable("color.minecraft." + dye.getDyeColor().getName())).withStyle(ChatFormatting.GOLD), true);
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, one ? 0.8F : 1.2F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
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

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) {
                if (level.getBlockEntity(pos) instanceof GlowColourBlockEntity be) {
                    be.setRgb(!be.rgb());
                    player.displayClientMessage(Component.translatable(be.rgb() ? "message.skyblocks.rgb_on" : "message.skyblocks.rgb_off")
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
            } else {
                level.setBlock(pos, state.cycle(LIT), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5F, state.getValue(LIT) ? 0.7F : 1.0F);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GlowColourBlockEntity.lavaLamp(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.lava_lamp").withStyle(ChatFormatting.GRAY));
    }
}
