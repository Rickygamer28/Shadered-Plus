package com.example.skyblocks.client;

import com.example.skyblocks.EnergyCellBlockEntity;
import com.example.skyblocks.ParticleAcceleratorBlockEntity;
import com.example.skyblocks.QuarryBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SolarCollectorBlockEntity;
import com.example.skyblocks.TeslaCoilBlock;
import com.example.skyblocks.WeatherMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The render test's second round of machines and energy (RenderTest): solar collectors by day and night, energy cells
 * from empty to full, a charged tesla coil beside a plain one, a time crystal slowing falling sand, an accelerator's
 * collision tracks, a quarry's progress map with its ores, and a weather machine's daily plan.
 */
final class EnergyTwoTest {
    private EnergyTwoTest() {}

    private static final String[] MODES = {"en2solar", "en2cells", "en2tesla", "en2slow", "en2tracks", "en2quarry", "en2plan"};
    private static String mode = "";
    static final BlockPos ACCEL = new BlockPos(3620, -60, 6), QUARRY = new BlockPos(3640, -60, 6), WEATHER = new BlockPos(3652, -60, 6),
            TESLA = new BlockPos(3580, -60, 6);
    private static final BlockPos[] SOLARS = {new BlockPos(3556, -60, 6), new BlockPos(3558, -60, 6), new BlockPos(3560, -60, 6)};
    private static final BlockPos[] CELLS = {new BlockPos(3561, -60, 6), new BlockPos(3566, -60, 6), new BlockPos(3568, -60, 6), new BlockPos(3570, -60, 6),
            new BlockPos(3572, -60, 6)};
    private static final AABB AREA = new AABB(3550, -64, -10, 3660, -30, 24);

    private static String[] ring(BlockPos c, String nbt) {
        int[][] at = {{-3, -1}, {-3, 0}, {-3, 1}, {-2, -2}, {-2, 2}, {-1, -3}, {-1, 3}, {0, -3}, {0, 3}, {1, -3}, {1, 3}, {2, -2}, {2, 2}, {3, -1}, {3, 0}, {3, 1}};
        String[] out = new String[at.length + 1];
        for (int i = 0; i < at.length; i++) {
            out[i] = "setblock " + (c.getX() + at[i][0]) + " " + c.getY() + " " + (c.getZ() + at[i][1]) + " skyblocks:accelerator_frame";
        }
        out[at.length] = "setblock " + c.getX() + " " + c.getY() + " " + c.getZ() + " skyblocks:particle_accelerator" + nbt;
        return out;
    }

    /** The quarry's area made again (stone, ores in it), the quarry afresh: it would have dug it all since the scene was built. */
    private static final String[] QUARRY_AREA = {
            "setblock 3640 -60 6 minecraft:air", "fill 3636 -63 6 3646 -61 14 minecraft:stone", "fill 3636 -60 7 3646 -60 14 minecraft:air",
            "setblock 3639 -62 9 minecraft:diamond_ore", "setblock 3641 -63 10 minecraft:gold_ore", "setblock 3642 -61 8 minecraft:iron_ore",
            "setblock 3640 -62 11 minecraft:redstone_ore", "setblock 3643 -63 12 minecraft:lapis_ore", "setblock 3638 -61 12 minecraft:emerald_ore",
            "setblock 3640 -60 6 skyblocks:quarry[facing=south]{running:1b,area:[I;6,6,5],fe:1000000,show:1b,"
                    + "upgrades:{Size:6,Items:[{Slot:0,id:\"skyblocks:quarry_ore_radar_upgrade\",count:1}]}}",
    };

    static final String[] SCENE;

    static {
        java.util.List<String> s = new java.util.ArrayList<>(java.util.List.of(
                "forceload add 3550 -10 3660 24",
                "fill 3550 -61 -10 3660 -61 24 minecraft:smooth_stone", "fill 3550 -60 -10 3660 -30 24 minecraft:air",
                // three solar collectors, the last charging an energy cell beside it
                "setblock 3556 -60 6 skyblocks:solar_collector", "setblock 3558 -60 6 skyblocks:solar_collector", "setblock 3560 -60 6 skyblocks:solar_collector",
                "setblock 3561 -60 6 skyblocks:energy_cell",
                // energy cells: empty, under a third, two thirds, full (giving out of its top and east side)
                "setblock 3566 -60 6 skyblocks:energy_cell", "setblock 3568 -60 6 skyblocks:energy_cell{energy:150000}",
                "setblock 3570 -60 6 skyblocks:energy_cell{energy:350000}", "setblock 3572 -60 6 skyblocks:energy_cell[out_up=true,out_east=true]{energy:500000}",
                // a tesla coil charged with energy, a plain one; a tough zombie 6.5 blocks from the charged one
                "setblock 3580 -60 6 skyblocks:tesla_coil{energy:100000}", "setblock 3586 -60 6 skyblocks:tesla_coil",
                // a time crystal slowing time (/8, 4 blocks round)
                "setblock 3600 -60 6 skyblocks:time_crystal{speed:3,radius:0,slow:1b}",
                // a weather machine with two masts, its daily plan on
                "setblock 3652 -59 6 skyblocks:weather_mast", "setblock 3652 -58 6 skyblocks:weather_mast",
                "setblock 3652 -60 6 skyblocks:weather_machine{plan:1b,plan_slots:[I;2,1,3,0]}"));
        s.addAll(java.util.List.of(ring(ACCEL, "{energy:4000000}")));
        s.addAll(java.util.List.of(QUARRY_AREA));
        SCENE = s.toArray(new String[0]);
    }

    static String setup(Minecraft mc, String where) {
        if (!mode.isEmpty()) {
            MachineRenderers.Accelerator.testAge = -1;
            mc.options.hideGui = true;
            if (mode.equals("en2plan") && mc.screen != null) mc.setScreen(null);
        }
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        mc.options.hideGui = !mode.equals("en2plan");
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                switch (m) {
                    case "en2tesla" -> {
                        run(server, "kill @e[tag=en2z]");
                        run(server, "summon minecraft:zombie 3580.5 -60 12.5 {NoAI:1b,Silent:1b,Tags:[\"en2z\"],PersistenceRequired:1b,Health:1000f,"
                                + "attributes:[{id:\"minecraft:generic.max_health\",base:1000}]}");
                    }
                    case "en2slow" -> run(server, "kill @e[type=falling_block,x=3590,y=-64,z=-4,dx=30,dy=30,dz=20]");
                    case "en2quarry" -> {
                        for (String c : QUARRY_AREA) run(server, c);
                    }
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput().withPermission(4), command);
    }

    private static Entity tagged(ServerLevel lvl, String tag) {
        return lvl.getEntities((Entity) null, AREA, e -> e.getTags().contains(tag)).stream().findFirst().orElse(null);
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        if (m.equals("en2tracks") && ticks == 99 && mc.level != null && mc.level.getBlockEntity(ACCEL) instanceof ParticleAcceleratorBlockEntity pa) {
            pa.flashAt = System.currentTimeMillis(); // (a collision two seconds ago: its tracks on the floor)
            MachineRenderers.Accelerator.testAge = 2.1F;
            pa.flashKind = 1;
            pa.clientSparked = true;
            pa.clientSmashed = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD);
            pa.clientMade = net.minecraft.world.item.ItemStack.EMPTY;
        }
        if (m.equals("en2quarry") && ticks == 98 && mc.level != null && mc.level.getBlockEntity(QUARRY) instanceof QuarryBlockEntity cq) {
            SkyBlocksMod.LOGGER.info("Shadered+ render test: quarry map (client) at {}: {}", spot, QuarryMap.debug(cq));
        }
        if (m.equals("en2plan") && ticks == 20 && mc.player != null && mc.gameMode != null) {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(WEATHER), Direction.NORTH, WEATHER, false));
        }
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "en2solar" -> {
                    if (ticks == 99) {
                        StringBuilder b = new StringBuilder();
                        for (BlockPos p : SOLARS) {
                            if (lvl.getBlockEntity(p) instanceof SolarCollectorBlockEntity sc) b.append(sc.rate()).append("/t ").append(sc.stored()).append(" ");
                        }
                        int cell = lvl.getBlockEntity(CELLS[0]) instanceof EnergyCellBlockEntity c ? c.stored() : -1;
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: solar at {}: {}; cell beside {}", spot, b, cell);
                    }
                }
                case "en2cells" -> {
                    if (ticks == 99) {
                        StringBuilder b = new StringBuilder();
                        for (BlockPos p : CELLS) {
                            b.append(lvl.getBlockEntity(p) instanceof EnergyCellBlockEntity c ? c.stored() : -1).append("(")
                                    .append(lvl.getBlockState(p).getAnalogOutputSignal(lvl, p)).append(") ");
                        }
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: energy cells at {}: {}", spot, b);
                    }
                }
                case "en2tesla" -> {
                    if (ticks == 99) {
                        Entity z = tagged(lvl, "en2z");
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: tesla at {}: charged {}, zombie health {}", spot,
                                lvl.getBlockState(TESLA).getValue(TeslaCoilBlock.CHARGED), z instanceof LivingEntity le ? le.getHealth() : -1);
                    }
                }
                case "en2slow" -> {
                    if (ticks == 50) {
                        run(server, "summon minecraft:falling_block 3601.5 -54 6.5 {BlockState:{Name:\"minecraft:orange_concrete_powder\"},Time:1,Tags:[\"en2in\"]}");
                        run(server, "summon minecraft:falling_block 3608.5 -54 6.5 {BlockState:{Name:\"minecraft:lime_concrete_powder\"},Time:1,Tags:[\"en2out\"]}");
                    } else if (ticks == 99) {
                        Entity in = tagged(lvl, "en2in"), out = tagged(lvl, "en2out");
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: slow field at {}: sand inside at {}, outside at {}", spot,
                                in == null ? "landed" : String.format("%.2f", in.getY()), out == null ? "landed" : String.format("%.2f", out.getY()));
                    }
                }
                case "en2quarry" -> {
                    if (ticks == 99 && lvl.getBlockEntity(QUARRY) instanceof QuarryBlockEntity q) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: quarry map at {}: status {}, layer {}, row {}, dug {}, radar {}", spot, q.status(), q.layer(), q.row(), q.mined(), q.radar());
                    }
                }
                case "en2plan" -> {
                    if (ticks == 99 && lvl.getBlockEntity(WEATHER) instanceof WeatherMachineBlockEntity wm) {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: weather plan at {}: formed {}, plan {}, mode {}, slot now {}, signal {}", spot, wm.size(), wm.plan(),
                                wm.mode(), WeatherMachineBlockEntity.slotNow(lvl), lvl.getBlockState(WEATHER).getAnalogOutputSignal(lvl, WEATHER));
                    }
                }
                default -> {}
            }
        });
    }
}
