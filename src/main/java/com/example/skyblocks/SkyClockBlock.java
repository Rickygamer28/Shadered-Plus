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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A sky clock: a round wall clock whose face is the sky outside as it is now - the sun climbing and setting, sunrise and
 * sunset colours, the stars and the moon (in its phase) by night, greyed over in rain - its hand on the sun
 * (client/SkyClockRenderer). FACING: the way it faces out from the wall.
 */
public class SkyClockBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<SkyClockBlock> CODEC = simpleCodec(SkyClockBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape SOUTH = Block.box(1, 1, 0, 15, 15, 2), NORTH = Block.box(1, 1, 14, 15, 15, 16),
            EAST = Block.box(0, 1, 1, 2, 15, 15), WEST = Block.box(14, 1, 1, 16, 15, 15);

    /** Its alarm: off, or a chime (and a redstone pulse) at dawn, noon, dusk or midnight. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty ALARM =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("alarm", 0, 4);
    /** (Ringing just now: its pulse on.) */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty RINGING =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("ringing");
    /** The alarms' times of day (the game's: 0 is sunrise's end, 6000 noon...): dawn, noon, dusk, midnight. */
    private static final int[] ALARMS = {0, 23200, 6000, 12500, 18000};
    private static final int RING = 30;

    public SkyClockBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(ALARM, 0).setValue(RINGING, false));
    }

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(ALARM);
    }

    @Override
    public String settingsKey() {
        return "sky_clock";
    }

    /** Sneak + right-click (empty hand): its alarm. */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
                                                                   net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ---- the time, for redstone: a comparator reads the hour (0 midnight, 4 sunrise, 8 noon, 12 sunset); its alarm ----

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, net.minecraft.world.level.Level level, BlockPos pos) {
        long t = Math.floorMod(level.getDayTime() + 6000L, 24000L); // (from midnight)
        return (int) Math.min(15, t * 16 / 24000);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return state.getValue(ALARM) != 0;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(RINGING) ? 15 : 0;
    }

    /** (On the server: its alarm rung as the day passes its time; a comparator behind it told the hour.) */
    static void serverTick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, SimpleRenderedBlockEntity be) {
        long now = level.getGameTime();
        if (Math.floorMod(now + pos.asLong(), 10L) != 0) {
            return;
        }
        int alarm = state.getValue(ALARM);
        long t = Math.floorMod(level.getDayTime(), 24000L);
        boolean ring = alarm != 0 && level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)
                && Math.floorMod(t - ALARMS[alarm], 24000L) < RING;
        if (ring != state.getValue(RINGING)) {
            level.setBlock(pos, state.setValue(RINGING, ring), Block.UPDATE_ALL);
            if (ring) { // (a little chord, rising)
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.26F);
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, 1.5F);
            }
        }
        if (Math.floorMod(now + pos.asLong(), 20L) == 0) {
            level.updateNeighbourForOutputSignal(pos, state.getBlock());
        }
    }

    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(net.minecraft.world.level.Level level, BlockState state,
                                                                                                        net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.SKY_CLOCK.get(), SkyClockBlock::serverTick);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ALARM, RINGING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (face.getAxis().isVertical()) {
            face = context.getHorizontalDirection().getOpposite();
        }
        BlockState state = defaultBlockState().setValue(FACING, face);
        return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction out = state.getValue(FACING);
        BlockPos behind = pos.relative(out.getOpposite());
        return level.getBlockState(behind).isFaceSturdy(level, behind, out);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        return dir == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, next, level, pos, nextPos);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> NORTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> SOUTH;
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.SKY_CLOCK.get(), pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.sky_clock").withStyle(ChatFormatting.GRAY));
    }
}
