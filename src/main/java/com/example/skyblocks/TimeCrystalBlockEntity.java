package com.example.skyblocks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

/**
 * The time crystal: switched on, it hurries time on round it - in a circle (its radius: 4, 8 or 12 blocks), from two
 * below it to six above: crops, saplings and everything else that grows (more random ticks), furnaces, brewing stands
 * and other machines (their ticks run again), all x4, x16, x64 or x256. It needs nothing to run, and it's light enough
 * for what grows: crops and saplings grow round it in the dark too.
 * Not sped up: other time crystals, spin pads and power cores, anything giving energy out (no free energy), and the
 * blocks tagged skyblocks:time_crystal_immune.
 * Its looks (client/TimeCrystalRenderer): rune rings spinning round the crystal, a clock face turning on the ground, and
 * a dome over what it hurries, its sky running through day and night as fast as it's set.
 */
public class TimeCrystalBlockEntity extends BlockEntity {
    public static final int[] SPEEDS = {4, 16, 64, 256};
    private static final int[] SIGNALS = {4, 8, 12, 15};
    public static final int[] RADII = {4, 8, 12};
    /** Below and above it, how far it reaches. */
    public static final int DOWN = 2, UP = 6;
    /** Most extra block-entity ticks in one tick (a busy base: the server keeps up). */
    private static final int MOST_TICKS = 4096;
    public static final TagKey<Block> IMMUNE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "time_crystal_immune"));

    private int speed = 1, radius = 1;
    private boolean on = true, dome = true;
    /** Slowing time instead of hurrying it (SlowFields): what's in its area moves at a half to an eighth of its speed. */
    private boolean slow;
    public static final int[] SLOWS = {2, 4, 6, 8};
    /** Growth sparkles shown (each crop or sapling that grows a stage: client/TimeSparkleParticle). */
    private boolean sparkles = true;
    /** With a focus shard: what it hurries - 0 plants (crops, saplings, what grows), 1 machines. */
    private int focus;

    // ---- its upgrade shards (TimeShardItem: range, focus, harvest, quiet), in three slots (TimeCrystalMenu) ----

    public final net.neoforged.neoforge.items.ItemStackHandler shards = new net.neoforged.neoforge.items.ItemStackHandler(3) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, net.minecraft.world.item.ItemStack stack) {
            return stack.getItem() instanceof TimeShardItem;
        }

        @Override
        protected void onContentsChanged(int slot) {
            countShards();
            machines.clear();
            machinesAt = Long.MIN_VALUE; // (looked for again straight away)
            changed();
        }
    };
    /** How many of each shard it has (the client: as the server said). */
    private int rangeShards, focusShards, harvestShards, quietShards;

    private void countShards() {
        int r = 0, f = 0, h = 0, q = 0;
        for (int i = 0; i < shards.getSlots(); i++) {
            if (shards.getStackInSlot(i).getItem() instanceof TimeShardItem shard) {
                switch (shard.kind()) {
                    case RANGE -> r++;
                    case FOCUS -> f++;
                    case HARVEST -> h++;
                    case QUIET -> q++;
                }
            }
        }
        rangeShards = Math.min(2, r);
        focusShards = f;
        harvestShards = h;
        quietShards = q;
    }

    public int rangeShards() {
        return rangeShards;
    }

    public boolean focused() {
        return focusShards > 0;
    }

    public int focus() {
        return focus;
    }

    public boolean harvests() {
        return harvestShards > 0;
    }

    public boolean quiet() {
        return quietShards > 0;
    }

    public boolean sparkles() {
        return sparkles;
    }

    /** How far it reaches below and above it: further with range shards. */
    public int down() {
        return DOWN + rangeShards;
    }

    public int up() {
        return UP + 3 * rangeShards;
    }

    public void toggleSparkles() {
        sparkles = !sparkles;
        changed();
    }

    public void toggleFocus() {
        focus = 1 - focus;
        machines.clear();
        machinesAt = Long.MIN_VALUE; // (looked for again straight away)
        changed();
    }

    /** Its shards dropped (it's broken). */
    public void dropShards() {
        for (int i = 0; i < shards.getSlots(); i++) {
            net.minecraft.world.item.ItemStack st = shards.getStackInSlot(i);
            if (!st.isEmpty()) {
                Block.popResource(level, worldPosition, st.copy());
                shards.setStackInSlot(i, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
    }
    /** Whether it's hurrying time right now (as the client sees it: switched on). */
    private boolean running;
    private float randomOwed;
    private final List<BlockPos> machines = new ArrayList<>();
    private long machinesAt = Long.MIN_VALUE;

    /** (client) Its rings' turn, eased up to speed and down when it stops. */
    public float spin, spinSpeed, shownOn;

    public TimeCrystalBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TIME_CRYSTAL.get(), pos, state);
    }

    public int speed() {
        return SPEEDS[speed];
    }

    public int speedIndex() {
        return speed;
    }

    /** How far round it reaches: as set, and 4 blocks more for each range shard (two at most). */
    public int radius() {
        return RADII[radius] + 4 * rangeShards;
    }

    public int radiusIndex() {
        return radius;
    }

    public boolean on() {
        return on;
    }

    public boolean dome() {
        return dome;
    }

    public boolean running() {
        return running;
    }

    public void setSpeed(int i) {
        speed = Math.floorMod(i, SPEEDS.length);
        changed();
    }

    public void setRadius(int i) {
        radius = Math.floorMod(i, RADII.length);
        machines.clear();
        machinesAt = Long.MIN_VALUE; // (looked for again straight away)
        changed();
    }

    public void toggleOn() {
        on = !on;
        changed();
    }

    public boolean slow() {
        return slow;
    }

    /** How many times slower things in its area go (slowing time). */
    public int slowBy() {
        return SLOWS[speed];
    }

    public void toggleSlow() {
        slow = !slow;
        changed();
    }

    public void toggleDome() {
        dome = !dome;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock()); // (a comparator reads its speed)
        }
    }

    /** Whether a redstone signal was on it last it looked. */
    private boolean powered;

    /** A redstone signal by it changed: as it comes on, it switches on; as it goes, off (its screen can still switch it between). */
    public void powerChanged(boolean now) {
        if (now == powered) {
            return;
        }
        powered = now;
        if (on != now) {
            on = now;
        }
        changed();
    }

    /** What a comparator reads: nothing while it's off; 4, 8, 12 or 15 by its speed (x4, x16, x64, x256). */
    public int signal() {
        return on ? SIGNALS[speed] : 0;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TimeCrystalBlockEntity be) {
        if (be.on != be.running) {
            be.running = be.on;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
        if (be.on && !be.slow) {
            be.hurry((ServerLevel) level);
        }
        if (be.on && be.slow) {
            SlowFields.keep(level, pos, be.radius(), be.down(), be.up(), be.slowBy());
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, TimeCrystalBlockEntity be) {
        float want = be.running ? (be.slow ? -0.015F : 0.06F + 0.05F * be.speed) : 0.0F; // (slowing time: turning back, slowly)
        if (be.running && be.slow) {
            SlowFields.keep(level, pos, be.radius(), be.down(), be.up(), be.slowBy());
        }
        be.spinSpeed += (want - be.spinSpeed) * 0.05F;
        be.spin += be.spinSpeed;
        be.shownOn += ((be.running ? 1.0F : 0.0F) - be.shownOn) * 0.06F;
    }

    /** Whether each kind of block is immune (in the tag) - asked once each, forgotten whenever tags are loaded again. */
    private static final java.util.Map<Block, Boolean> IMMUNE_BLOCKS = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether time crystals leave it be (the tag), remembered per kind of block (a tag belongs to the block, not its state). */
    static boolean immune(BlockState s) {
        Block b = s.getBlock();
        Boolean known = IMMUNE_BLOCKS.get(b);
        if (known == null) {
            known = s.is(IMMUNE);
            IMMUNE_BLOCKS.put(b, known);
        }
        return known;
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID)
    public static final class Tags {
        private Tags() {}

        @net.neoforged.bus.api.SubscribeEvent
        public static void reloaded(net.neoforged.neoforge.event.TagsUpdatedEvent event) {
            IMMUNE_BLOCKS.clear(); // (tags loaded again: asked again)
        }
    }

    /**
     * The thread hurrying time on right now (the server's, inside hurry()): farmland's water check is answered faster
     * then (FarmlandWaterMixin - the same rule, the same spots).
     */
    @org.jetbrains.annotations.Nullable
    public static volatile Thread hurrying;

    /** Time hurried on round it, for one tick. */
    private void hurry(ServerLevel level) {
        hurrying = Thread.currentThread();
        try {
            hurry0(level);
        } finally {
            hurrying = null;
        }
    }

    private void hurry0(ServerLevel level) {
        int r = radius(), extra = speed() - 1, down = down(), up = up();
        BlockPos c = worldPosition;
        boolean plants = !focused() || focus == 0, hurryMachines = !focused() || focus == 1;
        if (harvests()) {
            harvest(level);
        }
        if (!plants) {
            randomOwed = 0;
        }
        // what grows: as many more random ticks as the game gives this much space each tick, times the extra speed
        long blocks = plants ? (long) (2 * r + 1) * (2 * r + 1) * (down + up + 1) : 0;
        randomOwed += extra * blocks * level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING) / 4096.0F;
        int n = Math.min((int) randomOwed, 4096);
        randomOwed -= (int) randomOwed;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            int dx = level.random.nextInt(2 * r + 1) - r, dz = level.random.nextInt(2 * r + 1) - r;
            if (dx * dx + dz * dz > r * r + r) {
                continue; // (a circle)
            }
            p.set(c.getX() + dx, c.getY() - down + level.random.nextInt(down + up + 1), c.getZ() + dz);
            // (read straight from its chunk - what level.isLoaded and level.getBlockState do, one lookup instead of two)
            if (level.isOutsideBuildHeight(p) || !level.getChunkSource().hasChunk(p.getX() >> 4, p.getZ() >> 4)) {
                continue;
            }
            net.minecraft.world.level.chunk.LevelChunkSection section = level.getChunk(p.getX() >> 4, p.getZ() >> 4).getSection(level.getSectionIndex(p.getY()));
            if (!section.isRandomlyTicking()) {
                continue; // (nothing in its 16 x 16 x 16 that grows or changes by itself - nothing would happen: the game skips these too)
            }
            BlockState s = section.getBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15);
            if (immune(s)) {
                continue;
            }
            // (crops and saplings: grown in the dark too - the crystal's light is enough; in the light, as they would)
            if (s.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop && level.getRawBrightness(p, 0) < 9) {
                if (!crop.isMaxAge(s) && level.random.nextInt(8) == 0) {
                    level.setBlock(p, crop.getStateForAge(crop.getAge(s) + 1), Block.UPDATE_CLIENTS);
                }
            } else if (s.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock sapling && level.getMaxLocalRawBrightness(p.above()) < 9) {
                if (level.random.nextInt(7) == 0) {
                    sapling.advanceTree(level, p.immutable(), s, level.random);
                }
            } else if (s.isRandomlyTicking()) {
                s.randomTick(level, p.immutable(), level.random);
            }
            if (sparkles && s.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock) {
                // (a plant that grew a stage - or grew up: a sapling that's a tree now, a crop that's ripe - sparkles)
                BlockState now = section.getBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15);
                if (now != s) {
                    boolean done = now.getBlock() != s.getBlock() || (now.getBlock() instanceof net.minecraft.world.level.block.CropBlock cb && cb.isMaxAge(now));
                    if (done ? sparkDone.size() < 8 : sparkGrew.size() < 16) {
                        (done ? sparkDone : sparkGrew).add(p.asLong());
                    }
                }
            }
            net.minecraft.world.level.material.FluidState f = s.getFluidState();
            if (f.isRandomlyTicking()) {
                f.randomTick(level, p.immutable(), level.random);
            }
        }
        if (!sparkGrew.isEmpty() || !sparkDone.isEmpty()) {
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(level, new net.minecraft.world.level.ChunkPos(c),
                    new TimeCrystalPayload.Sparkles(sparkGrew.stream().mapToLong(Long::longValue).toArray(), sparkDone.stream().mapToLong(Long::longValue).toArray()));
            sparkGrew.clear();
            sparkDone.clear();
        }
        if (!hurryMachines) {
            return;
        }
        // machines: their ticks run again (the list found again every second)
        long t = level.getGameTime();
        if (machinesAt == Long.MIN_VALUE || t - machinesAt >= 20 || t < machinesAt) { // (once a second - none found too: not every tick)
            machinesAt = t;
            findMachines(level);
        }
        int budget = MOST_TICKS;
        for (BlockPos m : machines) {
            BlockEntity be = level.getBlockEntity(m);
            if (be == null || be.isRemoved()) {
                continue;
            }
            budget -= tick(level, be, Math.min(extra, budget));
            if (budget <= 0) {
                break;
            }
        }
    }

    /** (The plants that grew this tick, and those that grew up: sent to the players near it, for the sparkles.) */
    private final List<Long> sparkGrew = new ArrayList<>(), sparkDone = new ArrayList<>();
    /** (The harvest shard: the next column of its circle to look at.) */
    private int harvestAt;

    /**
     * The harvest shard: ripe crops round it picked and planted again, a few columns of its circle looked at each tick;
     * what they drop put in a chest, barrel or hopper next to the crystal (left growing if there's none, or no room).
     */
    private void harvest(ServerLevel level) {
        net.neoforged.neoforge.items.IItemHandler into = null;
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
            into = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, worldPosition.relative(d), d.getOpposite());
            if (into != null) {
                break;
            }
        }
        if (into == null) {
            return;
        }
        int r = radius(), side = 2 * r + 1, columns = side * side, picked = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 48 && picked < 4; k++) {
            harvestAt = (harvestAt + 1) % columns;
            int dx = harvestAt % side - r, dz = harvestAt / side - r;
            if (dx * dx + dz * dz > r * r + r) {
                continue;
            }
            for (int dy = -down(); dy <= up(); dy++) {
                p.set(worldPosition.getX() + dx, worldPosition.getY() + dy, worldPosition.getZ() + dz);
                if (!level.isLoaded(p)) {
                    break;
                }
                BlockState s = level.getBlockState(p);
                if (!(s.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop) || !crop.isMaxAge(s) || immune(s)) {
                    continue;
                }
                List<net.minecraft.world.item.ItemStack> drops = new ArrayList<>(Block.getDrops(s, level, p, null));
                // (one seed kept back, to plant it again)
                net.minecraft.world.item.ItemStack seed = crop.getCloneItemStack(level, p, s);
                for (net.minecraft.world.item.ItemStack d : drops) {
                    if (!seed.isEmpty() && net.minecraft.world.item.ItemStack.isSameItem(d, seed)) {
                        d.shrink(1);
                        break;
                    }
                }
                drops.removeIf(net.minecraft.world.item.ItemStack::isEmpty);
                if (!fits(into, drops)) {
                    return; // (no room: left growing)
                }
                for (net.minecraft.world.item.ItemStack d : drops) {
                    net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(into, d.copy(), false);
                }
                level.setBlock(p, crop.getStateForAge(0), Block.UPDATE_ALL);
                if (level.random.nextInt(3) == 0) { // (a few bits flying - not a cloud of them, at x256)
                    level.levelEvent(net.minecraft.world.level.block.LevelEvent.PARTICLES_DESTROY_BLOCK, p, Block.getId(s));
                }
                picked++;
            }
        }
    }

    /** Whether all of these go into it. */
    private static boolean fits(net.neoforged.neoforge.items.IItemHandler into, List<net.minecraft.world.item.ItemStack> drops) {
        // (tried on a copy of what it holds, one stack after another)
        net.neoforged.neoforge.items.ItemStackHandler copy = new net.neoforged.neoforge.items.ItemStackHandler(into.getSlots()) {
            @Override
            public int getSlotLimit(int slot) {
                return into.getSlotLimit(slot);
            }
        };
        for (int i = 0; i < into.getSlots(); i++) {
            copy.setStackInSlot(i, into.getStackInSlot(i).copy());
        }
        for (net.minecraft.world.item.ItemStack d : drops) {
            if (!net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(copy, d.copy(), false).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private void findMachines(ServerLevel level) {
        machines.clear();
        int r = radius();
        BlockPos c = worldPosition;
        for (int cx = (c.getX() - r) >> 4; cx <= (c.getX() + r) >> 4; cx++) {
            for (int cz = (c.getZ() - r) >> 4; cz <= (c.getZ() + r) >> 4; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(cx, cz);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos b = be.getBlockPos();
                    int dx = b.getX() - c.getX(), dy = b.getY() - c.getY(), dz = b.getZ() - c.getZ();
                    if (dx * dx + dz * dz > r * r + r || dy < -down() || dy > up() || !hurries(level, be)) {
                        continue;
                    }
                    machines.add(b.immutable());
                }
            }
        }
    }

    /** Whether it hurries this one. */
    private static boolean hurries(Level level, BlockEntity be) {
        if (be instanceof TimeCrystalBlockEntity || be instanceof SpinPadBlockEntity || be instanceof PowerCoreBlockEntity
                || be instanceof CoreFrameBlockEntity || immune(be.getBlockState())) {
            return false;
        }
        // (anything that gives energy out - a generator: sped up, it'd make energy out of nothing)
        IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, be.getBlockPos(), null);
        if (e != null && e.canExtract()) {
            return false;
        }
        @SuppressWarnings("unchecked")
        BlockEntityTicker<BlockEntity> ticker = be.getBlockState().getTicker(level, (BlockEntityType<BlockEntity>) be.getType());
        return ticker != null;
    }

    /** A block entity's tick run again (up to times); how many ran. */
    @SuppressWarnings("unchecked")
    private static int tick(Level level, BlockEntity be, int times) {
        int ran = 0;
        BlockState last = null;
        BlockEntityTicker<BlockEntity> ticker = null;
        for (int i = 0; i < times && !be.isRemoved(); i++) {
            BlockState s = be.getBlockState();
            if (s != last) { // (looked up again only when its state changed - a furnace lighting up, say)
                last = s;
                ticker = s.getTicker(level, (BlockEntityType<BlockEntity>) be.getType());
            }
            if (ticker == null) {
                break;
            }
            try {
                ticker.tick(level, be.getBlockPos(), s, be);
            } catch (RuntimeException e) {
                SkyBlocksMod.LOGGER.warn("Shadered+: a time crystal couldn't hurry {} at {}", be.getType(), be.getBlockPos(), e);
                return times;
            }
            ran++;
        }
        return ran;
    }

    // ---- saving, and what the client sees ----

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        save(tag);
        tag.put("shards", shards.serializeNBT(registries));
    }

    private void save(CompoundTag tag) {
        tag.putInt("speed", speed);
        tag.putInt("radius", radius);
        tag.putBoolean("off", !on);
        tag.putBoolean("no_dome", !dome);
        tag.putBoolean("slow", slow);
        tag.putBoolean("no_sparkles", !sparkles);
        tag.putInt("focus", focus);
        tag.putInt("range_shards", rangeShards);
        tag.putInt("focus_shards", focusShards);
        tag.putInt("harvest_shards", harvestShards);
        tag.putInt("quiet_shards", quietShards);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        speed = tag.contains("speed") ? Math.floorMod(tag.getInt("speed"), SPEEDS.length) : 1;
        radius = tag.contains("radius") ? Math.floorMod(tag.getInt("radius"), RADII.length) : 1;
        on = !tag.getBoolean("off");
        dome = !tag.getBoolean("no_dome");
        slow = tag.getBoolean("slow");
        running = tag.getBoolean("running");
        powered = tag.getBoolean("powered");
        sparkles = !tag.getBoolean("no_sparkles");
        focus = tag.getInt("focus") == 1 ? 1 : 0;
        if (tag.contains("shards")) { // (the server: its shards, counted again)
            shards.deserializeNBT(registries, tag.getCompound("shards"));
            countShards();
        } else { // (the client: how many of each, as said)
            rangeShards = Math.min(2, tag.getInt("range_shards"));
            focusShards = tag.getInt("focus_shards");
            harvestShards = tag.getInt("harvest_shards");
            quietShards = tag.getInt("quiet_shards");
        }
        machines.clear();
        machinesAt = Long.MIN_VALUE; // (looked for again straight away)
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        save(tag);
        tag.putBoolean("running", running);
        tag.putBoolean("powered", powered);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
