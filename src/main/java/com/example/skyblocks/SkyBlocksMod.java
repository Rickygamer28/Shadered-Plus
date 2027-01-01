package com.example.skyblocks;

import com.example.skyblocks.island.IslandMobsPayload;
import com.example.skyblocks.island.ScanIslandPayload;
import com.noodlegamer76.shadered.client.util.skyblock.SkyblockPass;
import com.noodlegamer76.shadered.item.SkyblockHolderBlockItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Shadered+: adds skies to Shadered as real Shadered sky types (see the mixins in skyblocks.mixins.json).
 * Everything that uses Shadered's SkyblockType (skyblocks, Illusorite ore veins, Illusorite, Sky Emitter,
 * filters, creative tab ore list...) then knows our skies too.
 */
@Mod(SkyBlocksMod.MOD_ID)
public class SkyBlocksMod {
    public static final String MOD_ID = "skyblocks";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    /** Shadered's creative tab (shadered:shadered_tab). */
    public static final ResourceKey<CreativeModeTab> SHADERED_TAB = ResourceKey.create(
            Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath("shadered", "shadered_tab"));

    public SkyBlocksMod(IEventBus modEventBus) {
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.TYPES.register(modEventBus);
        ModEntities.TYPES.register(modEventBus);
        modEventBus.addListener(ModEntities::attributes);
        ModParticles.TYPES.register(modEventBus);
        ModComponents.COMPONENTS.register(modEventBus);
        ModFluids.TYPES.register(modEventBus);
        ModFluids.FLUIDS.register(modEventBus);
        ModFluids.RECIPES.register(modEventBus);
        ModSkyShapes.init();
        ModSkyShapes.RECIPES.register(modEventBus);
        java.util.Objects.requireNonNull(SpinPadMenu.TYPE); // (its menu type put on the list before the list is registered)
        java.util.Objects.requireNonNull(TimeCrystalMenu.TYPE);
        java.util.Objects.requireNonNull(QuarryMenu.TYPE);
        java.util.Objects.requireNonNull(MachineMenu.TYPE); // (the same: the machines' menu)
        SingularityMenu.MENUS.register(modEventBus);
        TABS.register(modEventBus);
        modEventBus.addListener(SkyBlocksMod::addToShaderedTab);
        modEventBus.addListener(SkyBlocksMod::registerCapabilities);
        modEventBus.addListener(SkyBlocksMod::registerPayloads);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(SkyBlocksMod::giveGuide);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ArcadeVersus::tick);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ArcadeVersus::loggedOut);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ArcadeVersus::stopped);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(BonsaiTrees::register);
    }

    /** The guide book, once, the first time a player joins a world with Shadered+. */
    private static void giveGuide(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        net.minecraft.world.entity.player.Player player = event.getEntity();
        // (kept where it outlives dying, so it's only ever once)
        net.minecraft.nbt.CompoundTag all = player.getPersistentData();
        net.minecraft.nbt.CompoundTag data = all.getCompound("PlayerPersisted");
        if (!data.getBoolean("skyblocks_guide_given")) {
            data.putBoolean("skyblocks_guide_given", true);
            all.put("PlayerPersisted", data);
            player.getInventory().add(new net.minecraft.world.item.ItemStack(ModItems.GUIDE_BOOK.get()));
        }
    }

    /** Shadered+'s own creative tab, right after Shadered's: everything, grouped (see {@link #fillTab}). */
    public static final net.neoforged.neoforge.registries.DeferredRegister<CreativeModeTab> TABS =
            net.neoforged.neoforge.registries.DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
    public static final java.util.function.Supplier<CreativeModeTab> TAB = TABS.register("shadered_plus", () -> CreativeModeTab.builder()
            .title(net.minecraft.network.chat.Component.translatable("itemGroup.skyblocks.shadered_plus"))
            .icon(() -> new net.minecraft.world.item.ItemStack(ModItems.EFFECT_BLOCK.get()))
            .withTabsBefore(SHADERED_TAB)
            .displayItems((parameters, output) -> fillTab(output::accept))
            .build());

    /** Our skies and their liquids, in Shadered's tab with its own (Illusorite ores for our skies are added by Shadered). */
    private static void addToShaderedTab(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().equals(SHADERED_TAB)) {
            return;
        }
        skies(event::accept);
    }

    private static void skies(java.util.function.Consumer<net.minecraft.world.item.ItemStack> out) {
        for (int i = 0; i < ModItems.SKY_ITEMS.size(); i++) {
            out.accept(SkyblockHolderBlockItem.create(SkyTypes.type(i), SkyblockPass.NORMAL, ModItems.SKY_ITEMS.get(i).get()));
        }
        for (ModFluids.SkyLiquid liquid : ModFluids.ALL) {
            out.accept(new net.minecraft.world.item.ItemStack(liquid.bucket.get()));
        }
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.SKY_STUDIO.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.SKY_RIFT.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.SKY_BEACON.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.SKY_FOUNTAIN.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.SKY_CRYSTAL.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.HEAT_WAND.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.WATER_FOUNTAIN.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.PLANET_GLOBE.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.AURORA_CURTAIN.get()));
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.SKY_BRUSH.get()));
        for (ModSkyShapes.Shapes shapes : ModSkyShapes.ALL) {
            out.accept(SkyBrushItem.with(new net.minecraft.world.item.ItemStack(ModItems.SKY_BRUSH.get()), shapes.sky));
        }
        for (ModSkyShapes.Kind kind : ModSkyShapes.Kind.values()) {
            for (ModSkyShapes.Shapes shapes : ModSkyShapes.ALL) {
                out.accept(new net.minecraft.world.item.ItemStack(shapes.items.get(kind).get()));
            }
        }
    }

    /** Shadered+'s tab: like with like - the guide, then each of its chapters (lights, music, ... skies). */
    private static void fillTab(java.util.function.Consumer<net.minecraft.world.item.ItemStack> out) {
        out.accept(new net.minecraft.world.item.ItemStack(ModItems.GUIDE_BOOK.get()));
        for (GuideChapters.Chapter chapter : GuideChapters.all()) {
            if (!chapter.id().equals("new")) { // (they're in their own chapters too)
                chapter.items().forEach(out);
            }
        }
    }

    /** (the skies and their liquids, for the guide's last chapter) */
    static java.util.List<net.minecraft.world.item.ItemStack> skyStacks() {
        java.util.List<net.minecraft.world.item.ItemStack> list = new java.util.ArrayList<>();
        skies(list::add);
        return list;
    }

    /** Hoppers and pipes (any mod's) put things into the singularity and take them out. */
    private static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        // (a cat bowl: hoppers and pipes top it up with fish, one at a time)
        event.registerBlock(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                (level, pos, state, be, side) -> CatBowlBlock.filler(level, pos), ModBlocks.CAT_BOWL.get());
        // (a magma basin: a hopper under it doesn't snatch up what's still melting - the basin hands it what's done)
        event.registerBlock(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                (level, pos, state, be, side) -> side == net.minecraft.core.Direction.DOWN ? net.neoforged.neoforge.items.wrapper.EmptyItemHandler.INSTANCE : null,
                ModBlocks.MAGMA_BASIN.get());
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, ModBlockEntities.SINGULARITY.get(),
                (be, side) -> be.handler);
        // (the quarry's battery - with its energy upgrade in - charged by cables)
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, ModBlockEntities.QUARRY.get(), (be, side) -> be.battery);
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, ModBlockEntities.SOLAR_COLLECTOR.get(), (be, side) -> be.handler);
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, ModBlockEntities.TESLA_COIL.get(), (be, side) -> be.handler);
        // (the quarry: what it's dug taken out by hoppers and pipes)
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, ModBlockEntities.QUARRY.get(),
                (be, side) -> be.output);
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, ModBlockEntities.CONTAINMENT_FRAME.get(),
                (be, side) -> be.handler());
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, ModBlockEntities.SPECIAL_FRAME.get(),
                (be, side) -> be.handler());
        // (the whirlpool's fluids: buckets, pipes; on its tank's frames too)
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, ModBlockEntities.WHIRLPOOL.get(),
                (be, side) -> be.handler);
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, ModBlockEntities.TANK_FRAME.get(),
                (be, side) -> be.handler());
        // (the spin pad's energy: cables and machines take it out)
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, ModBlockEntities.SPIN_PAD.get(),
                (be, side) -> be.energyHere());
        // (the power core's energy: on it, and on its chamber's frames)
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, ModBlockEntities.POWER_CORE.get(),
                (be, side) -> be.handler);
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, ModBlockEntities.CORE_FRAME.get(),
                (be, side) -> be.handler());
        // (the new machines: their energy and items, on them and on their frames)
        for (var type : java.util.List.of(ModBlockEntities.PARTICLE_ACCELERATOR.get(), ModBlockEntities.WEATHER_MACHINE.get(), ModBlockEntities.STAR_FORGE.get())) {
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, type, (be, side) -> be.size() > 0 ? be.energyHandler() : null);
            event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, type, (be, side) -> be.itemHandler());
        }
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, ModBlockEntities.MACHINE_FRAME.get(),
                (be, side) -> be.energy());
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, ModBlockEntities.MACHINE_FRAME.get(),
                (be, side) -> be.items());
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // (versus at the arcade: each frame's buttons passed straight on as they come - not waiting for the next tick)
        event.registrar("1").executesOn(net.neoforged.neoforge.network.registration.HandlerThread.NETWORK)
                .playBidirectional(ArcadeNetPayload.TYPE, ArcadeNetPayload.STREAM_CODEC, ArcadeNetPayload::handle);
        event.registrar("1").playToClient(SkyPaint.Set.TYPE, SkyPaint.Set.STREAM_CODEC, SkyPaint.Set::handle)
                .playToClient(QuarryDigPayload.TYPE, QuarryDigPayload.STREAM_CODEC, QuarryDigPayload::handle)
                .playToClient(PitSinkPayload.TYPE, PitSinkPayload.STREAM_CODEC, PitSinkPayload::handle)
                .playToClient(WideBlockEvent.TYPE, WideBlockEvent.STREAM_CODEC, WideBlockEvent::handle)
                .playBidirectional(AquariumEventPayload.TYPE, AquariumEventPayload.STREAM_CODEC, new net.neoforged.neoforge.network.handling.DirectionalPayloadHandler<>(AquariumEventPayload::toClient, AquariumEventPayload::toServer))
                .playToClient(SkyPaint.Chunk.TYPE, SkyPaint.Chunk.STREAM_CODEC, SkyPaint.Chunk::handle)
                .playToClient(StudioSkies.Sync.TYPE, StudioSkies.Sync.STREAM_CODEC, StudioSkies.Sync::handle)
                .playToClient(SkyGlow.Trail.TYPE, SkyGlow.Trail.STREAM_CODEC, SkyGlow.Trail::handle)
                .playToClient(HeatMarks.Mark.TYPE, HeatMarks.Mark.STREAM_CODEC, HeatMarks.Mark::handle)
                .playToClient(HeatMarks.Chunk.TYPE, HeatMarks.Chunk.STREAM_CODEC, HeatMarks.Chunk::handle)
                .playToServer(StudioSkies.Save.TYPE, StudioSkies.Save.STREAM_CODEC, StudioSkies.Save::handle)
                .playToServer(StudioSkies.Take.TYPE, StudioSkies.Take.STREAM_CODEC, StudioSkies.Take::handle);
        event.registrar("1").playToServer(ScanIslandPayload.TYPE, ScanIslandPayload.STREAM_CODEC, ScanIslandPayload::handle)
                .playToServer(FogAreaPayload.TYPE, FogAreaPayload.STREAM_CODEC, FogAreaPayload::handle)
                .playToServer(NeonSignPayload.TYPE, NeonSignPayload.STREAM_CODEC, NeonSignPayload::handle)
                .playToServer(TelevisionPayload.TYPE, TelevisionPayload.STREAM_CODEC, TelevisionPayload::handle)
                .playToServer(TabletPayload.TYPE, TabletPayload.STREAM_CODEC, TabletPayload::handle)
                .playToServer(LathePayload.TYPE, LathePayload.STREAM_CODEC, LathePayload::handle)
                .playToServer(PartyPayload.TYPE, PartyPayload.STREAM_CODEC, PartyPayload::handle)
                .playToServer(WindChimesPayload.TYPE, WindChimesPayload.STREAM_CODEC, WindChimesPayload::handle)
                .playBidirectional(KeyPressPayload.TYPE, KeyPressPayload.STREAM_CODEC, KeyPressPayload::handle)
                .playToServer(QuarryPayload.TYPE, QuarryPayload.STREAM_CODEC, QuarryPayload::handle)
                .playToServer(WaveMachinePayload.TYPE, WaveMachinePayload.STREAM_CODEC, WaveMachinePayload::handle)
                .playToServer(QuarryPickPayload.TYPE, QuarryPickPayload.STREAM_CODEC, QuarryPickPayload::handle)
                .playToClient(NowPlayingPayload.TYPE, NowPlayingPayload.STREAM_CODEC, NowPlayingPayload::handle)
                .playToServer(ShaderPaintPayload.TYPE, ShaderPaintPayload.STREAM_CODEC, ShaderPaintPayload::handle)
                .playToServer(EffectBlockPayload.TYPE, EffectBlockPayload.STREAM_CODEC, EffectBlockPayload::handle)
                .playToServer(ArcadeScorePayload.TYPE, ArcadeScorePayload.STREAM_CODEC, ArcadeScorePayload::handle)
                .playToServer(LightBridgeSettingsPayload.TYPE, LightBridgeSettingsPayload.STREAM_CODEC, LightBridgeSettingsPayload::handle)
                .playToServer(ClawPayloads.Play.TYPE, ClawPayloads.Play.STREAM_CODEC, ClawPayloads.Play::handle)
                .playBidirectional(ClawPayloads.State.TYPE, ClawPayloads.State.STREAM_CODEC, ClawPayloads.State::handle)
                .playToServer(TrophyClaimPayload.TYPE, TrophyClaimPayload.STREAM_CODEC, TrophyClaimPayload::handle)
                .playBidirectional(ArcadeFramePayload.TYPE, ArcadeFramePayload.STREAM_CODEC, ArcadeFramePayload::handle)
                .playBidirectional(ArcadeVersusPayload.TYPE, ArcadeVersusPayload.STREAM_CODEC, ArcadeVersusPayload::handle)
                .playToServer(ArcadeGhostPayload.TYPE, ArcadeGhostPayload.STREAM_CODEC, ArcadeGhostPayload::handle)
                .playToServer(PhotoPayloads.Take.TYPE, PhotoPayloads.Take.STREAM_CODEC, PhotoPayloads.Take::handle)
                .playToServer(PhotoPayloads.Want.TYPE, PhotoPayloads.Want.STREAM_CODEC, PhotoPayloads.Want::handle)
                .playToClient(PhotoPayloads.Picture.TYPE, PhotoPayloads.Picture.STREAM_CODEC, PhotoPayloads.Picture::handle)
                .playToServer(PhotoPayloads.Filter.TYPE, PhotoPayloads.Filter.STREAM_CODEC, PhotoPayloads.Filter::handle)
                .playToServer(PhotoPayloads.Focus.TYPE, PhotoPayloads.Focus.STREAM_CODEC, PhotoPayloads.Focus::handle)
                .playToServer(PhotoPayloads.CatPose.TYPE, PhotoPayloads.CatPose.STREAM_CODEC, PhotoPayloads.CatPose::handle)
                .playToServer(AlbumPayloads.Edit.TYPE, AlbumPayloads.Edit.STREAM_CODEC, AlbumPayloads.Edit::handle)
                .playToClient(AlbumPayloads.Open.TYPE, AlbumPayloads.Open.STREAM_CODEC, AlbumPayloads.Open::handle)
                .playToServer(AlbumPayloads.TakeFromLectern.TYPE, AlbumPayloads.TakeFromLectern.STREAM_CODEC, AlbumPayloads.TakeFromLectern::handle)
                .playToServer(TripodPayloads.Action.TYPE, TripodPayloads.Action.STREAM_CODEC, TripodPayloads.Action::handle)
                .playToClient(TripodPayloads.Shoot.TYPE, TripodPayloads.Shoot.STREAM_CODEC, TripodPayloads.Shoot::handle)
                .playToServer(PondMaterialsPayload.TYPE, PondMaterialsPayload.STREAM_CODEC, PondMaterialsPayload::handle)
                .playToServer(SolarSystemClickPayload.TYPE, SolarSystemClickPayload.STREAM_CODEC, SolarSystemClickPayload::handle)
                .playToServer(PortalCrossPayload.TYPE, PortalCrossPayload.STREAM_CODEC, PortalCrossPayload::handle)
                .playToServer(WhirlpoolPayload.TYPE, WhirlpoolPayload.STREAM_CODEC, WhirlpoolPayload::handle)
                .playToServer(PowerCorePayload.TYPE, PowerCorePayload.STREAM_CODEC, PowerCorePayload::handle)
                .playToServer(PowerCorePayload.HistoryRequest.TYPE, PowerCorePayload.HistoryRequest.STREAM_CODEC, PowerCorePayload.HistoryRequest::handle)
                .playToClient(PowerCorePayload.History.TYPE, PowerCorePayload.History.STREAM_CODEC, PowerCorePayload.History::handle)
                .playToServer(TimeCrystalPayload.TYPE, TimeCrystalPayload.STREAM_CODEC, TimeCrystalPayload::handle)
                .playToServer(GalaxyProjectorPayload.TYPE, GalaxyProjectorPayload.STREAM_CODEC, GalaxyProjectorPayload::handle)
                .playToServer(BlockSettingPayload.TYPE, BlockSettingPayload.STREAM_CODEC, BlockSettingPayload::handle)
                .playToServer(BeatLampPayload.TYPE, BeatLampPayload.STREAM_CODEC, BeatLampPayload::handle)
                .playToClient(TimeCrystalPayload.Sparkles.TYPE, TimeCrystalPayload.Sparkles.STREAM_CODEC, TimeCrystalPayload.Sparkles::handle)
                .playToServer(ElevatorPayload.TYPE, ElevatorPayload.STREAM_CODEC, ElevatorPayload::handle)
                .playToServer(ElevatorPayload.Floor.TYPE, ElevatorPayload.Floor.STREAM_CODEC, ElevatorPayload.Floor::handle)
                .playToServer(HourglassPayload.TYPE, HourglassPayload.STREAM_CODEC, HourglassPayload::handle)
                .playToServer(SpotlightPayload.TYPE, SpotlightPayload.STREAM_CODEC, SpotlightPayload::handle)
                .playToServer(SonarPayload.TYPE, SonarPayload.STREAM_CODEC, SonarPayload::handle)
                .playToServer(PhasePayload.TYPE, PhasePayload.STREAM_CODEC, PhasePayload::handle)
                .playToServer(EraseTrailPayload.TYPE, EraseTrailPayload.STREAM_CODEC, EraseTrailPayload::handle)
                .playToServer(WandBrushPayload.TYPE, WandBrushPayload.STREAM_CODEC, WandBrushPayload::handle)
                .playToClient(MoonJar.Payload.TYPE, MoonJar.Payload.STREAM_CODEC, MoonJar.Payload::handle)
                .playToClient(SunJar.Payload.TYPE, SunJar.Payload.STREAM_CODEC, SunJar.Payload::handle)
                .playToServer(SingularityPayloads.Action.TYPE, SingularityPayloads.Action.STREAM_CODEC, SingularityPayloads.Action::handle)
                .playToClient(SingularityPayloads.Contents.TYPE, SingularityPayloads.Contents.STREAM_CODEC, SingularityPayloads.Contents::handle)
                .playToClient(SingularityPayloads.Stream.TYPE, SingularityPayloads.Stream.STREAM_CODEC, SingularityPayloads.Stream::handle)
                .playToClient(TeleportPadPayloads.Menu.TYPE, TeleportPadPayloads.Menu.STREAM_CODEC, TeleportPadPayloads.Menu::handle)
                .playToServer(TeleportPadPayloads.Action.TYPE, TeleportPadPayloads.Action.STREAM_CODEC, TeleportPadPayloads.Action::handle)
                .playToClient(PortalListPayload.TYPE, PortalListPayload.STREAM_CODEC, PortalListPayload::handle)
                .playToClient(IslandMobsPayload.TYPE, IslandMobsPayload.STREAM_CODEC, IslandMobsPayload::handle)
                .playToClient(com.example.skyblocks.portal.PortalSkiesPayload.TYPE,
                        com.example.skyblocks.portal.PortalSkiesPayload.STREAM_CODEC,
                        com.example.skyblocks.portal.PortalSkiesPayload::handle);
    }
}
