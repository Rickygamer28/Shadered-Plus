package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
 * An echo field: round it, whatever moves - players, mobs, dropped items - leaves a trail of fading rainbow ghosts of
 * itself, like a long-exposure photo (client/EchoField). Right-click: how far it reaches (4, 8 or 12 blocks). A dye:
 * its ghosts that colour. Sneak + right-click: its settings - their colours (rainbow, ghostly, a dye's), how long its
 * trails are, and whose (everything's, only players', only mobs').
 */
public class EchoFieldBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<EchoFieldBlock> CODEC = simpleCodec(EchoFieldBlock::new);
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 2);
    public static final int[] RADII = {4, 8, 12};
    /** Its ghosts' colours: 0 rainbow, 1 ghostly (white-blue), 2-17 a dye's (its id + 2). */
    public static final IntegerProperty COLOUR = IntegerProperty.create("colour", 0, 17);
    /** How long its trails are: 0 short, 1 as they were, 2 long. */
    public static final IntegerProperty LENGTH = IntegerProperty.create("length", 0, 2);
    /** Whose trails it shows: 0 everything's, 1 only players', 2 only mobs' (not players, nor dropped things). */
    public static final IntegerProperty WHO = IntegerProperty.create("who", 0, 2);
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 6, 14);

    public EchoFieldBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SIZE, 1).setValue(COLOUR, 0).setValue(LENGTH, 1).setValue(WHO, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SIZE, COLOUR, LENGTH, WHO);
    }

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return java.util.List.of(COLOUR, LENGTH, WHO);
    }

    @Override
    public String settingsKey() {
        return "echo_field";
    }

    /** A dye: its ghosts that dye's colour. */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.DyeItem dye)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(COLOUR, dye.getDyeColor().getId() + 2), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) { // its settings
            if (level.isClientSide) {
                com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        int size = (state.getValue(SIZE) + 1) % 3;
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(SIZE, size), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 0.8F + size * 0.3F);
        } else {
            player.displayClientMessage(Component.translatable("message.skyblocks.echo_field", RADII[size]), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.ECHO_FIELD.get(), pos, state);
    }
}
