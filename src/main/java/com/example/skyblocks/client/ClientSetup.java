package com.example.skyblocks.client;

import net.minecraft.client.Minecraft;

import com.example.skyblocks.ModBlockEntities;
import com.example.skyblocks.OiiaCatBlockEntity;
import com.example.skyblocks.ModItems;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.client.island.IslandScannerRenderer;
import com.example.skyblocks.client.island.SkyIslandRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {

    /** Add our skies' skybox passes to Shadered's renderer (Shadered adds its own in its client setup). */
    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(ShaderedSkies::register);
        event.enqueueWork(SkyUsage::report);
        // (a moon jar with the moon in it: its own model, the moon glowing inside)
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(com.example.skyblocks.ModItems.MOON_JAR.get(),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "moon"),
                (stack, level, entity, seed) -> com.example.skyblocks.MoonJarBlock.full(stack) ? 1.0F : 0.0F));
        // (a blank record dyed on the lathe: drawn as a record, in its colour - plain blanks keep their flat icon)
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(com.example.skyblocks.ModItems.BLANK_RECORD.get(),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "coloured"),
                (stack, level, entity, seed) -> stack.has(com.example.skyblocks.ModComponents.VINYL.get()) ? 1.0F : 0.0F));
        // (a trophy's place: a silver or bronze cup its own model)
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(com.example.skyblocks.ModItems.TROPHY.get(),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "place"),
                (stack, level, entity, seed) -> {
                    com.example.skyblocks.ModComponents.Trophy t = stack.get(com.example.skyblocks.ModComponents.TROPHY.get());
                    return t == null || t.place() == 1 ? 0.0F : t.place() == 2 ? 0.5F : 1.0F;
                }));
        event.enqueueWork(() -> net.minecraft.client.renderer.item.ItemProperties.register(com.example.skyblocks.ModItems.SUN_JAR.get(),
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "sun"),
                (stack, level, entity, seed) -> com.example.skyblocks.SunJarBlock.full(stack) ? 1.0F : 0.0F));
        // The Island Painting's window needs a stencil buffer (client/island/IslandWindow).
        event.enqueueWork(() -> net.minecraft.client.Minecraft.getInstance().getMainRenderTarget().enableStencil());
        // Sky Liquids' own surface is fully see-through and cut out (nothing drawn, nothing hidden): all you see is
        // their Shadered sky, drawn by client/SkyLiquidRenderer
        event.enqueueWork(() -> {
            for (com.example.skyblocks.ModFluids.SkyLiquid liquid : com.example.skyblocks.ModFluids.ALL) {
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(liquid.source.get(),
                        net.minecraft.client.renderer.RenderType.cutout());
                net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(liquid.flowing.get(),
                        net.minecraft.client.renderer.RenderType.cutout());
            }
        });
    }

    @SubscribeEvent
    public static void registerScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(com.example.skyblocks.SingularityMenu.TYPE.get(), SingularityScreen::new);
        event.register(com.example.skyblocks.SpinPadMenu.TYPE.get(), SpinPadScreen::new);
        event.register(com.example.skyblocks.TimeCrystalMenu.TYPE.get(), TimeCrystalScreen::new);
        event.register(com.example.skyblocks.QuarryMenu.TYPE.get(), QuarryScreen::new);
        event.register(com.example.skyblocks.MachineMenu.TYPE.get(), MachineScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.OIIA_CAT.get(), OiiaCatRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PARTICLE_ACCELERATOR.get(), MachineRenderers.Accelerator::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WEATHER_MACHINE.get(), MachineRenderers.Weather::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STAR_FORGE.get(), MachineRenderers.Forge::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WATER_CAUSTICS.get(), WaterCausticsRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DISCO_BALL.get(), DiscoBallRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SPEAKER.get(), SpeakerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LAVA_LAMP.get(), LavaLampRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PLASMA_BALL.get(), PlasmaBallRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SMALL_TANK.get(), SmallTankRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TESLA_COIL.get(), TeslaCoilRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SOLAR_SYSTEM.get(), SolarSystemRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.GALAXY_PROJECTOR.get(), GalaxyProjectorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MAGMA_BASIN.get(), MagmaBasinRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BLACK_HOLE.get(), BlackHoleRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SINGULARITY.get(), SingularityRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SPECIAL_FRAME.get(), SpecialFrameRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WHIRLPOOL.get(), WhirlpoolRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.POWER_CORE.get(), PowerCoreRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.KALEIDOSCOPE.get(), KaleidoscopeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SKY_STUDIO.get(), SkyStudioRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SKY_RIFT.get(), SkyRiftRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SKY_BEACON.get(), SkyBeaconRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SKY_FOUNTAIN.get(), FountainRenderer.of(true));
        event.registerBlockEntityRenderer(ModBlockEntities.WATER_FOUNTAIN.get(), FountainRenderer.of(false));
        event.registerBlockEntityRenderer(ModBlockEntities.PLANET_GLOBE.get(), PlanetGlobeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AURORA_CURTAIN.get(), AuroraCurtainRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.EFFECT_BLOCK.get(), EffectBlockRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WEATHER_GLOBE.get(), WeatherGlobeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LAVA_PILLAR.get(), LavaPillarRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LIGHT_BRIDGE_EMITTER.get(), LightBridgeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.LASER_PROJECTOR.get(), LaserProjectorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ARCADE.get(), ArcadeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BIG_SCREEN.get(), BigScreenRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CAT_FLAP.get(), CatFlapRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PROJECTOR_SCREEN.get(), ProjectorScreenRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TELEVISION.get(), TelevisionRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PROJECTOR.get(), ProjectorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BEAT_LAMP.get(), BeatRenderers.Lamp::new);
        event.registerBlockEntityRenderer(ModBlockEntities.GAMING_GEAR.get(), GamingGearRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TURNTABLE.get(), TurntableRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RECORD_CRATE.get(), RecordCrateRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.RECORD_LATHE.get(), RecordLatheRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CLAW_MACHINE.get(), ClawMachineRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TROPHY.get(), TrophyRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WATERFALL.get(), WaterfallRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STAGE.get(), StageRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SPOTLIGHT.get(), SpotlightRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TERRARIUM.get(), TerrariumRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.NEON_TUBE.get(), NeonTubeRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TELEPORT_PAD.get(), TeleportPadRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FIRE.get(), WallFireRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BRICK_HEARTH.get(), ClientSetup::hearthRenderer);
        event.registerBlockEntityRenderer(ModBlockEntities.VISUALIZER.get(), VisualizerRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HOLOGRAM.get(), HologramRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.JELLYFISH_TANK.get(), JellyTankRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.KOI_POND.get(), KoiPondRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BAMBOO_SPOUT.get(), BambooSpoutRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MUSIC_BOX.get(), MusicBoxRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.NEON_SIGN.get(), NeonSignRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FOG_MACHINE.get(), FogMachineRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BONSAI.get(), BonsaiRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HOT_SPRING.get(), HotSpringRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PHOTO_FRAME.get(), PhotoFrameRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TRIPOD.get(), TripodRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PHOTO_BOOTH.get(), PhotoBoothRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.GARDEN_LANTERN.get(), GardenLanternRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SKY_BOTTLE.get(), SkyBottleRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CORE_MONITOR.get(), CoreMonitorRenderer::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.OIIA_CAT.get(), OiiaCatEntityRenderer::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.YARN_BALL.get(), YarnBallRenderer::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.RUBBER_DUCK.get(), FloatingToyRenderers.Duck::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.SURFBOARD.get(), FloatingToyRenderers.Board::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.BEACH_BALL.get(), FloatingToyRenderers.Ball::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.AIR_MATTRESS.get(), FloatingToyRenderers.Mattress::new);
        event.registerBlockEntityRenderer(ModBlockEntities.GEODE_LAMP.get(), GeodeLampRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CLOUD.get(), CloudRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WIND_CHIMES.get(), WindChimesRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.WAVE_MACHINE.get(), WaveMachineRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.QUARRY.get(), QuarryRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.INFUSION_ALTAR.get(), InfusionAltarRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SKY_LANTERN.get(), SkyLanternRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CAT_WINDOW_PERCH.get(), CatWindowPerchRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FERROFLUID.get(), FerrofluidRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SKY_CLOCK.get(), SkyClockRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PRISM.get(), PrismRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.BOTTOMLESS_PIT.get(), BottomlessPitRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.JUMP_PAD.get(), JumpPadRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DIVING_BOARD.get(), DivingBoardRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.POOL_LIGHT.get(), PoolLightRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SOLAR_COLLECTOR.get(), SolarCollectorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.UPDRAFT_VENT.get(), UpdraftVentRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ROOM_WINDOW.get(), RoomWindowRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.MOON_JAR.get(), MoonJarRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SUN_JAR.get(), SunJarRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.DARK_FOUNTAIN.get(), DarkFountainRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SPIN_PAD.get(), SpinPadRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.TIME_CRYSTAL.get(), TimeCrystalRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ELEVATOR_BASE.get(), ElevatorRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.HOURGLASS.get(), HourglassRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.PHASE_BLOCK.get(), PhaseBlockRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ECHO_FIELD.get(), EchoField.Renderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.CHALK_RUNE.get(), MagicCircleRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FILTER.get(), FilterRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.SHADER_LIGHT.get(), ShaderLightRenderer::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.SKY_TRAIL.get(), SkyTrailRenderer::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.SKY_LANTERN.get(), SkyLanternEntityRenderer::new);
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.ELEVATOR_CABIN.get(), net.minecraft.client.renderer.entity.NoopRenderer::new); // (its base draws it)
        event.registerEntityRenderer(com.example.skyblocks.ModEntities.CHAIR_SEAT.get(), ChairSeatRenderer::new); // (unseen - but the seat it's in, turning)
        BlockEntityRendererProvider<OiiaCatBlockEntity> big = OiiaCatRenderer::new;
        event.registerBlockEntityRenderer(ModBlockEntities.BIG_OIIA_CAT.get(), big);
        event.registerBlockEntityRenderer(ModBlockEntities.SKY_ISLAND.get(), SkyIslandRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.ISLAND_SCANNER.get(), IslandScannerRenderer::new);
    }

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private DiscoBallItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new DiscoBallItemRenderer();
                }
                return renderer;
            }
        }, ModItems.DISCO_BALL.get());
        event.registerItem(new IClientItemExtensions() {
            private PhotoItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new PhotoItemRenderer();
                }
                return renderer;
            }
        }, ModItems.PHOTO.get());
        event.registerItem(new IClientItemExtensions() {
            private TabletRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new TabletRenderer();
                }
                return renderer;
            }
        }, ModItems.TABLET.get());
        event.registerItem(new IClientItemExtensions() {
            private RecordItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new RecordItemRenderer();
                }
                return renderer;
            }
        }, ModItems.BURNED_RECORD.get(), ModItems.BLANK_RECORD.get()); // (a blank: only once dyed - its model then drawn like this)
        event.registerItem(new IClientItemExtensions() {
            private PocketPlayerRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new PocketPlayerRenderer();
                }
                return renderer;
            }
        }, ModItems.POCKET_PLAYER.get());
        net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions liquidLook =
                new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions() {
            private final net.minecraft.resources.ResourceLocation still =
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/sky_liquid_still");
            private final net.minecraft.resources.ResourceLocation flowing =
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/sky_liquid_flow");

            @Override
            public net.minecraft.resources.ResourceLocation getStillTexture() {
                return still;
            }

            @Override
            public net.minecraft.resources.ResourceLocation getFlowingTexture() {
                return flowing;
            }

            /** Under the surface: deep space purple, and you can't see far. */
            @Override
            public org.joml.Vector3f modifyFogColor(net.minecraft.client.Camera camera, float partialTick,
                                                     net.minecraft.client.multiplayer.ClientLevel level, int renderDistance,
                                                     float darkenWorldAmount, org.joml.Vector3f fluidFogColor) {
                return new org.joml.Vector3f(0.06F, 0.02F, 0.12F);
            }

            @Override
            public void modifyFogRender(net.minecraft.client.Camera camera, net.minecraft.client.renderer.FogRenderer.FogMode mode,
                                        float renderDistance, float partialTick, float nearDistance, float farDistance,
                                        com.mojang.blaze3d.shaders.FogShape shape) {
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogStart(-4.0F);
                com.mojang.blaze3d.systems.RenderSystem.setShaderFogEnd(24.0F);
            }
        };
        event.registerItem(new IClientItemExtensions() {
            private SkyBrushItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new SkyBrushItemRenderer();
                }
                return renderer;
            }
        }, com.example.skyblocks.ModItems.SKY_BRUSH.get());
        // Sky Shapes' items: their shape, showing their sky
        IClientItemExtensions shapeLook = new IClientItemExtensions() {
            private SkyShapeItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new SkyShapeItemRenderer();
                }
                return renderer;
            }
        };
        for (com.example.skyblocks.ModSkyShapes.Shapes shapes : com.example.skyblocks.ModSkyShapes.ALL) {
            for (var item : shapes.items.values()) {
                event.registerItem(shapeLook, item.get());
            }
        }
        for (com.example.skyblocks.ModFluids.SkyLiquid liquid : com.example.skyblocks.ModFluids.ALL) {
            event.registerFluidType(liquidLook, liquid.type.get());
            final com.noodlegamer76.shadered.client.util.SkyblockType sky = liquid.sky;
            event.registerItem(new IClientItemExtensions() {
                private SkyLiquidBucketRenderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) {
                        renderer = new SkyLiquidBucketRenderer(sky);
                    }
                    return renderer;
                }
            }, liquid.bucket.get());
        }
        event.registerItem(new IClientItemExtensions() {
            private OiiaCatItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new OiiaCatItemRenderer();
                }
                return renderer;
            }
        }, ModItems.OIIA_CAT.get());
        event.registerItem(new IClientItemExtensions() {
            private com.example.skyblocks.client.island.SkyIslandItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new com.example.skyblocks.client.island.SkyIslandItemRenderer();
                }
                return renderer;
            }
        }, ModItems.SKY_ISLAND.get());
        event.registerItem(new IClientItemExtensions() {
            private FireTornadoItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new FireTornadoItemRenderer();
                }
                return renderer;
            }
        }, ModItems.FIRE_TORNADO.get());
        event.registerItem(new IClientItemExtensions() {
            private JellyTankItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new JellyTankItemRenderer();
                }
                return renderer;
            }
        }, ModItems.JELLYFISH_TANK.get());
        event.registerItem(new IClientItemExtensions() {
            private SingularityItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new SingularityItemRenderer();
                }
                return renderer;
            }
        }, ModItems.SINGULARITY.get());
        event.registerItem(new IClientItemExtensions() {
            private KaleidoscopeItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new KaleidoscopeItemRenderer();
                }
                return renderer;
            }
        }, ModItems.KALEIDOSCOPE.get());
        event.registerItem(new IClientItemExtensions() {
            private WeatherGlobeItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new WeatherGlobeItemRenderer();
                }
                return renderer;
            }
        }, ModItems.WEATHER_GLOBE.get());
        event.registerItem(new IClientItemExtensions() {
            private LavaPillarItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new LavaPillarItemRenderer();
                }
                return renderer;
            }
        }, ModItems.LAVA_PILLAR.get());
        event.registerItem(new IClientItemExtensions() {
            private EffectBlockItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new EffectBlockItemRenderer();
                }
                return renderer;
            }
        }, ModItems.EFFECT_BLOCK.get(), ModItems.EFFECT_GLASS.get());
        for (boolean bigHole : new boolean[] {false, true}) {
            event.registerItem(new IClientItemExtensions() {
                private BlackHoleItemRenderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) {
                        renderer = new BlackHoleItemRenderer(bigHole);
                    }
                    return renderer;
                }
            }, bigHole ? ModItems.BIG_BLACK_HOLE.get() : ModItems.BLACK_HOLE.get());
        }
        for (boolean holo : new boolean[] {false, true}) {
            event.registerItem(new IClientItemExtensions() {
                private SolarSystemItemRenderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) {
                        renderer = new SolarSystemItemRenderer(holo);
                    }
                    return renderer;
                }
            }, holo ? ModItems.PLANETARIUM.get() : ModItems.ORRERY.get());
        }
        for (int shape = 0; shape < 3; shape++) {
            final int kind = shape;
            event.registerItem(new IClientItemExtensions() {
                private SmallTankItemRenderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) {
                        renderer = new SmallTankItemRenderer(kind);
                    }
                    return renderer;
                }
            }, kind == 0 ? ModItems.FISHBOWL.get() : kind == 1 ? ModItems.TALL_TANK.get() : ModItems.SLIM_TANK.get());
        }
        event.registerItem(new IClientItemExtensions() {
            private PlasmaBallItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new PlasmaBallItemRenderer();
                }
                return renderer;
            }
        }, ModItems.PLASMA_BALL.get());
        for (boolean big : new boolean[] {false, true}) {
            event.registerItem(new IClientItemExtensions() {
                private LavaLampItemRenderer renderer;

                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (renderer == null) {
                        renderer = new LavaLampItemRenderer(big);
                    }
                    return renderer;
                }
            }, big ? ModItems.BIG_LAVA_LAMP.get() : ModItems.LAVA_LAMP.get());
        }
    }

    /** The shared models of the Sky Liquids (any sky without its own model files falls back to these). */
    private static final net.minecraft.client.resources.model.ModelResourceLocation BUCKET_MODEL =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "item/sky_liquid_bucket"));
    private static final net.minecraft.client.resources.model.ModelResourceLocation LIQUID_MODEL =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/sky_liquid"));

    /** The shared models of the Sky Shapes (ModSkyShapes): a sky added later, without model files, falls back to these. */
    private static final net.minecraft.client.resources.model.ModelResourceLocation SHAPE_ITEM_MODEL =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "item/sky_shape"));
    private static final net.minecraft.client.resources.model.ModelResourceLocation SHAPE_MODEL =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/sky_shape"));

    private static final net.minecraft.client.resources.model.ModelResourceLocation CAUSTICS_OVERLAY =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/water_caustics_overlay"));

    private static final net.minecraft.client.resources.model.ModelResourceLocation CAUSTICS_OVERLAY_SLOW =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/water_caustics_overlay_slow"));
    private static final net.minecraft.client.resources.model.ModelResourceLocation CAUSTICS_OVERLAY_FAST =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/water_caustics_overlay_fast"));

    private static final net.minecraft.client.resources.model.ModelResourceLocation RAIN_OVERLAY_FEW =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/rain_glass_overlay_few"));
    private static final net.minecraft.client.resources.model.ModelResourceLocation RAIN_OVERLAY_HEAVY =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/rain_glass_overlay_heavy"));
    private static final net.minecraft.client.resources.model.ModelResourceLocation RAIN_OVERLAY =
            net.minecraft.client.resources.model.ModelResourceLocation.standalone(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/rain_glass_overlay"));

    @SubscribeEvent
    public static void registerModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        event.register(BUCKET_MODEL);
        event.register(LIQUID_MODEL);
        event.register(SHAPE_ITEM_MODEL);
        event.register(SHAPE_MODEL);
        event.register(SkyBrushItemRenderer.BASE);
        event.register(CAUSTICS_OVERLAY);
        event.register(CAUSTICS_OVERLAY_SLOW);
        event.register(CAUSTICS_OVERLAY_FAST);
        event.register(RAIN_OVERLAY);
        event.register(RAIN_OVERLAY_FEW);
        event.register(RAIN_OVERLAY_HEAVY);
        event.register(BambooSpoutRenderer.TUBE);
        event.register(FountainRenderer.WATER_STATUE);
        event.register(FountainRenderer.SKY_STATUE);
        for (var top : ChairSeatRenderer.TOPS) event.register(top);
        for (var m : TrophyRenderer.CUPS) event.register(m);
        event.register(MusicBoxRenderer.LID);
        event.register(MusicBoxRenderer.DANCER);
        event.register(MusicBoxRenderer.KEY);
        for (var m : MusicBoxRenderer.FIGURES) event.register(m);
        for (var m : QuarryRenderer.MODELS) event.register(m);
    }

    /** The hearth is a glow-colour block entity too: the fires' renderer draws it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static net.minecraft.client.renderer.blockentity.BlockEntityRenderer<com.example.skyblocks.BrickHearthBlockEntity> hearthRenderer(
            net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context ctx) {
        return (net.minecraft.client.renderer.blockentity.BlockEntityRenderer) new WallFireRenderer(ctx);
    }

    /** The brick hearth's model shows the stone and wood chosen for it (client/HearthModel). */
    @SubscribeEvent
    public static void hearthModel(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (net.minecraft.world.level.block.state.BlockState state : com.example.skyblocks.ModBlocks.BRICK_HEARTH.get().getStateDefinition().getPossibleStates()) {
            var key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            net.minecraft.client.resources.model.BakedModel m = models.get(key);
            if (m != null) {
                models.put(key, new HearthModel(m));
            }
        }
    }

    /** The vanilla koi pond's model shows the rim and floor chosen for it (client/PondModel). */
    @SubscribeEvent
    public static void pondModel(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (net.minecraft.world.level.block.state.BlockState state : com.example.skyblocks.ModBlocks.VANILLA_KOI_POND.get().getStateDefinition().getPossibleStates()) {
            var key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            net.minecraft.client.resources.model.BakedModel m = models.get(key);
            if (m != null) {
                models.put(key, new PondModel(m));
            }
        }
    }

    /** The cat flap's model is built of the block it was given (client/CatFlapModel). */
    @SubscribeEvent
    public static void catFlapModel(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (net.minecraft.world.level.block.state.BlockState state : com.example.skyblocks.ModBlocks.CAT_FLAP.get().getStateDefinition().getPossibleStates()) {
            var key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            net.minecraft.client.resources.model.BakedModel m = models.get(key);
            if (m != null) {
                models.put(key, new CatFlapModel(m));
            }
        }
    }

    /** A star forge's frames: their veins, vents and chimney tops in its star's colour (a dull ember when it's out). */
    @SubscribeEvent
    public static void forgeFrameColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        int[] glow = {0x5A3A2A, 0xFF5A36, 0xFFB43A, 0x5AA8FF, 0xEEF4FF};
        event.register((state, level, pos, tint) -> state.hasProperty(com.example.skyblocks.MachineFrameBlock.GLOW)
                ? glow[state.getValue(com.example.skyblocks.MachineFrameBlock.GLOW)] : -1, com.example.skyblocks.ModBlocks.FORGE_FRAME.get());
    }

    /** The cat flap's faces in its block's own tint (grass, leaves...). */
    @SubscribeEvent
    public static void catFlapColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> {
            if (tint < CatFlapModel.TINT || level == null || pos == null || !(level.getBlockEntity(pos) instanceof com.example.skyblocks.CatFlapBlockEntity flap)
                    || flap.material() == null) {
                return -1;
            }
            return event.getBlockColors().getColor(flap.material(), level, pos, tint - CatFlapModel.TINT);
        }, com.example.skyblocks.ModBlocks.CAT_FLAP.get());
    }

    /** The water caustics block's model also draws the block put under its water (client/WaterCausticsModel). */
    @SubscribeEvent
    public static void causticsModel(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        net.minecraft.client.resources.model.BakedModel overlay = models.get(CAUSTICS_OVERLAY);
        if (overlay == null) {
            return;
        }
        // (its light dancing slower or faster: the same light, its own animation's speed - WaterCausticsBlock.SPEED)
        net.minecraft.client.resources.model.BakedModel slow = models.getOrDefault(CAUSTICS_OVERLAY_SLOW, overlay), fast = models.getOrDefault(CAUSTICS_OVERLAY_FAST, overlay);
        for (net.minecraft.world.level.block.state.BlockState state : com.example.skyblocks.ModBlocks.WATER_CAUSTICS.get().getStateDefinition().getPossibleStates()) {
            var key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
            net.minecraft.client.resources.model.BakedModel water = models.get(key);
            int speed = state.hasProperty(com.example.skyblocks.WaterCausticsBlock.SPEED) ? state.getValue(com.example.skyblocks.WaterCausticsBlock.SPEED) : 1;
            if (water != null) {
                models.put(key, new WaterCausticsModel(water, speed == 0 ? slow : speed == 2 ? fast : overlay));
            }
        }
        net.minecraft.client.resources.model.BakedModel rain = models.get(RAIN_OVERLAY);
        if (rain != null) { // (rain glass: the same, with the rain textures - a few drops, rain, or streaming: RainGlassBlock.DROPS)
            net.minecraft.client.resources.model.BakedModel few = models.getOrDefault(RAIN_OVERLAY_FEW, rain), heavy = models.getOrDefault(RAIN_OVERLAY_HEAVY, rain);
            for (net.minecraft.world.level.block.state.BlockState state : com.example.skyblocks.ModBlocks.RAIN_GLASS.get().getStateDefinition().getPossibleStates()) {
                var key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                net.minecraft.client.resources.model.BakedModel glass = models.get(key);
                int drops = state.hasProperty(com.example.skyblocks.RainGlassBlock.DROPS) ? state.getValue(com.example.skyblocks.RainGlassBlock.DROPS) : 1;
                if (glass != null) {
                    models.put(key, new WaterCausticsModel(glass, drops == 0 ? few : drops == 2 ? heavy : rain));
                }
            }
        }
    }

    @SubscribeEvent
    public static void particles(net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(com.example.skyblocks.ModParticles.FOG.get(), FogParticle.Provider::new);
        event.registerSpriteSet(com.example.skyblocks.ModParticles.STEAM.get(), SteamParticle.Provider::new);
        event.registerSpriteSet(com.example.skyblocks.ModParticles.TIME_SPARKLE.get(), TimeSparkleParticle.Provider::new);
        event.registerSpriteSet(com.example.skyblocks.ModParticles.FIREFLY.get(), FireflyParticle.Provider::new);
        event.registerSpriteSet(com.example.skyblocks.ModParticles.LAVA_BLOB.get(), LavaBlobParticle.Provider::new);
        event.registerSpriteSet(com.example.skyblocks.ModParticles.CONFETTI.get(), ConfettiParticle.Provider::new);
        event.registerSpriteSet(com.example.skyblocks.ModParticles.FUR.get(), FurParticle.Provider::new);
    }

    /** An arcade cabinet's paint: its dye's colour (a little lighter), over its grey sides and trim. */
    @SubscribeEvent
    public static void arcadeColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> {
            int c = state.getValue(com.example.skyblocks.ArcadeBlock.COLOR);
            if (tint != 0 || c == 0) return -1;
            int d = net.minecraft.world.item.DyeColor.byId(c - 1).getTextureDiffuseColor();
            int r = d >> 16 & 255, g = d >> 8 & 255, b = d & 255;
            return 0xFF000000 | (r + (255 - r) / 6) << 16 | (g + (255 - g) / 6) << 8 | (b + (255 - b) / 6);
        }, com.example.skyblocks.ModBlocks.ARCADE.get());
    }

    /** The vanilla koi pond's rim and floor: the colour of the blocks chosen for them (grass, leaves... as the biome has them). */
    @SubscribeEvent
    public static void pondColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> {
            if (tint < PondModel.RIM_TINT || level == null || pos == null
                    || !(level.getBlockEntity(pos) instanceof com.example.skyblocks.KoiPondBlockEntity pond)) {
                return -1;
            }
            net.minecraft.world.level.block.state.BlockState block = tint < PondModel.FLOOR_TINT ? pond.rim() : pond.floor();
            return block == null ? -1 : event.getBlockColors().getColor(block, level, pos, tint % 100);
        }, com.example.skyblocks.ModBlocks.VANILLA_KOI_POND.get());
    }

    /** The cat bed and bowl in their dye colour (tint 0), the cushion / inside a paler shade of it (tint 1). */
    @SubscribeEvent
    public static void catColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> catTint(state.getValue(com.example.skyblocks.CatBedBlock.COLOR), tint),
                com.example.skyblocks.ModBlocks.CAT_BED.get());
        // (the bowl: its water dish's water, the water's colour where it is - tint 2)
        event.register((state, level, pos, tint) -> tint == 2 ? (level != null && pos != null ? net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, pos) | 0xFF000000 : 0xFF3F76E4)
                : catTint(state.getValue(com.example.skyblocks.CatBedBlock.COLOR), tint), com.example.skyblocks.ModBlocks.CAT_BOWL.get());
        // (the terrarium pond's water and its plants)
        event.register((state, level, pos, tint) -> tint == 0 ? (level != null && pos != null ? net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, pos) | 0xFF000000 : 0xFF3F76E4)
                : tint == 1 ? (level != null && pos != null ? net.minecraft.client.renderer.BiomeColors.getAverageFoliageColor(level, pos) | 0xFF000000 : 0xFF48B518)
                // (its plants: fresher and greener misted)
                : tint == 3 ? (state.getValue(com.example.skyblocks.TerrariumBlock.MISTED) ? 0xFFC4F0BC : -1) : -1,
                com.example.skyblocks.ModBlocks.TERRARIUM.get());
        // (a watered bonsai's soil: darker)
        event.register((state, level, pos, tint) -> tint == 0 ? 0xFF767676 : -1, com.example.skyblocks.ModBlocks.BONSAI.get());
        // (a dyed cat tree's carpet)
        event.register((state, level, pos, tint) -> state.getValue(com.example.skyblocks.CatTreeBlock.CARPET) == 0 ? -1
                : catTint(net.minecraft.world.item.DyeColor.byId(state.getValue(com.example.skyblocks.CatTreeBlock.CARPET) - 1), 0),
                com.example.skyblocks.ModBlocks.CAT_TREE.get());
    }

    @SubscribeEvent
    public static void catItemColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> {
            var props = stack.get(net.minecraft.core.component.DataComponents.BLOCK_STATE);
            net.minecraft.world.item.DyeColor dye = props == null ? null : props.get(com.example.skyblocks.CatBedBlock.COLOR);
            if (dye == null) {
                dye = stack.is(com.example.skyblocks.ModItems.CAT_BOWL.get()) ? net.minecraft.world.item.DyeColor.LIGHT_BLUE : net.minecraft.world.item.DyeColor.RED;
            }
            return catTint(dye, tint);
        }, com.example.skyblocks.ModItems.CAT_BED.get(), com.example.skyblocks.ModItems.CAT_BOWL.get());
    }

    private static int catTint(net.minecraft.world.item.DyeColor dye, int tint) {
        int c = dye.getTextureDiffuseColor() & 0xFFFFFF;
        if (tint == 1) {
            int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
            c = (r + (255 - r) * 3 / 5) << 16 | (g + (255 - g) * 3 / 5) << 8 | (b + (255 - b) * 3 / 5);
        }
        return 0xFF000000 | c;
    }

    /** A yarn ball: its wool's colour - dyed (in a crafting grid, as leather is), or red as ever. */
    @SubscribeEvent
    public static void yarnItemColour(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0 ? 0xFF000000 | net.minecraft.world.item.component.DyedItemColor.getOrDefault(stack,
                com.example.skyblocks.YarnBallEntity.RED) : -1, com.example.skyblocks.ModItems.YARN_BALL.get());
    }

    /** Beach umbrellas and deck chairs: their fabric in its dye's colour. */
    @SubscribeEvent
    public static void beachBlockColour(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> tint == 0 && state.hasProperty(com.example.skyblocks.BeachColours.COLOR)
                        ? 0xFF000000 | state.getValue(com.example.skyblocks.BeachColours.COLOR).getTextureDiffuseColor() : -1,
                com.example.skyblocks.ModBlocks.BEACH_UMBRELLA.get(), com.example.skyblocks.ModBlocks.DECK_CHAIR.get());
    }

    /** A water slide's water: the water's colour where it is. */
    @SubscribeEvent
    public static void slideBlockColour(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> tint != 0 ? -1 : level != null && pos != null
                ? 0xFF000000 | net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, pos) : 0xFF3F76E4, com.example.skyblocks.ModBlocks.WATER_SLIDE.get());
    }

    /** (Their items: as they come - a red umbrella, a light blue chair.) */
    @SubscribeEvent
    public static void beachItemColour(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0 ? 0xFF000000 | net.minecraft.world.item.DyeColor.RED.getTextureDiffuseColor() : -1,
                com.example.skyblocks.ModItems.BEACH_UMBRELLA.get());
        event.register((stack, tint) -> tint == 0 ? 0xFF000000 | net.minecraft.world.item.DyeColor.LIGHT_BLUE.getTextureDiffuseColor() : -1,
                com.example.skyblocks.ModItems.DECK_CHAIR.get());
        event.register((stack, tint) -> tint == 0 ? 0xFF3F76E4 : -1, com.example.skyblocks.ModItems.WATER_SLIDE.get());
        event.register((stack, tint) -> tint == 0 ? 0xFF000000 | net.minecraft.world.item.component.DyedItemColor.getOrDefault(stack,
                com.example.skyblocks.AirMattressEntity.BLUE) : -1, com.example.skyblocks.ModItems.AIR_MATTRESS.get());
    }

    /** A worn swim ring, on players. */
    @SubscribeEvent
    public static void swimRingLayer(net.neoforged.neoforge.client.event.EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer r) r.addLayer(new SwimRingLayer(r));
        }
    }

    /** A surfboard: its stripe's colour - dyed, or teal. */
    @SubscribeEvent
    public static void surfboardItemColour(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 1 ? 0xFF000000 | net.minecraft.world.item.component.DyedItemColor.getOrDefault(stack,
                com.example.skyblocks.SurfboardEntity.TEAL) : -1, com.example.skyblocks.ModItems.SURFBOARD.get());
    }

    @SubscribeEvent
    public static void neonItemColour(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> 0xFF000000 | neon(net.minecraft.world.item.DyeColor.PINK), com.example.skyblocks.ModItems.NEON_TUBE.get());
    }

    private static int neon(net.minecraft.world.item.DyeColor dye) {
        int c = dye.getTextureDiffuseColor();
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        int max = Math.max(1, Math.max(r, Math.max(g, b)));
        // (as bright as it goes, keeping its hue; a little white in it)
        r = Math.min(255, r * 255 / max + 30);
        g = Math.min(255, g * 255 / max + 30);
        b = Math.min(255, b * 255 / max + 30);
        return (r << 16) | (g << 8) | b;
    }

    /** Light bridge emitters: their lens and strips in the bridge's colour (rainbow: a hue for where it is). */
    @SubscribeEvent
    public static void lightBridgeColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> {
            int c = state.getValue(com.example.skyblocks.LightBridgeEmitterBlock.COLOR);
            if (c < 16) {
                return 0xFF000000 | neon(net.minecraft.world.item.DyeColor.byId(c));
            }
            float h = pos == null ? 0.5F : ((pos.getX() + pos.getZ()) * 0.11F) % 1.0F;
            return 0xFF000000 | net.minecraft.util.Mth.hsvToRgb(h < 0 ? h + 1 : h, 0.55F, 1.0F);
        }, com.example.skyblocks.ModBlocks.LIGHT_BRIDGE_EMITTER.get());
        event.register((state, level, pos, tint) -> {
            int c = state.getValue(com.example.skyblocks.TeleportPadBlock.COLOR);
            if (c < 16) {
                return 0xFF000000 | neon(net.minecraft.world.item.DyeColor.byId(c));
            }
            float h = pos == null ? 0.5F : ((pos.getX() * 0.07F + pos.getZ() * 0.13F) % 1.0F);
            return 0xFF000000 | net.minecraft.util.Mth.hsvToRgb(h < 0 ? h + 1 : h, 0.55F, 1.0F);
        }, com.example.skyblocks.ModBlocks.TELEPORT_PAD.get());
    }

    @SubscribeEvent
    public static void lightBridgeItemColour(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> 0xFFA8ECFF, com.example.skyblocks.ModItems.LIGHT_BRIDGE_EMITTER.get(), com.example.skyblocks.ModItems.TELEPORT_PAD.get());
    }

    /** Portal mirrors: their colour. */
    @SubscribeEvent
    public static void portalColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> state.getValue(com.example.skyblocks.PortalMirrorBlock.COLOR).getTextureDiffuseColor(),
                com.example.skyblocks.ModBlocks.PORTAL_MIRROR.get());
    }

    @SubscribeEvent
    public static void portalItemColour(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0 ? net.minecraft.world.item.DyeColor.PURPLE.getTextureDiffuseColor() : 0xFFFFFFFF,
                com.example.skyblocks.ModItems.PORTAL_MIRROR.get());
    }

    /** The vanilla aquariums' water: the biome's water colour, as any water. */
    @SubscribeEvent
    public static void aquariumWater(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> level != null && pos != null ? net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, pos) : 0x3F76E4,
                com.example.skyblocks.ModBlocks.VANILLA_AQUARIUM.get(), com.example.skyblocks.ModBlocks.VANILLA_OCEAN_AQUARIUM.get());
    }

    @SubscribeEvent
    public static void aquariumWaterItem(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> tint == 0 ? 0xFF3F76E4 : 0xFFFFFFFF,
                com.example.skyblocks.ModItems.VANILLA_AQUARIUM.get(), com.example.skyblocks.ModItems.VANILLA_OCEAN_AQUARIUM.get());
    }

    /** Tinted blocks under the water (grass, leaves...) keep their colour. */
    @SubscribeEvent
    public static void causticsColours(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> level != null && pos != null
                && level.getBlockEntity(pos) instanceof com.example.skyblocks.HologramBlockEntity holo ? holo.colour() : 0x45E0FF,
                com.example.skyblocks.ModBlocks.HOLOGRAM_PROJECTOR.get());
        event.register((state, level, pos, tint) -> level != null && pos != null
                && level.getBlockEntity(pos) instanceof com.example.skyblocks.NeonSignBlockEntity sign ? sign.background() : com.example.skyblocks.NeonSignBlockEntity.DEFAULT_BACKGROUND,
                com.example.skyblocks.ModBlocks.NEON_SIGN.get());
        event.register((state, level, pos, tint) -> {
            if (tint == 7) { // (the caustics' own light: its tint - WaterCausticsBlock.TINT)
                return state.hasProperty(com.example.skyblocks.WaterCausticsBlock.TINT)
                        ? com.example.skyblocks.WaterCausticsBlock.TINTS[state.getValue(com.example.skyblocks.WaterCausticsBlock.TINT)] : -1;
            }
            if (level != null && pos != null && level.getBlockEntity(pos) instanceof com.example.skyblocks.WaterCausticsBlockEntity be
                    && be.inside() != null) {
                return Minecraft.getInstance().getBlockColors().getColor(be.inside(), level, pos, tint);
            }
            return -1;
        }, com.example.skyblocks.ModBlocks.WATER_CAUSTICS.get(), com.example.skyblocks.ModBlocks.RAIN_GLASS.get());
    }

    /** A sky added by another mod has no model files of ours: give its bucket and liquid the shared models. */
    @SubscribeEvent
    public static void fallbackModels(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        net.minecraft.client.resources.model.BakedModel missing = models.get(net.minecraft.client.resources.model.ModelBakery.MISSING_MODEL_VARIANT);
        net.minecraft.client.resources.model.BakedModel bucket = models.get(BUCKET_MODEL);
        net.minecraft.client.resources.model.BakedModel liquidModel = models.get(LIQUID_MODEL);
        net.minecraft.client.resources.model.BakedModel shapeItem = models.get(SHAPE_ITEM_MODEL);
        net.minecraft.client.resources.model.BakedModel shapeModel = models.get(SHAPE_MODEL);
        for (com.example.skyblocks.ModSkyShapes.Shapes shapes : com.example.skyblocks.ModSkyShapes.ALL) {
            for (var item : shapes.items.values()) {
                var key = net.minecraft.client.resources.model.ModelResourceLocation.inventory(item.getId());
                if (shapeItem != null && (models.get(key) == null || models.get(key) == missing)) {
                    models.put(key, shapeItem);
                }
            }
            for (var block : shapes.blocks.values()) {
                if (shapeModel == null) {
                    break;
                }
                for (net.minecraft.world.level.block.state.BlockState state : block.get().getStateDefinition().getPossibleStates()) {
                    var key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                    if (models.get(key) == null || models.get(key) == missing) {
                        models.put(key, shapeModel);
                    }
                }
            }
        }
        for (com.example.skyblocks.ModFluids.SkyLiquid liquid : com.example.skyblocks.ModFluids.ALL) {
            var item = net.minecraft.client.resources.model.ModelResourceLocation.inventory(liquid.bucket.getId());
            if (bucket != null && (models.get(item) == null || models.get(item) == missing)) {
                models.put(item, bucket);
            }
            if (liquidModel != null) {
                for (net.minecraft.world.level.block.state.BlockState state : liquid.block.get().getStateDefinition().getPossibleStates()) {
                    var key = net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(state);
                    if (models.get(key) == null || models.get(key) == missing) {
                        models.put(key, liquidModel);
                    }
                }
            }
        }
    }

    private ClientSetup() {}
}
