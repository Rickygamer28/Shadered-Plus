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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A bamboo water spout (a shishi-odoshi) for beside a pond: a bamboo pipe trickles water into a rocking bamboo tube;
 * as it fills it tips forward and pours into the pond in front, then swings back and knocks against its stone with a
 * hollow clack. Facing: the way it pours (towards a pond beside it, or one a block down beside it, when placed). The
 * tube and the water are drawn by client/BambooSpoutRenderer; its clack and splash come from BambooSpoutBlockEntity.
 */
public class BambooSpoutBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<BambooSpoutBlock> CODEC = simpleCodec(BambooSpoutBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape[] SHAPES = new VoxelShape[4];

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            // (built facing north - pouring towards -z - then turned)
            SHAPES[d.get2DDataValue()] = Shapes.or(box(d, 4, 0, 10.5, 12, 3, 15.5), box(d, 3, 0, 7, 13, 10, 9), box(d, 6.5, 3, 0, 9.5, 12, 16),
                    box(d, 12.5, 0, 0.5, 14.5, 15.5, 2.5));
        }
    }

    private static VoxelShape box(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (facing) {
            case SOUTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case WEST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            case EAST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
            default -> Block.box(x0, y0, z0, x1, y1, z1);
        };
    }

    /** How long it takes to fill: quickly (5 s a round), as it always did (8 s), slowly (14 s). */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty INTERVAL =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("interval", 0, 2);
    /** A redstone pulse with each knock (off at first). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty PULSE =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("pulse");
    /** Its knock scaring off animals and monsters near (what a real one's for; off at first). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty SCARE =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("scare");
    /** (Knocking just now: its pulse on.) */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty KNOCK =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("knock");
    private static final double[] CYCLES = {5.0, 8.0, 14.0};

    public BambooSpoutBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(INTERVAL, 1).setValue(PULSE, false)
                .setValue(SCARE, false).setValue(KNOCK, false));
    }

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return java.util.List.of(INTERVAL, PULSE, SCARE);
    }

    @Override
    public String settingsKey() {
        return "bamboo_spout";
    }

    /** Sneak + right-click (empty hand): its settings. */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                                   net.minecraft.world.phys.BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ---- its knock, on the server: a pulse, and anything near scared off ----

    @Override
    protected boolean isSignalSource(BlockState state) {
        return state.getValue(PULSE);
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(KNOCK) ? 15 : 0;
    }

    /** Knocked (on the server, as its round passes the clack). */
    static void knocked(Level level, BlockPos pos, BlockState state) {
        if (state.getValue(PULSE) && !state.getValue(KNOCK)) {
            level.setBlock(pos, state.setValue(KNOCK, true), Block.UPDATE_ALL);
            level.scheduleTick(pos, state.getBlock(), 4);
        }
        if (state.getValue(SCARE) && level instanceof net.minecraft.server.level.ServerLevel server) {
            net.minecraft.world.phys.AABB near = new net.minecraft.world.phys.AABB(pos).inflate(8.0, 3.0, 8.0);
            for (net.minecraft.world.entity.PathfinderMob mob : server.getEntitiesOfClass(net.minecraft.world.entity.PathfinderMob.class, near,
                    m -> m.isAlive() && !(m instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame()) && !(m instanceof net.minecraft.world.entity.npc.Npc)
                            && !m.isLeashed() && !m.isPassenger())) {
                net.minecraft.world.phys.Vec3 away = null;
                for (int i = 0; i < 4 && away == null; i++) {
                    away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(mob, 12, 5, pos.getCenter());
                }
                if (away == null) { // (straight away from it, then)
                    net.minecraft.world.phys.Vec3 d = mob.position().subtract(pos.getCenter()).multiply(1, 0, 1);
                    d = d.lengthSqr() < 1.0E-4 ? new net.minecraft.world.phys.Vec3(1, 0, 0) : d.normalize();
                    away = mob.position().add(d.scale(10.0));
                }
                mob.getNavigation().moveTo(away.x, away.y, away.z, 1.35);
            }
        }
    }

    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (state.getValue(KNOCK)) {
            level.setBlock(pos, state.setValue(KNOCK, false), Block.UPDATE_ALL);
        }
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, INTERVAL, PULSE, SCARE, KNOCK);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()];
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection();
        for (Direction d : Direction.Plane.HORIZONTAL) { // (pouring into a pond beside it - or a block down beside it - if there is one)
            BlockPos n = context.getClickedPos().relative(d);
            if (context.getLevel().getBlockState(n).getBlock() instanceof KoiPondBlock
                    || context.getLevel().getBlockState(n.below()).getBlock() instanceof KoiPondBlock) {
                facing = d;
                break;
            }
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    // ---- its rocking: the same on every computer (from the game's time and where it is) ----

    /** How long one round takes: filling, tipping, pouring, swinging back. */
    public static final double CYCLE = 8.0;
    public static final double TIP = 6.2, POUR = 6.55, BACK = 7.3, CLACK = 7.6;

    /** Where in its round it is now (seconds, 0 .. CYCLE). */
    public static double phase(BlockPos pos, double seconds) {
        double off = KoiPondBlock.u01(KoiPondBlock.hashu(Math.floorMod(pos.getX(), 512), pos.getY(), Math.floorMod(pos.getZ(), 512))) * CYCLE;
        double p = (seconds + off) % CYCLE;
        return p < 0.0 ? p + CYCLE : p;
    }

    /**
     * Where in its round it is now, its filling quicker or slower (BambooSpoutBlock.INTERVAL) - as the usual round's
     * seconds (0 .. CYCLE): the filling stretched or squeezed, the tipping, pouring and knocking the same.
     */
    public static double phase(BlockPos pos, double seconds, BlockState state) {
        int k = state.hasProperty(INTERVAL) ? state.getValue(INTERVAL) : 1;
        if (k == 1) {
            return phase(pos, seconds);
        }
        double len = CYCLES[k];
        double off = KoiPondBlock.u01(KoiPondBlock.hashu(Math.floorMod(pos.getX(), 512), pos.getY(), Math.floorMod(pos.getZ(), 512))) * len;
        double p = (seconds + off) % len;
        if (p < 0.0) p += len;
        double fill = len - (CYCLE - TIP);
        return p < fill ? p / fill * TIP : TIP + (p - fill);
    }

    /**
     * How the tube is tilted (degrees: + its open end up, - down). Filling, it slowly leans further forward; full, it
     * tips quickly, pours a moment, swings back up and knocks on its stone, bouncing a little.
     */
    public static float angle(double p) {
        double rest = 19.5;
        if (p < TIP) return (float) (rest - 6.0 * smooth(0.0, TIP, p));
        if (p < POUR) { double k = (p - TIP) / (POUR - TIP); return (float) (rest - 6.0 - (rest - 6.0 + 25.0) * k * k); }
        if (p < BACK) return (float) (-25.0 + 1.5 * Math.sin((p - POUR) * 14.0) * Math.exp(-(p - POUR) * 4.0));
        if (p < CLACK) { double k = (p - BACK) / (CLACK - BACK); return (float) (-25.0 + (rest + 25.0) * k * k); }
        double k = p - CLACK;
        return (float) (rest - 4.0 * Math.abs(Math.sin(k * 11.0)) * Math.exp(-k * 7.0));
    }

    private static double smooth(double a, double b, double x) {
        double k = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return k * k * (3.0 - 2.0 * k);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BambooSpoutBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? createTickerHelper(type, ModBlockEntities.BAMBOO_SPOUT.get(), BambooSpoutBlockEntity::clientTick)
                : state.getValue(PULSE) || state.getValue(SCARE) ? createTickerHelper(type, ModBlockEntities.BAMBOO_SPOUT.get(), BambooSpoutBlockEntity::serverTick)
                : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.bamboo_spout").withStyle(ChatFormatting.GRAY));
    }
}
