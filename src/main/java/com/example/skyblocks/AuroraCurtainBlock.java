package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * The Aurora Curtain: a slim rail that an aurora hangs from - folds of light down to the floor (or up to 8 blocks),
 * waving, brightest at its lower edge (client/AuroraCurtainRenderer, shaders/core/aurora_curtain). Curtains side by
 * side make one. Right-click it with a dye for its lower colour; sneak and right-click for its upper colour.
 */
public class AuroraCurtainBlock extends Block implements EntityBlock, BlockSettings {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final EnumProperty<DyeColor> BOTTOM = EnumProperty.create("bottom", DyeColor.class);
    public static final EnumProperty<DyeColor> TOP = EnumProperty.create("top", DyeColor.class);
    private static final VoxelShape ALONG_X = box(0, 13, 6, 16, 16, 10), ALONG_Z = box(6, 13, 0, 10, 16, 16);

    /** Only at night: fading in at dusk and out at dawn (indoors, where no daylight reaches, it's always night). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty NIGHT =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("night");
    /** How fast its folds sway: slowly, as ever, briskly. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty SPEED =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("speed", 0, 2);
    /** Shimmering slowly through every colour instead of its two dyes (glowstone dust: on and off; a dye: its dyes again). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty RAINBOW =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("rainbow");

    public AuroraCurtainBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(BOTTOM, DyeColor.LIME).setValue(TOP, DyeColor.PURPLE)
                .setValue(NIGHT, false).setValue(SPEED, 1).setValue(RAINBOW, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, BOTTOM, TOP, NIGHT, SPEED, RAINBOW);
    }

    // ---- its settings (sneak + right-click with an empty hand): the whole curtain's ----

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return java.util.List.of(NIGHT, SPEED);
    }

    @Override
    public String settingsKey() {
        return "aurora_curtain";
    }

    /** A setting changed: the curtains side by side with it (in its line) take it too. */
    @Override
    public void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        Direction.Axis axis = state.getValue(AXIS);
        for (Direction d : new Direction[] {Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE),
                Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE)}) {
            BlockPos.MutableBlockPos p = pos.mutable();
            for (int n = 0; n < 32; n++) {
                p.move(d);
                BlockState s = level.getBlockState(p);
                if (!s.is(this) || s.getValue(AXIS) != axis) break;
                level.setBlock(p, s.setValue(NIGHT, changed.getValue(NIGHT)).setValue(SPEED, changed.getValue(SPEED)), 3);
            }
        }
        level.setBlock(pos, changed, 3);
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Little sparkles drifting off its lower edge, in its lower colour (none while it's faded out by day). */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (random.nextInt(3) != 0) {
            return;
        }
        com.example.skyblocks.client.AuroraCurtainRenderer.sparkle(level, pos, state, random); // (client-only class: animateTick's only on a client)
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // (across the way you're looking: you see its face)
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getClockWise().getAxis());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.X ? ALONG_X : ALONG_Z;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                              BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.GLOWSTONE_DUST)) { // (the dust isn't used up)
            if (!level.isClientSide) {
                boolean rainbow = !state.getValue(RAINBOW);
                level.setBlock(pos, state.setValue(RAINBOW, rainbow), 3);
                level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, rainbow ? 1.8F : 0.8F);
                player.displayClientMessage(Component.translatable(rainbow ? "message.skyblocks.aurora_curtain.rainbow" : "message.skyblocks.aurora_curtain.dyes"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(stack.getItem() instanceof DyeItem dye)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        boolean top = player.isShiftKeyDown();
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(top ? TOP : BOTTOM, dye.getDyeColor()).setValue(RAINBOW, false), 3);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, top ? 1.5F : 1.0F);
            player.displayClientMessage(Component.translatable(top ? "message.skyblocks.aurora_curtain.top" : "message.skyblocks.aurora_curtain.bottom",
                    Component.translatable("color.minecraft." + dye.getDyeColor().getName())), true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.AURORA_CURTAIN.get(), pos, state);
    }
}
