package com.example.skyblocks.client;

import com.example.skyblocks.client.island.IslandScannerScreen;
import com.example.skyblocks.island.IslandScannerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Client-only actions called from common code (only ever run on the client, so servers never load this class). */
public final class ClientAccess {

    public static void openIslandScanner(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof IslandScannerBlockEntity scanner) {
            mc.setScreen(new IslandScannerScreen(pos, scanner.size(), scanner.above(), scanner.depth(), scanner.showArea()));
        }
    }

    public static void openSkyStudio(BlockPos pos) {
        Minecraft.getInstance().setScreen(new SkyStudioScreen(pos));
    }

    public static void openFogMachine(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof com.example.skyblocks.FogMachineBlockEntity machine) {
            mc.setScreen(new FogMachineScreen(pos, machine.front(), machine.back(), machine.left(), machine.right(), machine.height(), machine.showArea(), machine.bursts(), machine.timer()));
        }
    }

    /** An aquarium tapped or fed (by someone near): its fish answer. */
    public static void aquariumEvent(net.minecraft.core.BlockPos pos, int kind, float x, float y, float z, int seed) {
        var level = Minecraft.getInstance().level;
        var block = level == null ? null : level.getBlockState(pos).getBlock();
        if (block instanceof com.example.skyblocks.JellyfishTankBlock) { // (the jellyfish tank, the small tanks: theirs)
            if (kind == 0) JellyTankRenderer.tap(level, pos, x, y, z);
            return;
        }
        if (block instanceof com.example.skyblocks.KoiPondBlock) {
            if (kind == 1) KoiPondRenderer.food(level, pos, x, z, seed);
            return;
        }
        if (block instanceof com.example.skyblocks.SmallTankBlock) {
            SmallTankRenderer.event(level, pos, kind, x, y, z, seed);
            return;
        }
        AquariumRenderer.event(pos, kind, x, y, z, seed);
    }

    public static void openAquarium(boolean ocean, boolean deep, int theme) {
        Minecraft.getInstance().setScreen(new AquariumScreen(ocean, deep, theme));
    }

    /** An aquarium lid clicked: its tank's new light, said over the hotbar. */
    public static void showAquariumLight(int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("screen.skyblocks.aquarium_light").append(": ")
                    .append(net.minecraft.network.chat.Component.translatable("screen.skyblocks.aquarium_light." + AquariumSettings.LIGHTS[light])
                            .withStyle(net.minecraft.ChatFormatting.AQUA)), true);
        }
    }

    public static void openGuide() {
        Minecraft.getInstance().setScreen(new GuideScreen());
    }

    /** Someone's game on an arcade cabinet's screen (or their stopping). */
    public static void arcadeFrame(com.example.skyblocks.ArcadeFramePayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(p.pos()) instanceof com.example.skyblocks.TelevisionBlockEntity) {
            // (a game on a monitor: its picture there - not for whoever's playing it, who draws their own)
            if (mc.player != null && p.name().equals(mc.player.getGameProfile().getName())) return;
            if (p.picture().length == 0) {
                MonitorGames.stop(p.pos());
                return;
            }
            int[] picture = ArcadePicture.decode(p.picture(), p.w(), p.h());
            if (picture != null) MonitorGames.show(p.pos(), picture, p.w(), p.h(), p.game(), p.score(), p.name());
            ArcadeSounds.playAt(p.pos(), p.sounds());
            return;
        }
        if (mc.level != null && mc.level.getBlockEntity(p.pos()) instanceof com.example.skyblocks.ArcadeBlockEntity be) {
            int[] picture = p.picture().length == 0 ? null : ArcadePicture.decode(p.picture(), p.w(), p.h());
            if (picture != null || p.picture().length == 0) { // (one that didn't come right: the last one stays)
                be.livePicture = picture;
                be.liveW = p.w();
                be.liveH = p.h();
            }
            be.liveInput = p.input();
            if (picture != null) ArcadeRenderer.LIVE.add(p.pos().immutable());
            else if (p.picture().length == 0) ArcadeRenderer.LIVE.remove(p.pos());
            be.liveGame = p.game();
            be.liveScore = p.score();
            be.liveName = p.name();
            be.liveAt = mc.level.getGameTime();
            // its sounds, from the cabinet (not for whoever's playing it: they've heard them already)
            if (mc.player != null && !p.name().equals(mc.player.getGameProfile().getName())) ArcadeSounds.playAt(p.pos(), p.sounds());
        }
    }

    public static void openWaveMachine(net.minecraft.core.BlockPos pos) {
        Minecraft.getInstance().setScreen(new WaveMachineScreen(pos));
    }

    /** Wind chimes hit (WindChimesBlock's block event): all their tubes rung in a sweep. */
    public static void chimesSweep(net.minecraft.core.BlockPos pos, int velocity) {
        if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getBlockEntity(pos) instanceof com.example.skyblocks.WindChimesBlockEntity be) {
            com.example.skyblocks.client.chimes.ChimesSound.sweep(be, velocity);
        }
    }

    public static void openWindChimes(net.minecraft.core.BlockPos pos) {
        Minecraft.getInstance().setScreen(new WindChimesScreen(pos));
    }

    public static void openShaderPaint(net.minecraft.core.BlockPos pos) {
        Minecraft.getInstance().setScreen(new ShaderPaintScreen(pos));
    }

    public static void openClawMachine(net.minecraft.core.BlockPos pos) {
        Minecraft.getInstance().setScreen(new ClawScreen(pos));
    }

    public static void openLightBridge(net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof com.example.skyblocks.LightBridgeEmitterBlockEntity be) {
            mc.setScreen(new LightBridgeScreen(pos, be));
        }
    }

    /** A teleport pad's menu, from the server: opened, or brought up to date if it's open. */
    public static void teleportMenu(com.example.skyblocks.TeleportPadPayloads.Menu p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TeleportPadScreen s && s.pos().equals(p.pos())) {
            s.update(p);
        } else {
            mc.setScreen(new TeleportPadScreen(p));
        }
    }

    /** This client's own player. */
    @org.jetbrains.annotations.Nullable
    public static net.minecraft.world.entity.player.Player player() {
        return Minecraft.getInstance().player;
    }

    /** Someone's claw on a claw machine. */
    public static void clawState(com.example.skyblocks.ClawPayloads.State p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(p.pos()) instanceof com.example.skyblocks.ClawMachineBlockEntity be) {
            be.liveX = p.x() / 1000.0F;
            be.liveZ = p.z() / 1000.0F;
            be.liveOpen = p.depth() < 2000;
            be.liveDepth = (p.depth() % 2000) / 1000.0F;
            be.liveHolding = p.holding();
            be.liveAt = mc.level.getGameTime();
        }
    }

    /** Versus at the arcade: a match starting at the cabinet you're at, or ending. */
    public static void arcadeVersus(com.example.skyblocks.ArcadeVersusPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.kind() == com.example.skyblocks.ArcadeVersusPayload.START) {
            if (mc.screen instanceof ArcadeScreen s && s.pos().equals(p.pos())) {
                s.startVersus(p);
            } else { // (not at it any more)
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(com.example.skyblocks.ArcadeVersusPayload.of(
                        com.example.skyblocks.ArcadeVersusPayload.LEAVE, p.pos(), p.match()));
            }
        } else if (p.kind() == com.example.skyblocks.ArcadeVersusPayload.END && mc.screen instanceof ArcadeScreen s) {
            s.endVersus(p);
        }
    }

    public static void openArcade(net.minecraft.core.BlockPos pos) {
        Minecraft.getInstance().setScreen(new ArcadeScreen(pos));
    }

    public static void openEffectBlock(net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof com.example.skyblocks.EffectBlockEntity be) {
            mc.setScreen(new EffectBlockScreen(pos, be.settings()));
        }
    }

    public static void nowPlaying(com.example.skyblocks.NowPlayingPayload p) {
        com.example.skyblocks.client.tv.Pockets.heard(p);
    }

    public static void openTablet(net.minecraft.world.InteractionHand hand) {
        Minecraft.getInstance().setScreen(TelevisionScreen.tablet(hand));
    }

    public static void openTelevision(net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof com.example.skyblocks.TelevisionBlockEntity) {
            mc.setScreen(new TelevisionScreen(pos));
        }
    }

    /** The nearest gaming monitor's (or, none, television's) wall within 8 blocks: its first block; null if none. */
    @org.jetbrains.annotations.Nullable
    public static net.minecraft.core.BlockPos nearestScreen(net.minecraft.core.BlockPos from) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        net.minecraft.core.BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(from.offset(-8, -4, -8), from.offset(8, 4, 8))) {
            net.minecraft.world.level.block.state.BlockState st = mc.level.getBlockState(p);
            if (!(st.getBlock() instanceof com.example.skyblocks.TelevisionBlock) || st.getBlock() instanceof com.example.skyblocks.ProjectorBlock) continue;
            double d = p.distSqr(from) + (st.is(com.example.skyblocks.ModBlocks.GAMING_MONITOR.get()) ? 0 : 1000); // (monitors first)
            if (d < bestD) {
                bestD = d;
                best = p.immutable();
            }
        }
        return best == null ? null : com.example.skyblocks.TelevisionBlock.anchor(mc.level, best);
    }

    /** The window of the nearest gaming monitor (or, none, television) within 8 blocks - its wall's. */
    public static void openNearestScreen(net.minecraft.core.BlockPos from) {
        net.minecraft.core.BlockPos at = nearestScreen(from);
        Minecraft mc = Minecraft.getInstance();
        if (at == null) {
            if (mc.player != null) mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.no_monitor"), true);
            return;
        }
        openTelevision(at);
    }

    /** Choosing what a Record Lathe cuts. */
    public static void openLathe(net.minecraft.core.BlockPos pos) {
        Minecraft.getInstance().setScreen(new com.example.skyblocks.client.tv.LatheScreen(pos));
    }

    /** A Gaming Keyboard's search, for the nearest monitor. */
    public static void openSearch(net.minecraft.core.BlockPos from, boolean songs) {
        net.minecraft.core.BlockPos at = nearestScreen(from);
        Minecraft mc = Minecraft.getInstance();
        if (at == null) {
            if (mc.player != null) mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.no_monitor"), true);
            return;
        }
        var screen = new com.example.skyblocks.client.tv.SearchScreen(at, songs);
        screen.keyboard = from; // (its keys lighting up as you type)
        mc.setScreen(screen);
    }

    public static void openNeonSign(net.minecraft.core.BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof com.example.skyblocks.NeonSignBlockEntity sign) {
            mc.setScreen(new NeonSignScreen(pos, sign.text(), sign.colour(), sign.mode() | (sign.outline() ? com.example.skyblocks.NeonSignBlockEntity.OUTLINE_BIT : 0), sign.size(), sign.background(),
                    sign.font(), sign.colour2()));
        }
    }

    /** A block's settings screen (BlockSettings). */
    /** A rain glass's patter (RainGlassBlock.animateTick): started if none's playing near it. */
    public static void rainGlassPatter(BlockPos pos) {
        RainGlassPatter.near(pos);
    }

    /** A block event with its whole number (WideBlockEvent): run as a block event is, by the block there. */
    public static void wideBlockEvent(BlockPos pos, int id, int param) {
        net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null && level.isLoaded(pos)) {
            level.getBlockState(pos).triggerEvent(level, pos, id, param);
        }
    }

    /** A tesla coil's bolt to a lightning rod (TeslaCoilBlock): drawn bright for a moment. */
    public static void teslaStrike(BlockPos coil, BlockPos rod) {
        TeslaCoilRenderer.strike(coil, rod);
    }

    public static void openSettings(BlockPos pos) {
        BlockSettingsScreen.open(pos);
    }

    public static void openVanillaPond(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockEntity(pos) instanceof com.example.skyblocks.KoiPondBlockEntity pond) {
            mc.setScreen(new VanillaPondScreen(pos, pond.rim(), pond.floor()));
        }
    }

    private ClientAccess() {}

    /** A photo's picture came (PhotoPayloads.Picture). */
    public static void photo(int id, byte[] data) {
        PhotoCache.received(id, data);
    }

    /** A photo album in hand: opened (AlbumItem). */
    public static void openAlbum(net.minecraft.world.InteractionHand hand) {
        Minecraft.getInstance().setScreen(new AlbumScreen(hand, null, null));
    }

    /** The album on a lectern: opened to look through (AlbumPayloads.Open). */
    public static void openAlbumOnLectern(net.minecraft.core.BlockPos pos, com.example.skyblocks.ModComponents.Album album) {
        Minecraft.getInstance().setScreen(new AlbumScreen(null, pos, album));
    }

    /** A tripod's settings (TripodBlock: sneak + empty hand). */
    public static void openTripod(net.minecraft.core.BlockPos pos) {
        Minecraft.getInstance().setScreen(new TripodScreen(pos));
    }

    /** A tripod's gone off for us: its picture (TripodPayloads.Shoot). */
    public static void tripodShoot(net.minecraft.core.BlockPos pos, double x, double y, double z, float yaw, float pitch, int filter, int shape, int part) {
        CameraClient.takeFromTripod(pos, new net.minecraft.world.phys.Vec3(x, y, z), yaw, pitch, filter, shape, part);
    }

    /** The camera's button: take a photo of the view on the next frame (CameraItem). */
    public static void takePhoto() {
        CameraClient.take();
    }

    /** A jellyfish tank fed (its lower block): the food sprinkled in, for its shader. */
    public static void feedJellies(net.minecraft.core.BlockPos pos, int seed) {
        JellyTankRenderer.feed(pos, seed);
    }
}
