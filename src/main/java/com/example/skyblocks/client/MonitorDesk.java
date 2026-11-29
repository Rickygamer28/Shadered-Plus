package com.example.skyblocks.client;

import com.example.skyblocks.GamingGearBlock;
import com.example.skyblocks.GamingGearBlockEntity;
import com.example.skyblocks.ModBlocks;
import com.example.skyblocks.MonitorBlock;
import com.example.skyblocks.TelevisionBlock;
import com.example.skyblocks.TelevisionBlockEntity;
import com.example.skyblocks.TvWall;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A gaming monitor's desktop, while nothing plays on it and a Gaming PC is within 8 blocks: a wallpaper, the time, and
 * four apps - Videos and Music (the keyboard's search), Games (the arcade's games, played on the monitor) and Player
 * (the monitor's own window). Right-click an app on the screen to open it.
 */
public final class MonitorDesk {
    public static final String[] APPS = {"Videos", "Music", "Games", "Player"};
    public static final int[] COLOURS = {0xFFFF4D5E, 0xFFE8457A, 0xFF5BFF6A, 0xFF4FB3FF};
    private static final Map<BlockPos, long[]> PC = new HashMap<>();

    private MonitorDesk() {}

    /** Whether this monitor shows its desktop (when nothing plays on it). */
    public static boolean wanted(TelevisionBlockEntity be) {
        return be.getBlockState().getBlock() instanceof MonitorBlock && pc(be.getLevel(), be.getBlockPos()) != null;
    }

    /** The Gaming PC tower within 8 blocks (looked for once a second). */
    @Nullable
    public static GamingGearBlockEntity pc(Level level, BlockPos at) {
        if (level == null) return null;
        long now = System.currentTimeMillis();
        long[] c = PC.get(at);
        if (c == null || now - c[0] > 1000) {
            BlockPos found = null;
            double best = Double.MAX_VALUE;
            for (BlockPos p : BlockPos.betweenClosed(at.offset(-8, -3, -8), at.offset(8, 3, 8))) {
                BlockState st = level.getBlockState(p);
                if (st.getBlock() instanceof GamingGearBlock g && !g.keyboard && p.distSqr(at) < best) {
                    best = p.distSqr(at);
                    found = p.immutable();
                }
            }
            c = new long[] {now, found == null ? Long.MIN_VALUE : found.asLong()};
            PC.put(at.immutable(), c);
        }
        if (c[1] == Long.MIN_VALUE) return null;
        return level.getBlockEntity(BlockPos.of(c[1])) instanceof GamingGearBlockEntity g ? g : null;
    }

    /** App i's box on the screen: x0, y0, x1, y1 (0-1 of the screen across from its left, up from its bottom). */
    public static float[] tile(int i, float aw, float ah) {
        float t = Math.min(aw / 5.6F, ah * 0.42F);
        float gap = t * 0.3F, total = 4 * t + 3 * gap;
        float x0 = (aw - total) / 2 + i * (t + gap), y0 = ah * 0.45F - t / 2;
        return new float[] {x0 / aw, y0 / ah, (x0 + t) / aw, (y0 + t) / ah};
    }

    /** Where on its screen (0-1 across, 0-1 up) a point on a monitor wall is; null if not on its screen. */
    @Nullable
    public static float[] where(Level level, BlockPos anchor, BlockPos clicked, Vec3 hit) {
        BlockState st = level.getBlockState(anchor);
        if (!(st.getBlock() instanceof TelevisionBlock)) return null;
        TvWall wall = TvWall.of(level, anchor);
        int col = -1;
        for (int i = 0; i < wall.columns().size(); i++) {
            BlockPos b = wall.columns().get(i).bottom();
            if (b.getX() == clicked.getX() && b.getZ() == clicked.getZ()) col = i;
        }
        if (col < 0) return null;
        float[] starts = TelevisionRenderer.starts(anchor, wall);
        float x = TelevisionRenderer.across(anchor, wall.columns().get(col), hit);
        float lift = MonitorBlock.lift(st);
        float edge = TelevisionRenderer.EDGE, total = starts[starts.length - 1];
        float s = starts[col] + (1 - x);
        float y = (float) (hit.y - anchor.getY()) - lift;
        float aw = total - 2 * edge, ah = wall.height() - lift - 2 * edge;
        float fx = (s - edge) / aw, fy = (y - edge) / ah;
        return fx < 0 || fx > 1 || fy < 0 || fy > 1 ? null : new float[] {fx, fy, aw, ah};
    }

    /** The app under the crosshair on this monitor; -1 if none. */
    public static int hovered(TelevisionBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.hitResult instanceof BlockHitResult b) || b.getType() != HitResult.Type.BLOCK || mc.level == null) return -1;
        if (!(mc.level.getBlockState(b.getBlockPos()).getBlock() instanceof TelevisionBlock)) return -1;
        if (!TelevisionBlock.anchor(mc.level, b.getBlockPos()).equals(be.getBlockPos())) return -1;
        float[] at = where(mc.level, be.getBlockPos(), b.getBlockPos(), b.getLocation());
        return at == null ? -1 : app(at);
    }

    private static int app(float[] at) {
        for (int i = 0; i < APPS.length; i++) {
            float[] t = tile(i, at[2], at[3]);
            if (at[0] >= t[0] && at[0] <= t[2] && at[1] >= t[1] && at[1] <= t[3]) return i;
        }
        return -1;
    }

    /** A right-click on a monitor: an app opened, if its desktop is up and one was clicked (true); else false. */
    public static boolean click(BlockPos anchor, BlockPos clicked, Vec3 hit) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(anchor) instanceof TelevisionBlockEntity be)) return false;
        if (!be.source().isEmpty() || !wanted(be)) return false;
        float[] at = where(mc.level, anchor, clicked, hit);
        if (at == null) return false;
        int app = app(at);
        switch (app) {
            case 0 -> mc.setScreen(new com.example.skyblocks.client.tv.SearchScreen(anchor, false));
            case 1 -> mc.setScreen(new com.example.skyblocks.client.tv.SearchScreen(anchor, true));
            case 2 -> mc.setScreen(new ArcadeScreen(anchor, true));
            case 3 -> ClientAccess.openTelevision(anchor);
            default -> {
                return true; // (the desktop, between apps: nothing)
            }
        }
        return true;
    }
}
