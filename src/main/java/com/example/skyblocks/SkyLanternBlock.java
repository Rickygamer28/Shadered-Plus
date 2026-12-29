package com.example.skyblocks;

import com.example.skyblocks.island.ShaderedSkyItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A sky lantern: a lantern with a sky inside its glass (any Shadered sky - right-click it with a sky block to put that
 * sky in), lighting the room round it in that sky's colours (client/SkyLanternRenderer). Stands, or hangs from a chain.
 */
public class SkyLanternBlock extends LanternBlock implements EntityBlock {
    // (a paper sky lantern: its bamboo ring and burner, its paper tapering out to a rounded top - client/SkyLanternRenderer)
    private static final VoxelShape STANDING_SHAPE = Shapes.or(box(5, 0, 5, 11, 1.75, 11), box(4, 1.75, 4, 12, 12.6, 12));
    private static final VoxelShape HANGING_SHAPE = Shapes.or(box(5, 3, 5, 11, 3.75, 11), box(4, 3.75, 4, 12, 14.6, 12), box(7.5, 14.6, 7.5, 8.5, 16, 8.5));

    public SkyLanternBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(HANGING) ? HANGING_SHAPE : STANDING_SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SkyLanternBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.sky_lantern").withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                              BlockHitResult hit) {
        if ((stack.is(net.minecraft.world.item.Items.FLINT_AND_STEEL) || stack.is(net.minecraft.world.item.Items.FIRE_CHARGE))
                && level.getBlockEntity(pos) instanceof SkyLanternBlockEntity lit) {
            // lit: it fills with hot air and lifts off, drifting up and away with the wind - gone (SkyLanternEntity)
            if (!level.isClientSide) {
                SkyLanternEntity flying = new SkyLanternEntity(ModEntities.SKY_LANTERN.get(), level);
                flying.setSky(lit.sky(), lit.pass());
                // a wish: paper renamed to it, held in the other hand - it goes up with the lantern (the paper with it)
                ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
                boolean wished = other.is(net.minecraft.world.item.Items.PAPER) && other.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
                if (wished) {
                    flying.wish(other.getHoverName().getString(), player.getUUID());
                    if (!player.getAbilities().instabuild) other.shrink(1);
                }
                flying.moveTo(pos.getX() + 0.5, pos.getY() + (state.getValue(HANGING) ? 2.0 / 16 : 0.0), pos.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
                level.removeBlock(pos, false);
                level.addFreshEntity(flying);
                if (stack.is(net.minecraft.world.item.Items.FLINT_AND_STEEL)) {
                    stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
                    level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                } else {
                    if (!player.getAbilities().instabuild) stack.shrink(1);
                    level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6F, 1.4F);
                }
                level.playSound(null, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.8F, 1.3F);
                player.displayClientMessage(Component.translatable(wished ? "message.skyblocks.sky_lantern.wished" : "message.skyblocks.sky_lantern.released"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        ShaderedSkyItems.Sky sky = ShaderedSkyItems.sky(stack);
        if (sky == null || !(level.getBlockEntity(pos) instanceof SkyLanternBlockEntity lantern)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            lantern.setSky(sky.type().name(), sky.pass().name());
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 1.2F);
            player.displayClientMessage(Component.translatable("message.skyblocks.sky_lantern.sky", stack.getHoverName()), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
