package com.example.skyblocks.client;

import com.example.skyblocks.BambooSpoutBlock;
import com.example.skyblocks.DarkFountainBlock;
import com.example.skyblocks.FountainBlock;
import com.example.skyblocks.KoiPondBlock;
import com.example.skyblocks.ModBlocks;
import com.example.skyblocks.PondBridgeBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.WaterCausticsBlock;
import com.example.skyblocks.WaterCausticsBlockEntity;
import com.example.skyblocks.WaterfallBlock;
import com.example.skyblocks.WaterfallBlockEntity;
import com.example.skyblocks.WhirlpoolBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The render test's water and tanks upgrades (RenderTest): the jellyfish flinching and pulsing to music, the small tanks'
 * food and taps, the koi fed and leaping, the ducks coming for seeds, a frog's firefly, the hot spring's glow, the
 * fountains' shows, lights and a wish, the dark fountain's settings, the waterfalls (wide, a sky, a rainbow), the
 * whirlpools' streams, the bamboo spout's pulse and scare, the caustics' colours and ceiling, the bridge's wood and
 * lanterns, and a settings screen.
 */
final class GroupOneTest {
    private GroupOneTest() {}

    static final BlockPos JELLY = new BlockPos(2, -60, 0), TALL_TANK = new BlockPos(0, -58, 43), BOWL = new BlockPos(-3, -60, 42);
    static final BlockPos KOI = new BlockPos(-5, -61, 21), FOUNTAIN = new BlockPos(1198, -60, -2), SKY_FOUNTAIN = new BlockPos(1201, -60, -2);
    static final BlockPos DARK = new BlockPos(518, -60, 0), POOL = new BlockPos(58, -60, -14), TANK = new BlockPos(62, -58, -23);
    static final BlockPos FALLS = new BlockPos(2101, -52, -1), SPOUT = new BlockPos(2110, -60, 0), LAMP = new BlockPos(2111, -60, 0);
    static final BlockPos CAUSTICS = new BlockPos(2120, -60, 0), CAUSTICS2 = new BlockPos(2122, -60, 0), BRIDGE = new BlockPos(2130, -60, 1);
    private static String mode = "";
    private static boolean lampLit;
    private static net.minecraft.world.phys.Vec3 pigFrom;

    private static final String[] MODES = {"g1jelly", "g1tanks", "g1bowl", "g1koi", "g1ducks", "g1frog", "g1warm", "g1fountain", "g1coin", "g1dark", "g1darkoff",
            "g1falls", "g1pour", "g1bamboo", "g1caustic", "g1bridge", "g1settings"};

    /** Scene steps: "#g1falls" (a wall, three waterfalls), "#g1bamboo", "#g1caustics", "#g1bridge". */
    static boolean special(MinecraftServer server, ServerLevel lvl, String[] a) {
        switch (a[0]) {
            case "#g1falls" -> {
                for (int x = 2098; x <= 2108; x++) {
                    for (int y = -60; y <= -50; y++) {
                        lvl.setBlock(new BlockPos(x, y, 0), Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), 3);
                    }
                    lvl.setBlock(new BlockPos(x, -61, -1), Blocks.STONE.defaultBlockState(), 3);
                }
                BlockState fall = ModBlocks.WATERFALL.get().defaultBlockState().setValue(WaterfallBlock.FACING, Direction.NORTH);
                lvl.setBlock(FALLS, fall, 3);
                lvl.setBlock(FALLS.east(3), fall.setValue(WaterfallBlock.WIDTH, 2), 3);
                lvl.setBlock(FALLS.east(6), fall.setValue(WaterfallBlock.WIDTH, 0), 3);
                if (lvl.getBlockEntity(FALLS.east(6)) instanceof WaterfallBlockEntity w) {
                    w.setSky(com.noodlegamer76.shadered.client.util.SkyblockType.values()[0]);
                }
                return true;
            }
            case "#g1bamboo" -> {
                lvl.setBlock(SPOUT.offset(0, -1, -1), ModBlocks.KOI_POND.get().defaultBlockState(), 3);
                lvl.setBlock(SPOUT.below(), Blocks.STONE.defaultBlockState(), 3);
                lvl.setBlock(LAMP.below(), Blocks.STONE.defaultBlockState(), 3);
                lvl.setBlock(SPOUT, ModBlocks.BAMBOO_SPOUT.get().defaultBlockState().setValue(BambooSpoutBlock.FACING, Direction.NORTH)
                        .setValue(BambooSpoutBlock.INTERVAL, 0).setValue(BambooSpoutBlock.PULSE, true).setValue(BambooSpoutBlock.SCARE, true), 3);
                lvl.setBlock(LAMP, Blocks.REDSTONE_LAMP.defaultBlockState(), 3);
                return true;
            }
            case "#g1caustics" -> {
                for (int x = 2117; x <= 2125; x++) {
                    for (int z = -2; z <= 3; z++) {
                        lvl.setBlock(new BlockPos(x, -56, z), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
                    }
                }
                lvl.setBlock(CAUSTICS, ModBlocks.WATER_CAUSTICS.get().defaultBlockState().setValue(WaterCausticsBlock.TINT, 1).setValue(WaterCausticsBlock.CEILING, true), 3);
                lvl.setBlock(CAUSTICS2, ModBlocks.WATER_CAUSTICS.get().defaultBlockState().setValue(WaterCausticsBlock.TINT, 3).setValue(WaterCausticsBlock.SPEED, 2), 3);
                if (lvl.getBlockEntity(CAUSTICS) instanceof WaterCausticsBlockEntity be) be.setHeld(new ItemStack(Items.SAND));
                if (lvl.getBlockEntity(CAUSTICS2) instanceof WaterCausticsBlockEntity be) be.setHeld(new ItemStack(Items.STONE_BRICKS));
                return true;
            }
            case "#g1bridge" -> {
                for (int x = 2130; x <= 2134; x++) {
                    for (int z = 0; z <= 2; z++) {
                        lvl.setBlock(new BlockPos(x, -61, z), ModBlocks.KOI_POND.get().defaultBlockState(), 3);
                    }
                }
                int[] rise = {0, 1, 2, 1, 0};
                for (int i = 0; i < 5; i++) {
                    lvl.setBlock(BRIDGE.east(i), ModBlocks.POND_BRIDGE.get().defaultBlockState().setValue(PondBridgeBlock.AXIS, Direction.Axis.X)
                            .setValue(PondBridgeBlock.RISE, rise[i]).setValue(PondBridgeBlock.STYLE, 3).setValue(PondBridgeBlock.LANTERNS, true), 2);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    static String setup(Minecraft mc, String where) {
        if (mode.equals("g1settings") && mc.screen instanceof BlockSettingsScreen) {
            mc.setScreen(null);
        }
        // (the tests' switches off again)
        if (!mode.isEmpty()) {
            BeatRenderers.testBeat = -1.0F;
            KoiPondRenderer.testLeap = -1.0F;
            KoiPondBlock.testFrogTime = -1.0;
            VanillaPondRenderer.testSeedsX = Float.NaN;
            VanillaPondRenderer.testSnack = -1.0F;
            HotSpringFx.testWarm = false;
            WaterfallRenderer.testRainbow = false;
        }
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        MinecraftServer server = mc.getSingleplayerServer();
        switch (mode) {
            case "g1koi" -> KoiPondRenderer.testLeap = 0.45F;
            case "g1ducks" -> {
                VanillaPondRenderer.testSeedsX = 4.5F;
                VanillaPondRenderer.testSeedsZ = 18.3F;
            }
            case "g1frog" -> {
                KoiPondBlock.testFrogTime = 30.0;
                VanillaPondRenderer.testSnack = 3.55F;
            }
            case "g1warm" -> HotSpringFx.testWarm = true;
            case "g1falls" -> WaterfallRenderer.testRainbow = true;
            default -> {}
        }
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                switch (m) {
                    case "g1fountain" -> {
                        setAll(lvl, FOUNTAIN, 1, 0);
                        setAll(lvl, SKY_FOUNTAIN, 2, 1);
                        setAll(lvl, new BlockPos(1197, -60, 6), 2, 2);
                        setAll(lvl, new BlockPos(1201, -60, 4), 1, 2);
                    }
                    case "g1coin" -> {
                        var player = server.getPlayerList().getPlayers().get(0);
                        player.removeEffect(net.minecraft.world.effect.MobEffects.LUCK);
                        ItemEntity coin = new ItemEntity(lvl, FOUNTAIN.getX() + 0.5, FOUNTAIN.getY() + 0.4, FOUNTAIN.getZ() + 0.5, new ItemStack(Items.GOLD_NUGGET));
                        coin.setThrower(player);
                        coin.setDeltaMovement(0, 0, 0);
                        lvl.addFreshEntity(coin);
                    }
                    case "g1dark" -> {
                        BlockState s = lvl.getBlockState(DARK);
                        if (s.getBlock() instanceof DarkFountainBlock) lvl.setBlock(DARK, s.setValue(DarkFountainBlock.TALL, 3).setValue(DarkFountainBlock.SPEED, 2), 3);
                    }
                    case "g1darkoff" -> {
                        BlockState s = lvl.getBlockState(DARK);
                        if (s.getBlock() instanceof DarkFountainBlock) {
                            lvl.setBlock(DARK, s.setValue(DarkFountainBlock.REDSTONE, 1), 3);
                            lvl.setBlock(DARK.east(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
                        }
                    }
                    case "g1bamboo" -> {
                        lampLit = false;
                        var pig = new net.minecraft.world.entity.animal.Pig(net.minecraft.world.entity.EntityType.PIG, lvl);
                        pig.moveTo(SPOUT.getX() + 3.5, SPOUT.getY(), SPOUT.getZ() + 1.5, 0, 0);
                        lvl.addFreshEntity(pig);
                        pigFrom = pig.position();
                        pigId = pig.getId();
                    }
                    default -> {}
                }
            });
        }
        mc.options.hideGui = !mode.equals("g1warm") && !mode.equals("g1settings");
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    private static int pigId = -1;

    /** A fountain's whole basin set to this show and lights (as its settings screen does). */
    private static void setAll(ServerLevel lvl, BlockPos pos, int pattern, int lights) {
        BlockState s = lvl.getBlockState(pos);
        if (s.getBlock() instanceof FountainBlock f) {
            f.applySetting(lvl, pos, s, s.setValue(FountainBlock.PATTERN, pattern).setValue(FountainBlock.LIGHTS, lights));
        }
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty() || mc.player == null || mc.level == null) {
            return;
        }
        var level = mc.level;
        switch (mode) {
            case "g1jelly" -> {
                BeatRenderers.testBeat = 1.0F; // (music playing: each tick, over RenderTest's own)
                if (ticks == 88) JellyTankRenderer.tap(level, JELLY, 0.5F, 0.9F, 0.05F);
            }
            case "g1tanks" -> {
                if (ticks == 30) SmallTankRenderer.event(level, TALL_TANK, 1, 0.5F, 0.9F, 0.5F, 4242);
            }
            case "g1bowl" -> {
                if (ticks == 40) SmallTankRenderer.event(level, BOWL, 1, 0.5F, 0.7F, 0.5F, 99);
                if (ticks == 92) SmallTankRenderer.event(level, BOWL, 0, 0.5F, 0.35F, 0.1F, 0);
            }
            case "g1koi" -> {
                if (ticks == 30) KoiPondRenderer.food(level, KOI, 0.5F, 0.5F, 777);
            }
            case "g1pour" -> {
                for (BlockPos p : new BlockPos[] {POOL, TANK}) {
                    if (level.getBlockEntity(p) instanceof WhirlpoolBlockEntity wp && !wp.entries().isEmpty()) {
                        wp.pouredAt.put(wp.entries().get(0).fluid.getFluid(), System.currentTimeMillis() - 400L);
                    }
                }
            }
            case "g1settings" -> {
                if (ticks == 20) BlockSettingsScreen.open(FOUNTAIN);
            }
            default -> {}
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) {
            return;
        }
        if (mode.equals("g1bamboo")) {
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                if (lvl.getBlockState(LAMP).hasProperty(net.minecraft.world.level.block.RedstoneLampBlock.LIT)
                        && lvl.getBlockState(LAMP).getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT)) {
                    lampLit = true;
                }
            });
        }
        if (ticks == 99) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                var player = server.getPlayerList().getPlayers().get(0);
                switch (m) {
                    case "g1coin" -> {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: fountain wish at {}: luck {}", spot,
                                player.hasEffect(net.minecraft.world.effect.MobEffects.LUCK));
                        player.removeEffect(net.minecraft.world.effect.MobEffects.LUCK); // (its particles not in the later pictures)
                    }
                    case "g1bamboo" -> {
                        var pig = lvl.getEntity(pigId);
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: bamboo spout at {}: lamp pulsed {}, pig ran {} blocks", spot, lampLit,
                                pig == null || pigFrom == null ? -1 : String.format("%.1f", pig.position().distanceTo(pigFrom)));
                        if (pig != null) pig.discard();
                    }
                    case "g1darkoff" -> {
                        SkyBlocksMod.LOGGER.info("Shadered+ render test: dark fountain at {}: powered {}, running {}", spot,
                                lvl.getBlockState(DARK).getOptionalValue(DarkFountainBlock.POWERED).orElse(null),
                                DarkFountainBlock.running(lvl.getBlockState(DARK)));
                        lvl.setBlock(DARK.east(), Blocks.AIR.defaultBlockState(), 3);
                        BlockState s = lvl.getBlockState(DARK);
                        if (s.getBlock() instanceof DarkFountainBlock) lvl.setBlock(DARK, s.setValue(DarkFountainBlock.REDSTONE, 0), 3);
                    }
                    default -> {}
                }
            });
        }
    }
}
