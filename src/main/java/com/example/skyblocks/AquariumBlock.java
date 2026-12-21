package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * An aquarium: touching aquarium blocks make one glass tank of water with fish swimming in it, drawn by
 * client/AquariumRenderer (up close; further away the plain glass-and-water texture).
 */
public class AquariumBlock extends TransparentBlock {
    /** More of the same tank above / below (the plain texture then has no light surface / no sand on that edge). */
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;

    private final boolean ocean;
    private final boolean deep;
    /** 0 the plain aquarium, 1 the coral reef one, 2 the jungle river one. */
    private final int theme;

    public AquariumBlock(Properties properties) {
        this(properties, false);
    }

    /** ocean: the ocean aquarium (big sea animals, for giant tanks). */
    public AquariumBlock(Properties properties, boolean ocean) {
        this(properties, ocean, false);
    }

    /** deep: the deep sea aquarium (always dark: anglerfish, lanternfish, glowing jellyfish and squid). */
    public AquariumBlock(Properties properties, boolean ocean, boolean deep) {
        this(properties, ocean, deep, 0);
    }

    /** theme: 1 a coral reef (white sand, corals, reef fish), 2 a jungle river (dark water, driftwood, piranhas, tetras). */
    public AquariumBlock(Properties properties, boolean ocean, boolean deep, int theme) {
        super(properties);
        this.ocean = ocean;
        this.deep = deep;
        this.theme = theme;
        registerDefaultState(stateDefinition.any().setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(UP, DOWN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        return defaultBlockState().setValue(UP, level.getBlockState(pos.above()).is(this)).setValue(DOWN, level.getBlockState(pos.below()).is(this));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState next, LevelAccessor level, BlockPos pos, BlockPos nextPos) {
        if (dir == Direction.UP) return state.setValue(UP, next.is(this));
        if (dir == Direction.DOWN) return state.setValue(DOWN, next.is(this));
        return state;
    }

    public boolean ocean() {
        return ocean;
    }

    public boolean deep() {
        return deep;
    }

    public int theme() {
        return theme;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) { // which fish to show (a setting on this computer: the fish are only drawn there)
            com.example.skyblocks.client.ClientAccess.openAquarium(ocean, deep, theme); // (client-only class, never loaded on a server)
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * Food for the fish: anything edible, seeds, kelp or seagrass - one used (unless in creative), sprinkled in where
     * clicked, a little splash. (Sneak and it's the fish menu, as with an empty hand.)
     */
    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                                                  net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown() || !fishFood(stack)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            net.minecraft.world.phys.Vec3 at = hit.getLocation().subtract(pos.getX(), pos.getY(), pos.getZ());
            com.example.skyblocks.AquariumEventPayload p = new com.example.skyblocks.AquariumEventPayload(pos, 1, Math.round((float) at.x * 100),
                    Math.round((float) at.y * 100), Math.round((float) at.z * 100), level.random.nextInt(1 << 20));
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk((net.minecraft.server.level.ServerLevel) level, new net.minecraft.world.level.ChunkPos(pos), p);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.GENERIC_SPLASH, net.minecraft.sounds.SoundSource.BLOCKS, 0.25F, 1.6F);
            if (!player.getAbilities().instabuild) stack.shrink(1);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** What the fish will eat. */
    public static boolean fishFood(ItemStack stack) {
        return stack.has(net.minecraft.core.component.DataComponents.FOOD) || stack.is(net.minecraft.world.item.Items.WHEAT_SEEDS)
                || stack.is(net.minecraft.world.item.Items.KELP) || stack.is(net.minecraft.world.item.Items.DRIED_KELP)
                || stack.is(net.minecraft.world.item.Items.SEAGRASS) || stack.is(net.minecraft.world.item.Items.BEETROOT_SEEDS)
                || stack.is(net.minecraft.world.item.Items.MELON_SEEDS) || stack.is(net.minecraft.world.item.Items.PUMPKIN_SEEDS);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(theme == 1 ? "tooltip.skyblocks.reef_aquarium" : theme == 2 ? "tooltip.skyblocks.jungle_aquarium"
                        : deep ? "tooltip.skyblocks.deep_sea_aquarium" : ocean ? "tooltip.skyblocks.ocean_aquarium" : "tooltip.skyblocks.aquarium")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState next, Direction side) {
        return next.is(this) || super.skipRendering(state, next, side); // (one tank: no glass between its blocks)
    }
}
