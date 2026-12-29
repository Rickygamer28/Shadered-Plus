package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A music box: click it and its lid opens, a little dancer rises and turns, its key turns, and it plays a tune on
 * bells (MusicBoxSongs: Brahms' lullaby, Twinkle Twinkle, Fur Elise - sneak-click for the next); click again to stop.
 * While it plays, the fish in aquariums near it and the fireflies over ponds near it move in time with the notes, and
 * the synthwave skies react to it (client/MusicReactor hears note-block sounds). The tune is played on each computer
 * from when it started (MusicBoxBlockEntity), so everyone hears it together.
 */
public class MusicBoxBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<MusicBoxBlock> CODEC = simpleCodec(MusicBoxBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty PLAYING = BooleanProperty.create("playing");
    public static final IntegerProperty SONG = IntegerProperty.create("song", 0, MusicBoxSongs.COUNT - 1);
    /** (Winds down: each click winds it, and it plays a while, slowing at the end, till it stops - off, it plays till clicked.) */
    public static final BooleanProperty WIND = BooleanProperty.create("wind");
    /** Who turns on it: 0 the dancer, 1 a little bird (a feather), 2 a crystal (an amethyst shard), 3 a flower (a flower). */
    public static final IntegerProperty FIGURE = IntegerProperty.create("figure", 0, 3);
    private static final VoxelShape SHAPE_NS = Block.box(3, 0, 4, 13, 7, 12), SHAPE_EW = Block.box(4, 0, 3, 12, 7, 13);

    public MusicBoxBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PLAYING, false).setValue(SONG, 0)
                .setValue(WIND, false).setValue(FIGURE, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PLAYING, SONG, WIND, FIGURE);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? SHAPE_NS : SHAPE_EW;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); // (facing you)
    }

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(WIND);
    }

    @Override
    public String settingsKey() {
        return "music_box";
    }

    /** Winding turned on or off while it plays: started again, wound or not. */
    @Override
    public void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        level.setBlock(pos, changed, Block.UPDATE_ALL);
        if (changed.getValue(PLAYING) && level.getBlockEntity(pos) instanceof MusicBoxBlockEntity box) {
            box.start(level.getGameTime() + 4L, changed.getValue(WIND) ? MusicBoxBlockEntity.WOUND : 0L);
        }
    }

    /** Which figure an item puts on it (0 none of them). */
    private static int figureFor(ItemStack stack) {
        if (stack.is(net.minecraft.world.item.Items.FEATHER)) return 1;
        if (stack.is(net.minecraft.world.item.Items.AMETHYST_SHARD)) return 2;
        if (stack.is(net.minecraft.tags.ItemTags.SMALL_FLOWERS)) return 3;
        return 0;
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                   net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (stack.is(net.minecraft.world.item.Items.CLOCK)) {
            if (level.isClientSide) {
                com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        int figure = figureFor(stack);
        if (figure == 0) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            // (its figure swapped - the same again: the dancer back)
            int next = state.getValue(FIGURE) == figure ? 0 : figure;
            level.setBlock(pos, state.setValue(FIGURE, next), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.5F, 1.6F);
            player.displayClientMessage(Component.translatable("message.skyblocks.music_box.figure." + next), true);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            BlockState next;
            if (player.isShiftKeyDown()) { // (the next tune, from its start)
                next = state.setValue(SONG, (state.getValue(SONG) + 1) % MusicBoxSongs.COUNT).setValue(PLAYING, true);
            } else {
                next = state.setValue(PLAYING, !state.getValue(PLAYING));
            }
            if (level.getBlockEntity(pos) instanceof MusicBoxBlockEntity box) {
                if (next.getValue(PLAYING)) {
                    // (winding it: its key turned, and it plays a while)
                    box.start(level.getGameTime() + 4L, state.getValue(WIND) ? MusicBoxBlockEntity.WOUND : 0L);
                    if (state.getValue(WIND)) level.playSound(null, pos, SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), SoundSource.BLOCKS, 0.35F, 1.8F);
                } else {
                    box.start(box.start(), 0L); // (stopped by hand: not wound down)
                }
            }
            level.setBlock(pos, next, Block.UPDATE_ALL);
            if (player.isShiftKeyDown()) { // (which tune)
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.music_box." + MusicBoxSongs.NAMES[next.getValue(SONG)]), true);
            }
            level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.25F, next.getValue(PLAYING) ? 1.8F : 1.5F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MusicBoxBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, ModBlockEntities.MUSIC_BOX.get(), MusicBoxBlockEntity::clientTick)
                : state.getValue(WIND) ? createTickerHelper(type, ModBlockEntities.MUSIC_BOX.get(), MusicBoxBlockEntity::serverTick) : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.music_box").withStyle(ChatFormatting.GRAY));
    }
}
