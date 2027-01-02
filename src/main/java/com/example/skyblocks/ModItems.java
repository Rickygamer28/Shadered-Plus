package com.example.skyblocks;

import com.example.skyblocks.island.SkyIslandItem;

import com.noodlegamer76.shadered.block.InitBlocks;
import com.noodlegamer76.shadered.item.SkyblockItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * One Shadered skyblock item per sky. They are real Shadered SkyblockItems: they place Shadered's own
 * skyblock with our sky type, use Shadered's item renderer, work in the Sky Emitter, with filters, etc.
 */
public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SkyBlocksMod.MOD_ID);

    public static final List<DeferredItem<SkyblockItem>> SKY_ITEMS = new ArrayList<>();

    static {
        for (int i = 0; i < SkyNames.NAMES.length; i++) {
            final int index = i;
            SKY_ITEMS.add(ITEMS.register(SkyNames.itemId(i),
                    () -> new SkyblockItem(InitBlocks.SKYBLOCK.get(), new Item.Properties(), SkyTypes.itemType(index))));
        }
    }

    /** The OIIA cat model block (its renderer is registered in client/ClientSetup). */
    public static final DeferredItem<BlockItem> OIIA_CAT = ITEMS.registerSimpleBlockItem("oiia_cat", ModBlocks.OIIA_CAT);

    public static final DeferredItem<BlockItem> ISLAND_SCANNER = ITEMS.registerSimpleBlockItem("island_scanner", ModBlocks.ISLAND_SCANNER);

    /** Holds a scanned island (only made by the Island Scanner). */
    public static final DeferredItem<SkyIslandItem> SKY_ISLAND = ITEMS.register("sky_island",
            () -> new SkyIslandItem(ModBlocks.SKY_ISLAND.get(), new Item.Properties().stacksTo(1)));

    public static final DeferredItem<BlockItem> ISLAND_PAINTING = ITEMS.registerSimpleBlockItem("island_painting", ModBlocks.ISLAND_PAINTING);

    public static final DeferredItem<BlockItem> MIRROR = ITEMS.registerSimpleBlockItem("mirror", ModBlocks.MIRROR);
    public static final DeferredItem<BlockItem> ROUND_MIRROR = ITEMS.registerSimpleBlockItem("round_mirror", ModBlocks.ROUND_MIRROR);
    public static final DeferredItem<BlockItem> CRACKED_MIRROR = ITEMS.registerSimpleBlockItem("cracked_mirror", ModBlocks.CRACKED_MIRROR);
    public static final DeferredItem<BlockItem> VANITY_MIRROR = ITEMS.registerSimpleBlockItem("vanity_mirror", ModBlocks.VANITY_MIRROR);

    public static final DeferredItem<BlockItem> DANCE_FLOOR = ITEMS.registerSimpleBlockItem("dance_floor", ModBlocks.DANCE_FLOOR);

    public static final DeferredItem<BlockItem> FOG_MACHINE = ITEMS.registerSimpleBlockItem("fog_machine", ModBlocks.FOG_MACHINE);

    public static final DeferredItem<BlockItem> PROJECTOR = ITEMS.registerSimpleBlockItem("projector", ModBlocks.PROJECTOR);
    public static final DeferredItem<BlockItem> TV_STAND = ITEMS.registerSimpleBlockItem("tv_stand", ModBlocks.TV_STAND);
    public static final DeferredItem<BlockItem> TV_WALL_MOUNT = ITEMS.registerSimpleBlockItem("tv_wall_mount", ModBlocks.TV_WALL_MOUNT);
    public static final DeferredItem<BlockItem> SPEAKER = ITEMS.registerSimpleBlockItem("speaker", ModBlocks.SPEAKER);
    public static final DeferredItem<BlockItem> PROJECTOR_SCREEN = ITEMS.registerSimpleBlockItem("projector_screen", ModBlocks.PROJECTOR_SCREEN);

    public static final DeferredItem<BlockItem> AQUARIUM = ITEMS.registerSimpleBlockItem("aquarium", ModBlocks.AQUARIUM);

    public static final DeferredItem<BlockItem> OCEAN_AQUARIUM = ITEMS.registerSimpleBlockItem("ocean_aquarium", ModBlocks.OCEAN_AQUARIUM);
    public static final DeferredItem<BlockItem> VANILLA_AQUARIUM = ITEMS.registerSimpleBlockItem("vanilla_aquarium", ModBlocks.VANILLA_AQUARIUM);
    public static final DeferredItem<BlockItem> DEEP_SEA_AQUARIUM = ITEMS.registerSimpleBlockItem("deep_sea_aquarium", ModBlocks.DEEP_SEA_AQUARIUM);
    public static final DeferredItem<BlockItem> REEF_AQUARIUM = ITEMS.registerSimpleBlockItem("reef_aquarium", ModBlocks.REEF_AQUARIUM);
    public static final DeferredItem<BlockItem> JUNGLE_AQUARIUM = ITEMS.registerSimpleBlockItem("jungle_aquarium", ModBlocks.JUNGLE_AQUARIUM);
    public static final DeferredItem<BlockItem> AQUARIUM_STAND = ITEMS.registerSimpleBlockItem("aquarium_stand", ModBlocks.AQUARIUM_STAND);
    public static final DeferredItem<BlockItem> AQUARIUM_LID = ITEMS.registerSimpleBlockItem("aquarium_lid", ModBlocks.AQUARIUM_LID);
    public static final DeferredItem<BlockItem> VANILLA_OCEAN_AQUARIUM = ITEMS.registerSimpleBlockItem("vanilla_ocean_aquarium", ModBlocks.VANILLA_OCEAN_AQUARIUM);

    public static final DeferredItem<BlockItem> DISCO_BALL = ITEMS.registerSimpleBlockItem("disco_ball", ModBlocks.DISCO_BALL);

    public static final DeferredItem<BlockItem> WATER_CAUSTICS = ITEMS.registerSimpleBlockItem("water_caustics", ModBlocks.WATER_CAUSTICS);
    public static final DeferredItem<BlockItem> RAIN_GLASS = ITEMS.registerSimpleBlockItem("rain_glass", ModBlocks.RAIN_GLASS);
    public static final DeferredItem<BlockItem> LAVA_LAMP = ITEMS.registerSimpleBlockItem("lava_lamp", ModBlocks.LAVA_LAMP);
    public static final DeferredItem<BlockItem> PLASMA_BALL = ITEMS.registerSimpleBlockItem("plasma_ball", ModBlocks.PLASMA_BALL);
    public static final DeferredItem<BlockItem> MAGMA_BASIN = ITEMS.registerSimpleBlockItem("magma_basin", ModBlocks.MAGMA_BASIN);
    public static final DeferredItem<BlockItem> BLACK_HOLE = ITEMS.registerSimpleBlockItem("black_hole", ModBlocks.BLACK_HOLE);
    public static final DeferredItem<BlockItem> BIG_BLACK_HOLE = ITEMS.registerSimpleBlockItem("big_black_hole", ModBlocks.BIG_BLACK_HOLE);
    public static final DeferredItem<BlockItem> CONTAINMENT_FRAME = ITEMS.registerSimpleBlockItem("containment_frame", ModBlocks.CONTAINMENT_FRAME);
    public static final DeferredItem<BlockItem> WHIRLPOOL = ITEMS.registerSimpleBlockItem("whirlpool", ModBlocks.WHIRLPOOL,
            new net.minecraft.world.item.Item.Properties().stacksTo(1).fireResistant());
    public static final DeferredItem<BlockItem> TANK_FRAME = ITEMS.registerSimpleBlockItem("tank_frame", ModBlocks.TANK_FRAME);
    public static final DeferredItem<BlockItem> POWER_CORE = ITEMS.registerSimpleBlockItem("power_core", ModBlocks.POWER_CORE,
            new net.minecraft.world.item.Item.Properties().stacksTo(1).fireResistant());
    public static final DeferredItem<BlockItem> CORE_FRAME = ITEMS.registerSimpleBlockItem("core_frame", ModBlocks.CORE_FRAME);
    public static final DeferredItem<TimeShardItem> TIME_SHARD_RANGE = ITEMS.register("time_shard_range", () -> new TimeShardItem(TimeShardItem.Kind.RANGE, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<TimeShardItem> TIME_SHARD_FOCUS = ITEMS.register("time_shard_focus", () -> new TimeShardItem(TimeShardItem.Kind.FOCUS, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<TimeShardItem> TIME_SHARD_HARVEST = ITEMS.register("time_shard_harvest", () -> new TimeShardItem(TimeShardItem.Kind.HARVEST, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<TimeShardItem> TIME_SHARD_QUIET = ITEMS.register("time_shard_quiet", () -> new TimeShardItem(TimeShardItem.Kind.QUIET, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<BlockItem> CORE_MONITOR = ITEMS.registerSimpleBlockItem("core_monitor", ModBlocks.CORE_MONITOR);
    public static final DeferredItem<CoreTunerItem> CORE_TUNER = ITEMS.register("core_tuner", () -> new CoreTunerItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlockItem> PARTICLE_ACCELERATOR = ITEMS.registerSimpleBlockItem("particle_accelerator", ModBlocks.PARTICLE_ACCELERATOR);
    public static final DeferredItem<BlockItem> ACCELERATOR_FRAME = ITEMS.registerSimpleBlockItem("accelerator_frame", ModBlocks.ACCELERATOR_FRAME);
    public static final DeferredItem<BlockItem> WEATHER_MACHINE = ITEMS.registerSimpleBlockItem("weather_machine", ModBlocks.WEATHER_MACHINE);
    public static final DeferredItem<BlockItem> WEATHER_MAST = ITEMS.registerSimpleBlockItem("weather_mast", ModBlocks.WEATHER_MAST);
    public static final DeferredItem<BlockItem> STAR_FORGE = ITEMS.registerSimpleBlockItem("star_forge", ModBlocks.STAR_FORGE);
    public static final DeferredItem<BlockItem> FORGE_FRAME = ITEMS.registerSimpleBlockItem("forge_frame", ModBlocks.FORGE_FRAME);
    /** The star forge's alloys: star gold (from a yellow star up) and nebula steel (from a blue star up). */
    public static final DeferredItem<net.minecraft.world.item.Item> STAR_GOLD_INGOT = ITEMS.registerSimpleItem("star_gold_ingot");
    public static final DeferredItem<net.minecraft.world.item.Item> NEBULA_STEEL_INGOT = ITEMS.registerSimpleItem("nebula_steel_ingot");
    public static final DeferredItem<BlockItem> TANK_GLASS = ITEMS.registerSimpleBlockItem("tank_glass", ModBlocks.TANK_GLASS);
    public static final DeferredItem<BlockItem> PORT_FRAME = ITEMS.registerSimpleBlockItem("port_frame", ModBlocks.PORT_FRAME);
    public static final DeferredItem<BlockItem> DISPLAY_FRAME = ITEMS.registerSimpleBlockItem("display_frame", ModBlocks.DISPLAY_FRAME);
    public static final DeferredItem<BlockItem> MONITOR_FRAME = ITEMS.registerSimpleBlockItem("monitor_frame", ModBlocks.MONITOR_FRAME);
    public static final DeferredItem<BlockItem> CRAFTING_FRAME = ITEMS.registerSimpleBlockItem("crafting_frame", ModBlocks.CRAFTING_FRAME);
    public static final DeferredItem<BlockItem> REDSTONE_FRAME = ITEMS.registerSimpleBlockItem("redstone_frame", ModBlocks.REDSTONE_FRAME);
    public static final DeferredItem<BlockItem> SINGULARITY = ITEMS.registerSimpleBlockItem("singularity", ModBlocks.SINGULARITY,
            new net.minecraft.world.item.Item.Properties().stacksTo(1).fireResistant());
    public static final DeferredItem<BlockItem> BIG_LAVA_LAMP = ITEMS.registerSimpleBlockItem("big_lava_lamp", ModBlocks.BIG_LAVA_LAMP);
    public static final DeferredItem<BlockItem> FIRE_TORNADO = ITEMS.registerSimpleBlockItem("fire_tornado", ModBlocks.FIRE_TORNADO);
    public static final DeferredItem<BlockItem> BRICK_HEARTH = ITEMS.registerSimpleBlockItem("brick_hearth", ModBlocks.BRICK_HEARTH);
    public static final DeferredItem<BlockItem> DIVING_BOARD = ITEMS.registerSimpleBlockItem("diving_board", ModBlocks.DIVING_BOARD);
    public static final DeferredItem<BlockItem> BEACH_UMBRELLA = ITEMS.registerSimpleBlockItem("beach_umbrella", ModBlocks.BEACH_UMBRELLA);
    public static final DeferredItem<BlockItem> DECK_CHAIR = ITEMS.registerSimpleBlockItem("deck_chair", ModBlocks.DECK_CHAIR);
    public static final DeferredItem<SwimRingItem> SWIM_RING = ITEMS.register("swim_ring", () -> new SwimRingItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlockItem> MUSIC_VISUALIZER = ITEMS.registerSimpleBlockItem("music_visualizer", ModBlocks.MUSIC_VISUALIZER);
    public static final DeferredItem<BlockItem> HOLOGRAM_PROJECTOR = ITEMS.registerSimpleBlockItem("hologram_projector", ModBlocks.HOLOGRAM_PROJECTOR);
    public static final DeferredItem<BlockItem> JELLYFISH_TANK = ITEMS.registerSimpleBlockItem("jellyfish_tank", ModBlocks.JELLYFISH_TANK);
    public static final DeferredItem<BlockItem> KOI_POND = ITEMS.registerSimpleBlockItem("koi_pond", ModBlocks.KOI_POND);
    public static final DeferredItem<BlockItem> VANILLA_KOI_POND = ITEMS.registerSimpleBlockItem("vanilla_koi_pond", ModBlocks.VANILLA_KOI_POND);
    public static final DeferredItem<BlockItem> BAMBOO_SPOUT = ITEMS.registerSimpleBlockItem("bamboo_spout", ModBlocks.BAMBOO_SPOUT);
    public static final DeferredItem<BlockItem> MUSIC_BOX = ITEMS.registerSimpleBlockItem("music_box", ModBlocks.MUSIC_BOX);
    public static final DeferredItem<BlockItem> POND_STEPPING_STONE = ITEMS.registerSimpleBlockItem("pond_stepping_stone", ModBlocks.POND_STEPPING_STONE);
    public static final DeferredItem<BlockItem> POND_BRIDGE = ITEMS.registerSimpleBlockItem("pond_bridge", ModBlocks.POND_BRIDGE);
    public static final DeferredItem<BlockItem> NEON_SIGN = ITEMS.registerSimpleBlockItem("neon_sign", ModBlocks.NEON_SIGN);

    public static final DeferredItem<BlockItem> INFINITY_MIRROR = ITEMS.registerSimpleBlockItem("infinity_mirror", ModBlocks.INFINITY_MIRROR);

    public static final DeferredItem<BlockItem> INFINITY_CUBE = ITEMS.registerSimpleBlockItem("infinity_cube", ModBlocks.INFINITY_CUBE);

    public static final DeferredItem<BlockItem> FISHBOWL = ITEMS.registerSimpleBlockItem("fishbowl", ModBlocks.FISHBOWL);
    public static final DeferredItem<BlockItem> TALL_TANK = ITEMS.registerSimpleBlockItem("tall_tank", ModBlocks.TALL_TANK);
    public static final DeferredItem<BlockItem> SLIM_TANK = ITEMS.registerSimpleBlockItem("slim_tank", ModBlocks.SLIM_TANK);

    public static final DeferredItem<BlockItem> TESLA_COIL = ITEMS.registerSimpleBlockItem("tesla_coil", ModBlocks.TESLA_COIL);
    public static final DeferredItem<BlockItem> GALAXY_PROJECTOR = ITEMS.registerSimpleBlockItem("galaxy_projector", ModBlocks.GALAXY_PROJECTOR);

    public static final DeferredItem<BlockItem> PORTAL_MIRROR = ITEMS.registerSimpleBlockItem("portal_mirror", ModBlocks.PORTAL_MIRROR);
    /** The effect block: put against another, joins its effect (EffectBlockItem). */
    public static final DeferredItem<EffectBlockItem> EFFECT_BLOCK = ITEMS.register("effect_block",
            () -> new EffectBlockItem(ModBlocks.EFFECT_BLOCK.get(), new Item.Properties()));
    public static final DeferredItem<EffectBlockItem> EFFECT_GLASS = ITEMS.register("effect_glass",
            () -> new EffectBlockItem(ModBlocks.EFFECT_GLASS.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> WEATHER_GLOBE = ITEMS.registerSimpleBlockItem("weather_globe", ModBlocks.WEATHER_GLOBE);
    public static final DeferredItem<BlockItem> LAVA_PILLAR = ITEMS.registerSimpleBlockItem("lava_pillar", ModBlocks.LAVA_PILLAR);
    public static final DeferredItem<BlockItem> LIGHT_BRIDGE_EMITTER = ITEMS.registerSimpleBlockItem("light_bridge_emitter", ModBlocks.LIGHT_BRIDGE_EMITTER);
    public static final DeferredItem<BlockItem> TELEPORT_PAD = ITEMS.registerSimpleBlockItem("teleport_pad", ModBlocks.TELEPORT_PAD);
    public static final DeferredItem<BlockItem> JUMP_PAD = ITEMS.registerSimpleBlockItem("jump_pad", ModBlocks.JUMP_PAD);
    public static final DeferredItem<BlockItem> SOLAR_COLLECTOR = ITEMS.registerSimpleBlockItem("solar_collector", ModBlocks.SOLAR_COLLECTOR);
    /** A sun lens: fitted over a solar collector's core, twice the energy (SolarCollectorBlock). */
    public static final DeferredItem<net.minecraft.world.item.Item> SUN_LENS = ITEMS.registerSimpleItem("sun_lens");
    public static final DeferredItem<BlockItem> UPDRAFT_VENT = ITEMS.registerSimpleBlockItem("updraft_vent", ModBlocks.UPDRAFT_VENT);
    public static final DeferredItem<BlockItem> LIGHT_BRIDGE_BENDER = ITEMS.registerSimpleBlockItem("light_bridge_bender", ModBlocks.LIGHT_BRIDGE_BENDER);
    public static final DeferredItem<BlockItem> LASER_PROJECTOR = ITEMS.registerSimpleBlockItem("laser_projector", ModBlocks.LASER_PROJECTOR);
    /** The guide book (GuideBookItem). */
    /** Paints a sky onto the faces of blocks (SkyBrushItem, SkyPaint). */
    public static final DeferredItem<SkyBrushItem> SKY_BRUSH = ITEMS.register("sky_brush",
            () -> new SkyBrushItem(new Item.Properties().stacksTo(1)));


    public static final DeferredItem<net.minecraft.world.item.BlockItem> SKY_STUDIO = ITEMS.registerSimpleBlockItem("sky_studio", ModBlocks.SKY_STUDIO);

    public static final DeferredItem<GuideBookItem> GUIDE_BOOK = ITEMS.register("guide_book",
            () -> new GuideBookItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlockItem> ARCADE = ITEMS.registerSimpleBlockItem("arcade", ModBlocks.ARCADE);
    public static final DeferredItem<BlockItem> BIG_SCREEN = ITEMS.registerSimpleBlockItem("big_screen", ModBlocks.BIG_SCREEN);
    public static final DeferredItem<BlockItem> TELEVISION = ITEMS.registerSimpleBlockItem("television", ModBlocks.TELEVISION);
    public static final DeferredItem<BlockItem> GAMING_MONITOR = ITEMS.registerSimpleBlockItem("gaming_monitor", ModBlocks.GAMING_MONITOR);
    public static final DeferredItem<BlockItem> GAMING_PC = ITEMS.registerSimpleBlockItem("gaming_pc", ModBlocks.GAMING_PC);
    public static final DeferredItem<BlockItem> GAMING_KEYBOARD = ITEMS.registerSimpleBlockItem("gaming_keyboard", ModBlocks.GAMING_KEYBOARD);
    public static final DeferredItem<BlockItem> GAMING_CHAIR = ITEMS.registerSimpleBlockItem("gaming_chair", ModBlocks.GAMING_CHAIR);
    public static final DeferredItem<PocketPlayerItem> POCKET_PLAYER = ITEMS.registerItem("pocket_player", PocketPlayerItem::new,
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<BlockItem> TURNTABLE = ITEMS.registerSimpleBlockItem("turntable", ModBlocks.TURNTABLE);
    public static final DeferredItem<BlockItem> RECORD_LATHE = ITEMS.registerSimpleBlockItem("record_lathe", ModBlocks.RECORD_LATHE);
    public static final DeferredItem<BlockItem> RECORD_CRATE = ITEMS.registerSimpleBlockItem("record_crate", ModBlocks.RECORD_CRATE);
    public static final DeferredItem<Item> BLANK_RECORD = ITEMS.registerItem("blank_record", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<BurnedRecordItem> BURNED_RECORD = ITEMS.registerItem("burned_record", BurnedRecordItem::new,
            new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE));
    public static final DeferredItem<BlockItem> BEAT_LAMP = ITEMS.registerSimpleBlockItem("beat_lamp", ModBlocks.BEAT_LAMP);
    public static final DeferredItem<RemoteItem> REMOTE = ITEMS.register("remote", () -> new RemoteItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<TabletItem> TABLET = ITEMS.register("tablet", () -> new TabletItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlockItem> CLAW_MACHINE = ITEMS.registerSimpleBlockItem("claw_machine", ModBlocks.CLAW_MACHINE);
    public static final DeferredItem<BlockItem> TROPHY = ITEMS.registerSimpleBlockItem("trophy", ModBlocks.TROPHY);
    public static final DeferredItem<BlockItem> NEON_TUBE = ITEMS.registerSimpleBlockItem("neon_tube", ModBlocks.NEON_TUBE);
    public static final DeferredItem<BlockItem> WATERFALL = ITEMS.registerSimpleBlockItem("waterfall", ModBlocks.WATERFALL);
    public static final DeferredItem<BlockItem> STAGE = ITEMS.registerSimpleBlockItem("stage", ModBlocks.STAGE);
    public static final DeferredItem<BlockItem> SPOTLIGHT = ITEMS.registerSimpleBlockItem("spotlight", ModBlocks.SPOTLIGHT);
    public static final DeferredItem<BlockItem> BEAM_LIGHT = ITEMS.registerSimpleBlockItem("beam_light", ModBlocks.BEAM_LIGHT);
    public static final DeferredItem<BlockItem> PHASE_BLOCK = ITEMS.registerSimpleBlockItem("phase_block", ModBlocks.PHASE_BLOCK);
    public static final DeferredItem<BlockItem> ELEVATOR_SENSOR = ITEMS.registerSimpleBlockItem("elevator_sensor", ModBlocks.ELEVATOR_SENSOR);
    public static final DeferredItem<BlockItem> ECHO_FIELD = ITEMS.registerSimpleBlockItem("echo_field", ModBlocks.ECHO_FIELD);
    public static final DeferredItem<SonarItem> SONAR = ITEMS.register("sonar", () -> new SonarItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlockItem> TERRARIUM = ITEMS.registerSimpleBlockItem("terrarium", ModBlocks.TERRARIUM);
    public static final java.util.List<DeferredItem<BlockItem>> PLUSHIES = new ArrayList<>();

    static {
        for (net.neoforged.neoforge.registries.DeferredBlock<PlushieBlock> b : ModBlocks.PLUSHIES) {
            PLUSHIES.add(ITEMS.registerSimpleBlockItem(b));
        }
    }

    public static final DeferredItem<BlockItem> KALEIDOSCOPE = ITEMS.registerSimpleBlockItem("kaleidoscope", ModBlocks.KALEIDOSCOPE);
    public static final DeferredItem<BlockItem> ORRERY = ITEMS.registerSimpleBlockItem("orrery", ModBlocks.ORRERY);
    public static final DeferredItem<BlockItem> PLANETARIUM = ITEMS.registerSimpleBlockItem("planetarium", ModBlocks.PLANETARIUM);

    // ---- the garden, keepsakes ----
    public static final DeferredItem<BlockItem> ZEN_SAND = ITEMS.registerSimpleBlockItem("zen_sand", ModBlocks.ZEN_SAND);
    public static final DeferredItem<ZenRakeItem> ZEN_RAKE = ITEMS.register("zen_rake", () -> new ZenRakeItem(new Item.Properties().durability(250)));
    public static final DeferredItem<BlockItem> ZEN_STONE = ITEMS.registerSimpleBlockItem("zen_stone", ModBlocks.ZEN_STONE);
    public static final DeferredItem<BlockItem> BONSAI = ITEMS.registerSimpleBlockItem("bonsai", ModBlocks.BONSAI);
    public static final DeferredItem<BlockItem> HOT_SPRING = ITEMS.registerSimpleBlockItem("hot_spring", ModBlocks.HOT_SPRING);
    public static final DeferredItem<net.neoforged.neoforge.common.DeferredSpawnEggItem> OIIA_CAT_SPAWN_EGG = ITEMS.register("oiia_cat_spawn_egg",
            () -> new net.neoforged.neoforge.common.DeferredSpawnEggItem(ModEntities.OIIA_CAT, 0x8C8C8C, 0xE8E2D8, new Item.Properties()));
    public static final DeferredItem<CameraItem> CAMERA = ITEMS.register("camera", () -> new CameraItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<PhotoItem> PHOTO = ITEMS.register("photo", () -> new PhotoItem(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<AlbumItem> PHOTO_ALBUM = ITEMS.register("photo_album", () -> new AlbumItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<BlockItem> TRIPOD = ITEMS.registerSimpleBlockItem("tripod", ModBlocks.TRIPOD);
    public static final DeferredItem<net.minecraft.world.item.DoubleHighBlockItem> PHOTO_BOOTH = ITEMS.registerItem("photo_booth",
            p -> new net.minecraft.world.item.DoubleHighBlockItem(ModBlocks.PHOTO_BOOTH.get(), p));
    public static final DeferredItem<BlockItem> GARDEN_LANTERN = ITEMS.registerSimpleBlockItem("garden_lantern", ModBlocks.GARDEN_LANTERN);
    public static final DeferredItem<BlockItem> SKY_BOTTLE = ITEMS.registerSimpleBlockItem("sky_bottle", ModBlocks.SKY_BOTTLE);
    public static final DeferredItem<PhotoFrameItem> SMALL_PHOTO_FRAME = ITEMS.register("small_photo_frame",
            () -> new PhotoFrameItem(PhotoFrameBlock.Size.SMALL, new Item.Properties()));
    public static final DeferredItem<PhotoFrameItem> MEDIUM_PHOTO_FRAME = ITEMS.register("medium_photo_frame",
            () -> new PhotoFrameItem(PhotoFrameBlock.Size.MEDIUM, new Item.Properties()));
    public static final DeferredItem<PhotoFrameItem> LARGE_PHOTO_FRAME = ITEMS.register("large_photo_frame",
            () -> new PhotoFrameItem(PhotoFrameBlock.Size.LARGE, new Item.Properties()));
    // ---- the cat companion's things ----
    public static final DeferredItem<BlockItem> INFUSION_ALTAR = ITEMS.registerSimpleBlockItem("infusion_altar", ModBlocks.INFUSION_ALTAR);
    public static final DeferredItem<BlockItem> GEODE_LAMP = ITEMS.registerSimpleBlockItem("geode_lamp", ModBlocks.GEODE_LAMP);
    public static final DeferredItem<BlockItem> SKY_RIFT = ITEMS.registerSimpleBlockItem("sky_rift", ModBlocks.SKY_RIFT);
    public static final DeferredItem<BlockItem> SKY_BEACON = ITEMS.registerSimpleBlockItem("sky_beacon", ModBlocks.SKY_BEACON);
    public static final DeferredItem<HeatMarks.Wand> HEAT_WAND = ITEMS.registerItem("heat_wand", HeatMarks.Wand::new,
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> SKY_CRYSTAL = ITEMS.registerSimpleItem("sky_crystal");
    public static final DeferredItem<BlockItem> SKY_FOUNTAIN = ITEMS.registerSimpleBlockItem("sky_fountain", ModBlocks.SKY_FOUNTAIN);
    public static final DeferredItem<BlockItem> WATER_FOUNTAIN = ITEMS.registerSimpleBlockItem("water_fountain", ModBlocks.WATER_FOUNTAIN);
    public static final DeferredItem<BlockItem> PLANET_GLOBE = ITEMS.registerSimpleBlockItem("planet_globe", ModBlocks.PLANET_GLOBE);
    public static final DeferredItem<BlockItem> AURORA_CURTAIN = ITEMS.registerSimpleBlockItem("aurora_curtain", ModBlocks.AURORA_CURTAIN);
    public static final DeferredItem<BlockItem> SKY_LANTERN = ITEMS.registerSimpleBlockItem("sky_lantern", ModBlocks.SKY_LANTERN);
    public static final DeferredItem<BlockItem> CAT_WINDOW_PERCH = ITEMS.registerSimpleBlockItem("cat_window_perch", ModBlocks.CAT_WINDOW_PERCH);
    public static final DeferredItem<BlockItem> FERROFLUID = ITEMS.registerSimpleBlockItem("ferrofluid", ModBlocks.FERROFLUID);
    public static final DeferredItem<BlockItem> SKY_CLOCK = ITEMS.registerSimpleBlockItem("sky_clock", ModBlocks.SKY_CLOCK);
    public static final DeferredItem<BlockItem> PRISM = ITEMS.registerSimpleBlockItem("prism", ModBlocks.PRISM);
    public static final DeferredItem<BlockItem> CAT_BED = ITEMS.registerSimpleBlockItem("cat_bed", ModBlocks.CAT_BED);
    public static final DeferredItem<BlockItem> SCRATCHING_POST = ITEMS.registerSimpleBlockItem("scratching_post", ModBlocks.SCRATCHING_POST);
    public static final DeferredItem<BlockItem> CAT_TREE = ITEMS.registerSimpleBlockItem("cat_tree", ModBlocks.CAT_TREE);
    public static final DeferredItem<BlockItem> CAT_BOWL = ITEMS.registerSimpleBlockItem("cat_bowl", ModBlocks.CAT_BOWL);
    public static final DeferredItem<BlockItem> CARDBOARD_BOX = ITEMS.registerSimpleBlockItem("cardboard_box", ModBlocks.CARDBOARD_BOX);
    public static final DeferredItem<BlockItem> CAT_FLAP = ITEMS.registerSimpleBlockItem("cat_flap", ModBlocks.CAT_FLAP);
    public static final DeferredItem<Item> RUBBER_DUCK = ITEMS.register("rubber_duck", () -> new FloatingToyItem(new Item.Properties().stacksTo(16), 0));
    public static final DeferredItem<Item> SURFBOARD = ITEMS.register("surfboard", () -> new FloatingToyItem(new Item.Properties().stacksTo(1), 1));
    public static final DeferredItem<Item> AIR_MATTRESS = ITEMS.register("air_mattress", () -> new FloatingToyItem(new Item.Properties().stacksTo(1), 3));
    public static final DeferredItem<BlockItem> WATER_SLIDE = ITEMS.registerSimpleBlockItem("water_slide", ModBlocks.WATER_SLIDE);
    public static final DeferredItem<BlockItem> POOL_LIGHT = ITEMS.registerSimpleBlockItem("pool_light", ModBlocks.POOL_LIGHT);
    public static final DeferredItem<Item> BEACH_BALL = ITEMS.register("beach_ball", () -> new FloatingToyItem(new Item.Properties().stacksTo(16), 2));
    public static final DeferredItem<CatToyItems.YarnBall> YARN_BALL = ITEMS.register("yarn_ball", () -> new CatToyItems.YarnBall(new Item.Properties().stacksTo(16)));
    public static final DeferredItem<CatToyItems.FeatherWand> FEATHER_WAND = ITEMS.register("feather_wand",
            () -> new CatToyItems.FeatherWand(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<CatToyItems.LaserPointer> LASER_POINTER = ITEMS.register("laser_pointer",
            () -> new CatToyItems.LaserPointer(new Item.Properties().stacksTo(1)));

    // ---- shaders and tricks ----
    public static final DeferredItem<SkyWandItem> SKY_WAND = ITEMS.register("sky_wand", () -> new SkyWandItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<RiftKnifeItem> RIFT_KNIFE = ITEMS.register("rift_knife", () -> new RiftKnifeItem(new Item.Properties().durability(250)));
    public static final DeferredItem<BlockItem> BOTTOMLESS_PIT = ITEMS.registerSimpleBlockItem("bottomless_pit", ModBlocks.BOTTOMLESS_PIT);
    public static final DeferredItem<BlockItem> ROOM_WINDOW = ITEMS.registerSimpleBlockItem("room_window", ModBlocks.ROOM_WINDOW);
    public static final DeferredItem<MoonJarBlock.Jar> MOON_JAR = ITEMS.register("moon_jar", () -> new MoonJarBlock.Jar(ModBlocks.MOON_JAR.get(),
            new Item.Properties().stacksTo(16)));
    public static final DeferredItem<SunJarBlock.Jar> SUN_JAR = ITEMS.register("sun_jar", () -> new SunJarBlock.Jar(ModBlocks.SUN_JAR.get(),
            new Item.Properties().stacksTo(16)));
    public static final DeferredItem<BlockItem> SPIN_PAD = ITEMS.registerSimpleBlockItem("spin_pad", ModBlocks.SPIN_PAD);
    public static final DeferredItem<BlockItem> TIME_CRYSTAL = ITEMS.registerSimpleBlockItem("time_crystal", ModBlocks.TIME_CRYSTAL,
            new net.minecraft.world.item.Item.Properties().fireResistant());
    public static final DeferredItem<BlockItem> ELEVATOR_BASE = ITEMS.registerSimpleBlockItem("elevator_base", ModBlocks.ELEVATOR_BASE);
    public static final DeferredItem<BlockItem> ELEVATOR_PANEL = ITEMS.registerSimpleBlockItem("elevator_panel", ModBlocks.ELEVATOR_PANEL);
    public static final DeferredItem<BlockItem> HOURGLASS = ITEMS.registerSimpleBlockItem("hourglass", ModBlocks.HOURGLASS);
    public static final DeferredItem<MagicChalkItem> MAGIC_CHALK = ITEMS.register("magic_chalk", () -> new MagicChalkItem(new Item.Properties().durability(160)));

    // ---- the filter blocks (from The Valley Mod by D0nkey100) ----
    public static final DeferredItem<BlockItem> INVERTED_FILTER = ITEMS.registerSimpleBlockItem("inverted_filter", ModBlocks.INVERTED_FILTER);
    public static final DeferredItem<BlockItem> POSTERIZE_FILTER = ITEMS.registerSimpleBlockItem("posterize_filter", ModBlocks.POSTERIZE_FILTER);
    public static final DeferredItem<BlockItem> GRAYSCALE_FILTER = ITEMS.registerSimpleBlockItem("grayscale_filter", ModBlocks.GRAYSCALE_FILTER);
    public static final DeferredItem<BlockItem> CHROMATIC_ABERRATION_FILTER = ITEMS.registerSimpleBlockItem("chromatic_aberration_filter", ModBlocks.CHROMATIC_ABERRATION_FILTER);
    public static final DeferredItem<BlockItem> BLUEPRINT_FILTER = ITEMS.registerSimpleBlockItem("blueprint_filter", ModBlocks.BLUEPRINT_FILTER);
    public static final DeferredItem<BlockItem> GAME_BOY_FILTER = ITEMS.registerSimpleBlockItem("game_boy_filter", ModBlocks.GAME_BOY_FILTER);
    public static final DeferredItem<BlockItem> PIXEL_FILTER = ITEMS.registerSimpleBlockItem("pixel_filter", ModBlocks.PIXEL_FILTER);
    public static final DeferredItem<BlockItem> CROSS_STITCH_FILTER = ITEMS.registerSimpleBlockItem("cross_stitch_filter", ModBlocks.CROSS_STITCH_FILTER);
    public static final DeferredItem<BlockItem> RED_FILTER = ITEMS.registerSimpleBlockItem("red_filter", ModBlocks.RED_FILTER);
    public static final DeferredItem<BlockItem> SEPIA_FILTER = ITEMS.registerSimpleBlockItem("sepia_filter", ModBlocks.SEPIA_FILTER);
    public static final DeferredItem<BlockItem> THERMAL_FILTER = ITEMS.registerSimpleBlockItem("thermal_filter", ModBlocks.THERMAL_FILTER);
    public static final DeferredItem<BlockItem> NIGHT_VISION_FILTER = ITEMS.registerSimpleBlockItem("night_vision_filter", ModBlocks.NIGHT_VISION_FILTER);
    public static final DeferredItem<BlockItem> HALFTONE_FILTER = ITEMS.registerSimpleBlockItem("halftone_filter", ModBlocks.HALFTONE_FILTER);
    public static final DeferredItem<BlockItem> PENCIL_FILTER = ITEMS.registerSimpleBlockItem("pencil_filter", ModBlocks.PENCIL_FILTER);
    public static final DeferredItem<BlockItem> OIL_PAINT_FILTER = ITEMS.registerSimpleBlockItem("oil_paint_filter", ModBlocks.OIL_PAINT_FILTER);
    public static final DeferredItem<BlockItem> ASCII_FILTER = ITEMS.registerSimpleBlockItem("ascii_filter", ModBlocks.ASCII_FILTER);
    public static final DeferredItem<BlockItem> VHS_FILTER = ITEMS.registerSimpleBlockItem("vhs_filter", ModBlocks.VHS_FILTER);
    public static final DeferredItem<BlockItem> SCREEN_FILTER = ITEMS.registerSimpleBlockItem("screen_filter", ModBlocks.SCREEN_FILTER);
    public static final DeferredItem<BlockItem> TINT_FILTER = ITEMS.registerSimpleBlockItem("tint_filter", ModBlocks.TINT_FILTER);
    public static final DeferredItem<BlockItem> FROSTED_GLASS = ITEMS.registerSimpleBlockItem("frosted_glass", ModBlocks.FROSTED_GLASS);
    public static final DeferredItem<BlockItem> MAGNIFYING_GLASS = ITEMS.registerSimpleBlockItem("magnifying_glass", ModBlocks.MAGNIFYING_GLASS);
    public static final DeferredItem<BlockItem> RIPPLED_GLASS = ITEMS.registerSimpleBlockItem("rippled_glass", ModBlocks.RIPPLED_GLASS);
    public static final DeferredItem<BlockItem> SHADER_LIGHT = ITEMS.registerSimpleBlockItem("shader_light", ModBlocks.SHADER_LIGHT);

    public static final DeferredItem<BlockItem> CLOUD = ITEMS.registerSimpleBlockItem("cloud", ModBlocks.CLOUD);
    public static final DeferredItem<BlockItem> RAIN_CLOUD = ITEMS.registerSimpleBlockItem("rain_cloud", ModBlocks.RAIN_CLOUD);
    public static final DeferredItem<BlockItem> SNOW_CLOUD = ITEMS.registerSimpleBlockItem("snow_cloud", ModBlocks.SNOW_CLOUD);
    public static final DeferredItem<BlockItem> STORM_CLOUD = ITEMS.registerSimpleBlockItem("storm_cloud", ModBlocks.STORM_CLOUD);

    public static final DeferredItem<BlockItem> WIND_CHIMES = ITEMS.registerSimpleBlockItem("wind_chimes", ModBlocks.WIND_CHIMES);
    public static final DeferredItem<BlockItem> WAVE_MACHINE = ITEMS.registerSimpleBlockItem("wave_machine", ModBlocks.WAVE_MACHINE);

    public static final DeferredItem<BlockItem> QUARRY = ITEMS.registerSimpleBlockItem("quarry", ModBlocks.QUARRY);
    public static final DeferredItem<QuarryUpgradeItem> QUARRY_SPEED = ITEMS.registerItem("quarry_speed_upgrade", p -> new QuarryUpgradeItem(QuarryUpgradeItem.Kind.SPEED, p));
    public static final DeferredItem<QuarryUpgradeItem> QUARRY_FORTUNE = ITEMS.registerItem("quarry_fortune_upgrade", p -> new QuarryUpgradeItem(QuarryUpgradeItem.Kind.FORTUNE, p));
    public static final DeferredItem<QuarryUpgradeItem> QUARRY_SILK_TOUCH = ITEMS.registerItem("quarry_silk_touch_upgrade", p -> new QuarryUpgradeItem(QuarryUpgradeItem.Kind.SILK_TOUCH, p));
    public static final DeferredItem<QuarryUpgradeItem> QUARRY_CHUNK_LOADER = ITEMS.registerItem("quarry_chunk_loader_upgrade", p -> new QuarryUpgradeItem(QuarryUpgradeItem.Kind.CHUNK_LOADER, p));
    public static final DeferredItem<QuarryUpgradeItem> QUARRY_ORE_RADAR = ITEMS.registerItem("quarry_ore_radar_upgrade", p -> new QuarryUpgradeItem(QuarryUpgradeItem.Kind.ORE_RADAR, p));
    public static final DeferredItem<QuarryUpgradeItem> QUARRY_QUIET = ITEMS.registerItem("quarry_quiet_upgrade", p -> new QuarryUpgradeItem(QuarryUpgradeItem.Kind.QUIET, p));
    public static final DeferredItem<QuarryUpgradeItem> QUARRY_ENERGY = ITEMS.registerItem("quarry_energy_upgrade", p -> new QuarryUpgradeItem(QuarryUpgradeItem.Kind.ENERGY, p));

    private ModItems() {}
}
