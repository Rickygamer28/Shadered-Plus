package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A stage: half a block high, side by side they make one stage with a row of bulbs round its edge chasing to the
 * music; when a song starts, a burst of stage smoke (client/StageRenderer).
 */
public class StageBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<StageBlock> CODEC = simpleCodec(StageBlock::new);
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 8, 16);
    /** Its bulbs' colour: a dye's (0-15), or 16 as ever (warm yellow and white). The whole joined stage's. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty BULBS =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("bulbs", 0, 16);
    /** Pyro: sparks shooting up off its edge on the hardest beats. Off at first. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty PYRO =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("pyro");
    /** Curtains along its front edge: 0 none; 1 + the front's direction (2D value: south, west, north, east). The whole joined stage's. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty CURTAIN =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("curtain", 0, 4);
    private static final int MAX_JOINED = 1024;

    public StageBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BULBS, 16).setValue(PYRO, false).setValue(CURTAIN, 0));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BULBS, PYRO, CURTAIN);
    }

    /** Placed by a stage: one with it (its bulbs, its pyro). */
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockState next = context.getLevel().getBlockState(context.getClickedPos().relative(d));
            if (next.getBlock() instanceof StageBlock) {
                return defaultBlockState().setValue(BULBS, next.getValue(BULBS)).setValue(PYRO, next.getValue(PYRO)).setValue(CURTAIN, next.getValue(CURTAIN));
            }
        }
        return defaultBlockState();
    }

    // ---- its settings (sneak + right-click with an empty hand); a dye: its bulbs' colour - the whole joined stage ----

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(PYRO);
    }

    @Override
    public String settingsKey() {
        return "stage";
    }

    @Override
    public void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        for (BlockPos p : joined(level, pos)) {
            BlockState s = level.getBlockState(p);
            level.setBlock(p, s.setValue(PYRO, changed.getValue(PYRO)), Block.UPDATE_ALL);
        }
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                                   net.minecraft.world.phys.BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                                  net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
                                                                  net.minecraft.world.phys.BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.RED_WOOL)) {
            // red wool: curtains hung along the stage's front - the edge facing you (the same again: taken down)
            if (!level.isClientSide) {
                int front = 1 + player.getDirection().getOpposite().get2DDataValue();
                int set = state.getValue(CURTAIN) == front ? 0 : front;
                for (BlockPos p : joined(level, pos)) {
                    level.setBlock(p, level.getBlockState(p).setValue(CURTAIN, set), Block.UPDATE_ALL);
                }
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.WOOL_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, set == 0 ? 0.8F : 1.0F);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(set == 0 ? "message.skyblocks.stage.curtains_off"
                        : "message.skyblocks.stage.curtains_on"), true);
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(stack.getItem() instanceof net.minecraft.world.item.DyeItem dye)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            int c = dye.getDyeColor().getId();
            int set = state.getValue(BULBS) == c ? 16 : c; // (the same dye again: back to warm yellow and white)
            for (BlockPos p : joined(level, pos)) {
                level.setBlock(p, level.getBlockState(p).setValue(BULBS, set), Block.UPDATE_ALL);
            }
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.DYE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The stage blocks joined to this one, side by side. */
    private static java.util.Set<BlockPos> joined(Level level, BlockPos start) {
        java.util.Set<BlockPos> found = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
        found.add(start);
        todo.add(start);
        while (!todo.isEmpty() && found.size() < MAX_JOINED) {
            BlockPos p = todo.poll();
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos n = p.relative(d);
                if (!found.contains(n) && level.getBlockState(n).getBlock() instanceof StageBlock) {
                    found.add(n);
                    todo.add(n);
                }
            }
        }
        return found;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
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
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.STAGE.get(), pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.stage").withStyle(ChatFormatting.GRAY));
    }
}
