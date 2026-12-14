package com.example.skyblocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A light bridge emitter. Two of them joined by the light (straight across, round benders, up or down) make a bridge,
 * kept by one of the two (the one further north-west-down, by position): it puts the bridge's blocks down and takes them
 * away, draws it, and carries things along it when it's a moving walkway or a tunnel. Each keeps its colour (-1: rainbow),
 * what kind of bridge it makes, and which way that carries things.
 */
public class LightBridgeEmitterBlockEntity extends BlockEntity {
    private int colour = -1;
    private int mode = LightBridgePath.BRIDGE;
    private boolean reverse;
    /** How it looks: how wide (1-3 blocks), its pattern, how see-through (0 faint - 3 solid), glowing rails along its edges. */
    private int width = 1, pattern, opacity = 2;
    private boolean rails;
    public static final int PATTERNS = 5;
    /** The keeper's: the corners of its bridge (none: no bridge), and where it put its blocks (server). */
    private List<LightBridgePath.Node> nodes = List.of();
    private final List<BlockPos> placed = new ArrayList<>();
    private int placedWidth = 1, placedMode;
    @Nullable
    private LightBridgePath path;

    public LightBridgeEmitterBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.LIGHT_BRIDGE_EMITTER.get(), pos, state);
    }

    public int colour() {
        return colour;
    }

    public int mode() {
        return mode;
    }

    public boolean reverse() {
        return reverse;
    }

    /** Its bridge, if it keeps one. */
    @Nullable
    public LightBridgePath path() {
        if (path == null && nodes.size() >= 2) {
            path = new LightBridgePath(nodes, mode, width);
        }
        return nodes.size() >= 2 ? path : null;
    }

    public int width() {
        return width;
    }

    public int pattern() {
        return pattern;
    }

    public int opacity() {
        return opacity;
    }

    public boolean rails() {
        return rails;
    }

    /** Everything about it at once (from the settings screen). */
    public void setSettings(int m, boolean rev, int w, int pat, int op, boolean r) {
        mode = Math.floorMod(m, LightBridgePath.MODES);
        reverse = rev;
        width = Math.max(1, Math.min(3, w));
        pattern = Math.floorMod(pat, PATTERNS);
        opacity = Math.max(0, Math.min(3, op));
        rails = r;
        path = null;
        changed();
    }

    public void setColour(int c) {
        colour = c;
        changed();
    }

    public void setMode(int m, boolean rev) {
        mode = m;
        reverse = rev;
        path = null;
        changed();
    }

    private Direction facing() {
        return getBlockState().getValue(LightBridgeEmitterBlock.FACING);
    }

    /** The emitter at the other end of its light, if the light reaches one. */
    @Nullable
    public LightBridgeEmitterBlockEntity partner() {
        if (level == null) return null;
        List<LightBridgePath.Node> found = LightBridgePath.trace(level, worldPosition, facing());
        if (found == null) return null;
        LightBridgePath.Node end = found.get(found.size() - 1);
        return level.getBlockEntity(new BlockPos(end.x(), end.y(), end.z())) instanceof LightBridgeEmitterBlockEntity e ? e : null;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, LightBridgeEmitterBlockEntity be) {
        if (level.getGameTime() % 10L == Math.floorMod(pos.asLong(), 10L)) {
            be.update(level, pos, state);
        }
        be.carry(level, null);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, LightBridgeEmitterBlockEntity be) {
        Player me = com.example.skyblocks.client.ClientAccess.player();
        if (me != null) be.carry(level, me);
    }

    /** Looks again where its light goes, and puts its bridge there (or takes it away). */
    private void update(Level level, BlockPos pos, BlockState state) {
        List<LightBridgePath.Node> found = LightBridgePath.trace(level, pos, state.getValue(LightBridgeEmitterBlock.FACING));
        List<LightBridgePath.Node> want = List.of();
        if (found != null) {
            LightBridgePath.Node end = found.get(found.size() - 1);
            BlockPos other = new BlockPos(end.x(), end.y(), end.z());
            boolean keeper = pos.asLong() < other.asLong();
            if (keeper && !level.hasNeighborSignal(pos) && !level.hasNeighborSignal(other)) {
                want = found;
            }
        }
        if (want.equals(nodes) && placedWidth == width && placedMode == mode && (want.isEmpty() || stillThere(level))) {
            return;
        }
        boolean had = !nodes.isEmpty();
        clear(level);
        nodes = want;
        placedWidth = width;
        placedMode = mode;
        path = null;
        LightBridgePath p = path();
        if (p != null && !place(level, p)) {
            clear(level);
            nodes = List.of();
            path = null;
        }
        if (had != !nodes.isEmpty()) {
            level.playSound(null, pos, nodes.isEmpty() ? SoundEvents.BEACON_DEACTIVATE : SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.6F, 1.6F);
        }
        if (had || !nodes.isEmpty()) changed();
    }

    private boolean stillThere(Level level) {
        for (BlockPos p : placed) {
            if (!(level.getBlockState(p).getBlock() instanceof LightBridgeBlock)) return false;
        }
        return true;
    }

    /** Where its blocks go - the bridge's plate, the wall, or the tunnel's light - and whether there's room for them all. */
    private boolean place(Level level, LightBridgePath p) {
        if (!p.walkable) return false;
        Map<BlockPos, BlockState> want = new HashMap<>();
        BlockState base = ModBlocks.LIGHT_BRIDGE.get().defaultBlockState();
        for (int si = 0; si < p.samples.size(); si++) {
            LightBridgePath.Sample a = p.samples.get(si);
            boolean steep = p.slopeAt(si) > LightBridgePath.RAMP_SLOPE;
            float half = p.width / 2.0F - 0.05F;
            for (float across = -half; across <= half + 0.01F; across += Math.min(0.45F, half)) {
                double x = a.x() - a.dz() * across, z = a.z() + a.dx() * across;
                double y = a.y();
                int by = (int) Math.floor(y + 1e-4);
                int off = Math.min(14, Math.round((float) ((y - by) * 16)));
                BlockPos cell = BlockPos.containing(x, by, z);
                if (p.mode == LightBridgePath.WALL) {
                    LightBridgeBlock.Kind k = Math.abs(a.dx()) > 0.9F ? LightBridgeBlock.Kind.WALL_X
                            : Math.abs(a.dz()) > 0.9F ? LightBridgeBlock.Kind.WALL_Z : LightBridgeBlock.Kind.WALL;
                    if (Math.abs(across) > 0.1F) continue;
                    for (int h = 0; h < 3; h++) {
                        want.put(cell.above(h), base.setValue(LightBridgeBlock.KIND, k).setValue(LightBridgeBlock.OFFSET, 0));
                    }
                } else if (p.mode == LightBridgePath.TUNNEL) {
                    for (int h = 0; h < Math.round(p.tunnelRadius() * 2); h++) {
                        want.putIfAbsent(cell.above(h), base.setValue(LightBridgeBlock.KIND, LightBridgeBlock.Kind.TUNNEL));
                    }
                } else {
                    BlockState had = want.get(cell);
                    boolean ramp = steep || had != null && had.getValue(LightBridgeBlock.KIND) == LightBridgeBlock.Kind.RAMP;
                    int o = had == null ? off : Math.max(off, had.getValue(LightBridgeBlock.OFFSET));
                    want.put(cell, base.setValue(LightBridgeBlock.OFFSET, o).setValue(LightBridgeBlock.KIND,
                            ramp ? LightBridgeBlock.Kind.RAMP : LightBridgeBlock.Kind.FLOOR));
                }
            }
        }
        for (BlockPos c : want.keySet()) {
            BlockState s = level.getBlockState(c);
            if (!s.isAir() && !(s.getBlock() instanceof LightBridgeBlock) && !(s.getBlock() instanceof LightBridgeEmitterBlock)
                    && !(s.getBlock() instanceof LightBridgeBenderBlock) && !s.canBeReplaced()) {
                return false;
            }
        }
        for (Map.Entry<BlockPos, BlockState> e : want.entrySet()) {
            BlockState s = level.getBlockState(e.getKey());
            if (s.getBlock() instanceof LightBridgeEmitterBlock || s.getBlock() instanceof LightBridgeBenderBlock) continue;
            level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_ALL);
            placed.add(e.getKey().immutable());
        }
        return true;
    }

    /** Takes its blocks away. */
    public void clear(Level level) {
        for (BlockPos p : placed) {
            if (level.getBlockState(p).getBlock() instanceof LightBridgeBlock) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        placed.clear();
    }

    /**
     * Holds whatever walks on it to its surface - smoothly up and down its slopes, however steep - and a moving walkway
     * carries it along; a tunnel carries whatever is in it through, floating. On the server for everything but players;
     * on each player's own client for them (their movement is theirs).
     */
    private void carry(Level level, @Nullable Player only) {
        LightBridgePath p = path();
        if (p == null || p.mode == LightBridgePath.WALL || p.samples.isEmpty()) return;
        double[] b = p.bounds();
        AABB box = new AABB(b[0], b[1], b[2], b[3], b[4], b[5]);
        List<? extends Entity> who = only != null ? List.of(only)
                : level.getEntities((Entity) null, box, e -> !(e instanceof Player) && !e.isSpectator() && !e.isPassenger() && !e.noPhysics);
        float[] dist = new float[2];
        LightBridgePath.Sample[] at = new LightBridgePath.Sample[1];
        float sign = reverse ? -1 : 1;
        for (Entity e : who) {
            if (only != null && (!box.contains(e.position()) || e.isSpectator() || e.isPassenger() || only.getAbilities().flying)) continue;
            Vec3 v = e.getDeltaMovement();
            if (p.mode == LightBridgePath.TUNNEL) {
                int i = p.nearestIndex(e.getX(), e.getY(), e.getZ(), dist);
                if (i < 0) continue;
                LightBridgePath.Sample a = p.samples.get(i);
                float along = reverse ? p.length - a.s() : a.s();
                double cy = a.y() + p.tunnelRadius() - 0.2, ey = e.getY() + e.getBbHeight() / 2;
                double off = Math.hypot(dist[0], ey - cy);
                if (off > p.tunnelRadius() + 0.6) continue;
                double hx = a.dx() * sign, hz = a.dz() * sign;
                double speed = 0.24;
                // up or down with it as it climbs (not trailing behind, into what's under its end), and centred in it
                double rise = p.riseAt(i) * sign * speed;
                double vy = rise + (cy - ey) * 0.3;
                if (along > p.length - 1.2F) { // the end: up over the far emitter's deck, and set down on it
                    double deck = (reverse ? p.samples.get(0) : p.samples.get(p.samples.size() - 1)).y() + 2.0 / 16;
                    vy = Math.max(vy, (deck + 0.25 - e.getY()) * 0.4);
                    if (along > p.length - 0.3F) {
                        e.setDeltaMovement(hx * 0.12, Math.max(0.0, vy), hz * 0.12);
                        e.resetFallDistance();
                        e.hurtMarked = only == null;
                        continue;
                    }
                }
                e.setDeltaMovement(hx * speed + (a.x() - e.getX()) * 0.12, vy, hz * speed + (a.z() - e.getZ()) * 0.12);
                e.resetFallDistance();
                e.hurtMarked = only == null;
                continue;
            }
            double top = p.surface(e.getX(), e.getY(), e.getZ(), dist, at);
            if (Double.isNaN(top) || dist[0] > p.width / 2.0F + 0.1F) continue;
            double dy = e.getY() - top;
            boolean moved = false;
            // held to its surface: lifted up onto it from below, kept on it going down a slope (not while jumping up off
            // it, nor when standing on something a little above it - a flat stretch's plate, an emitter's deck)
            boolean below = dy < -0.02 && dy > -1.1;
            boolean above = dy > 0.0 && dy < 0.35 && !e.onGround();
            if ((below || above) && v.y <= 0.08) {
                // never into a block: where its end meets an emitter on a block, up onto that instead
                double to = top;
                for (int k = 0; k <= 10 && !level.noCollision(e, e.getBoundingBox().move(0, to - e.getY(), 0)); k++) {
                    to = top + (k + 1) / 16.0;
                }
                if (!level.noCollision(e, e.getBoundingBox().move(0, to - e.getY(), 0))) continue;
                top = to;
                e.setPos(e.getX(), top, e.getZ());
                v = new Vec3(v.x, 0, v.z);
                e.setOnGround(true);
                e.resetFallDistance();
                moved = true;
            }
            if (p.mode == LightBridgePath.SPEED && Math.abs(e.getY() - top) < 0.3) {
                LightBridgePath.Sample a = at[0];
                float along = reverse ? p.length - a.s() : a.s();
                if (along < p.length - 0.6F) {
                    double hx = a.dx() * sign, hz = a.dz() * sign;
                    double speed = 0.42, now = v.x * hx + v.z * hz;
                    double push = Math.max(0, speed - now) * 0.35;
                    // and towards its middle, so a curve doesn't fling you off its edge
                    double lx = -a.dz(), lz = a.dx(), sideways = v.x * lx + v.z * lz;
                    double centre = -dist[1] * 0.18 - sideways * 0.25;
                    v = new Vec3(v.x + hx * push + lx * centre, v.y, v.z + hz * push + lz * centre);
                    moved = true;
                }
            }
            if (moved) {
                e.setDeltaMovement(v);
                e.hurtMarked = only == null;
            }
        }
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.saveAdditional(tag);
        saveShared(tag);
        long[] p = new long[placed.size()];
        for (int i = 0; i < p.length; i++) p[i] = placed.get(i).asLong();
        tag.putLongArray("placed", p);
    }

    private void saveShared(CompoundTag tag) {
        tag.putInt("colour", colour);
        tag.putInt("mode", mode);
        tag.putBoolean("reverse", reverse);
        tag.putIntArray("nodes", LightBridgePath.pack(nodes));
        tag.putInt("width", width);
        tag.putInt("pattern", pattern);
        tag.putInt("opacity", opacity);
        tag.putBoolean("rails", rails);
    }

    @Override
    public void load(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.load(tag);
        colour = tag.contains("colour") ? tag.getInt("colour") : -1;
        mode = tag.getInt("mode");
        reverse = tag.getBoolean("reverse");
        nodes = LightBridgePath.unpack(tag.getIntArray("nodes"));
        width = tag.contains("width") ? Math.max(1, Math.min(3, tag.getInt("width"))) : 1;
        pattern = tag.getInt("pattern");
        opacity = tag.contains("opacity") ? tag.getInt("opacity") : 2;
        rails = tag.getBoolean("rails");
        path = null;
        if (tag.contains("placed")) {
            placed.clear();
            for (long l : tag.getLongArray("placed")) placed.add(BlockPos.of(l));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        CompoundTag tag = new CompoundTag();
        saveShared(tag);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 1.20.1: how big it's drawn - its renderer says (1.21 asks the renderer). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        net.minecraft.world.phys.AABB box = com.example.skyblocks.compat.RenderBoxes.box(this);
        return box != null ? box : super.getRenderBoundingBox();
    }
}
