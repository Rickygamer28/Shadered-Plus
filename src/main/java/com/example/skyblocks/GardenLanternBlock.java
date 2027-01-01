package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A stone garden lantern: a wide foot, a post, a fire box with a candle inside (paper windows front and back, round
 * moon windows at the sides), a broad roof and a knob on top. Left to itself it lights at dusk and goes out at dawn
 * (always lit where there's no day); right-click: always lit, or out. Moths come to it at night (client/
 * GardenLanternRenderer), and in the snow its roof gets a cap of snow, melting off again once it's warm.
 */
public class GardenLanternBlock extends BaseEntityBlock {
    public static final MapCodec<GardenLanternBlock> CODEC = simpleCodec(GardenLanternBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty LIT = net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;
    public static final BooleanProperty SNOWY = net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY;
    public static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(3, 0, 3, 13, 2, 13), Block.box(6, 2, 6, 10, 7, 10),
            Block.box(4, 7, 4, 12, 8, 12), Block.box(4.5, 8, 4.5, 11.5, 12, 11.5), Block.box(2, 12, 2, 14, 14, 14), Block.box(5, 14, 5, 11, 16, 11));

    public enum Mode implements StringRepresentable {
        AUTO("auto"), ON("on"), OFF("off");
        private final String name;

        Mode(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public GardenLanternBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false).setValue(SNOWY, false).setValue(MODE, Mode.AUTO));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, SNOWY, MODE);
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
        BlockState s = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        return s.setValue(LIT, lit(context.getLevel(), s));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.GARDEN_LANTERN.get(), pos, state);
    }

    static boolean lit(Level level, BlockState state) {
        return switch (state.getValue(MODE)) {
            case ON -> true;
            case OFF -> false;
            default -> !level.isDay(); // (dusk till dawn; where there's no day at all, always)
        };
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!old.is(this)) level.scheduleTick(pos, this, 20);
    }

    /** A look every few seconds: dusk or dawn, and snow. */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockState now = state.setValue(LIT, lit(level, state));
        var biome = level.getBiome(pos).value();
        boolean cold = biome.coldEnoughToSnow(pos);
        if (!cold) {
            now = now.setValue(SNOWY, false); // (warm: the snow melts off)
        } else if (level.isRaining() && level.canSeeSky(pos.above()) && random.nextInt(4) == 0) {
            now = now.setValue(SNOWY, true); // (snowing on it: a cap builds up)
        }
        if (now != state) level.setBlock(pos, now, Block.UPDATE_ALL);
        level.scheduleTick(pos, this, 60 + random.nextInt(20));
    }

    /** Right-click: lights by itself, always lit, out. A shovel brushes its snow off. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        Mode next = Mode.values()[(state.getValue(MODE).ordinal() + 1) % Mode.values().length];
        if (!level.isClientSide) {
            BlockState s = state.setValue(MODE, next);
            s = s.setValue(LIT, lit(level, s));
            level.setBlock(pos, s, Block.UPDATE_ALL);
            level.playSound(null, pos, s.getValue(LIT) && !state.getValue(LIT) ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.CANDLE_EXTINGUISH,
                    SoundSource.BLOCKS, 0.6F, 1.0F);
            player.displayClientMessage(Component.translatable("message.skyblocks.garden_lantern." + next.getSerializedName()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                   net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(SNOWY) && stack.getItem() instanceof net.minecraft.world.item.ShovelItem) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(SNOWY, false), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 0.8F, 1.0F);
                if (!player.getAbilities().instabuild) stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            }
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** A candle's smoke curling up out of its roof now and then. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) && random.nextInt(4) == 0) {
            level.addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.1, pos.getY() + 1.02,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.1, 0, 0.01, 0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.garden_lantern").withStyle(ChatFormatting.GRAY));
    }
}
