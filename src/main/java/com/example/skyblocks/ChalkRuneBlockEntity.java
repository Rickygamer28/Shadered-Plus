package com.example.skyblocks;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A chalk rune's magic circle. Every second: is a ring of chalk (marks or runes) closed round it - 7 x 7 (a big circle),
 * or 5 x 5? Then the circle's lit (ACTIVE), and its rune works on what's inside it (the ring's reach, three blocks up):
 * feather - slow falling; heart - regeneration; ward - monsters pushed out of it; swift - speed; growth - plants grown
 * (as with bone meal, now and then); moon - night vision.
 */
public class ChalkRuneBlockEntity extends BlockEntity {
    public static final String[] RUNES = {"", "feather", "heart", "ward", "swift", "growth", "moon", "haste", "breath", "ember", "fortune"};
    /** (client and server) How far its ring reaches (2, 3), or 0: not closed. */
    private int ring;

    public ChalkRuneBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CHALK_RUNE.get(), pos, state);
    }

    private long ringAt = Long.MIN_VALUE / 2;

    /** Its ring's reach while it's lit (2 or 3), 0 if not (on a client: looked at again every second). */
    public int ring() {
        if (!getBlockState().getValue(ChalkRuneBlock.ACTIVE)) {
            return 0;
        }
        if (level != null && level.isClientSide && level.getGameTime() - ringAt >= 20) {
            ringAt = level.getGameTime();
            ring = closed(level, worldPosition);
        }
        return ring;
    }

    /** The ring closed round a rune: its reach (3, then 2), or 0. */
    static int closed(Level level, BlockPos pos) {
        if (level == null) {
            return 0;
        }
        for (int r = 3; r >= 2; r--) {
            boolean all = true;
            for (int dx = -r; dx <= r && all; dx++) {
                for (int dz = -r; dz <= r && all; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) {
                        continue;
                    }
                    BlockState s = level.getBlockState(pos.offset(dx, 0, dz));
                    all = s.getBlock() instanceof ChalkMarkBlock || s.getBlock() instanceof ChalkRuneBlock;
                }
            }
            if (all) {
                return r;
            }
        }
        return 0;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ChalkRuneBlockEntity be) {
        long time = level.getGameTime() + pos.hashCode();
        if (time % 20 == 0) {
            int r = closed(level, pos);
            boolean active = r > 0;
            if (active != state.getValue(ChalkRuneBlock.ACTIVE)) {
                level.setBlock(pos, state.setValue(ChalkRuneBlock.ACTIVE, active), 3);
                level.playSound(null, pos, active ? SoundEvents.AMETHYST_BLOCK_RESONATE : SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 0.8F,
                        active ? 1.3F : 0.8F);
            }
            be.ring = r;
        }
        if (be.ring <= 0 || !state.getValue(ChalkRuneBlock.ACTIVE)) {
            return;
        }
        int rune = state.getValue(ChalkRuneBlock.RUNE);
        double reach = be.ring + 0.5;
        AABB area = new AABB(pos.getX() + 0.5 - reach, pos.getY(), pos.getZ() + 0.5 - reach, pos.getX() + 0.5 + reach, pos.getY() + 3, pos.getZ() + 0.5 + reach);
        // a greater circle (the 7 x 7 ring) works stronger than a lesser one (5 x 5); what it gives lasts a while after
        // you step out of it - half a minute from a lesser circle, a minute and a half from a greater
        boolean greater = be.ring >= 3;
        int amp = greater ? 1 : 0, linger = greater ? 1800 : 600;
        if (rune == 3 && time % 4 == 0) {
            // ward: monsters inside thrown out, away from its middle (harder from a greater circle), and left slowed and
            // weakened and glowing, so they're seen coming back
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, e -> e instanceof Enemy)) {
                Vec3 away = new Vec3(e.getX() - (pos.getX() + 0.5), 0, e.getZ() - (pos.getZ() + 0.5));
                away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                double push = greater ? 0.95 : 0.7;
                e.setDeltaMovement(away.x * push, 0.3, away.z * push);
                e.hurtMarked = true;
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, amp, true, true));
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, amp, true, true));
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, true, false));
            }
        }
        if (time % 20 != 0) {
            return;
        }
        if (rune == 5 && level instanceof ServerLevel sl) {
            // growth: plants in it grown, as bone meal would (four a second; eight from a greater circle), and the young
            // of animals in it grown up faster
            for (int i = 0; i < (greater ? 8 : 4); i++) {
                BlockPos p = pos.offset(level.random.nextInt(2 * be.ring + 1) - be.ring, level.random.nextInt(3) - 1, level.random.nextInt(2 * be.ring + 1) - be.ring);
                BlockState s = level.getBlockState(p);
                if (s.getBlock() instanceof BonemealableBlock b && b.isValidBonemealTarget(level, p, s) && b.isBonemealSuccess(level, level.random, p, s)) {
                    b.performBonemeal(sl, level.random, p, s);
                    level.levelEvent(1505, p, 0); // (its green sparkles)
                }
            }
            for (net.minecraft.world.entity.AgeableMob young : level.getEntitiesOfClass(net.minecraft.world.entity.AgeableMob.class, area, net.minecraft.world.entity.AgeableMob::isBaby)) {
                young.ageUp(greater ? 60 : 30, true); // (a minute - or half - sooner grown, each second)
            }
            return;
        }
        // ward: those who aren't monsters, kept from harm; the rest: everyone in it but monsters (feather and moon: monsters too)
        List<LivingEntity> in = level.getEntitiesOfClass(LivingEntity.class, area, e -> !(e instanceof Enemy) || rune == 1 || rune == 6);
        for (LivingEntity e : in) {
            switch (rune) {
                case 1 -> { // feather: slow falling, and jumping higher
                    keep(e, MobEffects.SLOW_FALLING, linger, 0);
                    keep(e, MobEffects.JUMP, linger, greater ? 2 : 1);
                }
                case 2 -> { // heart: regeneration II (III), a little absorption to start with
                    keep(e, MobEffects.REGENERATION, linger, amp + 1);
                    if (!e.hasEffect(MobEffects.ABSORPTION)) {
                        e.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, linger, amp, true, true));
                    }
                }
                case 3 -> keep(e, MobEffects.DAMAGE_RESISTANCE, linger, amp);
                case 4 -> keep(e, MobEffects.MOVEMENT_SPEED, linger, amp + 1);
                case 6 -> keep(e, MobEffects.NIGHT_VISION, greater ? 6000 : 2400, 0);
                case 7 -> keep(e, MobEffects.DIG_SPEED, linger, amp + 1);
                case 8 -> { // breath: water breathing - and swimming like a dolphin, from a greater circle
                    keep(e, MobEffects.WATER_BREATHING, linger, 0);
                    if (greater) {
                        keep(e, MobEffects.DOLPHINS_GRACE, linger, 0);
                    }
                }
                case 9 -> { // ember: fire resistance, and anyone burning put out
                    keep(e, MobEffects.FIRE_RESISTANCE, linger, 0);
                    if (e.isOnFire()) {
                        e.clearFire();
                        level.playSound(null, e.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4F, 1.6F);
                    }
                }
                case 10 -> keep(e, MobEffects.LUCK, linger, amp); // fortune: luck (better fishing and chest loot)
                default -> {}
            }
        }
    }

    /**
     * An effect given (or kept up) for {@code duration} ticks at this strength - topped up only once a little of it's
     * gone, so it ticks on as it should (regeneration heals by how much of it is left) rather than starting over each
     * second; never weakening a stronger one already there.
     */
    private static void keep(LivingEntity e, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int duration, int amp) {
        MobEffectInstance had = e.getEffect(effect);
        if (had != null && (had.getAmplifier() > amp || had.getAmplifier() == amp && (had.isInfiniteDuration() || had.getDuration() > duration - 100))) {
            return;
        }
        e.addEffect(new MobEffectInstance(effect, duration, amp, true, true));
    }
}
