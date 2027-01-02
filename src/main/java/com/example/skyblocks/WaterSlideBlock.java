package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * A piece of water slide: a chute with water running down it, carrying whatever's in it the way it faces (FACING) -
 * straight on, down a slope, or round a bend to the left or right. Right-click it to change which piece it is. Players
 * go down it lying on their front.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID)
public class WaterSlideBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<WaterSlideBlock> CODEC = simpleCodec(WaterSlideBlock::new);

    public enum Kind implements StringRepresentable {
        STRAIGHT("straight"), SLOPE("slope"), LEFT("left"), RIGHT("right");

        private final String name;

        Kind(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final EnumProperty<Kind> KIND = EnumProperty.create("kind", Kind.class);
    /** How fast it carries you along (blocks a tick) - faster down a slope. */
    private static final double SPEED = 0.5, SLOPE_SPEED = 0.68;
    private static final VoxelShape[][] SHAPES = new VoxelShape[4][4];
    /** How high its walls stand (sixteenths). */
    private static final double WALL = 12.0;

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int i = d.get2DDataValue();
            // (as if facing north - carried north - turned. Its walls stand higher than they're drawn, past what you'd
            // step up onto: carried round a bend you stay in it)
            VoxelShape floor = turn(d, 0, 0, 0, 16, 2, 16);
            SHAPES[i][Kind.STRAIGHT.ordinal()] = Shapes.or(floor, turn(d, 0, 2, 0, 1, WALL, 16), turn(d, 15, 2, 0, 16, WALL, 16));
            VoxelShape slope = Shapes.or(turn(d, 0, 0, 0, 1, 16, 16), turn(d, 15, 0, 0, 16, 16, 16));
            for (int s = 0; s < 4; s++) {
                // (down towards the north in four steps: stepped down as you're carried on)
                slope = Shapes.or(slope, turn(d, 1, 0, s * 4, 15, 2 + 14 * (s + 0.5) / 4, s * 4 + 4));
            }
            SHAPES[i][Kind.SLOPE.ordinal()] = slope;
            // (a bend: in from the south, out to the west (left) or the east (right) - walls round its outside)
            SHAPES[i][Kind.LEFT.ordinal()] = Shapes.or(floor, turn(d, 0, 2, 0, 16, WALL, 1), turn(d, 15, 2, 0, 16, WALL, 16), turn(d, 0, 2, 15, 1, WALL, 16));
            SHAPES[i][Kind.RIGHT.ordinal()] = Shapes.or(floor, turn(d, 0, 2, 0, 16, WALL, 1), turn(d, 0, 2, 0, 1, WALL, 16), turn(d, 15, 2, 15, 16, WALL, 16));
        }
    }

    /** A box given as if facing north, turned to face d. */
    private static VoxelShape turn(Direction d, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (d) {
            case SOUTH -> box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case WEST -> box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            case EAST -> box(16 - z1, y0, x0, 16 - z0, y1, x1);
            default -> box(x0, y0, z0, x1, y1, z1);
        };
    }

    public WaterSlideBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, Kind.STRAIGHT));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, KIND);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection()); // (carrying you away from where you stand)
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(FACING).get2DDataValue()][state.getValue(KIND).ordinal()];
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return InteractionResult.PASS;
        if (!level.isClientSide) {
            Kind next = Kind.values()[(state.getValue(KIND).ordinal() + 1) % Kind.values().length];
            level.setBlock(pos, state.setValue(KIND, next), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.4F, 1.4F);
            player.displayClientMessage(Component.translatable("message.skyblocks.water_slide_" + next.getSerializedName()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /**
     * Which way it carries you at a point in it (x z in the block, 0..1), and on a bend how far to pull you back onto
     * its middle line (added to the way, as speed).
     */
    static Vec3 way(BlockState state, double x, double z) {
        Direction f = state.getValue(FACING);
        Kind kind = state.getValue(KIND);
        if (kind == Kind.LEFT || kind == Kind.RIGHT) {
            Direction out = kind == Kind.LEFT ? f.getCounterClockWise() : f.getClockWise();
            // (round the bend: along a quarter circle about its inside corner - where the side you came in by meets the
            // side you leave by - half a block out, the chute's middle)
            double cx = 0.5 - f.getStepX() * 0.5 + out.getStepX() * 0.5, cz = 0.5 - f.getStepZ() * 0.5 + out.getStepZ() * 0.5;
            double rx = x - cx, rz = z - cz, r = Math.sqrt(rx * rx + rz * rz);
            if (r < 1.0E-3) return new Vec3(out.getStepX(), 0, out.getStepZ());
            double tx = -rz / r, tz = rx / r;
            if (tx * (f.getStepX() + out.getStepX()) + tz * (f.getStepZ() + out.getStepZ()) < 0) {
                tx = -tx;
                tz = -tz;
            }
            double pull = (0.5 - r) * 0.6; // (out towards the middle line, or in)
            return new Vec3(tx + rx / r * pull, 0, tz + rz / r * pull);
        }
        return new Vec3(f.getStepX(), 0, f.getStepZ());
    }

    /** (Either side) players sliding now: when they were last in a slide - lying down till they're out of it. */
    private static final Map<Player, Long> SLIDING = new WeakHashMap<>(), SLIDING_CLIENT = new WeakHashMap<>();

    /** (Each side its own: a player's entity here and on the game's own server are equal - the same id.) */
    private static Map<Player, Long> sliding(Level level) {
        return level.isClientSide ? SLIDING_CLIENT : SLIDING;
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity e) {
        Kind kind = state.getValue(KIND);
        if (e.isSpectator() || e.isPassenger() || e.noPhysics || e.getY() > pos.getY() + (kind == Kind.SLOPE ? 1.05 : 0.5)) return; // (over its walls: not in it)
        if (e instanceof Player p) {
            if (p.getAbilities().flying) return;
            p.setForcedPose(Pose.SWIMMING); // (on their front, head first)
            Map<Player, Long> map = sliding(level);
            synchronized (map) {
                map.put(p, level.getGameTime());
            }
        }
        // (a player's own movement is theirs: carried on their own client; anything else on the server)
        boolean mine = e instanceof Player p ? level.isClientSide && p.isLocalPlayer() : !level.isClientSide;
        if (!level.isClientSide && e instanceof Player && level.getGameTime() % 9 == 0) {
            level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.GENERIC_SWIM, SoundSource.BLOCKS, 0.25F, 1.3F);
        }
        if (!mine) return;
        double lx = e.getX() - pos.getX(), lz = e.getZ() - pos.getZ();
        Vec3 w = way(state, lx, lz);
        double sp = kind == Kind.SLOPE ? SLOPE_SPEED : SPEED;
        // (kept to the middle of the chute, not riding up its walls)
        double side = kind == Kind.STRAIGHT || kind == Kind.SLOPE ? (lx - 0.5) * -w.z + (lz - 0.5) * w.x : 0.0;
        double cx = w.z * side * 0.25, cz = -w.x * side * 0.25;
        Vec3 v = e.getDeltaMovement();
        double vy = kind == Kind.SLOPE ? Math.min(v.y, -0.2) : v.y;
        e.setDeltaMovement(w.x * sp + cx, vy, w.z * sp + cz);
        e.hasImpulse = true;
        e.resetFallDistance();
        if (!level.isClientSide) e.hurtMarked = true;
    }

    /** Out of the slide a moment: standing up again (or swimming, in the pool it's brought them to). */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (p.getForcedPose() != Pose.SWIMMING) return;
        Long at;
        Map<Player, Long> map = sliding(p.level());
        synchronized (map) {
            at = map.get(p);
        }
        if (at == null || p.level().getGameTime() - at > 8 || p.level().getGameTime() < at) { // (not between two pieces, a drop from one to the next)
            p.setForcedPose(null);
            synchronized (map) {
                map.remove(p);
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.water_slide").withStyle(ChatFormatting.GRAY));
    }
}
