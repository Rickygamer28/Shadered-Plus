package com.example.skyblocks;

import com.example.skyblocks.island.IslandPaintingBlock;
import com.example.skyblocks.island.IslandScannerBlock;
import com.example.skyblocks.island.SkyIslandBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Model blocks (like Shadered's Maxwell). Skies are not blocks here: they are Shadered sky types (ModItems). */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(SkyBlocksMod.MOD_ID);

    public static final DeferredBlock<OiiaCatBlock> OIIA_CAT = BLOCKS.registerBlock("oiia_cat", OiiaCatBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).sound(SoundType.WOOL).noOcclusion());

    /** What a 3x3x3 cube of OIIA cats turns into (no item: it is only made by building the cube). */
    public static final DeferredBlock<BigOiiaCatBlock> BIG_OIIA_CAT = BLOCKS.registerBlock("big_oiia_cat", BigOiiaCatBlock::new,
            BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).sound(SoundType.WOOL).noOcclusion()
                    .pushReaction(PushReaction.BLOCK));

    /** Scans the area around it into a Sky Island item (island/IslandScannerBlock). */
    public static final DeferredBlock<IslandScannerBlock> ISLAND_SCANNER = BLOCKS.registerBlock("island_scanner",
            IslandScannerBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.LODESTONE).noOcclusion().lightLevel(state -> 7));

    /** A placed Sky Island: a pedestal with the scanned island floating above it (island/SkyIslandBlock). */
    public static final DeferredBlock<SkyIslandBlock> SKY_ISLAND = BLOCKS.registerBlock("sky_island", SkyIslandBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.AMETHYST).noOcclusion());

    /** A framed shadow box for the wall that shows a Sky Island inside (island/IslandPaintingBlock). */
    public static final DeferredBlock<IslandPaintingBlock> ISLAND_PAINTING = BLOCKS.registerBlock("island_painting",
            IslandPaintingBlock::new, BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WOOD).noOcclusion()
                    .pushReaction(PushReaction.DESTROY));

    /** A mirror: its faces show a live reflection of the world (client/MirrorRenderer); a plain shiny block otherwise. */
    public static final DeferredBlock<net.minecraft.world.level.block.Block> MIRROR = BLOCKS.registerSimpleBlock("mirror",
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS)
                    .mapColor(net.minecraft.world.level.material.MapColor.ICE).isValidSpawn((s, l, p, e) -> false));

    /** The mirror's variants: a round mirror in a gold ring, a cracked mirror, a vanity mirror framed with bulbs. */
    public static final DeferredBlock<RoundMirrorBlock> ROUND_MIRROR = BLOCKS.registerBlock("round_mirror", RoundMirrorBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.GOLD).isValidSpawn((s, l, p, e) -> false));
    public static final DeferredBlock<net.minecraft.world.level.block.Block> CRACKED_MIRROR = BLOCKS.registerSimpleBlock("cracked_mirror",
            BlockBehaviour.Properties.of().strength(0.4F).sound(SoundType.GLASS)
                    .mapColor(net.minecraft.world.level.material.MapColor.ICE).isValidSpawn((s, l, p, e) -> false));
    public static final DeferredBlock<net.minecraft.world.level.block.Block> VANITY_MIRROR = BLOCKS.registerSimpleBlock("vanity_mirror",
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS).lightLevel(state -> 12)
                    .mapColor(net.minecraft.world.level.material.MapColor.SNOW).isValidSpawn((s, l, p, e) -> false));

    /** A fog machine: low fog drifting along the floor (FogMachineBlock, client/FogParticle). */
    public static final DeferredBlock<FogMachineBlock> FOG_MACHINE = BLOCKS.registerBlock("fog_machine", FogMachineBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().mapColor(net.minecraft.world.level.material.MapColor.METAL));

    /** A speaker: its cone thumps with the bass, and it carries the music's reaction further (SpeakerBlock). */
    public static final DeferredBlock<ProjectorBlock> PROJECTOR = BLOCKS.registerBlock("projector", ProjectorBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 3));
    /** A pull-down projector screen (ProjectorScreenBlock). */
    public static final DeferredBlock<ProjectorScreenBlock> PROJECTOR_SCREEN = BLOCKS.registerBlock("projector_screen", ProjectorScreenBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WOOL).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_GRAY));
    public static final DeferredBlock<TvStandBlock> TV_STAND = BLOCKS.registerBlock("tv_stand", p -> new TvStandBlock(p, TvStandBlock.STAND_SHAPES),
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<TvStandBlock> TV_WALL_MOUNT = BLOCKS.registerBlock("tv_wall_mount", p -> new TvStandBlock(p, TvStandBlock.MOUNT_SHAPES),
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<SpeakerBlock> SPEAKER = BLOCKS.registerBlock("speaker", SpeakerBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WOOD)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** An aquarium: touching blocks make one tank with fish in it (AquariumBlock, client/AquariumRenderer). */
    public static final DeferredBlock<AquariumBlock> AQUARIUM = BLOCKS.registerBlock("aquarium", AquariumBlock::new,
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS).lightLevel(state -> 6));

    /** The ocean aquarium: the same, with sharks, rays, turtles... for giant tanks. */
    public static final DeferredBlock<AquariumBlock> OCEAN_AQUARIUM = BLOCKS.registerBlock("ocean_aquarium",
            properties -> new AquariumBlock(properties, true),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS).lightLevel(state -> 6));

    /** The deep sea aquarium: always dark, its creatures glowing (anglerfish, lanternfish, jellyfish, glow squid). */
    public static final DeferredBlock<AquariumBlock> DEEP_SEA_AQUARIUM = BLOCKS.registerBlock("deep_sea_aquarium",
            properties -> new AquariumBlock(properties, false, true),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS).lightLevel(state -> 2));

    /** The coral reef aquarium: white sand, corals and anemones, reef fish (clownfish, tangs, pufferfish...). */
    public static final DeferredBlock<AquariumBlock> REEF_AQUARIUM = BLOCKS.registerBlock("reef_aquarium",
            properties -> new AquariumBlock(properties, false, false, 1),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS).lightLevel(state -> 7));

    /** The jungle river aquarium: tea-coloured water, driftwood and plants, piranhas, tetras, angelfish, an axolotl. */
    public static final DeferredBlock<AquariumBlock> JUNGLE_AQUARIUM = BLOCKS.registerBlock("jungle_aquarium",
            properties -> new AquariumBlock(properties, false, false, 2),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS).lightLevel(state -> 5));

    /** An aquarium stand: a dark wood cabinet for a tank to sit on. */
    public static final DeferredBlock<AquariumStandBlock> AQUARIUM_STAND = BLOCKS.registerBlock("aquarium_stand", AquariumStandBlock::new,
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.DARK_OAK_PLANKS));
    /** An aquarium lid: a hood with a lamp over a tank; click it to change the tank's light. */
    public static final DeferredBlock<AquariumLidBlock> AQUARIUM_LID = BLOCKS.registerBlock("aquarium_lid", AquariumLidBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 10)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** The aquariums in plain Minecraft style (VanillaAquariumBlock, client/VanillaAquariumRenderer). */
    public static final DeferredBlock<VanillaAquariumBlock> VANILLA_AQUARIUM = BLOCKS.registerBlock("vanilla_aquarium",
            properties -> new VanillaAquariumBlock(properties, false),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS).lightLevel(state -> 6));
    public static final DeferredBlock<VanillaAquariumBlock> VANILLA_OCEAN_AQUARIUM = BLOCKS.registerBlock("vanilla_ocean_aquarium",
            properties -> new VanillaAquariumBlock(properties, true),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS).lightLevel(state -> 6));

    /** A disco ball throwing real light spots around (DiscoBallBlock, client/DiscoBallRenderer). */
    public static final DeferredBlock<DiscoBallBlock> DISCO_BALL = BLOCKS.registerBlock("disco_ball", DiscoBallBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(state -> state.getValue(DiscoBallBlock.MODE) > 0 ? 12 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));

    /** A dance floor tile: touching tiles play one animation together (DanceFloorBlock, client/DanceFloorRenderer). */
    public static final DeferredBlock<DanceFloorBlock> DANCE_FLOOR = BLOCKS.registerBlock("dance_floor", DanceFloorBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.GLASS).lightLevel(state -> 10)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_MAGENTA).isValidSpawn((s, l, p, e) -> false));

    /**
     * Water caustics: the moving light on the bottom of a pool (animated textures, tools/make_water_caustics.py); right-click
     * it with a full block to show that block's texture under the light (WaterCausticsBlock, client/WaterCausticsModel).
     */
    public static final DeferredBlock<WaterCausticsBlock> WATER_CAUSTICS = BLOCKS.registerBlock("water_caustics", WaterCausticsBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.DIAMOND));

    /** Rain glass: rain running down a window, over any block put behind it (RainGlassBlock). */
    public static final DeferredBlock<RainGlassBlock> RAIN_GLASS = BLOCKS.registerBlock("rain_glass", RainGlassBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS).noOcclusion()
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> false)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE));

    /** A lava lamp: glowing wax rising and sinking in a glass (LavaLampBlock, client/LavaLampRenderer). */
    public static final DeferredBlock<LavaLampBlock> LAVA_LAMP = BLOCKS.registerBlock("lava_lamp", LavaLampBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(state -> state.getValue(LavaLampBlock.LIT) ? 12 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_ORANGE));

    /** A plasma ball: filaments of light in a glass globe (PlasmaBallBlock, client/PlasmaBallRenderer). */
    public static final DeferredBlock<PlasmaBallBlock> PLASMA_BALL = BLOCKS.registerBlock("plasma_ball", PlasmaBallBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(state -> state.getValue(LavaLampBlock.LIT) ? 9 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE));

    /** A tesla coil: lightning crackling from its ring (TeslaCoilBlock, client/TeslaCoilRenderer). */
    public static final DeferredBlock<TeslaCoilBlock> TESLA_COIL = BLOCKS.registerBlock("tesla_coil", TeslaCoilBlock::new,
            BlockBehaviour.Properties.of().strength(3.0F, 6.0F).sound(SoundType.COPPER).noOcclusion().requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(TeslaCoilBlock.LIT) ? 10 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_ORANGE));

    /** A galaxy projector: stars and nebulae thrown on the room round it (GalaxyProjectorBlock, client/GalaxyProjectorRenderer). */
    public static final DeferredBlock<GalaxyProjectorBlock> GALAXY_PROJECTOR = BLOCKS.registerBlock("galaxy_projector", GalaxyProjectorBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(state -> state.getValue(GalaxyProjectorBlock.LIT) ? 4 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE));

    /** Working models of the solar system (SolarSystemBlock, client/SolarSystemRenderer): a brass orrery, a hologram planetarium. */
    public static final DeferredBlock<SolarSystemBlock> ORRERY = BLOCKS.registerBlock("orrery", p -> new SolarSystemBlock(p, false),
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 7)
                    .mapColor(net.minecraft.world.level.material.MapColor.GOLD));
    public static final DeferredBlock<SolarSystemBlock> PLANETARIUM = BLOCKS.registerBlock("planetarium", p -> new SolarSystemBlock(p, true),
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 9)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLUE));

    /** An effect block: a full block showing an animated shader effect of your choosing (EffectBlock, client/EffectBlockRenderer). */
    public static final DeferredBlock<EffectBlock> EFFECT_BLOCK = BLOCKS.registerBlock("effect_block", EffectBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F, 6.0F).sound(SoundType.GLASS).lightLevel(state -> 12)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_MAGENTA));

    /** Effect Glass: the effect block, see-through (EffectGlassBlock). */
    public static final DeferredBlock<EffectGlassBlock> EFFECT_GLASS = BLOCKS.registerBlock("effect_glass", EffectGlassBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> 12)
                    .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false).mapColor(net.minecraft.world.level.material.MapColor.NONE));

    /** A weather globe: a glass ball showing the weather and time of day outside (WeatherGlobeBlock). */
    public static final DeferredBlock<WeatherGlobeBlock> WEATHER_GLOBE = BLOCKS.registerBlock("weather_globe", WeatherGlobeBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> 3)
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOD));

    /** A lava lamp pillar: stack them for one tall lamp (LavaPillarBlock). */
    public static final DeferredBlock<LavaPillarBlock> LAVA_PILLAR = BLOCKS.registerBlock("lava_pillar", LavaPillarBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> 11)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_ORANGE));

    /** A light bridge emitter: two facing each other make a walkable bridge of light (LightBridgeEmitterBlock). */
    public static final DeferredBlock<LightBridgeEmitterBlock> LIGHT_BRIDGE_EMITTER = BLOCKS.registerBlock("light_bridge_emitter", LightBridgeEmitterBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.METAL).lightLevel(state -> 7).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));
    /** Linked by colour: crouch on one to beam to the next (TeleportPadBlock). */
    public static final DeferredBlock<TeleportPadBlock> TELEPORT_PAD = BLOCKS.registerBlock("teleport_pad", TeleportPadBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.METAL).lightLevel(state -> 7).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));
    /** A solar collector (SolarCollectorBlock): a sun-following panel making energy. */
    public static final DeferredBlock<SolarCollectorBlock> SOLAR_COLLECTOR = BLOCKS.registerBlock("solar_collector", SolarCollectorBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.METAL).noOcclusion().mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLUE));
    /** A jump pad (JumpPadBlock): throws you up into the air. */
    public static final DeferredBlock<JumpPadBlock> JUMP_PAD = BLOCKS.registerBlock("jump_pad", JumpPadBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> state.getValue(JumpPadBlock.POWERED) ? 0 : 5)
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));
    /** An updraft vent (UpdraftVentBlock): a column of air you float up. */
    public static final DeferredBlock<UpdraftVentBlock> UPDRAFT_VENT = BLOCKS.registerBlock("updraft_vent", UpdraftVentBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.METAL).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));
    /** Turns a light bridge round a corner (LightBridgeBenderBlock). */
    public static final DeferredBlock<LightBridgeBenderBlock> LIGHT_BRIDGE_BENDER = BLOCKS.registerBlock("light_bridge_bender", LightBridgeBenderBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.METAL).lightLevel(state -> 6).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));
    /** The bridge's blocks, put down and taken away by the emitters (LightBridgeBlock). */
    public static final DeferredBlock<LightBridgeBlock> LIGHT_BRIDGE = BLOCKS.registerBlock("light_bridge", LightBridgeBlock::new,
            BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noLootTable().noOcclusion().lightLevel(state -> 8)
                    .isValidSpawn((s, l, p, e) -> false).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                    .mapColor(net.minecraft.world.level.material.MapColor.NONE));

    /** A party laser projector (LaserProjectorBlock, client/LaserProjectorRenderer). */
    public static final DeferredBlock<LaserProjectorBlock> LASER_PROJECTOR = BLOCKS.registerBlock("laser_projector", LaserProjectorBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 5)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** An arcade cabinet, two blocks tall: Snake and Breakout, its best scores kept (ArcadeBlock). */
    public static final DeferredBlock<ArcadeBlock> ARCADE = BLOCKS.registerBlock("arcade", ArcadeBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.WOOD).noOcclusion().lightLevel(state -> 7)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE));

    /** A big screen for the arcade: a wall of them is one screen, showing the nearest game being played (BigScreenBlock). */
    public static final DeferredBlock<BigScreenBlock> BIG_SCREEN = BLOCKS.registerBlock("big_screen", BigScreenBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 10)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** A television: plays YouTube links, video links and video files; a wall of them is one big television (TelevisionBlock). */
    public static final DeferredBlock<TelevisionBlock> TELEVISION = BLOCKS.registerBlock("television", TelevisionBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 4)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** A gaming monitor: a television in a monitor's frame, with colour-shifting light along its bottom edge (TelevisionBlock). */
    public static final DeferredBlock<MonitorBlock> GAMING_MONITOR = BLOCKS.registerBlock("gaming_monitor", MonitorBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 5)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    /** A gaming PC tower, lit inside (GamingGearBlock). */
    public static final DeferredBlock<GamingGearBlock> GAMING_PC = BLOCKS.registerBlock("gaming_pc", p -> new GamingGearBlock(p, false),
            BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 7)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    /** A gaming keyboard and mouse (GamingGearBlock). */
    public static final DeferredBlock<GamingGearBlock> GAMING_KEYBOARD = BLOCKS.registerBlock("gaming_keyboard", p -> new GamingGearBlock(p, true),
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 3)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** A gaming chair (GamingChairBlock). */
    public static final DeferredBlock<GamingChairBlock> GAMING_CHAIR = BLOCKS.registerBlock("gaming_chair", GamingChairBlock::new,
            BlockBehaviour.Properties.of().strength(1.2F).sound(SoundType.WOOL).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** A turntable (TurntableBlock): plays burned records. */
    public static final DeferredBlock<TurntableBlock> TURNTABLE = BLOCKS.registerBlock("turntable", TurntableBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.WOOD).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BROWN));
    /** A record lathe (RecordLatheBlock): cuts blank records. */
    public static final DeferredBlock<RecordLatheBlock> RECORD_LATHE = BLOCKS.registerBlock("record_lathe", RecordLatheBlock::new,
            BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));
    /** A record crate (RecordCrateBlock). */
    public static final DeferredBlock<RecordCrateBlock> RECORD_CRATE = BLOCKS.registerBlock("record_crate", RecordCrateBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WOOD).noOcclusion().ignitedByLava()
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOD));

    public static final DeferredBlock<BeatLampBlock> BEAT_LAMP = BLOCKS.registerBlock("beat_lamp", BeatLampBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> 7));

    /** A claw machine, two blocks tall: win plushies (ClawMachineBlock). */
    public static final DeferredBlock<ClawMachineBlock> CLAW_MACHINE = BLOCKS.registerBlock("claw_machine", ClawMachineBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 9)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY).mapColor(net.minecraft.world.level.material.MapColor.COLOR_PINK));
    /** A high-score trophy (TrophyBlock). */
    public static final DeferredBlock<TrophyBlock> TROPHY = BLOCKS.registerBlock("trophy", TrophyBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.METAL).noOcclusion().mapColor(net.minecraft.world.level.material.MapColor.GOLD));
    /** Neon tubes (NeonTubeBlock). */
    public static final DeferredBlock<NeonTubeBlock> NEON_TUBE = BLOCKS.registerBlock("neon_tube", NeonTubeBlock::new,
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.GLASS).noOcclusion().noCollission().lightLevel(state -> 9)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PINK));
    /** A waterfall down a wall (WaterfallBlock). */
    public static final DeferredBlock<WaterfallBlock> WATERFALL = BLOCKS.registerBlock("waterfall", WaterfallBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.STONE).noOcclusion().mapColor(net.minecraft.world.level.material.MapColor.STONE));
    /** A stage (StageBlock) and a spotlight (SpotlightBlock). */
    public static final DeferredBlock<StageBlock> STAGE = BLOCKS.registerBlock("stage", StageBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.WOOD).mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    public static final DeferredBlock<SpotlightBlock> SPOTLIGHT = BLOCKS.registerBlock("spotlight", SpotlightBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 7)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    /** A floor sensor (ElevatorSensorBlock): a redstone signal for an elevator's floor. */
    public static final DeferredBlock<ElevatorSensorBlock> ELEVATOR_SENSOR = BLOCKS.registerBlock("elevator_sensor", ElevatorSensorBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.METAL).noOcclusion()
                    .lightLevel(state -> state.getValue(ElevatorSensorBlock.POWERED) ? 7 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED));
    /** A phase block (PhaseBlock): a wall a redstone signal burns away. */
    public static final DeferredBlock<PhaseBlock> PHASE_BLOCK = BLOCKS.registerBlock("phase_block", PhaseBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 3)
                    .isViewBlocking((s, l, p) -> false).isSuffocating((s, l, p) -> !s.getValue(PhaseBlock.OPEN))
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_CYAN));
    /** An echo field (EchoFieldBlock). */
    public static final DeferredBlock<EchoFieldBlock> ECHO_FIELD = BLOCKS.registerBlock("echo_field", EchoFieldBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.AMETHYST).noOcclusion().lightLevel(state -> 6)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_MAGENTA));
    /** A beam light (BeamLightBlock): a small white lamp pointed where you like. */
    public static final DeferredBlock<BeamLightBlock> BEAM_LIGHT = BLOCKS.registerBlock("beam_light", BeamLightBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 5)
                    .mapColor(net.minecraft.world.level.material.MapColor.SNOW));
    /** A pet terrarium (TerrariumBlock). */
    public static final DeferredBlock<TerrariumBlock> TERRARIUM = BLOCKS.registerBlock("terrarium", TerrariumBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> 6)
                    .mapColor(net.minecraft.world.level.material.MapColor.SAND));

    /** The plushies (PlushieBlock): won from a claw machine. */
    public static final String[] PLUSHIE_NAMES = {"cat", "ember", "frost", "moss", "bloom", "frog", "axolotl", "clownfish", "blue_tang", "goldfish", "angelfish", "shark", "octopus", "crab", "ocean_sunfish", "gecko", "koi"};
    public static final java.util.List<DeferredBlock<PlushieBlock>> PLUSHIES = new java.util.ArrayList<>();

    static {
        for (String name : PLUSHIE_NAMES) {
            PLUSHIES.add(BLOCKS.registerBlock("plushie_" + name, PlushieBlock::new,
                    BlockBehaviour.Properties.of().strength(0.4F).sound(SoundType.WOOL).noOcclusion()
                            .mapColor(net.minecraft.world.level.material.MapColor.WOOL)));
        }
    }

    /** A kaleidoscope: coloured glass turning in windows on every side of a brass frame (KaleidoscopeBlock). */
    public static final DeferredBlock<KaleidoscopeBlock> KALEIDOSCOPE = BLOCKS.registerBlock("kaleidoscope", KaleidoscopeBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.COPPER).lightLevel(state -> 10)
                    .mapColor(net.minecraft.world.level.material.MapColor.GOLD));

    /** A portal mirror: look through it into the world past the other one of its colour, walk through it to get there (PortalMirrorBlock). */
    public static final DeferredBlock<PortalMirrorBlock> PORTAL_MIRROR = BLOCKS.registerBlock("portal_mirror", PortalMirrorBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.AMETHYST).lightLevel(state -> 8)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE));

    /** A magma basin: churning lava in a stone basin, basins side by side make one pool (MagmaBasinBlock). */
    public static final DeferredBlock<MagmaBasinBlock> MAGMA_BASIN = BLOCKS.registerBlock("magma_basin", MagmaBasinBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.POLISHED_DEEPSLATE).noOcclusion().requiresCorrectToolForDrops()
                    .lightLevel(state -> 13)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_ORANGE));

    /** A black hole ornament: the world bent round it, in a swirl of glowing dust (BlackHoleBlock). */
    public static final DeferredBlock<BlackHoleBlock> BLACK_HOLE = BLOCKS.registerBlock("black_hole", p -> new BlackHoleBlock(p, false),
            BlockBehaviour.Properties.of().strength(3.0F, 9.0F).sound(SoundType.AMETHYST).noOcclusion().lightLevel(state -> 6)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    /** The big black hole: three blocks across, with a hot accretion disk (BlackHoleBlock). */
    public static final DeferredBlock<BlackHoleBlock> BIG_BLACK_HOLE = BLOCKS.registerBlock("big_black_hole", p -> new BlackHoleBlock(p, true),
            BlockBehaviour.Properties.of().strength(3.0F, 9.0F).sound(SoundType.AMETHYST).noOcclusion().lightLevel(state -> 11)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** The singularity: a black hole in a containment frame that stores items (SingularityBlock). */
    public static final DeferredBlock<SingularityBlock> SINGULARITY = BLOCKS.registerBlock("singularity", SingularityBlock::new,
            BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.NETHERITE_BLOCK).noOcclusion().lightLevel(state -> 7)
                    .requiresCorrectToolForDrops().mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** A containment frame: built round a singularity, a chamber the black hole grows to fill (ContainmentFrameBlock). */
    public static final DeferredBlock<ContainmentFrameBlock> CONTAINMENT_FRAME = BLOCKS.registerBlock("containment_frame", ContainmentFrameBlock::new,
            BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(state -> state.getValue(ContainmentFrameBlock.FORMED) ? 9 : 2)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** The whirlpool singularity: a vortex in a frame that stores fluids (WhirlpoolBlock). */
    public static final DeferredBlock<WhirlpoolBlock> WHIRLPOOL = BLOCKS.registerBlock("whirlpool", WhirlpoolBlock::new,
            BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.NETHERITE_BLOCK).noOcclusion().lightLevel(state -> 6)
                    .requiresCorrectToolForDrops().mapColor(net.minecraft.world.level.material.MapColor.WATER));

    /** A tank frame: built round a whirlpool with glass sides, a containment tank it fills (TankFrameBlock). */
    public static final DeferredBlock<TankFrameBlock> TANK_FRAME = BLOCKS.registerBlock("tank_frame", TankFrameBlock::new,
            BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(state -> state.getValue(TankFrameBlock.FORMED) ? 9 : 2)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_CYAN));

    /** The power core: energy storage you can watch fill (PowerCoreBlock). */
    public static final DeferredBlock<PowerCoreBlock> POWER_CORE = BLOCKS.registerBlock("power_core", PowerCoreBlock::new,
            BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.NETHERITE_BLOCK).noOcclusion().lightLevel(state -> 12)
                    .requiresCorrectToolForDrops().mapColor(net.minecraft.world.level.material.MapColor.GOLD));

    /** A core frame: built round a power core, a core chamber (CoreFrameBlock). */
    /** A screen showing a power core, anywhere (CoreMonitorBlock, client/CoreMonitorRenderer). */
    public static final DeferredBlock<CoreMonitorBlock> CORE_MONITOR = BLOCKS.registerBlock("core_monitor", CoreMonitorBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 5)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    public static final DeferredBlock<CoreFrameBlock> CORE_FRAME = BLOCKS.registerBlock("core_frame", CoreFrameBlock::new,
            BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion()
                    .lightLevel(state -> state.getValue(CoreFrameBlock.FORMED) ? 9 : 2)
                    .mapColor(net.minecraft.world.level.material.MapColor.GOLD));

    /** The new machines' frames: the particle accelerator's ring, the weather machine's masts, the star forge's chamber (MachineFrameBlock). */
    public static final DeferredBlock<MachineFrameBlock> ACCELERATOR_FRAME = BLOCKS.registerBlock("accelerator_frame",
            p -> new MachineFrameBlock(MachineFrameBlock.Kind.ACCELERATOR, p), machineProps(net.minecraft.world.level.material.MapColor.COLOR_CYAN));
    public static final DeferredBlock<MachineFrameBlock> WEATHER_MAST = BLOCKS.registerBlock("weather_mast",
            p -> new MachineFrameBlock(MachineFrameBlock.Kind.WEATHER, p), machineProps(net.minecraft.world.level.material.MapColor.QUARTZ));
    public static final DeferredBlock<MachineFrameBlock> FORGE_FRAME = BLOCKS.registerBlock("forge_frame",
            p -> new MachineFrameBlock(MachineFrameBlock.Kind.FORGE, p), machineProps(net.minecraft.world.level.material.MapColor.NETHER));
    /** The new machines (MachineBlock): the particle accelerator, the weather machine, the star forge. */
    public static final DeferredBlock<MachineBlock> PARTICLE_ACCELERATOR = BLOCKS.registerBlock("particle_accelerator",
            p -> new MachineBlock(MachineFrameBlock.Kind.ACCELERATOR, p), machineProps(net.minecraft.world.level.material.MapColor.COLOR_CYAN).lightLevel(s -> 10));
    public static final DeferredBlock<MachineBlock> WEATHER_MACHINE = BLOCKS.registerBlock("weather_machine",
            p -> new MachineBlock(MachineFrameBlock.Kind.WEATHER, p), machineProps(net.minecraft.world.level.material.MapColor.QUARTZ).lightLevel(s -> 10));
    public static final DeferredBlock<MachineBlock> STAR_FORGE = BLOCKS.registerBlock("star_forge",
            p -> new MachineBlock(MachineFrameBlock.Kind.FORGE, p), machineProps(net.minecraft.world.level.material.MapColor.NETHER).lightLevel(s -> 12));

    private static BlockBehaviour.Properties machineProps(net.minecraft.world.level.material.MapColor colour) {
        return BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion()
                .mapColor(colour);
    }

    /** Tank glass: clear glass without a border - a containment tank's sides of it read as one pane. */
    public static final DeferredBlock<TankGlassBlock> TANK_GLASS = BLOCKS.registerBlock("tank_glass",
            TankGlassBlock::new, BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));

    /** The special containment frames: a frame that does something more (SpecialFrameBlock). */
    public static final DeferredBlock<SpecialFrameBlock> PORT_FRAME = specialFrame("port_frame", SpecialFrameBlock.Kind.PORT);
    public static final DeferredBlock<SpecialFrameBlock> DISPLAY_FRAME = specialFrame("display_frame", SpecialFrameBlock.Kind.DISPLAY);
    public static final DeferredBlock<SpecialFrameBlock> MONITOR_FRAME = specialFrame("monitor_frame", SpecialFrameBlock.Kind.MONITOR);
    public static final DeferredBlock<SpecialFrameBlock> CRAFTING_FRAME = specialFrame("crafting_frame", SpecialFrameBlock.Kind.CRAFTING);
    public static final DeferredBlock<SpecialFrameBlock> REDSTONE_FRAME = specialFrame("redstone_frame", SpecialFrameBlock.Kind.REDSTONE);

    private static DeferredBlock<SpecialFrameBlock> specialFrame(String name, SpecialFrameBlock.Kind kind) {
        return BLOCKS.registerBlock(name, p -> new SpecialFrameBlock(p, kind),
                BlockBehaviour.Properties.of().strength(5.0F, 1200.0F).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().noOcclusion()
                        .lightLevel(state -> state.getValue(ContainmentFrameBlock.FORMED) ? 9 : 2)
                        .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    }

    /** The big lava lamp: two blocks tall (BigLavaLampBlock). */
    public static final DeferredBlock<BigLavaLampBlock> BIG_LAVA_LAMP = BLOCKS.registerBlock("big_lava_lamp", BigLavaLampBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(state -> state.getValue(LavaLampBlock.LIT) ? 14 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_ORANGE));

    /** The fire tornado: a whirl of flame in a tall glass case (FireTornadoBlock, client/WallFireRenderer). */
    public static final DeferredBlock<FireTornadoBlock> FIRE_TORNADO = BLOCKS.registerBlock("fire_tornado", FireTornadoBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(state -> state.getValue(LavaLampBlock.LIT) ? 15 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** By the pool: a diving board (DivingBoardBlock), a beach umbrella, a deck chair. */
    public static final DeferredBlock<DivingBoardBlock> DIVING_BOARD = BLOCKS.registerBlock("diving_board", DivingBoardBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.WOOD).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                    .mapColor(net.minecraft.world.level.material.MapColor.QUARTZ));
    public static final DeferredBlock<BeachUmbrellaBlock> BEACH_UMBRELLA = BLOCKS.registerBlock("beach_umbrella", BeachUmbrellaBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.WOOL).noOcclusion().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOL));
    public static final DeferredBlock<DeckChairBlock> DECK_CHAIR = BLOCKS.registerBlock("deck_chair", DeckChairBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.WOOD).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOD));

    /** A water slide piece (WaterSlideBlock) and a pool light (PoolLightBlock). */
    public static final DeferredBlock<WaterSlideBlock> WATER_SLIDE = BLOCKS.registerBlock("water_slide", WaterSlideBlock::new,
            BlockBehaviour.Properties.of().strength(1.2F).sound(SoundType.STONE).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.SNOW));
    public static final DeferredBlock<PoolLightBlock> POOL_LIGHT = BLOCKS.registerBlock("pool_light", PoolLightBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 15)
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));

    /** A music visualizer screen (VisualizerBlock, client/VisualizerRenderer). */
    public static final DeferredBlock<VisualizerBlock> MUSIC_VISUALIZER = BLOCKS.registerBlock("music_visualizer", VisualizerBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 7)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));

    /** A hologram projector (HologramProjectorBlock, client/HologramRenderer). */
    public static final DeferredBlock<HologramProjectorBlock> HOLOGRAM_PROJECTOR = BLOCKS.registerBlock("hologram_projector", HologramProjectorBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 6)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_GRAY));

    /** A jellyfish tank, 2 tall (JellyfishTankBlock, client/JellyTankRenderer). */
    public static final DeferredBlock<JellyfishTankBlock> JELLYFISH_TANK = BLOCKS.registerBlock("jellyfish_tank", JellyfishTankBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(state -> state.getValue(LavaLampBlock.LIT) ? 11 : 3)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLUE));

    /** The small fish tanks (SmallTankBlock, client/SmallTankRenderer): a fishbowl, a tall cylinder tank, a slim wall tank. */
    public static final DeferredBlock<SmallTankBlock> FISHBOWL = BLOCKS.registerBlock("fishbowl", p -> new SmallTankBlock(p, SmallTankBlock.BOWL),
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE));
    public static final DeferredBlock<SmallTankBlock> TALL_TANK = BLOCKS.registerBlock("tall_tank", p -> new SmallTankBlock(p, SmallTankBlock.TALL),
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> 6)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE));
    public static final DeferredBlock<SmallTankBlock> SLIM_TANK = BLOCKS.registerBlock("slim_tank", p -> new SmallTankBlock(p, SmallTankBlock.SLIM),
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> 6)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE));

    /** A koi pond (KoiPondBlock, client/KoiPondRenderer). */
    public static final DeferredBlock<KoiPondBlock> KOI_POND = BLOCKS.registerBlock("koi_pond", KoiPondBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.STONE).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.WATER));
    /** The koi pond in plain Minecraft style: the game's own water, lily pads, frogs, tropical fish, a turtle. */
    public static final DeferredBlock<KoiPondBlock> VANILLA_KOI_POND = BLOCKS.registerBlock("vanilla_koi_pond", KoiPondBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.STONE).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.WATER));

    /** A bamboo water spout (a shishi-odoshi) for beside a pond: it fills, tips, pours and clacks (BambooSpoutBlock). */
    public static final DeferredBlock<BambooSpoutBlock> BAMBOO_SPOUT = BLOCKS.registerBlock("bamboo_spout", BambooSpoutBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F, 3.0F).sound(SoundType.BAMBOO_WOOD).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.PLANT));
    /** A music box: its lid opens, a dancer turns, it plays a tune; fish and fireflies near it move in time (MusicBoxBlock). */
    public static final DeferredBlock<MusicBoxBlock> MUSIC_BOX = BLOCKS.registerBlock("music_box", MusicBoxBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F, 3.0F).sound(SoundType.CHERRY_WOOD).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PINK));
    /** A flat stepping stone, for across a koi pond (frogs sit on it). */
    public static final DeferredBlock<SteppingStoneBlock> POND_STEPPING_STONE = BLOCKS.registerBlock("pond_stepping_stone", SteppingStoneBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F, 6.0F).sound(SoundType.STONE).noOcclusion().requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.STONE));
    /** A little arched wooden bridge, for over a koi pond. */
    public static final DeferredBlock<PondBridgeBlock> POND_BRIDGE = BLOCKS.registerBlock("pond_bridge", PondBridgeBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 3.0F).sound(SoundType.WOOD).noOcclusion()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED));

    /** A classic brick hearth, 2 wide and 2 tall (BrickHearthBlock, client/WallFireRenderer). */
    public static final DeferredBlock<BrickHearthBlock> BRICK_HEARTH = BLOCKS.registerBlock("brick_hearth", BrickHearthBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.STONE).noOcclusion().requiresCorrectToolForDrops()
                    .lightLevel(state -> state.getValue(BrickHearthBlock.LIT) ? 15 : 0)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BROWN));

    /** A neon sign: your own glowing text on a clear panel (NeonSignBlock, client/NeonSignRenderer). */
    public static final DeferredBlock<NeonSignBlock> NEON_SIGN = BLOCKS.registerBlock("neon_sign", NeonSignBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS).noOcclusion().noCollission().lightLevel(state -> 8)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PINK));

    /** An infinity mirror: a tunnel of LED rings going on forever (InfinityMirrorBlock, client/InfinityMirrorRenderer). */
    public static final DeferredBlock<InfinityMirrorBlock> INFINITY_MIRROR = BLOCKS.registerBlock("infinity_mirror",
            InfinityMirrorBlock::new, BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLUE).lightLevel(state -> 11)
                    .isValidSpawn((s, l, p, e) -> false));

    /** An infinity cube: a glowing grid of LED edges going on forever in every direction (client/InfinityCubeRenderer). */
    public static final DeferredBlock<InfinityCubeBlock> INFINITY_CUBE = BLOCKS.registerBlock("infinity_cube",
            InfinityCubeBlock::new, BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.GLASS)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE).lightLevel(state -> 12)
                    .isValidSpawn((s, l, p, e) -> false));

    // ---- the garden, keepsakes ----

    /** Zen sand: rake patterns into it (ZenSandBlock, ZenRakeItem). */
    public static final DeferredBlock<ZenSandBlock> ZEN_SAND = BLOCKS.registerBlock("zen_sand", ZenSandBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.SAND).mapColor(net.minecraft.world.level.material.MapColor.SAND));
    /** Garden stones for zen sand (ZenStoneBlock). */
    public static final DeferredBlock<ZenStoneBlock> ZEN_STONE = BLOCKS.registerBlock("zen_stone", ZenStoneBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.STONE));
    /** A bonsai pot and the little tree growing in it (BonsaiBlock, client/BonsaiRenderer). */
    public static final DeferredBlock<BonsaiBlock> BONSAI = BLOCKS.registerBlock("bonsai", BonsaiBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.DECORATED_POT).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.TERRACOTTA_BROWN));
    /** A hot spring (HotSpringBlock, client/HotSpringRenderer). */
    public static final DeferredBlock<HotSpringBlock> HOT_SPRING = BLOCKS.registerBlock("hot_spring", HotSpringBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.TUFF).noOcclusion().lightLevel(state -> 6)
                    .mapColor(net.minecraft.world.level.material.MapColor.WATER).isValidSpawn((s, l, p, e) -> false));
    /** A camera tripod with a self-timer (TripodBlock, client/TripodRenderer). */
    /** A photo booth (PhotoBoothBlock): four shots of you, printed as a strip. */
    public static final DeferredBlock<PhotoBoothBlock> PHOTO_BOOTH = BLOCKS.registerBlock("photo_booth", PhotoBoothBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F, 4.0F).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 4)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_RED));
    /** A stone garden lantern, a candle inside (GardenLanternBlock, client/GardenLanternRenderer). */
    public static final DeferredBlock<GardenLanternBlock> GARDEN_LANTERN = BLOCKS.registerBlock("garden_lantern", GardenLanternBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.STONE).noOcclusion().requiresCorrectToolForDrops()
                    .lightLevel(s -> s.getValue(GardenLanternBlock.LIT) ? 14 : 0).mapColor(net.minecraft.world.level.material.MapColor.STONE));
    public static final DeferredBlock<SkyBottleBlock> SKY_BOTTLE = BLOCKS.registerBlock("sky_bottle", SkyBottleBlock::new,
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 12)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE));
    public static final DeferredBlock<TripodBlock> TRIPOD = BLOCKS.registerBlock("tripod", TripodBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_GRAY));
    /** A framed photo (PhotoFrameBlock; placed from a PhotoItem, gives the photo back when broken). */
    public static final DeferredBlock<PhotoFrameBlock> PHOTO_FRAME = BLOCKS.registerBlock("photo_frame", PhotoFrameBlock::new,
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.WOOD).noOcclusion().noCollission().noLootTable()
                    .pushReaction(PushReaction.DESTROY));

    // ---- the cat companion's things ----
    public static final DeferredBlock<CatBedBlock> CAT_BED = BLOCKS.registerBlock("cat_bed", CatBedBlock::new,
            BlockBehaviour.Properties.of().strength(0.4F).sound(SoundType.WOOL).noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOL));
    public static final DeferredBlock<ScratchingPostBlock> SCRATCHING_POST = BLOCKS.registerBlock("scratching_post", ScratchingPostBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.WOOL).noOcclusion().ignitedByLava()
                    .mapColor(net.minecraft.world.level.material.MapColor.SAND));
    public static final DeferredBlock<CatTreeBlock> CAT_TREE = BLOCKS.registerBlock("cat_tree", CatTreeBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.WOOL).noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.SAND));
    public static final DeferredBlock<CatBowlBlock> CAT_BOWL = BLOCKS.registerBlock("cat_bowl", CatBowlBlock::new,
            BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.DECORATED_POT).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.QUARTZ));
    public static final DeferredBlock<CardboardBoxBlock> CARDBOARD_BOX = BLOCKS.registerBlock("cardboard_box", CardboardBoxBlock::new,
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.SCAFFOLDING).noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOD));
    public static final DeferredBlock<CatFlapBlock> CAT_FLAP = BLOCKS.registerBlock("cat_flap", CatFlapBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.WOOD).ignitedByLava().isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false).mapColor(net.minecraft.world.level.material.MapColor.WOOD));

    /** A crystal geode lamp (GeodeLampBlock, client/GeodeLampRenderer). */
    public static final DeferredBlock<GeodeLampBlock> GEODE_LAMP = BLOCKS.registerBlock("geode_lamp", GeodeLampBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.AMETHYST).noOcclusion().lightLevel(state -> 12)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE));

    /** The infusion altar: paint shaders onto an item (InfusionAltarBlock, client/ShaderPaintScreen). */
    public static final DeferredBlock<InfusionAltarBlock> INFUSION_ALTAR = BLOCKS.registerBlock("infusion_altar", InfusionAltarBlock::new,
            BlockBehaviour.Properties.of().strength(3.0F, 6.0F).sound(SoundType.DEEPSLATE_TILES).noOcclusion().lightLevel(state -> 5)
                    .requiresCorrectToolForDrops().mapColor(net.minecraft.world.level.material.MapColor.DEEPSLATE));

    /** A sky lantern: a sky in a lantern, lighting the room in its colours (SkyLanternBlock, client/SkyLanternRenderer). */
    /** The Sky Studio: design your own skies (StudioSkies). */
    public static final DeferredBlock<SkyStudioBlock> SKY_STUDIO = BLOCKS.registerBlock("sky_studio", SkyStudioBlock::new,
            net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().strength(2.0F).sound(net.minecraft.world.level.block.SoundType.AMETHYST)
                    .lightLevel(s -> 7).noOcclusion());

    public static final DeferredBlock<SkyHolderBlock> SKY_RIFT = BLOCKS.registerBlock("sky_rift", SkyHolderBlock::rift,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.AMETHYST).noOcclusion().noCollission().lightLevel(state -> 10)
                    .pushReaction(PushReaction.DESTROY).mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE));
    public static final DeferredBlock<SkyHolderBlock> SKY_BEACON = BLOCKS.registerBlock("sky_beacon", SkyHolderBlock::beacon,
            BlockBehaviour.Properties.of().strength(3.0F).sound(SoundType.GLASS).noOcclusion().lightLevel(state -> 15)
                    .mapColor(net.minecraft.world.level.material.MapColor.DIAMOND));
    public static final DeferredBlock<FountainBlock> SKY_FOUNTAIN = BLOCKS.registerBlock("sky_fountain", FountainBlock::sky,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.CALCITE).noOcclusion().lightLevel(state -> 7).requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE));
    public static final DeferredBlock<FountainBlock> WATER_FOUNTAIN = BLOCKS.registerBlock("water_fountain", FountainBlock::water,
            BlockBehaviour.Properties.of().strength(2.0F, 6.0F).sound(SoundType.STONE).noOcclusion().requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.STONE));
    public static final DeferredBlock<PlanetGlobeBlock> PLANET_GLOBE = BLOCKS.registerBlock("planet_globe", PlanetGlobeBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.COPPER).noOcclusion().lightLevel(state -> 4)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_ORANGE));
    public static final DeferredBlock<AuroraCurtainBlock> AURORA_CURTAIN = BLOCKS.registerBlock("aurora_curtain", AuroraCurtainBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.CHAIN).noOcclusion().noCollission().lightLevel(state -> 9)
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_GREEN));
    public static final DeferredBlock<SkyLanternBlock> SKY_LANTERN = BLOCKS.registerBlock("sky_lantern", SkyLanternBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.BAMBOO_WOOD).noOcclusion().lightLevel(state -> 15)
                    .pushReaction(PushReaction.DESTROY).mapColor(net.minecraft.world.level.material.MapColor.SAND)); // (paper and bamboo now)

    public static final DeferredBlock<CatWindowPerchBlock> CAT_WINDOW_PERCH = BLOCKS.registerBlock("cat_window_perch", CatWindowPerchBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.WOOL).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOL));
    public static final DeferredBlock<FerrofluidBlock> FERROFLUID = BLOCKS.registerBlock("ferrofluid", FerrofluidBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    public static final DeferredBlock<SkyClockBlock> SKY_CLOCK = BLOCKS.registerBlock("sky_clock", SkyClockBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.DESTROY).lightLevel(state -> 6)
                    .mapColor(net.minecraft.world.level.material.MapColor.GOLD));
    public static final DeferredBlock<PrismBlock> PRISM = BLOCKS.registerBlock("prism", PrismBlock::new,
            BlockBehaviour.Properties.of().strength(0.6F).sound(SoundType.GLASS).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.NONE));

    /** A bottomless pit: a solid block whose top looks like a hole going down for ever (client/BottomlessPitRenderer). */
    public static final DeferredBlock<BottomlessPitBlock> BOTTOMLESS_PIT = BLOCKS.registerBlock("bottomless_pit", BottomlessPitBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F, 6.0F).sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    /** A room window: a whole room behind its glass, that isn't there (client/RoomWindowRenderer). */
    public static final DeferredBlock<RoomWindowBlock> ROOM_WINDOW = BLOCKS.registerBlock("room_window", RoomWindowBlock::new,
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.GLASS).mapColor(net.minecraft.world.level.material.MapColor.SNOW));
    /** A moon jar: catch the moon in it (MoonJarBlock). */
    public static final DeferredBlock<MoonJarBlock> MOON_JAR = BLOCKS.registerBlock("moon_jar", MoonJarBlock::new,
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.GLASS).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> state.getValue(MoonJarBlock.MOON) ? 13 : 0).mapColor(net.minecraft.world.level.material.MapColor.NONE));
    /** A sun jar: catch the sun in it (SunJarBlock). */
    public static final DeferredBlock<SunJarBlock> SUN_JAR = BLOCKS.registerBlock("sun_jar", SunJarBlock::new,
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.GLASS).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> state.getValue(SunJarBlock.SUN) ? (state.getValue(SunJarBlock.ECLIPSE) ? 7 : 15) : 0).mapColor(net.minecraft.world.level.material.MapColor.NONE));
    /** A dark fountain: cut open with the rift knife (DarkFountainBlock). */
    public static final DeferredBlock<DarkFountainBlock> DARK_FOUNTAIN = BLOCKS.registerBlock("dark_fountain", DarkFountainBlock::new,
            BlockBehaviour.Properties.of().strength(-1.0F, 3600000.0F).noCollission().noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK)
                    .replaceable().mapColor(net.minecraft.world.level.material.MapColor.COLOR_BLACK));
    /** A spin pad: an OIIA cat spins on it, making Forge Energy (SpinPadBlockEntity). */
    public static final DeferredBlock<SpinPadBlock> SPIN_PAD = BLOCKS.registerBlock("spin_pad", SpinPadBlock::new,
            BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));

    /** The time crystal: fed energy, hurries time on round it (TimeCrystalBlock). */
    public static final DeferredBlock<TimeCrystalBlock> TIME_CRYSTAL = BLOCKS.registerBlock("time_crystal", TimeCrystalBlock::new,
            BlockBehaviour.Properties.of().strength(4.0F, 1200.0F).sound(SoundType.AMETHYST).noOcclusion().lightLevel(state -> 11)
                    .requiresCorrectToolForDrops().mapColor(net.minecraft.world.level.material.MapColor.COLOR_PURPLE));

    /** An elevator: its base, at the bottom of its shaft, and a call panel on each floor (ElevatorBaseBlock, ElevatorPanelBlock). */
    public static final DeferredBlock<ElevatorBaseBlock> ELEVATOR_BASE = BLOCKS.registerBlock("elevator_base", ElevatorBaseBlock::new,
            BlockBehaviour.Properties.of().strength(3.5F, 6.0F).sound(SoundType.METAL).lightLevel(state -> 7).requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));
    public static final DeferredBlock<ElevatorPanelBlock> ELEVATOR_PANEL = BLOCKS.registerBlock("elevator_panel", ElevatorPanelBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.METAL).noCollission().noOcclusion().lightLevel(state -> 5)
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));

    /** An hourglass timer (HourglassBlock). */
    public static final DeferredBlock<HourglassBlock> HOURGLASS = BLOCKS.registerBlock("hourglass", HourglassBlock::new,
            BlockBehaviour.Properties.of().strength(1.0F).sound(SoundType.WOOD).noOcclusion().lightLevel(state -> 5)
                    .mapColor(net.minecraft.world.level.material.MapColor.WOOD));
    /** Chalk on the ground (MagicChalkItem): a mark, and a rune - the middle of a magic circle (ChalkMarkBlock, ChalkRuneBlock). */
    public static final DeferredBlock<ChalkMarkBlock> CHALK_MARK = BLOCKS.registerBlock("chalk_mark", ChalkMarkBlock::new,
            BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.CALCITE).noOcclusion().replaceable()
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY).mapColor(net.minecraft.world.level.material.MapColor.SNOW));
    public static final DeferredBlock<ChalkRuneBlock> CHALK_RUNE = BLOCKS.registerBlock("chalk_rune", ChalkRuneBlock::new,
            BlockBehaviour.Properties.of().noCollission().instabreak().sound(SoundType.CALCITE).noOcclusion()
                    .lightLevel(state -> state.getValue(ChalkRuneBlock.ACTIVE) ? 10 : 0)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY).mapColor(net.minecraft.world.level.material.MapColor.SNOW));

    // ---- the filter blocks (from The Valley Mod by D0nkey100, used with permission) ----
    public static final DeferredBlock<FilterBlock> INVERTED_FILTER = BLOCKS.registerBlock("inverted_filter", p -> new FilterBlock(1, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> POSTERIZE_FILTER = BLOCKS.registerBlock("posterize_filter", p -> new FilterBlock(2, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> GRAYSCALE_FILTER = BLOCKS.registerBlock("grayscale_filter", p -> new FilterBlock(3, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> CHROMATIC_ABERRATION_FILTER = BLOCKS.registerBlock("chromatic_aberration_filter", p -> new FilterBlock(4, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> BLUEPRINT_FILTER = BLOCKS.registerBlock("blueprint_filter", p -> new FilterBlock(5, true, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> GAME_BOY_FILTER = BLOCKS.registerBlock("game_boy_filter", p -> new FilterBlock(6, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> PIXEL_FILTER = BLOCKS.registerBlock("pixel_filter", p -> new FilterBlock(7, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> CROSS_STITCH_FILTER = BLOCKS.registerBlock("cross_stitch_filter", p -> new FilterBlock(8, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> RED_FILTER = BLOCKS.registerBlock("red_filter", p -> new FilterBlock(9, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> SCREEN_FILTER = BLOCKS.registerBlock("screen_filter", p -> new FilterBlock(14, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> TINT_FILTER = BLOCKS.registerBlock("tint_filter", p -> new FilterBlock(20, true, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    // ---- lens glass: glass that bends what's behind it (the filters' way: shaders/core/filter_glass, 30 .. 32) ----
    public static final DeferredBlock<FilterBlock> FROSTED_GLASS = BLOCKS.registerBlock("frosted_glass", p -> new FilterBlock(30, true, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> MAGNIFYING_GLASS = BLOCKS.registerBlock("magnifying_glass", p -> new FilterBlock(31, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> RIPPLED_GLASS = BLOCKS.registerBlock("rippled_glass", p -> new FilterBlock(32, true, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    // ---- Shadered+'s own filters (40 ..): sepia, thermal, night vision, halftone, pencil sketch, oil painting, ASCII, VHS ----
    public static final DeferredBlock<FilterBlock> SEPIA_FILTER = BLOCKS.registerBlock("sepia_filter", p -> new FilterBlock(40, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> THERMAL_FILTER = BLOCKS.registerBlock("thermal_filter", p -> new FilterBlock(41, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> NIGHT_VISION_FILTER = BLOCKS.registerBlock("night_vision_filter", p -> new FilterBlock(42, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> HALFTONE_FILTER = BLOCKS.registerBlock("halftone_filter", p -> new FilterBlock(43, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> PENCIL_FILTER = BLOCKS.registerBlock("pencil_filter", p -> new FilterBlock(44, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> OIL_PAINT_FILTER = BLOCKS.registerBlock("oil_paint_filter", p -> new FilterBlock(45, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> ASCII_FILTER = BLOCKS.registerBlock("ascii_filter", p -> new FilterBlock(46, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<FilterBlock> VHS_FILTER = BLOCKS.registerBlock("vhs_filter", p -> new FilterBlock(47, false, p),
            BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.GLASS));
    public static final DeferredBlock<?>[] FILTERS = {INVERTED_FILTER, POSTERIZE_FILTER, GRAYSCALE_FILTER, CHROMATIC_ABERRATION_FILTER, BLUEPRINT_FILTER, GAME_BOY_FILTER, PIXEL_FILTER, CROSS_STITCH_FILTER, RED_FILTER, SCREEN_FILTER, TINT_FILTER,
            FROSTED_GLASS, MAGNIFYING_GLASS, RIPPLED_GLASS, SEPIA_FILTER, THERMAL_FILTER, NIGHT_VISION_FILTER, HALFTONE_FILTER,
            PENCIL_FILTER, OIL_PAINT_FILTER, ASCII_FILTER, VHS_FILTER};

    public static final DeferredBlock<ShaderLightBlock> SHADER_LIGHT = BLOCKS.registerBlock("shader_light", ShaderLightBlock::new,
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.GLASS).lightLevel(s -> s.getValue(ShaderLightBlock.LEVEL))
                    .mapColor(net.minecraft.world.level.material.MapColor.COLOR_LIGHT_BLUE));

    public static final DeferredBlock<CloudBlock> CLOUD = BLOCKS.registerBlock("cloud", p -> new CloudBlock(p, CloudBlock.Kind.PLAIN),
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.WOOL).noOcclusion().jumpFactor(1.35F).speedFactor(0.9F)
                    .isValidSpawn((st, l, ps, e) -> false).isRedstoneConductor((st, l, ps) -> false).isSuffocating((st, l, ps) -> false)
                    .isViewBlocking((st, l, ps) -> false).mapColor(net.minecraft.world.level.material.MapColor.SNOW));
    public static final DeferredBlock<CloudBlock> RAIN_CLOUD = BLOCKS.registerBlock("rain_cloud", p -> new CloudBlock(p, CloudBlock.Kind.RAIN),
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.WOOL).noOcclusion().jumpFactor(1.35F).speedFactor(0.9F)
                    .isValidSpawn((st, l, ps, e) -> false).isRedstoneConductor((st, l, ps) -> false).isSuffocating((st, l, ps) -> false)
                    .isViewBlocking((st, l, ps) -> false).mapColor(net.minecraft.world.level.material.MapColor.SNOW));
    public static final DeferredBlock<CloudBlock> SNOW_CLOUD = BLOCKS.registerBlock("snow_cloud", p -> new CloudBlock(p, CloudBlock.Kind.SNOW),
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.WOOL).noOcclusion().jumpFactor(1.35F).speedFactor(0.9F)
                    .isValidSpawn((st, l, ps, e) -> false).isRedstoneConductor((st, l, ps) -> false).isSuffocating((st, l, ps) -> false)
                    .isViewBlocking((st, l, ps) -> false).mapColor(net.minecraft.world.level.material.MapColor.SNOW));
    public static final DeferredBlock<CloudBlock> STORM_CLOUD = BLOCKS.registerBlock("storm_cloud", p -> new CloudBlock(p, CloudBlock.Kind.STORM),
            BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.WOOL).noOcclusion().jumpFactor(1.35F).speedFactor(0.9F).lightLevel(s -> s.getValue(CloudBlock.FLASH) ? 9 : 0)
                    .isValidSpawn((st, l, ps, e) -> false).isRedstoneConductor((st, l, ps) -> false).isSuffocating((st, l, ps) -> false)
                    .isViewBlocking((st, l, ps) -> false).mapColor(net.minecraft.world.level.material.MapColor.SNOW));

    /** Wind chimes, playing the wind or any song (WindChimesBlock, client/WindChimesRenderer). */
    public static final DeferredBlock<WindChimesBlock> WIND_CHIMES = BLOCKS.registerBlock("wind_chimes", WindChimesBlock::new,
            BlockBehaviour.Properties.of().strength(0.8F).sound(SoundType.CHAIN).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));

    /** The quarry (QuarryBlock, client/QuarryRenderer). */
    public static final DeferredBlock<QuarryBlock> QUARRY = BLOCKS.registerBlock("quarry", QuarryBlock::new,
            BlockBehaviour.Properties.of().strength(3.5F, 9.0F).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));

    /** The wave machine (WaveMachineBlock, client/WaveMachineRenderer). */
    public static final DeferredBlock<WaveMachineBlock> WAVE_MACHINE = BLOCKS.registerBlock("wave_machine", WaveMachineBlock::new,
            BlockBehaviour.Properties.of().strength(3.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .mapColor(net.minecraft.world.level.material.MapColor.METAL));

    private ModBlocks() {}
}
