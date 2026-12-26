package com.example.skyblocks.client;

import com.example.skyblocks.CoreMonitorBlockEntity;
import com.example.skyblocks.CoreNetworks;
import com.example.skyblocks.PowerCoreBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The render test's power core spots (RenderTest): two cores linked (one full-ish, one empty: they even out) and a core
 * monitor showing the first; its graph, its network page, charging turned on; the monitor's screen, opened the real way.
 */
final class PowerTest {
    private PowerTest() {}

    static final BlockPos A = new BlockPos(1950, -60, 0), B = new BlockPos(1956, -60, 0), MONITOR = new BlockPos(1953, -59, -2);
    private static String mode = "";

    /** Scene step "#cores": the two cores, linked; the monitor showing the first. */
    static boolean special(MinecraftServer server, ServerLevel lvl, String[] a) {
        if (!a[0].equals("#cores")) {
            return false;
        }
        lvl.setBlock(A, com.example.skyblocks.ModBlocks.POWER_CORE.get().defaultBlockState(), 3);
        lvl.setBlock(B, com.example.skyblocks.ModBlocks.POWER_CORE.get().defaultBlockState(), 3);
        lvl.setBlock(MONITOR, com.example.skyblocks.ModBlocks.CORE_MONITOR.get().defaultBlockState()
                .setValue(com.example.skyblocks.CoreMonitorBlock.FACING, Direction.SOUTH), 3);
        if (lvl.getBlockEntity(A) instanceof PowerCoreBlockEntity core) {
            core.testHistory(700_000_000L);
        }
        if (lvl.getBlockEntity(B) instanceof PowerCoreBlockEntity core) {
            core.setSkin(3);
        }
        CoreNetworks.get(server).link(GlobalPos.of(Level.OVERWORLD, A), GlobalPos.of(Level.OVERWORLD, B));
        if (lvl.getBlockEntity(MONITOR) instanceof CoreMonitorBlockEntity m) {
            m.setCore(GlobalPos.of(Level.OVERWORLD, A));
        }
        return true;
    }

    static String setup(Minecraft mc, String where) {
        if (mc.screen instanceof PowerCoreScreen || mc.screen instanceof CoreMonitorScreen) {
            mc.setScreen(null);
        }
        mode = "";
        String[] w = where.split(" ");
        if (!w[0].equals("coreview") && !w[0].equals("coregraph") && !w[0].equals("corenet") && !w[0].equals("monitorui")) {
            return where;
        }
        mode = w[0];
        mc.options.hideGui = mode.equals("coreview");
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty() || mc.player == null || mc.gameMode == null) {
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (ticks == 20 && (mode.equals("coregraph") || mode.equals("corenet"))) {
            if (mode.equals("corenet") && server != null) {
                server.execute(() -> CoreNetworks.get(server).toggleCharging(server.getPlayerList().getPlayers().get(0).getUUID(), GlobalPos.of(Level.OVERWORLD, A)));
            }
            PowerCoreScreen.open(A);
            if (mc.screen instanceof PowerCoreScreen s) {
                s.showPage(mode.equals("coregraph") ? 2 : 3);
            }
        }
        if (ticks == 20 && mode.equals("monitorui")) {
            var r = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(MONITOR), Direction.SOUTH, MONITOR, false));
            SkyBlocksMod.LOGGER.info("Shadered+ render test: core monitor used at {}: {} screen {}", spot, r, mc.screen instanceof CoreMonitorScreen);
        }
        if (ticks == 99 && server != null) {
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                if (lvl.getBlockEntity(A) instanceof PowerCoreBlockEntity a && lvl.getBlockEntity(B) instanceof PowerCoreBlockEntity b
                        && lvl.getBlockEntity(MONITOR) instanceof CoreMonitorBlockEntity m) {
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: cores at {}: {} and {} (network {}), monitor status {} reads {} with {} points",
                            spot, a.energy(), b.energy(), CoreNetworks.get(server).netOf(GlobalPos.of(Level.OVERWORLD, A)), m.status(), m.energy(), m.recent().length);
                }
            });
        }
    }
}
