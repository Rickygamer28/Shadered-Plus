package com.example.skyblocks.client;

import com.example.skyblocks.PortalMirrorBlock;
import com.example.skyblocks.PortalMirrors;
import com.example.skyblocks.SkyBlocksMod;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Ripples on portal mirrors: where something goes through one (in at one end, out at the other), rings spread over its
 * face for a couple of seconds (mirror_surface and portal_far shaders, Ripple0 .. 3). Seen on the client: anything near
 * the camera that jumps a long way in a tick from beside a portal - a portal's teleport - leaves a ripple where it went
 * in and where it came out.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
public final class PortalRipples {
    private PortalRipples() {}

    private record Ripple(Vec3 at, long since) {}

    private static final ArrayDeque<Ripple> RIPPLES = new ArrayDeque<>();
    private static final Map<Entity, Vec3> LAST = new WeakHashMap<>();
    private static final long LIFE = 2_400_000_000L; // (how long one lasts, ns)

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null) {
            LAST.clear();
            RIPPLES.clear();
            return;
        }
        Vec3 eye = mc.player.position();
        for (Entity e : level.entitiesForRendering()) {
            Vec3 now = e.position().add(0, e.getBbHeight() * 0.5, 0);
            if (now.distanceToSqr(eye) > 48 * 48) {
                LAST.remove(e);
                continue;
            }
            Vec3 was = LAST.put(e, now);
            if (was != null && was.distanceToSqr(now) > 2.5 * 2.5) {
                // (a long jump: through a portal, if it was beside one - and where it came out)
                Vec3 in = onPortal(level, was);
                if (in != null) {
                    add(in);
                    Vec3 out = onPortal(level, now);
                    if (out != null) {
                        add(out);
                    }
                }
            }
        }
        long t = System.nanoTime();
        while (!RIPPLES.isEmpty() && t - RIPPLES.peekFirst().since() > LIFE) {
            RIPPLES.pollFirst();
        }
    }

    private static void add(Vec3 at) {
        RIPPLES.addLast(new Ripple(at, System.nanoTime()));
        while (RIPPLES.size() > 4) {
            RIPPLES.pollFirst();
        }
    }

    /** The point on the nearest portal's face beside p (within a block or so), or null. */
    private static Vec3 onPortal(ClientLevel level, Vec3 p) {
        BlockPos c = BlockPos.containing(p);
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        Vec3 best = null;
        double bestD = 2.5 * 2.5;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    BlockState st = level.getBlockState(m);
                    if (!PortalMirrors.isPortal(st) || !st.hasProperty(PortalMirrorBlock.FACING)) {
                        continue;
                    }
                    Direction f = st.getValue(PortalMirrorBlock.FACING);
                    double plane = PortalMirrors.plane(m, f);
                    Vec3 on = switch (f.getAxis()) {
                        case X -> new Vec3(plane, p.y, p.z);
                        case Z -> new Vec3(p.x, p.y, plane);
                        default -> p;
                    };
                    // (kept on that block's face)
                    on = new Vec3(Math.max(m.getX(), Math.min(m.getX() + 1, on.x)), Math.max(m.getY(), Math.min(m.getY() + 1, on.y)),
                            Math.max(m.getZ(), Math.min(m.getZ() + 1, on.z)));
                    double d = on.distanceToSqr(p);
                    if (d < bestD) {
                        bestD = d;
                        best = on;
                    }
                }
            }
        }
        return best;
    }

    /** Hands the shader the ripples (positions from (cx, cy, cz), as its faces are). */
    static void apply(ShaderInstance shader, double cx, double cy, double cz) {
        long t = System.nanoTime();
        int k = 0;
        Vec3 test = MirrorsTwoTest.ripple(); // (the render test's, held part way out)
        if (test != null) {
            shader.safeGetUniform("Ripple0").set((float) (test.x - cx), (float) (test.y - cy), (float) (test.z - cz), 0.35F);
            k = 1;
        }
        for (Ripple r : RIPPLES) {
            if (k >= 4) {
                break;
            }
            shader.safeGetUniform("Ripple" + k).set((float) (r.at().x - cx), (float) (r.at().y - cy), (float) (r.at().z - cz), (t - r.since()) / 1.0e9F);
            k++;
        }
        for (; k < 4; k++) {
            shader.safeGetUniform("Ripple" + k).set(0.0F, 0.0F, 0.0F, -1.0F);
        }
    }
}
