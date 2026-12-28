package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A bottomless pit: a solid block you can walk on, whose top looks like a shaft going down for ever - its walls the
 * ground round it, fading into the dark, dust drifting in it (client/BottomlessPitRenderer). Pits side by side make
 * one wider hole. Sneak + right-click: its settings - things dropped on it sinking away into the dark, gone (off at
 * first); now and then a pair of eyes far down, blinking (off at first).
 */
public class BottomlessPitBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<BottomlessPitBlock> CODEC = simpleCodec(BottomlessPitBlock::new);
    /** Whether what's dropped on it sinks away into the dark (and is gone). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty BIN =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("bin");
    /** Whether, now and then, eyes look up out of the dark. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty EYES =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("eyes");
    /** How long something lies on it before it sinks (ticks). */
    private static final int REST = 16;
    /** (Server) Things lying on pits: when each was first seen there. */
    private static final java.util.Map<java.util.UUID, Long> LYING = new java.util.HashMap<>();

    public BottomlessPitBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BIN, false).setValue(EYES, false));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(BIN, EYES);
    }

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(BIN, EYES);
    }

    @Override
    public String settingsKey() {
        return "bottomless_pit";
    }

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

    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(net.minecraft.world.level.Level level, BlockState state,
            net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide || !state.getValue(BIN) ? null : createTickerHelper(type, ModBlockEntities.BOTTOMLESS_PIT.get(), BottomlessPitBlock::binTick);
    }

    /**
     * A void bin's: what's dropped on it, once it's lain there a moment, sinks away down the shaft - taken away here, and
     * those near shown it going (PitSinkPayload).
     */
    private static void binTick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, SimpleRenderedBlockEntity be) {
        long now = level.getGameTime();
        if ((now + pos.asLong()) % 4L != 0 || !(level instanceof net.minecraft.server.level.ServerLevel server)) {
            return;
        }
        BlockPos above = pos.above();
        if (level.getBlockState(above).isSolidRender(level, above)) {
            return; // (covered over)
        }
        net.minecraft.world.phys.AABB top = new net.minecraft.world.phys.AABB(pos.getX(), pos.getY() + 1.0, pos.getZ(), pos.getX() + 1.0, pos.getY() + 1.6, pos.getZ() + 1.0);
        for (net.minecraft.world.entity.item.ItemEntity item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, top,
                e -> e.isAlive() && e.onGround() && e.getBlockX() == pos.getX() && e.getBlockZ() == pos.getZ())) {
            Long first = LYING.putIfAbsent(item.getUUID(), now);
            if (first == null || now - first < REST) {
                continue;
            }
            LYING.remove(item.getUUID());
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(server, new net.minecraft.world.level.ChunkPos(pos),
                    new PitSinkPayload(pos, item.getX(), item.getY(), item.getZ(), item.getItem().copy(), item.getAge(), item.bobOffs, item.getId()));
            level.playSound(null, item.getX(), item.getY(), item.getZ(), net.minecraft.sounds.SoundEvents.SOUL_ESCAPE.value(),
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 0.55F + level.random.nextFloat() * 0.15F);
            item.discard();
        }
        if (LYING.size() > 256) {
            LYING.values().removeIf(t -> now - t > 400 || t > now);
        }
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.BOTTOMLESS_PIT.get(), pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.bottomless_pit").withStyle(ChatFormatting.GRAY));
    }
}
