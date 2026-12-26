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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * An elevator's call panel: put beside its shaft (2 to 4 blocks from the shaft's middle) on a floor - standing on the
 * floor, or on a wall at eye height - it makes that a floor. Right-click: the cabin's called there (the floor's chosen
 * inside it, on its buttons); sneak + right-click: the elevator's look and speed (client/ElevatorScreen).
 */
public class ElevatorPanelBlock extends HorizontalDirectionalBlock {
    /** A redstone signal, while the cabin's stopped at its floor (when its elevator's set to: ElevatorBaseBlockEntity). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty POWERED =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    public static final MapCodec<ElevatorPanelBlock> CODEC = simpleCodec(ElevatorPanelBlock::new);
    private static final VoxelShape NORTH = Block.box(4, 3, 14, 12, 13, 16), SOUTH = Block.box(4, 3, 0, 12, 13, 2),
            WEST = Block.box(14, 3, 4, 16, 13, 12), EAST = Block.box(0, 3, 4, 2, 13, 12);

    public ElevatorPanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case EAST -> EAST;
            default -> NORTH;
        };
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    /** The floor a panel is on (where you stand, y): on the floor, its own height; on a wall, the one below. */
    public static int landing(BlockGetter level, BlockPos panel) {
        if (!level.getBlockState(panel.below()).getCollisionShape(level, panel.below()).isEmpty()) {
            return panel.getY();
        }
        if (!level.getBlockState(panel.below(2)).getCollisionShape(level, panel.below(2)).isEmpty()) {
            return panel.getY() - 1;
        }
        return panel.getY();
    }

    /** The elevator a panel belongs to: its base, below it, the shaft's middle 2 to 4 blocks from it. */
    @Nullable
    public static ElevatorBaseBlockEntity base(Level level, BlockPos panel) {
        // a base whose shaft - up to 7 across - this panel is beside (1 to 3 blocks out from it), below it: the nearest
        // below first, then west to east, then north to south - looked for among the block entities there are in the
        // chunks under it (spot by spot in a chunk packed with them), not at each of the 19 x 19 x 258 spots
        int x0 = panel.getX() - 9, x1 = panel.getX() + 9, z0 = panel.getZ() - 9, z1 = panel.getZ() + 9;
        int y1 = panel.getY() - 1, y0 = Math.max(level.getMinBuildHeight(), panel.getY() - (ElevatorBaseBlockEntity.REACH + 2));
        if (y1 < y0) {
            return null;
        }
        ElevatorBaseBlockEntity best = null;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunk(cx, cz);
                int ax = Math.max(x0, cx << 4), bx = Math.min(x1, (cx << 4) + 15), az = Math.max(z0, cz << 4), bz = Math.min(z1, (cz << 4) + 15);
                java.util.Map<BlockPos, net.minecraft.world.level.block.entity.BlockEntity> there = chunk.getBlockEntities();
                if (there.size() <= (bx - ax + 1) * (bz - az + 1) * (y1 - y0 + 1)) {
                    for (net.minecraft.world.level.block.entity.BlockEntity found : there.values()) {
                        BlockPos b = found.getBlockPos();
                        if (found instanceof ElevatorBaseBlockEntity be && !be.isRemoved() && b.getX() >= ax && b.getX() <= bx && b.getZ() >= az
                                && b.getZ() <= bz && b.getY() >= y0 && b.getY() <= y1 && besides(be, panel) && before(be, best)) {
                            best = be;
                        }
                    }
                } else {
                    for (int x = ax; x <= bx; x++) {
                        for (int z = az; z <= bz; z++) {
                            for (int y = y0; y <= y1; y++) {
                                if (level.getBlockEntity(p.set(x, y, z)) instanceof ElevatorBaseBlockEntity be && besides(be, panel) && before(be, best)) {
                                    best = be;
                                }
                            }
                        }
                    }
                }
            }
        }
        return best;
    }

    /** Whether the panel is beside this base's shaft: 1 to 3 blocks out from it. */
    private static boolean besides(ElevatorBaseBlockEntity be, BlockPos panel) {
        int out = be.outside(panel.getX(), panel.getZ());
        return out >= 1 && out <= 3;
    }

    /** Whether a found base comes before the best so far, in the order they were always looked at (highest, then x, then z). */
    private static boolean before(ElevatorBaseBlockEntity be, @org.jetbrains.annotations.Nullable ElevatorBaseBlockEntity best) {
        if (best == null) {
            return true;
        }
        BlockPos a = be.getBlockPos(), b = best.getBlockPos();
        return a.getY() != b.getY() ? a.getY() > b.getY() : a.getX() != b.getX() ? a.getX() < b.getX() : a.getZ() < b.getZ();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        ElevatorBaseBlockEntity be = base(level, pos);
        if (be == null) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.skyblocks.elevator.no_base").withStyle(ChatFormatting.RED), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) {
                com.example.skyblocks.client.ElevatorScreen.open(be.getBlockPos());
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        int landing = landing(level, pos);
        int floor = be.floorAt(landing);
        if (be.floorList()) {
            // (set to: a list of its floors, to call it here or send it to one - client/ElevatorFloorsScreen)
            if (level.isClientSide) {
                com.example.skyblocks.client.ElevatorFloorsScreen.open(be.getBlockPos(), floor);
            } else {
                level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5F, 1.4F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!level.isClientSide) {
            ElevatorCabinEntity cabin = be.cabin();
            boolean here = cabin != null && !cabin.moving() && Math.abs(cabin.landing() - landing) < 0.5F;
            if (!here && be.call(floor, player)) {
                player.displayClientMessage(Component.translatable("message.skyblocks.elevator.called_to", be.floorLabel(floor)).withStyle(ChatFormatting.AQUA), true);
            }
            level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5F, 1.4F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!level.isClientSide && !old.is(this)) {
            tellBase(level, pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        super.onRemove(state, level, pos, now, moving);
        if (!level.isClientSide && !now.is(this)) {
            tellBase(level, pos);
        }
    }

    /** Named in an anvil: its floor given that name. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        Component name = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        if (level.isClientSide || name == null || !(placer instanceof Player p)) {
            return;
        }
        ElevatorBaseBlockEntity be = base(level, pos);
        int landing = landing(level, pos);
        if (be != null && be.mayChangeAt(p, landing)) {
            be.setName(landing, name.getString());
        }
    }

    /** Its elevator's floors found again (one more, or one less). */
    private static void tellBase(Level level, BlockPos pos) {
        ElevatorBaseBlockEntity be = base(level, pos);
        if (be != null) {
            be.floorsChanged();
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.elevator_panel").withStyle(ChatFormatting.GRAY));
    }
}
