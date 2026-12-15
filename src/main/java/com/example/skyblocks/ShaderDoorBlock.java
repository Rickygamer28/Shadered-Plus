package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import com.example.skyblocks.compat.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Shadered+'s doors: two blocks tall, opened by hand or by a redstone signal, each with a look of its own drawn by
 * client/ShaderDoorRenderer (from the lower half's block entity, ShaderDoorBlockEntity). FACING is its front, towards
 * whoever placed it; a swinging door's panel shuts against its front and swings in round its hinge.
 *
 * Swinging: sky (a sky through it - a sky block or the Sky Brush on it), starfall (drifting stars, a shooting star each
 * time it opens), elsewhere (a room behind its glass that isn't there), portal (PortalDoorBlock), painted (any block's
 * look, or a sky), disco, cat (a flap OIIA cats come through), arcade (can be locked to the high scorers of an arcade
 * cabinet near it). Sliding: the airlock (opening one shuts the others in line with it). A frame with something in it:
 * the rift, the energy field, the waterfall and the vine curtain (those last two never stop you; opening them stills
 * the water, ties the vines back).
 */
public class ShaderDoorBlock extends BaseEntityBlock {
    public enum Kind {
        SKY("sky_door", Motion.SWING), RIFT("rift_door", Motion.FIELD), STARFALL("starfall_door", Motion.SWING),
        ELSEWHERE("elsewhere_door", Motion.SWING), PORTAL("portal_door", Motion.SWING), PAINTED("painted_door", Motion.SWING),
        ENERGY("energy_door", Motion.FIELD), AIRLOCK("airlock_door", Motion.SLIDE), DISCO("disco_door", Motion.SWING),
        CAT("cat_door", Motion.SWING), ARCADE("arcade_door", Motion.SWING), WATERFALL("waterfall_door", Motion.FIELD),
        VINE("vine_curtain", Motion.FIELD);

        public final String id;
        public final Motion motion;

        Kind(String id, Motion motion) {
            this.id = id;
            this.motion = motion;
        }

        /** Whether it never stops you (the waterfall, the vines). */
        public boolean passable() {
            return this == WATERFALL || this == VINE;
        }
    }

    public enum Motion { SWING, SLIDE, FIELD }

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static final EnumProperty<DoorHingeSide> HINGE = BlockStateProperties.DOOR_HINGE;

    private final Kind kind;

    public ShaderDoorBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(HALF, DoubleBlockHalf.LOWER).setValue(OPEN, false)
                .setValue(POWERED, false).setValue(HINGE, DoorHingeSide.LEFT));
    }

    public Kind kind() {
        return kind;
    }


    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF, OPEN, POWERED, HINGE);
    }

    // ---- placing, and the two halves staying together ----

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(context)) {
            return null;
        }
        Direction front = context.getHorizontalDirection().getOpposite();
        // the hinge: on the side of the door you clicked nearer (as you look at it, your left or right)
        Direction right = front.getCounterClockWise(); // (your right, looking at its front)
        Vec3 hit = context.getClickLocation().subtract(pos.getX() + 0.5, 0.0, pos.getZ() + 0.5);
        double along = hit.x * right.getStepX() + hit.z * right.getStepZ();
        boolean powered = level.hasNeighborSignal(pos) || level.hasNeighborSignal(pos.above());
        return defaultBlockState().setValue(FACING, front).setValue(HINGE, along > 0.0 ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT)
                .setValue(POWERED, powered).setValue(OPEN, powered);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockState below = level.getBlockState(pos.below());
            return below.is(this) && below.getValue(HALF) == DoubleBlockHalf.LOWER;
        }
        return true;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (direction.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (direction == Direction.UP)) {
            // (the other half: gone, or not this door's other half any more - so this one goes too)
            return neighbor.is(this) && neighbor.getValue(HALF) != half
                    ? state.setValue(OPEN, neighbor.getValue(OPEN)).setValue(POWERED, neighbor.getValue(POWERED)).setValue(FACING, neighbor.getValue(FACING))
                            .setValue(HINGE, neighbor.getValue(HINGE))
                    : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            // (broken from its top in creative: no door dropped from its bottom)
            BlockPos below = pos.below();
            BlockState lower = level.getBlockState(below);
            if (lower.is(this) && lower.getValue(HALF) == DoubleBlockHalf.LOWER) {
                level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                level.levelEvent(player, 2001, below, Block.getId(lower));
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    // ---- opening ----

    protected InteractionResult useWithoutItem121(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (kind == Kind.ARCADE && player.isShiftKeyDown()) {
            return toggleLock(level, lower(pos, state), player);
        }
        if (kind == Kind.ARCADE && !state.getValue(OPEN) && !mayOpen(level, lower(pos, state), player)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.skyblocks.arcade_door.locked"), true);
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.7F, 0.6F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        setOpen(player, level, state, pos, !state.getValue(OPEN));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    protected ItemInteractionResult useItemOn121(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (kind == Kind.SKY || kind == Kind.PAINTED) {
            SkyblockType sky = SkyBrushItem.sky(stack);
            if (sky == null) {
                sky = SkyLiquidBucketRecipe.skyOf(stack);
            }
            BlockPos lower = lower(pos, state);
            if (!(level.getBlockEntity(lower) instanceof ShaderDoorBlockEntity door)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (sky != null) {
                if (!level.isClientSide && sky != door.sky()) {
                    door.setSky(sky);
                    level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            if (kind == Kind.PAINTED && stack.getItem() instanceof BlockItem bi && !(bi.getBlock() instanceof ShaderDoorBlock)) {
                BlockState look = bi.getBlock().defaultBlockState();
                if (look.getRenderShape() != RenderShape.MODEL) {
                    return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
                }
                if (!level.isClientSide && look != door.look()) {
                    door.setLook(look);
                    level.playSound(null, pos, look.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.9F, 1.0F);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        BlockPos other = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
        boolean powered = level.hasNeighborSignal(pos) || level.hasNeighborSignal(other);
        if (!defaultBlockState().is(block) && powered != state.getValue(POWERED)) {
            if (powered != state.getValue(OPEN)) {
                playSound(null, level, pos, powered);
                level.gameEvent(null, powered ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
                if (powered) {
                    opened(level, lower(pos, state));
                }
            }
            level.setBlock(pos, state.setValue(POWERED, powered).setValue(OPEN, powered), Block.UPDATE_CLIENTS);
        }
    }

    /** Opens or shuts it (both halves: the other follows in updateShape). */
    public void setOpen(@Nullable Entity by, Level level, BlockState state, BlockPos pos, boolean open) {
        if (!state.is(this) || state.getValue(OPEN) == open) {
            return;
        }
        level.setBlock(pos, state.setValue(OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
        playSound(by, level, pos, open);
        level.gameEvent(by, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
        if (open) {
            opened(level, lower(pos, state));
        }
    }

    /** Just opened: an airlock shuts the others in line with it (one open at a time), with a hiss and a puff between them. */
    private void opened(Level level, BlockPos lower) {
        if (kind != Kind.AIRLOCK || level.isClientSide) {
            return;
        }
        BlockState me = level.getBlockState(lower);
        if (!me.is(this)) {
            return;
        }
        Direction front = me.getValue(FACING);
        for (Direction way : new Direction[] {front, front.getOpposite()}) {
            for (int i = 1; i <= 8; i++) {
                BlockPos p = lower.relative(way, i);
                BlockState s = level.getBlockState(p);
                if (s.is(this) && s.getValue(HALF) == DoubleBlockHalf.LOWER && s.getValue(FACING).getAxis() == front.getAxis()) {
                    if (s.getValue(OPEN) && !s.getValue(POWERED)) {
                        setOpen(null, level, s, p, false);
                    }
                    if (level instanceof ServerLevel server) {
                        double mx = (lower.getX() + p.getX()) / 2.0 + 0.5, mz = (lower.getZ() + p.getZ()) / 2.0 + 0.5;
                        server.sendParticles(ParticleTypes.CLOUD, mx, lower.getY() + 0.8, mz, 14, 0.35, 0.5, 0.35, 0.02);
                        level.playSound(null, mx, lower.getY() + 1.0, mz, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 0.6F);
                    }
                    break;
                }
                if (!s.isAir() && !s.canBeReplaced()) {
                    break; // (a wall between them)
                }
            }
        }
    }

    private void playSound(@Nullable Entity by, Level level, BlockPos pos, boolean open) {
        float pitch = level.random.nextFloat() * 0.1F + 0.95F;
        SoundEvent sound = switch (kind) {
            case SKY -> open ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_BLOCK_RESONATE;
            case RIFT -> open ? SoundEvents.EVOKER_CAST_SPELL : SoundEvents.ILLUSIONER_MIRROR_MOVE;
            case STARFALL -> open ? SoundEvents.AMETHYST_CLUSTER_BREAK : SoundEvents.AMETHYST_BLOCK_STEP;
            case PORTAL -> open ? SoundEvents.ENDER_EYE_LAUNCH : SoundEvents.ENDER_EYE_DEATH;
            case ENERGY -> open ? SoundEvents.BEACON_DEACTIVATE : SoundEvents.BEACON_ACTIVATE;
            case AIRLOCK -> open ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT;
            case WATERFALL -> open ? SoundEvents.BUCKET_FILL : SoundEvents.BUCKET_EMPTY;
            case VINE -> open ? SoundEvents.CAVE_VINES_PLACE : SoundEvents.CAVE_VINES_BREAK;
            default -> open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE;
        };
        level.playSound(by instanceof Player p ? p : null, pos, sound, SoundSource.BLOCKS, 1.0F, pitch);
        if (!open) {
            return;
        }
        switch (kind) { // (and something of its own as it opens)
            case CAT -> level.playSound(null, pos, SoundEvents.CAT_AMBIENT, SoundSource.BLOCKS, 0.8F, 1.0F + level.random.nextFloat() * 0.2F);
            case DISCO -> {
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8F, 1.0F);
                level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.6F, 1.5F);
            }
            case ARCADE -> level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.8F, 1.6F);
            case STARFALL, SKY -> level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7F, 1.6F);
            case AIRLOCK -> level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 0.8F);
            default -> {}
        }
    }

    // ---- the arcade door's lock ----

    private InteractionResult toggleLock(Level level, BlockPos lower, Player player) {
        if (!level.isClientSide && level.getBlockEntity(lower) instanceof ShaderDoorBlockEntity door) {
            boolean lock = !door.locked();
            if (lock && cabinets(level, lower).isEmpty()) {
                player.displayClientMessage(Component.translatable("message.skyblocks.arcade_door.no_cabinet"), true);
                return InteractionResult.SUCCESS;
            }
            door.setLocked(lock);
            player.displayClientMessage(Component.translatable(lock ? "message.skyblocks.arcade_door.lock" : "message.skyblocks.arcade_door.unlock"), true);
            level.playSound(null, lower, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.8F, lock ? 0.8F : 1.4F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Whether this player may open it: it's not locked, or they hold a best score on an arcade cabinet near it. */
    private static boolean mayOpen(Level level, BlockPos lower, Player player) {
        if (!(level.getBlockEntity(lower) instanceof ShaderDoorBlockEntity door) || !door.locked() || player.isCreative()) {
            return true;
        }
        String name = player.getGameProfile().getName();
        for (ArcadeBlockEntity cabinet : cabinets(level, lower)) {
            for (int g = 0; g < ArcadeBlockEntity.GAMES.length; g++) {
                if (cabinet.best(g) > 0 && name.equals(cabinet.bestBy(g))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<ArcadeBlockEntity> cabinets(Level level, BlockPos at) {
        List<ArcadeBlockEntity> found = new java.util.ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-8, -3, -8), at.offset(8, 4, 8))) {
            if (level.getBlockEntity(p) instanceof ArcadeBlockEntity a) {
                found.add(a);
            }
        }
        return found;
    }

    // ---- shapes ----

    private static final VoxelShape[] FRONT = new VoxelShape[4], SIDE_L = new VoxelShape[4], SIDE_R = new VoxelShape[4], MIDDLE = new VoxelShape[4],
            POSTS = new VoxelShape[4];

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int i = d.get2DDataValue();
            // (front: the 3 pixels against its front face)
            FRONT[i] = switch (d) {
                case SOUTH -> box(0, 0, 13, 16, 16, 16);
                case NORTH -> box(0, 0, 0, 16, 16, 3);
                case EAST -> box(13, 0, 0, 16, 16, 16);
                default -> box(0, 0, 0, 3, 16, 16);
            };
            MIDDLE[i] = d.getAxis() == Direction.Axis.Z ? box(0, 0, 6.5, 16, 16, 9.5) : box(6.5, 0, 0, 9.5, 16, 16);
            POSTS[i] = d.getAxis() == Direction.Axis.Z ? Shapes.or(box(0, 0, 6, 2, 16, 10), box(14, 0, 6, 16, 16, 10))
                    : Shapes.or(box(6, 0, 0, 10, 16, 2), box(6, 0, 14, 10, 16, 16));
            // (swung open: the 3 pixels against the side its hinge is on - left or right as you look at its front)
            SIDE_L[i] = side(d.getClockWise());
            SIDE_R[i] = side(d.getCounterClockWise());
        }
    }

    private static VoxelShape side(Direction d) {
        return switch (d) {
            case SOUTH -> box(0, 0, 13, 16, 16, 16);
            case NORTH -> box(0, 0, 0, 16, 16, 3);
            case EAST -> box(13, 0, 0, 16, 16, 16);
            default -> box(0, 0, 0, 3, 16, 16);
        };
    }

    private VoxelShape solid(BlockState state) {
        int i = state.getValue(FACING).get2DDataValue();
        boolean open = state.getValue(OPEN);
        return switch (kind.motion) {
            case SWING -> !open ? FRONT[i] : state.getValue(HINGE) == DoorHingeSide.LEFT ? SIDE_L[i] : SIDE_R[i];
            case SLIDE -> open ? POSTS[i] : MIDDLE[i];
            case FIELD -> open || kind.passable() ? POSTS[i] : Shapes.or(MIDDLE[i], POSTS[i]);
        };
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return solid(state);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (kind == Kind.CAT && state.getValue(HALF) == DoubleBlockHalf.LOWER && context instanceof EntityCollisionContext e
                && e.getEntity() instanceof OiiaCatEntity) {
            return Shapes.empty(); // (its flap)
        }
        if (kind == Kind.PORTAL && state.getValue(OPEN)) {
            return Shapes.empty(); // (open: walked into, through to the other side)
        }
        return solid(state);
    }

    @Override
    public boolean isPathfindable(BlockState state, net.minecraft.world.level.BlockGetter level121, BlockPos pos121, net.minecraft.world.level.pathfinder.PathComputationType type) {
        return switch (type) {
            case LAND, AIR -> state.getValue(OPEN) || kind.passable();
            case WATER -> false;
        };
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    // ---- things going through it ----

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        switch (kind) {
            case CAT -> {
                if (!level.isClientSide && entity instanceof OiiaCatEntity && state.getValue(HALF) == DoubleBlockHalf.LOWER && !state.getValue(OPEN)
                        && level.getGameTime() % 8 == 0) {
                    level.blockEvent(pos, this, 1, 0);
                    level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.4F, 1.5F);
                }
            }
            case WATERFALL -> {
                if (!state.getValue(OPEN)) {
                    if (entity.isOnFire()) {
                        entity.clearFire();
                    }
                    if (level.isClientSide && level.random.nextInt(3) == 0) {
                        level.addParticle(ParticleTypes.SPLASH, entity.getX() + (level.random.nextDouble() - 0.5) * 0.6, entity.getY() + level.random.nextDouble() * entity.getBbHeight(),
                                entity.getZ() + (level.random.nextDouble() - 0.5) * 0.6, 0.0, 0.0, 0.0);
                    }
                }
            }
            case PORTAL -> {
                if (state.getValue(OPEN)) {
                    PortalMirrors.entityInside(state, level, pos, entity);
                }
            }
            default -> {}
        }
    }

    // ---- drawn by its renderer ----

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new ShaderDoorBlockEntity(pos, state) : null;
    }

    public static BlockPos lower(BlockPos pos, BlockState state) {
        return state.hasProperty(HALF) && state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
    }

    @Override
    public void appendHoverText(ItemStack stack, @org.jetbrains.annotations.Nullable net.minecraft.world.level.BlockGetter context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks." + kind.id).withStyle(ChatFormatting.GRAY));
    }

    /** 1.20.1: one use() - an item first (useItemOn121), then the empty-hand use (useWithoutItem121), as 1.21 does. */
    @Override
    public net.minecraft.world.InteractionResult use(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        com.example.skyblocks.compat.ItemInteractionResult r = useItemOn121(player.getItemInHand(hand), state, level, pos, player, hand, hit);
        if (r != com.example.skyblocks.compat.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            return r.result();
        }
        return hand == net.minecraft.world.InteractionHand.MAIN_HAND ? useWithoutItem121(state, level, pos, player, hit) : net.minecraft.world.InteractionResult.PASS;
    }
}
