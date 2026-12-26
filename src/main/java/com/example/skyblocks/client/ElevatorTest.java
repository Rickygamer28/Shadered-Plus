package com.example.skyblocks.client;

import com.example.skyblocks.ElevatorBaseBlockEntity;
import com.example.skyblocks.ElevatorCabinEntity;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The render test's elevator spots for named and private floors, the floor list and stopping on the way (RenderTest):
 * the first elevator's floors named (its top one private, someone else's), seen from its cabin and its buttons; its floor
 * list opened at a call panel the real way; sent to the top and then asked for the middle as it rises - it stops there.
 */
final class ElevatorTest {
    private ElevatorTest() {}

    private static final BlockPos BASE = new BlockPos(700, -61, 0), PANEL = new BlockPos(702, -60, 1);
    private static String mode = "";

    private static ElevatorBaseBlockEntity base(MinecraftServer server) {
        return server.overworld().getBlockEntity(BASE) instanceof ElevatorBaseBlockEntity be ? be : null;
    }

    static String setup(Minecraft mc, String where) {
        if (mc.screen instanceof ElevatorFloorsScreen) {
            mc.setScreen(null);
        }
        mode = "";
        String[] w = where.split(" ");
        if (!w[0].equals("elevnames") && !w[0].equals("elevlist") && !w[0].equals("elevway")) {
            return where;
        }
        mode = w[0];
        apply(mc);
        mc.options.hideGui = !mode.equals("elevlist");
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    /** Its floors named, the top one private, the list on or off (again a little later: its floors found by then). */
    private static void apply(Minecraft mc) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                ElevatorBaseBlockEntity be = base(server);
                if (be == null) {
                    return;
                }
                int[] f = be.floors();
                String[] names = {"Lobby", "Mines", "Sky Garden"};
                for (int i = 0; i < f.length && i < names.length; i++) {
                    be.setName(f[i], names[i]);
                }
                if (f.length > 2 && be.lock(2) == null) {
                    be.setLockedTo(java.util.UUID.nameUUIDFromBytes("test".getBytes()), "Alex", 2);
                }
                if (be.floorList() != mode.equals("elevlist")) {
                    be.toggleFloorList();
                }
                server.getPlayerList().getPlayers().get(0).setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                be.floorsChanged();
                SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator floors {} named, top private, list {}, panels {}", f.length, be.floorList(), be.panels().length);
            });
        }
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty() || mc.player == null || mc.gameMode == null) {
            return;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (ticks == 10) {
            apply(mc);
        }
        switch (mode) {
            case "elevlist" -> {
                if (ticks == 20) {
                    var r = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(PANEL), Direction.WEST, PANEL, false));
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator panel used at {}: {} list open {}", spot, r, mc.screen instanceof ElevatorFloorsScreen);
                }
            }
            case "elevway" -> {
                if (server == null) {
                    return;
                }
                if (ticks == 20) {
                    server.execute(() -> {
                        ElevatorBaseBlockEntity be = base(server);
                        if (be != null) {
                            be.call(2);
                        }
                    });
                }
                if (ticks == 35) {
                    server.execute(() -> {
                        ElevatorBaseBlockEntity be = base(server);
                        if (be != null) {
                            be.call(1); // (asked for as it passes on its way up: it stops there first)
                        }
                    });
                }
                if (ticks == 50 || ticks == 95) {
                    server.execute(() -> {
                        ElevatorBaseBlockEntity be = base(server);
                        ElevatorCabinEntity c = be == null ? null : be.cabin();
                        if (c != null) {
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: elevator on the way at {} tick {}: at {} going to {} moving {}, floors {} still asked for {}",
                                    spot, ticks, String.format("%.2f", c.landing()), c.target(), c.moving(), java.util.Arrays.toString(be.floors()), be.stopsForTest());
                        }
                    });
                }
            }
            default -> {
            }
        }
    }
}
