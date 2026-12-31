package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A tesla coil: lightning crackling from the ring on top into the air, jumping to you when you come near and between
 * coils near each other, wilder with music (client/TeslaCoilRenderer). Powered by redstone it zaps hostile mobs that
 * come close. Right-click: on / off; with a dye: the lightning's colour; sneak + right-click: RGB.
 */
public class TeslaCoilBlock extends BaseEntityBlock {
    public static final MapCodec<TeslaCoilBlock> CODEC = simpleCodec(TeslaCoilBlock::new);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** Fed energy (TeslaCoilBlockEntity): bigger arcs, zaps reaching further and harder. */
    public static final BooleanProperty CHARGED = BooleanProperty.create("charged");
    public static final double CHARGED_RANGE = 8.0;
    /** How far it zaps hostile mobs when powered (blocks). */
    public static final double ZAP_RANGE = 4.5;
    private static final VoxelShape SHAPE = Shapes.or(Block.box(1.5, 0, 1.5, 14.5, 2.5, 14.5), Block.box(6, 2.5, 6, 10, 11.5, 10), Block.box(0.5, 11.5, 0.5, 15.5, 15, 15.5));

    public TeslaCoilBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, true).setValue(CHARGED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT, CHARGED);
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof DyeItem dye) || !(level.getBlockEntity(pos) instanceof GlowColourBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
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
                            .withStyle(ChatFormatting.AQUA), true);
                }
            } else {
                level.setBlock(pos, state.cycle(LIT), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5F, state.getValue(LIT) ? 0.7F : 1.0F);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        if (random.nextInt(3) == 0) { // (the crackle)
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.BLOCKS,
                    0.06F + random.nextFloat() * 0.06F, 1.6F + random.nextFloat() * 0.4F, false);
        }
    }

    /**
     * Powered by redstone - or charged with energy - a jolt now and then for each hostile mob within reach (charged: out to
     * 8 blocks, twice as hard, each zap a burst of its energy). Lit and fed, it's charged, drawing a little all the while.
     */
    private static void serverTick(Level level, BlockPos pos, BlockState state, TeslaCoilBlockEntity be) {
        boolean lit = state.getValue(LIT);
        boolean charged = lit && be.use(TeslaCoilBlockEntity.DRAW);
        if (charged != state.getValue(CHARGED) && (charged || level.getGameTime() % 10L == 0)) { // (going flat: not flickering)
            level.setBlock(pos, state = state.setValue(CHARGED, charged), Block.UPDATE_CLIENTS);
        }
        charged = state.getValue(CHARGED);
        if (lit && level.getGameTime() % 40L == (pos.asLong() & 31L)) {
            strikeRod(level, pos);
        }
        if (!lit || level.getGameTime() % 25L != (pos.asLong() & 15L) || !(charged || level.hasNeighborSignal(pos))) {
            return;
        }
        double range = charged ? CHARGED_RANGE : ZAP_RANGE;
        AABB box = new AABB(pos).inflate(range);
        double cx = pos.getX() + 0.5, cy = pos.getY() + 0.85, cz = pos.getZ() + 0.5;
        boolean zapped = false;
        boolean redstone = level.hasNeighborSignal(pos);
        for (Monster m : level.getEntitiesOfClass(Monster.class, box, m -> m.isAlive() && m.distanceToSqr(cx, cy, cz) < range * range)) {
            boolean strong = charged && be.use(TeslaCoilBlockEntity.PER_ZAP); // (out of energy part way: the rest as redstone has it)
            if (!strong && (!redstone || m.distanceToSqr(cx, cy, cz) >= ZAP_RANGE * ZAP_RANGE)) continue;
            m.hurt(level.damageSources().lightningBolt(), strong ? 6.0F : 3.0F);
            zapped = true;
        }
        if (zapped) {
            level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 0.3F, 1.9F);
        }
    }

    /**
     * Now and then (about every three seconds, lit) a bolt hits a lightning rod near it - as real lightning would, it
     * powers the rod for a moment (a redstone pulse) - and every player near sees that bolt.
     */
    private static void strikeRod(Level level, BlockPos pos) {
        if (level.random.nextFloat() > 0.65F) {
            return;
        }
        java.util.List<BlockPos> rods = new java.util.ArrayList<>();
        int r = (int) Math.ceil(ZAP_RANGE);
        double cx = pos.getX() + 0.5, cy = pos.getY() + 0.85, cz = pos.getZ() + 0.5;
        for (BlockPos q : BlockPos.betweenClosed(pos.offset(-r, -r, -r), pos.offset(r, r, r))) {
            BlockState s = level.getBlockState(q);
            if (s.getBlock() instanceof net.minecraft.world.level.block.LightningRodBlock && !s.getValue(net.minecraft.world.level.block.LightningRodBlock.POWERED)
                    && q.distToCenterSqr(cx, cy, cz) <= ZAP_RANGE * ZAP_RANGE) {
                rods.add(q.immutable());
            }
        }
        if (rods.isEmpty()) {
            return;
        }
        BlockPos rod = rods.get(level.random.nextInt(rods.size()));
        BlockState s = level.getBlockState(rod);
        ((net.minecraft.world.level.block.LightningRodBlock) s.getBlock()).onLightningStrike(s, level, rod);
        int dx = rod.getX() - pos.getX() + 8, dy = rod.getY() - pos.getY() + 8, dz = rod.getZ() - pos.getZ() + 8;
        if (level instanceof net.minecraft.server.level.ServerLevel sl) { // (12 bits: more than a block event carries)
            WideBlockEvent.send(sl, pos, 3, dx | dy << 4 | dz << 8);
        }
        level.playSound(null, rod, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 0.35F, 1.7F + level.random.nextFloat() * 0.3F);
    }

    /** (3: a bolt to the lightning rod at this offset - seen by the players near.) */
    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id == 3) {
            if (level.isClientSide) {
                com.example.skyblocks.client.ClientAccess.teslaStrike(pos, pos.offset((param & 15) - 8, (param >> 4 & 15) - 8, (param >> 8 & 15) - 8));
            }
            return true;
        }
        return super.triggerEvent(state, level, pos, id, param);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ModBlockEntities.TESLA_COIL.get(), TeslaCoilBlock::serverTick);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TeslaCoilBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.tesla_coil").withStyle(ChatFormatting.GRAY));
    }
}
