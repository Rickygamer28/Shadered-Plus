package com.example.skyblocks;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A sky lantern let go (lit with flint and steel: SkyLanternBlock): it rises - slowly at first, its paper filling with
 * hot air - and drifts away with the wind, swaying, its sky glowing in it, until it's a speck high up and goes out.
 * Not saved: once it's off and away, it's gone (as a real one would be). Drawn by client/SkyLanternEntityRenderer.
 */
public class SkyLanternEntity extends Entity {
    private static final EntityDataAccessor<String> SKY = SynchedEntityData.defineId(SkyLanternEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> PASS = SynchedEntityData.defineId(SkyLanternEntity.class, EntityDataSerializers.STRING);
    /** How long it flies (ticks), and how long it fades out at the end. */
    public static final int LIFE = 900, FADE = 80;
    /** A wish it carries (the server's: paper renamed to it, held when it was lit), and whose - told them as it goes out high up. */
    private String wish = "";
    private java.util.UUID wisher;

    public void wish(String wish, java.util.UUID wisher) {
        this.wish = wish;
        this.wisher = wisher;
    }

    public SkyLanternEntity(EntityType<? extends SkyLanternEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public void setSky(String sky, String pass) {
        entityData.set(SKY, sky);
        entityData.set(PASS, pass);
    }

    public String sky() {
        return entityData.get(SKY);
    }

    public String pass() {
        return entityData.get(PASS);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SKY, "SPACE");
        builder.define(PASS, "NORMAL");
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && (tickCount > LIFE || getY() > level().getMaxBuildHeight() + 64)) {
            if (!wish.isEmpty() && wisher != null && level().getPlayerByUUID(wisher) instanceof net.minecraft.server.level.ServerPlayer p) {
                p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.sky_lantern.wish", wish)
                        .withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.ITALIC));
            }
            discard();
            return;
        }
        // rising (faster once its air's hot), drifting with the wind (one way for the whole world, turning slowly), swaying
        float lift = Math.min(1.0F, tickCount / 60.0F);
        double windAngle = (level().getDayTime() % 24000L) / 24000.0 * Math.PI * 2.0 + (getId() % 7) * 0.15;
        double sway = Math.sin(tickCount * 0.05 + getId()) * 0.012;
        Vec3 v = new Vec3(Math.cos(windAngle) * 0.025 * lift + sway, 0.012 + 0.05 * lift, Math.sin(windAngle) * 0.025 * lift - sway);
        setDeltaMovement(v);
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        if (level().isClientSide && random.nextInt(6) == 0 && tickCount < LIFE - FADE) {
            level().addParticle(net.minecraft.core.particles.ParticleTypes.SMALL_FLAME, getX(), getY() + 0.06, getZ(), 0.0, -0.01, 0.0);
        }
    }

    /** How bright it still is (fading out at the end of its flight), 0..1. */
    public float glow(float partialTick) {
        float left = LIFE - (tickCount + partialTick);
        return Math.max(0.0F, Math.min(1.0F, left / FADE));
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 192 * 192; // (seen a long way off, a light in the sky)
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("sky")) setSky(tag.getString("sky"), tag.getString("pass"));
        wish = tag.getString("wish");
        wisher = tag.hasUUID("wisher") ? tag.getUUID("wisher") : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putString("sky", sky());
        tag.putString("pass", pass());
        if (!wish.isEmpty()) tag.putString("wish", wish);
        if (wisher != null) tag.putUUID("wisher", wisher);
    }
}
