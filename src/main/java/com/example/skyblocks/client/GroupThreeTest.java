package com.example.skyblocks.client;

import com.example.skyblocks.BlackHoleBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.StarForgeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The render test's space upgrades (RenderTest): the black hole feeding and pulling, the singularity's longer vacuum,
 * the orrery's metals and the planetarium's colours, the globe's moon, the infinity cube's patterns, the moon jar's
 * phase, the sun jar's power, the star forge's flare. Its own corner of the world is built by the scene's lines
 * ("#g3space" there).
 */
final class GroupThreeTest {
    private GroupThreeTest() {}

    static final BlockPos HOLE = new BlockPos(-2, -60, 12), BIG_HOLE = new BlockPos(2, -59, 13), SINGULARITY = new BlockPos(2200, -60, 4);
    static final BlockPos MOON_JAR = new BlockPos(513, -60, 0), CORE = new BlockPos(2288, -58, 2), FORGE = new BlockPos(1312, -58, 2);
    private static final String[] MODES = {"g3feed", "g3pull", "g3vacuum", "g3orrery", "g3holo", "g3holoclose", "g3globe", "g3cube", "g3moon", "g3sun", "g3flare"};
    private static String mode = "";
    private static long energyAt;
    private static int pig = -1;

    /** The scene's lines for its corner: a floor, a singularity, orreries, planetariums, globes, infinity cubes, a powered core by a sun jar. */
    static final String[] SCENE = {
            "forceload add 2196 -8 2296 16",
            "fill 2196 -61 -8 2296 -61 16 minecraft:smooth_stone", "fill 2196 -60 -8 2296 -48 16 minecraft:air",
            "setblock 2200 -60 4 skyblocks:singularity{vacuum:1b,vacuum_reach:16}",
            // the orrery's four metals (brass, silver, copper, gold)
            "setblock 2210 -60 4 skyblocks:orrery", "setblock 2213 -60 4 skyblocks:orrery[metal=1]{finish:1}",
            "setblock 2216 -60 4 skyblocks:orrery[metal=2]{finish:2}", "setblock 2219 -60 4 skyblocks:orrery[metal=3]{finish:3}",
            // the planetarium's four lights (blue, green, gold, white)
            "setblock 2230 -60 6 skyblocks:planetarium", "setblock 2236 -60 6 skyblocks:planetarium{finish:1}",
            "setblock 2242 -60 6 skyblocks:planetarium{finish:2}", "setblock 2248 -60 6 skyblocks:planetarium{finish:3}",
            // globes with moons: a ringed gas giant turning quickly, an ocean world
            "setblock 2260 -60 4 skyblocks:planet_globe{look:1,rings:1b,moon:1b,spin:2}", "setblock 2262 -60 4 skyblocks:planet_globe{look:0,moon:1b}",
            // infinity cubes: steady, breathing, chasing, sparkling
            "setblock 2270 -60 4 skyblocks:infinity_cube", "setblock 2272 -60 4 skyblocks:infinity_cube[pattern=1]",
            "setblock 2274 -60 4 skyblocks:infinity_cube[pattern=2,speed=2]", "setblock 2276 -60 4 skyblocks:infinity_cube[pattern=3,color=4]",
            // a sun jar by an empty power core, wheat round it
            "fill 2286 -60 0 2290 -56 4 skyblocks:core_frame hollow", "fill 2287 -59 4 2289 -57 4 air", "setblock 2288 -58 2 skyblocks:power_core{energy:0L}",
            "fill 2281 -61 -1 2284 -61 5 minecraft:farmland[moisture=7]", "fill 2281 -60 -1 2284 -60 5 minecraft:wheat[age=0]",
            "setblock 2285 -60 2 skyblocks:sun_jar[sun=true]",
    };

    static String setup(Minecraft mc, String where) {
        mode = "";
        String[] w = where.split(" ");
        if (!java.util.Arrays.asList(MODES).contains(w[0])) {
            return where;
        }
        mode = w[0];
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            String m = mode;
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                switch (m) {
                    case "g3feed" -> {
                        BlockState s = lvl.getBlockState(HOLE);
                        if (s.getBlock() instanceof BlackHoleBlock) lvl.setBlock(HOLE, s.setValue(BlackHoleBlock.FEED, true), 3);
                        for (int i = 0; i < 6; i++) {
                            double a = i * Math.PI / 3;
                            lvl.addFreshEntity(new ItemEntity(lvl, HOLE.getX() + 0.5 + Math.cos(a) * 2.5, HOLE.getY() + 0.2, HOLE.getZ() + 0.5 + Math.sin(a) * 2.5,
                                    new ItemStack(i % 2 == 0 ? Items.COBBLESTONE : Items.DIRT)));
                        }
                    }
                    case "g3pull" -> {
                        BlockState s = lvl.getBlockState(BIG_HOLE);
                        if (s.getBlock() instanceof BlackHoleBlock) lvl.setBlock(BIG_HOLE, s.setValue(BlackHoleBlock.PULL, true), 3);
                        var p = EntityType.PIG.create(lvl);
                        if (p != null) {
                            p.moveTo(BIG_HOLE.getX() + 5.5, -60, BIG_HOLE.getZ() + 0.5, 90, 0);
                            lvl.addFreshEntity(p);
                            pig = p.getId();
                            SkyBlocksMod.LOGGER.info("Shadered+ render test: black hole gravity: pig starts {} from it", String.format("%.2f", dist(p.position(), BIG_HOLE)));
                        }
                    }
                    case "g3vacuum" -> lvl.addFreshEntity(new ItemEntity(lvl, SINGULARITY.getX() + 12.5, -59.8, SINGULARITY.getZ() + 0.5, new ItemStack(Items.DIAMOND)));
                    case "g3moon" -> {
                        var wolf = EntityType.WOLF.create(lvl);
                        if (wolf != null) {
                            wolf.moveTo(MOON_JAR.getX() + 1.5, -60, MOON_JAR.getZ() + 2.5, 200, 0);
                            lvl.addFreshEntity(wolf);
                        }
                    }
                    case "g3sun" -> energyAt = energy(lvl);
                    default -> {}
                }
            });
        }
        return String.join(" ", java.util.Arrays.copyOfRange(w, 1, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (mode.isEmpty() || server == null) {
            return;
        }
        String m = mode;
        if (ticks == 92 && m.equals("g3feed")) { // (one more, right at its edge: eaten at once, its flare in the shot)
            server.execute(() -> {
                ServerLevel lvl = server.overworld();
                lvl.addFreshEntity(new ItemEntity(lvl, HOLE.getX() + 0.5, HOLE.getY() + 0.62, HOLE.getZ() + 0.5, new ItemStack(Items.COBBLESTONE), 0, 0, 0));
            });
        }
        if (ticks == 90 && m.equals("g3flare")) {
            server.execute(() -> {
                if (server.overworld().getBlockEntity(FORGE) instanceof StarForgeBlockEntity forge) forge.flare(server.overworld());
            });
        }
        if (ticks != 99) {
            return;
        }
        server.execute(() -> {
            ServerLevel lvl = server.overworld();
            switch (m) {
                case "g3feed" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: black hole feeding at {}: items left near it {} (of 7)", spot,
                        lvl.getEntitiesOfClass(ItemEntity.class, new AABB(HOLE).inflate(4.0)).size());
                case "g3pull" -> {
                    var p = lvl.getEntity(pig);
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: black hole gravity at {}: pig now {} from it", spot,
                            p == null ? "gone" : String.format("%.2f", dist(p.position(), BIG_HOLE)));
                }
                case "g3vacuum" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: singularity vacuum (16) at {}: the diamond 12 away {}", spot,
                        lvl.getEntitiesOfClass(ItemEntity.class, new AABB(SINGULARITY).inflate(16.0)).isEmpty() ? "pulled in" : "still there");
                case "g3moon" -> SkyBlocksMod.LOGGER.info("Shadered+ render test: moon jar at {}: comparator {} (moon phase {})", spot,
                        lvl.getBlockState(MOON_JAR).getAnalogOutputSignal(lvl, MOON_JAR), lvl.getMoonPhase());
                case "g3sun" -> {
                    int grown = 0;
                    for (BlockPos q : BlockPos.betweenClosed(2281, -60, -1, 2284, -60, 5)) {
                        BlockState s = lvl.getBlockState(q);
                        if (s.is(Blocks.WHEAT) && s.getValue(net.minecraft.world.level.block.CropBlock.AGE) > 0) grown++;
                    }
                    SkyBlocksMod.LOGGER.info("Shadered+ render test: sun jar at {}: power core got {} FE in ~5 s; wheat grown {} of 28", spot, energy(lvl) - energyAt, grown);
                }
                default -> {}
            }
        });
    }

    private static double dist(net.minecraft.world.phys.Vec3 at, BlockPos hole) {
        return at.distanceTo(new net.minecraft.world.phys.Vec3(hole.getX() + 0.5, at.y, hole.getZ() + 0.5));
    }

    private static long energy(ServerLevel lvl) {
        var e = lvl.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, CORE, null);
        return e == null ? -1 : e.getEnergyStored();
    }
}
