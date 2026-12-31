package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import org.jetbrains.annotations.Nullable;

/**
 * A jump pad: a low springy pad, a glowing ring on it (client/JumpPadRenderer). Step on it and it throws you up into the
 * air - forward too, the way you were going - as hard as it's set (STRENGTH 1 .. 4: right-click); you land from it
 * unhurt. Things on it go up too. Crouch to walk over it; a redstone signal turns it off.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public class JumpPadBlock extends BaseEntityBlock {
    public static final MapCodec<JumpPadBlock> CODEC = simpleCodec(JumpPadBlock::new);
    public static final IntegerProperty STRENGTH = IntegerProperty.create("strength", 1, 4);
    public static final BooleanProperty POWERED = BooleanProperty.create("powered");
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 4, 16);
    /** How fast each strength throws you up (blocks a tick): about 3, 6, 10 and 16 blocks high. */
    private static final double[] UP = {0.75, 1.0, 1.3, 1.65};
    /** (on an entity: the game time it was last thrown - its next landing's fall doesn't hurt) */
    private static final String THROWN = "skyblocks_jump_pad";

    public JumpPadBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(STRENGTH, 2).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STRENGTH, POWERED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(POWERED, ctx.getLevel().hasNeighborSignal(ctx.getClickedPos()));
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        boolean p = level.hasNeighborSignal(pos);
        if (p != state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, p), Block.UPDATE_ALL);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        int s = state.getValue(STRENGTH) % 4 + 1;
        if (!level.isClientSide) {
            level.setBlock(pos, state.setValue(STRENGTH, s), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.SLIME_BLOCK_PLACE, SoundSource.BLOCKS, 0.7F, 0.7F + s * 0.2F);
            player.displayClientMessage(Component.translatable("message.skyblocks.jump_pad.strength", s), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity e) {
        super.stepOn(level, pos, state, e);
        if (state.getValue(POWERED) || e.isSteppingCarefully() || e.isSpectator() || e.isPassenger()
                || !(e instanceof LivingEntity || e instanceof ItemEntity)) {
            return;
        }
        // (a player's own movement is theirs: thrown on their own client; anything else on the server; marked on the server either way)
        boolean mine = e instanceof Player p ? level.isClientSide && p.isLocalPlayer() : !level.isClientSide;
        if (mine) {
            Vec3 v = e.getDeltaMovement();
            double s = state.getValue(STRENGTH), push = 1.0 + 0.45 * s;
            double hx = Math.max(-1.2, Math.min(1.2, v.x * push)), hz = Math.max(-1.2, Math.min(1.2, v.z * push));
            e.setDeltaMovement(hx, UP[(int) s - 1], hz);
            e.hasImpulse = true;
            if (!level.isClientSide) e.hurtMarked = true;
        }
        if (!level.isClientSide) {
            e.getPersistentData().putLong(THROWN, level.getGameTime());
            if (level.getGameTime() - e.getPersistentData().getLong(THROWN + "_sound") > 6) {
                e.getPersistentData().putLong(THROWN + "_sound", level.getGameTime());
                level.playSound(null, pos, SoundEvents.SLIME_JUMP, SoundSource.BLOCKS, 0.8F, 0.6F + state.getValue(STRENGTH) * 0.15F);
                level.blockEvent(pos, this, 1, 0);
                ((ServerLevel) level).sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 6, 0.3, 0.05, 0.3, 0.02);
            }
        }
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id == 1 && level.getBlockEntity(pos) instanceof SimpleRenderedBlockEntity be) {
            be.clientB = level.getGameTime(); // (when it last threw something: its ring flares)
            return true;
        }
        return super.triggerEvent(state, level, pos, id, param);
    }

    /** Landing from a jump pad doesn't hurt (within 15 seconds of being thrown). */
    @SubscribeEvent
    public static void onFall(LivingFallEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || !e.getPersistentData().contains(THROWN)) return;
        long at = e.getPersistentData().getLong(THROWN);
        e.getPersistentData().remove(THROWN);
        if (e.level().getGameTime() - at < 300) {
            event.setDistance(0.0F);
            event.setCanceled(true);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.JUMP_PAD.get(), pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.jump_pad").withStyle(ChatFormatting.GRAY));
    }
}
