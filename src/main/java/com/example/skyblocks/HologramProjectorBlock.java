package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A hologram projector: right-click it with any item or block to project a slowly turning, flickering hologram of it
 * (a copy: your item isn't used up); with a spawn egg: that mob, in a cage of light; empty-handed on an empty projector:
 * yourself. Empty hand on a showing one: clear it; sneak + right-click: small / medium / large; a dye: the hologram's
 * colour. Drawn by client/HologramRenderer.
 */
public class HologramProjectorBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<HologramProjectorBlock> CODEC = simpleCodec(HologramProjectorBlock::new);
    public static final IntegerProperty SIZE = IntegerProperty.create("size", 0, 2);
    /** How the hologram moves: a slow spin, a fast spin, still (facing south), or turning to face the nearest player. */
    public static final IntegerProperty MOTION = IntegerProperty.create("motion", 0, 3);

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return java.util.List.of(SIZE, MOTION);
    }

    @Override
    public String settingsKey() {
        return "hologram_projector";
    }
    private static final VoxelShape SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 4.6, 13.0);

    public HologramProjectorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(SIZE, 1).setValue(MOTION, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SIZE, MOTION);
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
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof HologramBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; // (an empty hand: clear / size, below)
        }
        if (!level.isClientSide) {
            if (stack.is(net.minecraft.world.item.Items.NAME_TAG) && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
                projectNamed(level, pos, be, player, stack.getHoverName().getString().trim()); // (a named name tag: that player)
            } else if (stack.getItem() instanceof DyeItem dye) {
                be.setColour(dye.getDyeColor().getTextureDiffuseColor());
                level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
            } else if (stack.getItem() instanceof net.minecraft.world.item.SpawnEggItem egg) {
                be.setMob(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(egg.getType(stack)).toString());
                level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.4F, 1.5F);
            } else {
                be.setShown(stack);
                level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.4F, 1.8F);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide && player.isShiftKeyDown()) com.example.skyblocks.client.ClientAccess.openSettings(pos); // (sneak: its settings)
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof HologramBlockEntity be) {
            if (player.isShiftKeyDown()) {
                // (its settings: size and how it moves - on the client, below)
            } else if (be.showing()) {
                be.clear();
                level.playSound(null, pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.3F, 2.0F);
            } else { // (nothing shown: project the player themselves)
                be.setPlayer(player.getGameProfile());
                level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.4F, 1.3F);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * A player's hologram by name (a name tag's): one on this server now, at once; else looked up (their skin too) in
     * the background, then shown - or a word that there's nobody of that name.
     */
    private static void projectNamed(Level level, BlockPos pos, HologramBlockEntity be, Player by, String name) {
        net.minecraft.server.MinecraftServer server = level.getServer();
        if (server == null || name.isEmpty()) return;
        net.minecraft.server.level.ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            be.setPlayer(online.getGameProfile());
            level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.4F, 1.3F);
            return;
        }
        var cache = server.getProfileCache();
        if (cache == null) {
            by.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.hologram.no_player", name), true);
            return;
        }
        cache.getAsync(name).thenApplyAsync(found -> found.map(p -> {
            try {
                var result = server.getSessionService().fetchProfile(p.getId(), true); // (with their skin)
                return result != null ? result.profile() : p;
            } catch (RuntimeException e) {
                return p;
            }
        }), net.minecraft.Util.backgroundExecutor()).whenComplete((profile, error) -> server.execute(() -> {
            if (profile != null && profile.isPresent() && level.getBlockEntity(pos) == be) {
                be.setPlayer(profile.get());
                level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.4F, 1.3F);
            } else {
                by.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.hologram.no_player", name), true);
            }
        }));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HologramBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.hologram_projector").withStyle(ChatFormatting.GRAY));
    }
}
