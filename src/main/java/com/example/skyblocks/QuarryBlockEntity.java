package com.example.skyblocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * The quarry: digs out the area in front of it (as wide, as long and as deep as you set - to the bottom of the world if
 * you like), a layer at a time from its own level down, and puts what it digs into a container beside it (or its own
 * slots, stopping when they're full). Upgrades in its slots: speed (up to 3), fortune or silk touch, a chunk loader (it
 * digs with nobody near), an ore radar (what's left to find), quiet, and energy (fuel, or a redstone signal, makes it
 * much faster). Six looks (client/QuarryRenderer): a laser bore, a singularity, a nanobot swarm, a scanner, a crystal resonator, and a
 * little you - the one who placed it, in their own skin - mining with the pickaxe chosen for it.
 */
public class QuarryBlockEntity extends BlockEntity {
    public static final int MAX_SIZE = 4096, SKINS = 6;
    public static final int LASER = 0, SINGULARITY = 1, NANOBOTS = 2, SCANNER = 3, CRYSTAL = 4, MINI = 5;
    /** What it's doing (shown). */
    public static final int IDLE = 0, RUNNING = 1, DONE = 2, FULL = 3, WAITING = 4, HELD = 5;

    private int width = 16, length = 16, depth = 0, skin = LASER;
    private boolean running, showArea = true;
    /** What a redstone signal does: 0 nothing, 1 holds it (while powered), 2 lets it dig (only while powered). */
    private int redstone;
    public static final int REDSTONE_MODES = 3;
    private int status = IDLE;
    /** Where it's got to: the layer (y), and the place in it (i along its length, j across). */
    private int cy = Integer.MIN_VALUE, ci, cj;
    private long mined;
    private double progress;
    private int burnLeft;
    /** Who placed it (its little miner wears their skin), and the pickaxe its little miner swings (an item id). */
    @Nullable
    private java.util.UUID owner;
    private String ownerName = "";
    private String pick = "minecraft:diamond_pickaxe";
    /** With the energy upgrade: its battery (FE) - charged by cables and pipes from other mods, or by burning what's in its fuel slot. */
    public static final int BATTERY = 1_000_000, PER_BLOCK = 250, FROM_FUEL = 40;
    public final Battery battery = new Battery();

    /** Its battery: taking in only with the energy upgrade in, giving out nothing (it's for its own use). */
    public final class Battery extends net.neoforged.neoforge.energy.EnergyStorage {
        Battery() {
            super(BATTERY, 100_000, 0);
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int took = has(QuarryUpgradeItem.Kind.ENERGY) ? super.receiveEnergy(amount, simulate) : 0;
            if (took > 0 && !simulate) setChanged();
            return took;
        }

        void set(int fe) {
            energy = Math.max(0, Math.min(capacity, fe));
        }

        boolean use(int fe) {
            if (energy < fe) return false;
            energy -= fe;
            setChanged();
            return true;
        }

        boolean full() {
            return energy >= capacity;
        }
    }

    /** (Client: its battery as its screen was last told.) */
    public int shownEnergy;

    /** The ore radar's last count of what's left (block id: how many), and how far its count has got (0 .. 1). */
    private final Map<String, Integer> radar = new LinkedHashMap<>();
    private final Map<String, Integer> radarCounting = new HashMap<>();
    /** The ores it's dug so far (block id: how many) - shown beside what's left. */
    private final Map<String, Integer> oresDug = new LinkedHashMap<>();
    private long radarAt;
    private float radarDone;
    @Nullable
    private ChunkPos forced;

    public final ItemStackHandler buffer = new ItemStackHandler(27) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    /** What it's dug, as hoppers and pipes see it: taken out, nothing put in. */
    public final IItemHandler output = new IItemHandler() {
        @Override
        public int getSlots() {
            return buffer.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return buffer.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return buffer.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return buffer.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    };
    public final ItemStackHandler upgrades = new ItemStackHandler(QuarryMenu.UPGRADES) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof QuarryUpgradeItem;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            if (level != null && !level.isClientSide) sync();
        }
    };
    public final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getBurnTime(RecipeType.SMELTING) > 0;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    /** Client only: for the renderer (what was dug lately, and when). */
    public final List<long[]> clientMined = new ArrayList<>();
    public int clientLastState;
    public final float[] clientHead = new float[3];
    /** (Client: the tick its laser last let off smoke.) */
    public long clientSmoke;
    /** (Client: when it last dug, and about how many ticks a block takes.) */
    public long clientLastDig;
    public float clientDigInterval = 10.0F;
    /** (Client: where its little miner stands, and which way it faces.) */
    public final float[] clientMini = new float[6];
    private long clientNextTick = Long.MIN_VALUE;
    @Nullable
    private BlockPos clientNext;

    /** (client) The block it'll dig next, as this side sees it: from the last one dug, on along its order to the first
     *  that's there - looked up once a tick. */
    @Nullable
    public BlockPos clientNext() {
        if (level == null) return null;
        long now = level.getGameTime();
        if (now == clientNextTick) return clientNext;
        clientNextTick = now;
        clientNext = null;
        int i = ci, j = cj, y = layer();
        int min = bottom();
        for (int n = 0; n < 1024 && y >= min; n++) {
            BlockPos p = at(i, j, y);
            BlockState s = level.getBlockState(p);
            if (!s.isAir() && !(s.getBlock() instanceof LiquidBlock) && !p.equals(worldPosition) && !s.hasBlockEntity()) {
                clientNext = p;
                break;
            }
            if (++j >= width) {
                j = 0;
                if (++i >= length) {
                    i = 0;
                    y--;
                }
            }
        }
        return clientNext;
    }

    public QuarryBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.QUARRY.get(), pos, state);
    }

    // ---- the area ----

    public Direction facing() {
        return getBlockState().getValue(QuarryBlock.FACING);
    }

    public int width() {
        return width;
    }

    public int length() {
        return length;
    }

    public int depth() {
        return depth;
    }

    public int skin() {
        return skin;
    }

    public boolean running() {
        return running;
    }

    public boolean showArea() {
        return showArea;
    }

    public int status() {
        return status;
    }

    public long mined() {
        return mined;
    }

    /** Where in its layer it's got to: the row (along, away from it) and the block across it. */
    public int row() {
        return ci;
    }

    public int across() {
        return cj;
    }

    public int layer() {
        return cy == Integer.MIN_VALUE ? worldPosition.getY() : cy;
    }

    public Map<String, Integer> radar() {
        return radar;
    }

    public Map<String, Integer> oresDug() {
        return oresDug;
    }

    public float radarDone() {
        return radarDone;
    }

    @Nullable
    public java.util.UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void setOwner(net.minecraft.world.entity.player.Player p) {
        owner = p.getUUID();
        ownerName = p.getGameProfile().getName();
        sync();
    }

    /** The pickaxe its little miner swings. */
    public ItemStack pick() {
        var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(pick)).orElse(Items.DIAMOND_PICKAXE);
        return new ItemStack(item == Items.AIR ? Items.DIAMOND_PICKAXE : item);
    }

    public void setPick(net.minecraft.world.item.Item item) {
        pick = BuiltInRegistries.ITEM.getKey(item).toString();
        sync();
    }

    /** Whether an item's a pickaxe (tagged one, made as one, or able to dig as one - other mods' pickaxes and paxels too). */
    public static boolean isPickaxe(net.minecraft.world.item.Item item) {
        ItemStack s = new ItemStack(item);
        return s.is(net.minecraft.tags.ItemTags.PICKAXES) || item instanceof net.minecraft.world.item.PickaxeItem
                || s.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.PICKAXE_DIG);
    }

    public int burnLeft() {
        return burnLeft;
    }

    /** Its lowest layer (y). */
    public int bottom() {
        int min = level == null ? -64 : level.getMinBuildHeight();
        return depth <= 0 ? min : Math.max(min, worldPosition.getY() - depth + 1);
    }

    /** The block at a place in the area: i along it (away from the quarry), j across it (from its left). */
    public BlockPos at(int i, int j, int y) {
        Direction f = facing(), right = f.getClockWise();
        int jj = j - (width - 1) / 2;
        return new BlockPos(worldPosition.getX() + f.getStepX() * (i + 1) + right.getStepX() * jj, y,
                worldPosition.getZ() + f.getStepZ() * (i + 1) + right.getStepZ() * jj);
    }

    /** The area's corners (world, min and max; inclusive), top layer the quarry's own. */
    public BlockPos cornerA() {
        BlockPos a = at(0, 0, worldPosition.getY()), b = at(length - 1, width - 1, worldPosition.getY());
        return new BlockPos(Math.min(a.getX(), b.getX()), bottom(), Math.min(a.getZ(), b.getZ()));
    }

    public BlockPos cornerB() {
        BlockPos a = at(0, 0, worldPosition.getY()), b = at(length - 1, width - 1, worldPosition.getY());
        return new BlockPos(Math.max(a.getX(), b.getX()), worldPosition.getY(), Math.max(a.getZ(), b.getZ()));
    }

    public void setArea(int w, int l, int d) {
        width = Math.max(1, Math.min(MAX_SIZE, w));
        length = Math.max(1, Math.min(MAX_SIZE, l));
        depth = Math.max(0, Math.min(4096, d));
        restart();
    }

    public void setSkin(int s) {
        skin = Math.floorMod(s, SKINS);
        sync();
    }

    public int redstone() {
        return redstone;
    }

    public void cycleRedstone() {
        redstone = (redstone + 1) % REDSTONE_MODES;
        if (redstone == 0 && status == HELD) status = running ? RUNNING : IDLE;
        sync();
    }

    /** Whether it's at work now: running, and not held by redstone (what its look shows). */
    public boolean working() {
        return running && status != HELD;
    }

    public void setShowArea(boolean show) {
        showArea = show;
        sync();
    }

    public void setRunning(boolean run) {
        running = run;
        if (run && status == DONE) restart();
        status = run ? RUNNING : IDLE;
        if (!run) unforce();
        sync();
    }

    /** From the top again (a new area). */
    private void restart() {
        cy = Integer.MIN_VALUE;
        ci = cj = 0;
        mined = 0;
        status = running ? RUNNING : IDLE;
        radar.clear();
        radarCounting.clear();
        oresDug.clear();
        radarAt = 0;
        radarDone = 0;
        sync();
    }

    // ---- upgrades ----

    public int count(QuarryUpgradeItem.Kind kind) {
        int n = 0;
        for (int i = 0; i < upgrades.getSlots(); i++) {
            ItemStack s = upgrades.getStackInSlot(i);
            if (s.getItem() instanceof QuarryUpgradeItem u && u.kind() == kind) n += s.getCount();
        }
        return n;
    }

    public boolean has(QuarryUpgradeItem.Kind kind) {
        return count(kind) > 0;
    }

    /** Ticks a block takes now: 20 by itself; halved by each speed upgrade; a quarter of that powered. */
    public double ticksPerBlock() {
        double t = 20.0 / (1 << Math.min(3, count(QuarryUpgradeItem.Kind.SPEED)));
        return powered() ? t / 4 : t;
    }

    /** With the energy upgrade and enough in its battery for a block: four times as fast (each block costs PER_BLOCK FE). */
    public boolean powered() {
        return has(QuarryUpgradeItem.Kind.ENERGY) && energy() >= PER_BLOCK;
    }

    /** Its battery (server: as it is; client: as its screen was told). */
    public int energy() {
        return level != null && level.isClientSide ? shownEnergy : battery.getEnergyStored();
    }

    // ---- digging ----

    public static void serverTick(Level level, BlockPos pos, BlockState state, QuarryBlockEntity q) {
        if (!(level instanceof ServerLevel server)) return;
        if (q.has(QuarryUpgradeItem.Kind.ORE_RADAR)) q.countOres(server);
        // (its fuel slot: a little generator charging its battery, burning while there's room)
        if (q.has(QuarryUpgradeItem.Kind.ENERGY)) {
            if (q.burnLeft <= 0 && !q.battery.full()) {
                ItemStack f = q.fuel.getStackInSlot(0);
                int t = f.isEmpty() ? 0 : f.getBurnTime(RecipeType.SMELTING);
                if (t > 0) {
                    ItemStack rest = f.getCraftingRemainingItem();
                    q.fuel.extractItem(0, 1, false);
                    if (!rest.isEmpty() && q.fuel.getStackInSlot(0).isEmpty()) q.fuel.setStackInSlot(0, rest);
                    q.burnLeft += t;
                }
            }
            if (q.burnLeft > 0) {
                q.burnLeft--;
                q.battery.set(q.battery.getEnergyStored() + FROM_FUEL);
                q.setChanged();
            }
        }
        if (!q.running) return;
        if (q.redstone != 0) { // (held by redstone - or let go)
            boolean powered = level.hasNeighborSignal(pos);
            if (q.redstone == 1 ? powered : !powered) {
                if (q.status != HELD) {
                    q.status = HELD;
                    q.sync();
                }
                return;
            }
            if (q.status == HELD) {
                q.status = RUNNING;
                q.sync();
            }
        }
        if (q.cy == Integer.MIN_VALUE) q.cy = pos.getY();
        q.progress += 1.0;
        int n = 0;
        double cost = q.ticksPerBlock();
        while (q.progress >= cost && n < 16 && q.running) {
            q.progress -= cost;
            n++;
            if (!q.digOne(server)) {
                q.progress = 0;
                break;
            }
        }
    }

    /** Digs the next block there is to dig - false if it can't now (done, full, waiting for its chunk). */
    private boolean digOne(ServerLevel level) {
        for (int tries = 0; tries < 512; tries++) {
            if (cy < bottom()) {
                running = false;
                status = DONE;
                unforce();
                sync();
                return false;
            }
            BlockPos p = at(ci, cj, cy);
            ChunkPos chunk = new ChunkPos(p);
            if (!level.hasChunk(chunk.x, chunk.z)) {
                if (has(QuarryUpgradeItem.Kind.CHUNK_LOADER)) {
                    force(level, chunk);
                }
                if (status != WAITING) {
                    status = WAITING;
                    sync();
                }
                return false;
            }
            if (has(QuarryUpgradeItem.Kind.CHUNK_LOADER) && !chunk.equals(forced)) force(level, chunk);
            BlockState s = level.getBlockState(p);
            if (diggable(level, p, s) && allowed(level, p, s)) {
                if (!room()) {
                    if (status != FULL) {
                        status = FULL;
                        sync();
                    }
                    return false;
                }
                if (s.is(Tags.Blocks.ORES)) dugOre(s, ci, cj, cy);
                if (has(QuarryUpgradeItem.Kind.ENERGY)) battery.use(PER_BLOCK);
                dig(level, p, s);
                advance();
                if (status != RUNNING) {
                    status = RUNNING;
                    sync();
                }
                return true;
            }
            advance();
        }
        return true;
    }

    private void advance() {
        // (along each row, back along the next - a layer at a time, top down)
        cj++;
        if (cj >= width) {
            cj = 0;
            ci++;
            if (ci >= length) {
                ci = 0;
                cy--;
                setChanged();
            }
        }
    }

    private static final com.mojang.authlib.GameProfile DIGGER = new com.mojang.authlib.GameProfile(
            java.util.UUID.fromString("5b1c2f0e-7a51-4d1e-9c3e-51ad0e4e0a17"), "[Shadered Quarry]");

    /** Allowed to break it here (a protection or land-claim mod can say no): asked as a stand-in player. */
    private boolean allowed(ServerLevel level, BlockPos p, BlockState s) {
        var digger = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, DIGGER);
        boolean ok = !net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level, p, s, digger)).isCanceled();
        return ok;
    }

    private boolean diggable(Level level, BlockPos p, BlockState s) {
        if (s.isAir() || s.getBlock() instanceof LiquidBlock || p.equals(worldPosition)) return false;
        return s.getDestroySpeed(level, p) >= 0 && !s.hasBlockEntity(); // (not bedrock; chests and machines left alone)
    }

    /** Room for what it digs: a container beside it, or a free slot of its own. */
    private boolean room() {
        if (output() != null) return true;
        for (int i = 0; i < buffer.getSlots(); i++) if (buffer.getStackInSlot(i).isEmpty()) return true;
        return false;
    }

    @Nullable
    private IItemHandler output() {
        if (level == null) return null;
        for (Direction d : Direction.values()) {
            BlockPos n = worldPosition.relative(d);
            IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, n, d.getOpposite());
            if (h != null && !(level.getBlockEntity(n) instanceof QuarryBlockEntity)) {
                // (only if it has room for something)
                for (int i = 0; i < h.getSlots(); i++) {
                    if (h.getStackInSlot(i).getCount() < h.getSlotLimit(i)) return h;
                }
            }
        }
        return null;
    }

    private void dig(ServerLevel level, BlockPos p, BlockState s) {
        ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
        var enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        if (has(QuarryUpgradeItem.Kind.SILK_TOUCH)) {
            tool.enchant(enchantments.getOrThrow(Enchantments.SILK_TOUCH), 1);
        } else if (has(QuarryUpgradeItem.Kind.FORTUNE)) {
            tool.enchant(enchantments.getOrThrow(Enchantments.FORTUNE), 3);
        }
        List<ItemStack> drops = Block.getDrops(s, level, p, null, null, tool);
        IItemHandler out = output();
        for (ItemStack d : drops) {
            ItemStack rest = out == null ? d : ItemHandlerHelper.insertItemStacked(out, d, false);
            if (!rest.isEmpty()) rest = ItemHandlerHelper.insertItemStacked(buffer, rest, false);
            // (what doesn't fit anywhere: dropped at the quarry)
            if (!rest.isEmpty()) Block.popResource(level, worldPosition.above(), rest);
        }
        level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        if (!has(QuarryUpgradeItem.Kind.QUIET)) {
            level.playSound(null, p, s.getSoundType().getBreakSound(), SoundSource.BLOCKS, 0.5F, 0.9F + level.random.nextFloat() * 0.2F);
        }
        mined++;
        // (told to those near: where, and what - for its look)
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(worldPosition),
                new QuarryDigPayload(worldPosition, ci, cj, cy, Block.getId(s)));
        if (mined % 20 == 0) setChanged();
    }

    /** (client) Told it's dug a block: where in its area, and what it was. */
    public void clientDug(int i, int j, int y, int state) {
        if (level == null) return;
        BlockPos p = at(i, j, y);
        cy = y;
        ci = i;
        cj = j;
        clientLastState = state;
        synchronized (clientMined) {
            clientMined.add(new long[] {p.asLong(), level.getGameTime(), state, 0});
            // (how long a block takes now, as seen: for the little miner's swing and the cracks)
            if (clientLastDig > 0) clientDigInterval = Mth.clamp(level.getGameTime() - clientLastDig, 1, 40) * 0.3F + clientDigInterval * 0.7F;
            clientLastDig = level.getGameTime();
            if (clientMined.size() > 160) clientMined.remove(0);
        }
    }

    /** Where it's digging now (the next block): client and server. */
    public BlockPos current() {
        return at(Math.min(ci, length - 1), Math.min(cj, width - 1), layer());
    }

    // ---- chunks kept loaded (the chunk loader) ----

    private void force(ServerLevel level, ChunkPos chunk) {
        if (chunk.equals(forced)) return;
        unforce();
        forced = chunk;
        QuarryChunks.CONTROLLER.forceChunk(level, worldPosition, chunk.x, chunk.z, true, true);
        ChunkPos own = new ChunkPos(worldPosition);
        QuarryChunks.CONTROLLER.forceChunk(level, worldPosition, own.x, own.z, true, true);
    }

    private void unforce() {
        if (forced != null && level instanceof ServerLevel server) {
            QuarryChunks.CONTROLLER.forceChunk(server, worldPosition, forced.x, forced.z, false, true);
            ChunkPos own = new ChunkPos(worldPosition);
            QuarryChunks.CONTROLLER.forceChunk(server, worldPosition, own.x, own.z, false, true);
        }
        forced = null;
    }

    private boolean unloading;

    @Override
    public void onChunkUnloaded() {
        unloading = true; // (the world closing, or its chunk let go: what it keeps loaded stays so - see QuarryChunks)
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (!unloading) unforce(); // (broken: lets go)
        super.setRemoved();
    }

    @Override
    public void clearRemoved() {
        unloading = false;
        super.clearRemoved();
    }

    // ---- the ore radar ----

    private int rx, rz, ry = Integer.MIN_VALUE;

    /** An ore dug: one fewer left (at once - not only at the radar's next count), one more dug. */
    private void dugOre(BlockState s, int i, int j, int y) {
        String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
        oresDug.merge(id, 1, Integer::sum);
        radar.computeIfPresent(id, (k, n) -> n > 1 ? n - 1 : null);
        // (and out of the count under way, if it's counted it already)
        boolean counted = ry != Integer.MIN_VALUE && (y > ry || y == ry && (i < rx || i == rx && j < rz));
        if (counted) radarCounting.computeIfPresent(id, (k, n) -> n > 1 ? n - 1 : null);
        sync();
    }

    /** Counts the ores left in the area, a little each tick (what's in loaded chunks), over and over. */
    private long radarFinished;

    private void countOres(ServerLevel level) {
        if (ry == Integer.MIN_VALUE && radarDone >= 1.0F && level.getGameTime() - radarFinished < 200) {
            return; // (counted: counted again after a while - not over and over, 4096 blocks every tick, for ever)
        }
        if (ry == Integer.MIN_VALUE || ry > layer()) {
            ry = layer();
            rx = rz = 0;
            radarCounting.clear();
        }
        long total = (long) width * length * Math.max(1, layer() - bottom() + 1);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        Direction f0 = facing(), right0 = f0.getClockWise();
        for (int k = 0; k < 2048; k++) {
            if (ry < bottom()) {
                radar.clear();
                radarCounting.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> radar.put(e.getKey(), e.getValue()));
                radarDone = 1;
                radarFinished = level.getGameTime();
                ry = Integer.MIN_VALUE;
                sync();
                return;
            }
            int jj = rz - (width - 1) / 2; // (as at(), without a new position each block)
            p.set(worldPosition.getX() + f0.getStepX() * (rx + 1) + right0.getStepX() * jj, ry,
                    worldPosition.getZ() + f0.getStepZ() * (rx + 1) + right0.getStepZ() * jj);
            if (level.isLoaded(p)) {
                BlockState s = level.getBlockState(p);
                if (s.is(Tags.Blocks.ORES)) {
                    radarCounting.merge(BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString(), 1, Integer::sum);
                }
            }
            rz++;
            if (rz >= width) {
                rz = 0;
                rx++;
                if (rx >= length) {
                    rx = 0;
                    ry--;
                }
            }
        }
        long doneNow = (long) (layer() - ry) * width * length;
        float f = (float) Math.min(1.0, doneNow / (double) total);
        if (radar.isEmpty() && level.getGameTime() - radarAt > 40) {
            radarAt = level.getGameTime();
            radarDone = f;
            sync();
        }
    }

    // ---- saved, and sent ----

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void saveCommon(CompoundTag tag) {
        tag.putIntArray("area", new int[] {width, length, depth});
        tag.putInt("skin", skin);
        tag.putBoolean("running", running);
        tag.putBoolean("show", showArea);
        tag.putInt("redstone", redstone);
        tag.putInt("status", status);
        tag.putIntArray("at", new int[] {cy, ci, cj});
        tag.putLong("mined", mined);
        tag.putInt("burn", burnLeft);
        if (owner != null) tag.putUUID("owner", owner);
        tag.putString("ownerName", ownerName);
        tag.putString("pick", pick);
        if (forced != null) tag.putLong("forced", forced.toLong());
        ListTag r = new ListTag();
        int n = 0;
        for (Map.Entry<String, Integer> e : radar.entrySet()) {
            if (n++ >= 48) break;
            CompoundTag t = new CompoundTag();
            t.putString("b", e.getKey());
            t.putInt("n", e.getValue());
            r.add(t);
        }
        tag.put("radar", r);
        ListTag d = new ListTag();
        for (Map.Entry<String, Integer> e : oresDug.entrySet()) {
            if (d.size() >= 48) break;
            CompoundTag t = new CompoundTag();
            t.putString("b", e.getKey());
            t.putInt("n", e.getValue());
            d.add(t);
        }
        tag.put("oresDug", d);
        tag.putFloat("radarDone", radarDone);
    }

    private void loadCommon(CompoundTag tag) {
        int[] a = tag.getIntArray("area");
        if (a.length == 3) {
            width = a[0];
            length = a[1];
            depth = a[2];
        }
        skin = tag.getInt("skin");
        running = tag.getBoolean("running");
        showArea = !tag.contains("show") || tag.getBoolean("show");
        redstone = Math.floorMod(tag.getInt("redstone"), REDSTONE_MODES);
        status = tag.getInt("status");
        int[] at = tag.getIntArray("at");
        if (at.length == 3) {
            cy = at[0];
            ci = at[1];
            cj = at[2];
        }
        mined = tag.getLong("mined");
        burnLeft = tag.getInt("burn");
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        ownerName = tag.getString("ownerName");
        if (tag.contains("pick")) pick = tag.getString("pick");
        forced = tag.contains("forced") ? new ChunkPos(tag.getLong("forced")) : null;
        radar.clear();
        for (var t : tag.getList("radar", 10)) {
            CompoundTag c = (CompoundTag) t;
            radar.put(c.getString("b"), c.getInt("n"));
        }
        radarDone = tag.getFloat("radarDone");
        oresDug.clear();
        for (var t : tag.getList("oresDug", 10)) {
            CompoundTag c = (CompoundTag) t;
            oresDug.put(c.getString("b"), c.getInt("n"));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveCommon(tag);
        tag.put("buffer", buffer.serializeNBT(registries));
        tag.put("upgrades", upgrades.serializeNBT(registries));
        tag.put("fuel", fuel.serializeNBT(registries));
        tag.putInt("fe", battery.getEnergyStored());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadCommon(tag);
        if (tag.contains("buffer")) buffer.deserializeNBT(registries, tag.getCompound("buffer"));
        if (tag.contains("upgrades")) readUpgrades(registries, tag.getCompound("upgrades"));
        if (tag.contains("fuel")) fuel.deserializeNBT(registries, tag.getCompound("fuel"));
        battery.set(tag.getInt("fe"));
    }

    /** To the client: its settings and progress, and its upgrades (the look shows some) - not what it holds. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveCommon(tag);
        tag.put("upgrades", upgrades.serializeNBT(registries));
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        loadCommon(tag);
        if (tag.contains("upgrades")) readUpgrades(registries, tag.getCompound("upgrades"));
    }

    /** Its upgrades read back - kept at six slots (one saved with four - before it had six - keeps its four, and gets two more). */
    private void readUpgrades(HolderLookup.Provider registries, CompoundTag tag) {
        upgrades.deserializeNBT(registries, tag);
        if (upgrades.getSlots() < QuarryMenu.UPGRADES) {
            List<ItemStack> had = new ArrayList<>();
            for (int i = 0; i < upgrades.getSlots(); i++) had.add(upgrades.getStackInSlot(i).copy());
            upgrades.setSize(QuarryMenu.UPGRADES);
            for (int i = 0; i < had.size(); i++) upgrades.setStackInSlot(i, had.get(i));
        }
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        handleUpdateTag(pkt.getTag(), registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Its things dropped (broken). */
    public void dropAll() {
        if (level == null) return;
        for (ItemStackHandler h : new ItemStackHandler[] {buffer, upgrades, fuel}) {
            for (int i = 0; i < h.getSlots(); i++) {
                Block.popResource(level, worldPosition, h.getStackInSlot(i));
                h.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    /** The radar's line for a block id: its item's name. */
    public static ItemStack icon(String blockId) {
        Block b = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(blockId));
        return new ItemStack(b.asItem());
    }
}
