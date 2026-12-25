package com.example.skyblocks;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/**
 * The whirlpool singularity: a vortex that keeps fluids - each kind its own band swirling down it, the funnel wider and
 * deeper the fuller it is. Buckets and any mod's pipes fill and empty it (a fluid handler). Built round with a
 * containment tank (tank frames along the edges of a 5, 7 or 9 cube, glass on its sides), it holds far more, and the tank
 * fills up with what it holds, in layers by how heavy each fluid is. Drain mode: it drains the fluid source blocks round
 * it. Fluids marked void (or in a marked tag) are taken in and gone.
 */
public class WhirlpoolBlockEntity extends BlockEntity {
    /** One kind of fluid kept, and how much (mB). */
    public static final class Entry {
        public final FluidStack fluid; // (amount 1: what it is)
        public long amount;

        Entry(FluidStack fluid, long amount) {
            this.fluid = fluid.copyWithAmount(1);
            this.amount = amount;
        }
    }

    public static final int[] TANKS = {9, 7, 5};
    public static final int MAX_TAGS = 16;
    /** How far round it source blocks are drained in drain mode (further in a tank: + its size). */
    public static final int DRAIN_RANGE = 8;

    private final List<Entry> entries = new ArrayList<>();
    private final Set<Fluid> voided = new HashSet<>();
    private final List<TagKey<Fluid>> voidTags = new ArrayList<>();
    private boolean drain;
    /** Shown as a plain tank of what it holds, not a whirlpool (its look only). */
    private boolean still;
    /** Its fluids shown in its looks in the order of its list (moved about in its screen), not by how heavy each is. */
    private boolean ownOrder;
    /** Its look (SKINS): the whirlpool, or a skin (client/StorageSkins). */
    private int skin;
    public static final String[] SKINS = {"whirlpool", "planet", "bubbles", "helix"};
    /** Its containment tank: how many blocks across (0: none). */
    private int tank;
    /** Its frames drawn plain (formed, lit - but not as girders, corners and panels): chosen in its screen. */
    private boolean plainFrames;

    public boolean plainFrames() {
        return plainFrames;
    }

    private long total;
    private int lastSignal = -1;
    /** (Server: a tank frame was put down near it; changes not yet sent to the client.) */
    private boolean relink, syncPending;

    public void relinkSoon() {
        relink = true;
    }
    /** (Drain mode, server: source blocks found, waiting to be drained; which layer of its range is looked at next.) */
    private final java.util.ArrayDeque<BlockPos> sources = new java.util.ArrayDeque<>();
    private int scanLayer;
    /** (Client: when what it holds last changed - its surface ripples; how full it looks now, easing.) */
    public long rippleAt;
    public float shownFull = -1.0F;
    /** (client) the whirlpool's look in its tank as last worked out - kept while it stays the same (WhirlpoolRenderer) */
    public Object tankLook;
    /** (Client, the plain tank: when each fluid was last seen coming in - poured in from the top - and each layer's height as shown, sliding.) */
    public final java.util.Map<net.minecraft.world.level.material.Fluid, Long> pouredAt = new java.util.HashMap<>();
    public final java.util.Map<net.minecraft.world.level.material.Fluid, Float> shownShare = new java.util.HashMap<>();
    public float labelFade;
    public long lastFrame;
    private boolean seenOnce;

    public WhirlpoolBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WHIRLPOOL.get(), pos, state);
    }

    public List<Entry> entries() {
        return entries;
    }

    public Set<Fluid> voided() {
        return voided;
    }

    public List<TagKey<Fluid>> voidTags() {
        return voidTags;
    }

    public boolean drain() {
        return drain;
    }

    public boolean still() {
        return still;
    }

    public int skin() {
        return skin;
    }

    public void cycleSkin() {
        skin = (skin + 1) % SKINS.length;
        changed(true);
    }

    public boolean ownOrder() {
        return ownOrder;
    }

    public void toggleOwnOrder() {
        ownOrder = !ownOrder;
        changed(true);
    }

    /** A fluid moved up (-1) or down (+1) its list - shown in that order from then on. */
    public void move(int index, int dir) {
        int to = index + dir;
        if (index < 0 || index >= entries.size() || to < 0 || to >= entries.size()) return;
        java.util.Collections.swap(entries, index, to);
        ownOrder = true;
        changed(true);
    }

    public void togglePlainFrames() {
        plainFrames = !plainFrames;
        if (tank > 0 && level != null && !level.isClientSide) setFrames(tank, true);
        changed(true);
    }

    public void toggleStill() {
        still = !still;
        changed(true);
    }

    public int tank() {
        return tank;
    }

    public long total() {
        return total;
    }

    /** How much it holds of each fluid (mB): 1024 buckets; in a tank 5, 7, 9 across, 16384, 65536, 262144. */
    public long capacity() {
        return tank >= 9 ? 262_144_000L : tank >= 7 ? 65_536_000L : tank >= 5 ? 16_384_000L : 1_024_000L;
    }

    /** How many kinds of fluid: 8; in a tank 16, 32, 64. */
    public int maxKinds() {
        return tank >= 9 ? 64 : tank >= 7 ? 32 : tank >= 5 ? 16 : 8;
    }

    public float fullness() {
        // (each fluid has its own limit: how full they are, on average)
        return entries.isEmpty() ? 0.0F : (float) Math.min(1.0, (double) total / ((double) capacity() * entries.size()));
    }

    public int signal() {
        return total <= 0 ? 0 : Math.max(1, (int) Math.floor(fullness() * 15.0));
    }

    /** Whether this fluid is taken in and gone (marked, or in a marked tag). */
    public boolean voids(FluidStack stack) {
        if (voided.contains(stack.getFluid())) {
            return true;
        }
        for (TagKey<Fluid> tag : voidTags) {
            if (stack.getFluid().is(tag)) {
                return true;
            }
        }
        return false;
    }

    public void toggleVoid(Fluid fluid) {
        if (!voided.remove(fluid)) {
            voided.add(fluid);
        }
        changed(true);
    }

    /** Adds a fluid tag ("c:water", "#minecraft:lava") to the void filter, or takes it out. */
    public void toggleVoidTag(String text) {
        String t = text.trim();
        if (t.startsWith("#")) {
            t = t.substring(1);
        }
        ResourceLocation id = ResourceLocation.tryParse(t);
        if (id == null) {
            return;
        }
        TagKey<Fluid> tag = TagKey.create(Registries.FLUID, id);
        if (!voidTags.remove(tag)) {
            if (voidTags.size() >= MAX_TAGS) {
                return;
            }
            voidTags.add(tag);
        }
        changed(true);
    }

    public void toggleDrain() {
        drain = !drain;
        sources.clear();
        changed(true);
    }

    // ---- filling and emptying ----

    @Nullable
    private Entry find(FluidStack stack) {
        for (Entry e : entries) {
            if (FluidStack.isSameFluidSameComponents(e.fluid, stack)) {
                return e;
            }
        }
        return null;
    }

    /** Puts in as much of this as it can; how much it took. */
    public int fill(FluidStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (voids(stack)) {
            return stack.getAmount(); // (gone)
        }
        Entry e = find(stack);
        if (e == null && entries.size() >= maxKinds()) {
            return 0;
        }
        int n = (int) Math.min(stack.getAmount(), capacity() - (e == null ? 0 : e.amount)); // (the limit: each fluid's own)
        if (n <= 0) {
            return 0;
        }
        if (!simulate) {
            if (e == null) {
                entries.add(new Entry(stack, n));
            } else {
                e.amount += n;
            }
            total += n;
            changed(true);
        }
        return n;
    }

    /** Takes out up to {@code amount} of this fluid. */
    public FluidStack drain(FluidStack like, int amount, boolean simulate) {
        Entry e = find(like);
        if (e == null || amount <= 0) {
            return FluidStack.EMPTY;
        }
        int n = (int) Math.min(amount, e.amount);
        FluidStack out = e.fluid.copyWithAmount(n);
        if (!simulate) {
            e.amount -= n;
            total -= n;
            if (e.amount <= 0) {
                entries.remove(e);
            }
            changed(true);
        }
        return out;
    }

    public final IFluidHandler handler = new IFluidHandler() {
        @Override
        public int getTanks() {
            return entries.size() + 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            if (tank < 0 || tank >= entries.size()) {
                return FluidStack.EMPTY;
            }
            Entry e = entries.get(tank);
            return e.fluid.copyWithAmount((int) Math.min(e.amount, Integer.MAX_VALUE));
        }

        @Override
        public int getTankCapacity(int tank) {
            return (int) Math.min(capacity(), Integer.MAX_VALUE);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return true;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return WhirlpoolBlockEntity.this.fill(resource, action.simulate());
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return WhirlpoolBlockEntity.this.drain(resource, resource.getAmount(), action.simulate());
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return entries.isEmpty() ? FluidStack.EMPTY : WhirlpoolBlockEntity.this.drain(entries.get(0).fluid, maxDrain, action.simulate());
        }
    };

    private void changed(boolean looks) {
        setChanged();
        if (level != null && !level.isClientSide) {
            if (looks) {
                syncPending = true; // (sent at most every few ticks)
            }
            int s = signal();
            if (s != lastSignal) {
                lastSignal = s;
                level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            }
        }
    }

    // ---- the containment tank ----

    /** Whether a tank this size is round it: tank frames along every edge, glass on its sides, nothing inside. */
    private boolean tankFits(int size) {
        int r = (size - 1) / 2;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // (each column's chunk fetched once and its blocks read straight from it - what the level's own lookups do, block
        // by block; the same blocks, the same answer, in any order)
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                p.set(worldPosition.getX() + dx, worldPosition.getY(), worldPosition.getZ() + dz);
                net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkAt(p);
                for (int dy = -r; dy <= r; dy++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    int rims = (Math.abs(dx) == r ? 1 : 0) + (Math.abs(dy) == r ? 1 : 0) + (Math.abs(dz) == r ? 1 : 0);
                    p.setY(worldPosition.getY() + dy);
                    boolean outside = level.isOutsideBuildHeight(p);
                    BlockState s = outside ? net.minecraft.world.level.block.Blocks.VOID_AIR.defaultBlockState() : chunk.getBlockState(p);
                    if (rims >= 2) {
                        if (!(s.getBlock() instanceof TankFrameBlock)) {
                            return false;
                        }
                        if (chunk.getBlockEntity(p, net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.IMMEDIATE) instanceof TankFrameBlockEntity f
                                && f.master() != null && !f.master().equals(worldPosition)
                                && level.getBlockEntity(f.master()) instanceof WhirlpoolBlockEntity other && other.tank > 0) {
                            return false; // (another one's)
                        }
                    } else if (rims == 1) {
                        if (!s.is(Tags.Blocks.GLASS_BLOCKS) && !s.is(ModBlocks.TANK_GLASS.get()) && !(s.getBlock() instanceof TankFrameBlock)) {
                            return false; // (its sides: glass)
                        }
                    } else if (!s.isAir()) {
                        return false; // (inside: room for what it holds)
                    }
                }
            }
        }
        return true;
    }

    private void setFrames(int size, boolean formed) {
        int r = (size - 1) / 2;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    int rims = (Math.abs(dx) == r ? 1 : 0) + (Math.abs(dy) == r ? 1 : 0) + (Math.abs(dz) == r ? 1 : 0);
                    if (rims < 1) {
                        continue;
                    }
                    p.set(worldPosition.getX() + dx, worldPosition.getY() + dy, worldPosition.getZ() + dz);
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof TankGlassBlock) { // (its glass: seamless while formed)
                        if (s.getValue(TankGlassBlock.FORMED) != formed) {
                            level.setBlock(p, s.setValue(TankGlassBlock.FORMED, formed), Block.UPDATE_CLIENTS);
                        }
                        continue;
                    }
                    if (!(s.getBlock() instanceof TankFrameBlock) || !(level.getBlockEntity(p) instanceof TankFrameBlockEntity f)) {
                        continue;
                    }
                    if (formed) {
                        f.setMaster(worldPosition);
                    } else if (f.master() == null || f.master().equals(worldPosition)) {
                        f.setMaster(null);
                    } else {
                        continue;
                    }
                    // (formed, it's drawn as its part of the whole: a corner, an edge, a face)
                    BlockState next = FramePart.shape(s.setValue(TankFrameBlock.FORMED, formed), dx, dy, dz, r, formed && !plainFrames);
                    if (next != s) {
                        level.setBlock(p, next, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
    }

    private void checkTank() {
        long timed = System.nanoTime();
        checkTank0();
        com.example.skyblocks.client.RenderTest.time("whirlpool tank check", timed);
    }

    private void checkTank0() {
        int found = 0;
        if (tank > 0 && tankFits(tank)) {
            found = tank;
        } else {
            for (int size : TANKS) {
                if (tankFits(size)) {
                    found = size;
                    break;
                }
            }
        }
        if (found != tank) {
            if (tank > 0) {
                setFrames(tank, false);
            }
            boolean grew = found > tank;
            tank = found;
            if (tank > 0) {
                setFrames(tank, true);
            }
            BlockState s = level.getBlockState(worldPosition);
            if (s.getBlock() instanceof WhirlpoolBlock && s.getValue(WhirlpoolBlock.IN_TANK) != (tank > 0)) {
                level.setBlock(worldPosition, s.setValue(WhirlpoolBlock.IN_TANK, tank > 0), Block.UPDATE_CLIENTS);
            }
            // (out of its tank with more than it can hold alone: it keeps it all, but takes no more till it's below)
            level.playSound(null, worldPosition, grew ? SoundEvents.CONDUIT_ACTIVATE : SoundEvents.CONDUIT_DEACTIVATE, SoundSource.BLOCKS, 1.0F, 1.0F);
            changed(true);
        } else if (tank > 0 && relink) {
            relink = false;
            setFrames(tank, true); // (frames put in since: linked too)
        }
    }

    public void unform() {
        if (tank > 0 && level != null && !level.isClientSide) {
            setFrames(tank, false);
            tank = 0;
        }
    }

    // ---- drain mode: the source blocks round it drained, in streams ----

    public static void serverTick(Level level, BlockPos pos, BlockState state, WhirlpoolBlockEntity be) {
        if (be.syncPending && level.getGameTime() % 4 == 0) {
            be.syncPending = false;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
        long time = level.getGameTime() + pos.hashCode();
        if (time % 20 == 0) {
            be.checkTank();
        }
        if (!be.drain || !(level instanceof ServerLevel server)) {
            return;
        }
        int range = DRAIN_RANGE + be.tank;
        if (time % 2 == 0) {
            be.scanLayer(server, range);
        }
        if (time % 4 == 0) {
            for (int i = 0; i < 2 && !be.sources.isEmpty(); i++) {
                be.drainSource(server, be.sources.poll());
            }
        }
    }

    /** Looks through one layer of its range for source blocks (the whole range, a layer a turn). */
    private void scanLayer(ServerLevel server, int range) {
        if (sources.size() > 64) {
            return;
        }
        int r = tank > 0 ? (tank - 1) / 2 : 0;
        scanLayer = Math.floorMod(scanLayer, range * 2 + 1);
        int dy = scanLayer - range;
        scanLayer++;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                if (Math.abs(dx) <= r && Math.abs(dy) <= r && Math.abs(dz) <= r) {
                    continue; // (its own tank)
                }
                p.set(worldPosition.getX() + dx, worldPosition.getY() + dy, worldPosition.getZ() + dz);
                if (!server.isLoaded(p)) {
                    continue;
                }
                BlockState s = server.getBlockState(p);
                if (s.getBlock() instanceof LiquidBlock && s.getFluidState().isSource()) {
                    sources.add(p.immutable());
                }
            }
        }
    }

    private void drainSource(ServerLevel server, BlockPos p) {
        BlockState s = server.getBlockState(p);
        FluidState fs = s.getFluidState();
        if (!(s.getBlock() instanceof LiquidBlock) || !fs.isSource()) {
            return;
        }
        FluidStack stack = new FluidStack(fs.getType(), 1000);
        if (fill(stack, true) < 1000) {
            return; // (no room)
        }
        server.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        fill(stack, false);
        // a stream from where it was to the vortex
        Vec3 from = Vec3.atCenterOf(p), to = Vec3.atCenterOf(worldPosition);
        BlockParticleOption particle = new BlockParticleOption(ParticleTypes.BLOCK, fs.createLegacyBlock());
        for (int k = 0; k <= 10; k++) {
            double t = k / 10.0;
            Vec3 at = from.lerp(to, t).add(0.0, Math.sin(t * Math.PI) * from.distanceTo(to) * 0.25, 0.0);
            server.sendParticles(particle, at.x, at.y, at.z, 2, 0.08, 0.08, 0.08, 0.0);
        }
        if (server.getRandom().nextInt(3) == 0) {
            server.playSound(null, worldPosition, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.4F, 0.8F + server.getRandom().nextFloat() * 0.3F);
        }
    }

    // ---- saving, and what the client sees ----

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        save(tag, registries);
    }

    private void save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Entry e : entries) {
            CompoundTag t = new CompoundTag();
            t.put("fluid", e.fluid.save(registries));
            t.putLong("amount", e.amount);
            list.add(t);
        }
        tag.put("fluids", list);
        ListTag gone = new ListTag();
        for (Fluid f : voided) {
            gone.add(StringTag.valueOf(BuiltInRegistries.FLUID.getKey(f).toString()));
        }
        tag.put("void", gone);
        ListTag tags = new ListTag();
        for (TagKey<Fluid> t : voidTags) {
            tags.add(StringTag.valueOf(t.location().toString()));
        }
        tag.put("voidTags", tags);
        tag.putBoolean("drain", drain);
        tag.putBoolean("still", still);
        tag.putBoolean("ownOrder", ownOrder);
        tag.putBoolean("plainFrames", plainFrames);
        tag.putInt("skin", skin);
        tag.putInt("tank", tank);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        long before = total;
        java.util.Map<net.minecraft.world.level.material.Fluid, Long> had = new java.util.HashMap<>();
        for (Entry e : entries) {
            had.merge(e.fluid.getFluid(), e.amount, Long::sum);
        }
        entries.clear();
        total = 0;
        for (Tag t : tag.getList("fluids", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            FluidStack f = FluidStack.parseOptional(registries, c.getCompound("fluid"));
            long amount = c.getLong("amount");
            if (!f.isEmpty() && amount > 0) {
                entries.add(new Entry(f, amount));
                total += amount;
            }
        }
        if (total != before) {
            rippleAt = System.currentTimeMillis();
        }
        if (level != null && level.isClientSide) {
            if (seenOnce) { // (more of a fluid than before: it's being poured in)
                long now = System.currentTimeMillis();
                for (Entry e : entries) {
                    if (e.amount > had.getOrDefault(e.fluid.getFluid(), 0L)) {
                        pouredAt.put(e.fluid.getFluid(), now);
                    }
                }
            }
            seenOnce = true;
        }
        voided.clear();
        for (Tag t : tag.getList("void", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(t.getAsString());
            if (id != null) {
                BuiltInRegistries.FLUID.getOptional(id).ifPresent(voided::add);
            }
        }
        voidTags.clear();
        for (Tag t : tag.getList("voidTags", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(t.getAsString());
            if (id != null && voidTags.size() < MAX_TAGS) {
                voidTags.add(TagKey.create(Registries.FLUID, id));
            }
        }
        drain = tag.getBoolean("drain");
        still = tag.getBoolean("still");
        ownOrder = tag.getBoolean("ownOrder");
        plainFrames = tag.getBoolean("plainFrames");
        skin = Math.floorMod(tag.getInt("skin"), SKINS.length);
        tank = tag.getInt("tank");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        save(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Itself as an item, keeping what it holds. */
    public ItemStack asItem(HolderLookup.Provider registries) {
        ItemStack stack = new ItemStack(ModItems.WHIRLPOOL.get());
        if (!entries.isEmpty() || !voided.isEmpty() || !voidTags.isEmpty() || drain || still || ownOrder) {
            CompoundTag tag = saveWithoutMetadata(registries);
            tag.remove("tank");
            net.minecraft.world.item.BlockItem.setBlockEntityData(stack, ModBlockEntities.WHIRLPOOL.get(), tag);
        }
        return stack;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }
}
