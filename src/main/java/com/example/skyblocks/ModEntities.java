package com.example.skyblocks;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entities: the OIIA cat companion, and its yarn ball. */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, SkyBlocksMod.MOD_ID);

    public static final Supplier<EntityType<OiiaCatEntity>> OIIA_CAT = TYPES.register("oiia_cat",
            () -> EntityType.Builder.<OiiaCatEntity>of(OiiaCatEntity::new, MobCategory.CREATURE).sized(0.5F, 0.6F).clientTrackingRange(10)
                    .build("oiia_cat"));

    public static final Supplier<EntityType<RubberDuckEntity>> RUBBER_DUCK = TYPES.register("rubber_duck",
            () -> EntityType.Builder.<RubberDuckEntity>of(RubberDuckEntity::new, MobCategory.MISC).sized(0.35F, 0.35F).clientTrackingRange(8)
                    .updateInterval(1).build("rubber_duck"));
    public static final Supplier<EntityType<SurfboardEntity>> SURFBOARD = TYPES.register("surfboard",
            () -> EntityType.Builder.<SurfboardEntity>of(SurfboardEntity::new, MobCategory.MISC).sized(1.1F, 0.2F).clientTrackingRange(10)
                    .updateInterval(1).build("surfboard"));
    public static final Supplier<EntityType<AirMattressEntity>> AIR_MATTRESS = TYPES.register("air_mattress",
            () -> EntityType.Builder.<AirMattressEntity>of(AirMattressEntity::new, MobCategory.MISC).sized(1.0F, 0.25F).clientTrackingRange(10)
                    .updateInterval(1).build("air_mattress"));
    public static final Supplier<EntityType<BeachBallEntity>> BEACH_BALL = TYPES.register("beach_ball",
            () -> EntityType.Builder.<BeachBallEntity>of(BeachBallEntity::new, MobCategory.MISC).sized(0.5F, 0.5F).clientTrackingRange(8)
                    .updateInterval(1).build("beach_ball"));
    public static final Supplier<EntityType<YarnBallEntity>> YARN_BALL = TYPES.register("yarn_ball",
            () -> EntityType.Builder.<YarnBallEntity>of(YarnBallEntity::new, MobCategory.MISC).sized(0.25F, 0.25F).clientTrackingRange(8)
                    .updateInterval(1).build("yarn_ball"));

    /** A line of sky drawn in the air with the sky wand. */
    public static final Supplier<EntityType<SkyTrailEntity>> SKY_TRAIL = TYPES.register("sky_trail",
            () -> EntityType.Builder.<SkyTrailEntity>of(SkyTrailEntity::new, MobCategory.MISC).sized(0.25F, 0.25F).clientTrackingRange(10)
                    .updateInterval(2).fireImmune().build("sky_trail"));

    /** A sky lantern let go: drifting up and away on the wind. */
    public static final Supplier<EntityType<SkyLanternEntity>> SKY_LANTERN = TYPES.register("sky_lantern",
            () -> EntityType.Builder.<SkyLanternEntity>of(SkyLanternEntity::new, MobCategory.MISC).sized(0.5F, 0.8F).clientTrackingRange(12)
                    .updateInterval(3).noSave().fireImmune().build("sky_lantern"));

    /** An elevator's cabin: a floor riding up and down its shaft. */
    public static final Supplier<EntityType<ChairSeatEntity>> CHAIR_SEAT = TYPES.register("chair_seat",
            () -> EntityType.Builder.<ChairSeatEntity>of(ChairSeatEntity::new, MobCategory.MISC).sized(0.2F, 0.01F)
                    .clientTrackingRange(10).updateInterval(20).noSave().fireImmune().build("chair_seat"));
    public static final Supplier<EntityType<ElevatorCabinEntity>> ELEVATOR_CABIN = TYPES.register("elevator_cabin",
            () -> EntityType.Builder.<ElevatorCabinEntity>of(ElevatorCabinEntity::new, MobCategory.MISC).sized(2.9F, ElevatorCabinEntity.PLATE)
                    .clientTrackingRange(16).updateInterval(10).fireImmune().build("elevator_cabin"));


    static void attributes(EntityAttributeCreationEvent event) {
        event.put(OIIA_CAT.get(), OiiaCatEntity.createAttributes().build());
    }

    private ModEntities() {}
}
