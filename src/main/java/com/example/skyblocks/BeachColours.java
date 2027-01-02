package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** The fabric of a beach umbrella or a deck chair: any dye's colour, dyed on where it stands. */
public final class BeachColours {
    private BeachColours() {}

    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);

    /** A dye used on it: its fabric that colour (the block at pos, and any other part given). */
    public static ItemInteractionResult dye(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, BlockPos... others) {
        if (!(stack.getItem() instanceof DyeItem dye) || state.getValue(COLOR) == dye.getDyeColor()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(COLOR, dye.getDyeColor()), 3);
            for (BlockPos o : others) {
                BlockState os = level.getBlockState(o);
                if (os.is(state.getBlock())) level.setBlock(o, os.setValue(COLOR, dye.getDyeColor()), 3);
            }
            level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
