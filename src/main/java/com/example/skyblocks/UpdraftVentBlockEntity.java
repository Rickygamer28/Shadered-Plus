package com.example.skyblocks;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * An updraft vent at work: its column of air (up to its reach, stopped by the first solid block - found again once a
 * second), and whatever's in it lifted - floating up, slowing to a hover near its top, sinking slowly while crouching. On
 * the server for everything but players; on each player's own client for them (their movement is theirs).
 */
public class UpdraftVentBlockEntity extends BlockEntity {
    /** How tall its column is now (blocks above it), when last looked. Client: its fan's turn, a tick ago. */
    public int column;
    private long lookedAt = -1000L;
    public float fan, oFan, speed;

    public UpdraftVentBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.UPDRAFT_VENT.get(), pos, state);
    }

    /** Its column's height, looked at again once a second (or when it's changed). */
    public int column(Level level) {
        long now = level.getGameTime();
        if (now - lookedAt >= 20 || now < lookedAt) {
            lookedAt = now;
            int reach = UpdraftVentBlock.reach(getBlockState()), h = 0;
            BlockPos.MutableBlockPos p = worldPosition.mutable();
            while (h < reach) {
                p.move(0, 1, 0);
                BlockState st = level.getBlockState(p);
                if (st.isFaceSturdy(level, p, net.minecraft.core.Direction.DOWN) || st.blocksMotion() && !st.getCollisionShape(level, p).isEmpty()) break;
                h++;
            }
            column = h;
        }
        return column;
    }

    private AABB box(int h) {
        return new AABB(worldPosition.getX() + 0.05, worldPosition.getY() + 1, worldPosition.getZ() + 0.05,
                worldPosition.getX() + 0.95, worldPosition.getY() + 1 + h, worldPosition.getZ() + 0.95);
    }

    /** Lifts e, in a column h high above y0. */
    private static void lift(Entity e, double y0, int h) {
        Vec3 v = e.getDeltaMovement();
        double up = e.getY() - y0; // (how far up it is)
        double target;
        if (e.isShiftKeyDown()) {
            target = -0.12; // (sinking slowly)
        } else if (up < h - 1.6) {
            target = 0.42;
        } else {
            target = 0.06 * (h - 0.4 - up); // (near the top: slowing to hover there)
        }
        double vy = v.y + (target - v.y) * 0.22;
        e.setDeltaMovement(v.x * 0.96, vy, v.z * 0.96);
        e.resetFallDistance();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, UpdraftVentBlockEntity be) {
        if (state.getValue(UpdraftVentBlock.POWERED)) return;
        int h = be.column(level);
        if (h <= 0) return;
        List<Entity> in = level.getEntities((Entity) null, be.box(h), e -> !(e instanceof Player) && !e.isSpectator() && !e.isPassenger() && !e.noPhysics);
        for (Entity e : in) {
            lift(e, pos.getY() + 1, h);
            e.hurtMarked = true;
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, UpdraftVentBlockEntity be) {
        boolean on = !state.getValue(UpdraftVentBlock.POWERED);
        be.speed += ((on ? 1.0F : 0.0F) - be.speed) * 0.05F;
        be.oFan = be.fan;
        be.fan += be.speed * 32.0F;
        if (!on) return;
        int h = be.column(level);
        if (h <= 0) return;
        Player me = com.example.skyblocks.client.ClientAccess.player();
        if (me != null && !me.isSpectator() && !me.getAbilities().flying && be.box(h).intersects(me.getBoundingBox())) {
            lift(me, pos.getY() + 1, h);
        }
        if (me != null && me.distanceToSqr(pos.getCenter()) < 32 * 32 && level.random.nextInt(4) == 0) {
            level.addParticle(ParticleTypes.WHITE_ASH, pos.getX() + 0.15 + level.random.nextDouble() * 0.7, pos.getY() + 1.0,
                    pos.getZ() + 0.15 + level.random.nextDouble() * 0.7, 0, 0.25, 0);
        }
    }
}
