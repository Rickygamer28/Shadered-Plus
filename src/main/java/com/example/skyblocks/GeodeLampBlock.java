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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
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
 * A crystal geode lamp: a cluster of glowing crystals in a cracked-open geode, throwing sparkling spots of coloured light
 * over the walls round it (client/GeodeLampRenderer). Right-click to change its crystals: amethyst, aqua, rose,
 * citrine, rainbow, moonstone.
 */
public class GeodeLampBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<GeodeLampBlock> CODEC = simpleCodec(GeodeLampBlock::new);
    public static final IntegerProperty CRYSTAL = IntegerProperty.create("crystal", 0, 5);
    /** Its spots of light sparkling with the music playing near. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty MUSIC =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("music");
    /** A soft chime as someone walks past it. Off at first. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty CHIME =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("chime");
    /** Its spots of light slowly drifting and turning round the room. On at first. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty DRIFT =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("drift");

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return java.util.List.of(MUSIC, CHIME, DRIFT);
    }

    @Override
    public String settingsKey() {
        return "geode_lamp";
    }

    /** (Chiming: once a second at most, for someone walking by within two and a half blocks.) */
    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                                                         net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide || !state.getValue(CHIME)) {
            return null;
        }
        return (l, p, s, be) -> {
            if (!(be instanceof SimpleRenderedBlockEntity lamp) || (l.getGameTime() + p.hashCode()) % 5 != 0 || l.getGameTime() - lamp.clientTick < 20) {
                return;
            }
            for (Player near : l.players()) {
                double dx = near.getX() - near.xo, dz = near.getZ() - near.zo;
                if (!near.isSpectator() && near.distanceToSqr(p.getCenter()) < 2.5 * 2.5 && dx * dx + dz * dz > 0.0004) {
                    lamp.clientTick = l.getGameTime(); // (on the server: when it last chimed)
                    float pitch = 0.9F + l.random.nextFloat() * 0.6F;
                    l.playSound(null, p, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.55F, pitch);
                    if (l.random.nextBoolean()) {
                        l.playSound(null, p, SoundEvents.AMETHYST_CLUSTER_STEP, SoundSource.BLOCKS, 0.35F, pitch * 1.3F);
                    }
                    return;
                }
            }
        };
    }
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 13, 14);

    public GeodeLampBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CRYSTAL, 0).setValue(MUSIC, true).setValue(CHIME, false).setValue(DRIFT, true));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CRYSTAL, MUSIC, CHIME, DRIFT);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return Block.canSupportCenter(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        return dir == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, dir, next, level, pos, nextPos);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) { // its settings
            if (level.isClientSide) {
                com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.cycle(CRYSTAL), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, 0.8F + level.random.nextFloat() * 0.4F);
            player.displayClientMessage(Component.translatable("message.skyblocks.geode_lamp." + state.cycle(CRYSTAL).getValue(CRYSTAL)), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.GEODE_LAMP.get(), pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.geode_lamp").withStyle(ChatFormatting.GRAY));
    }
}
