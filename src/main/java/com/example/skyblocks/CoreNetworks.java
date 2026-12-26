package com.example.skyblocks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Power cores linked wirelessly (CoreTunerItem): which network each is in, each network's settings (across dimensions or
 * not, a transfer loss or not), and the core each player charges their gear from (PowerCoreBlockEntity). Kept with the
 * world. A network's cores share their energy: each holds the same share of what it can hold (the first loaded one of a
 * network - or of each dimension's part of it, kept to their own dimensions - evens them out every half second).
 */
public class CoreNetworks extends SavedData {
    /** A network's settings: its cores' energy evened out across dimensions too; 5% of what moves between them lost. */
    public record Settings(boolean acrossDimensions, boolean loss) {}

    public static final float LOSS = 0.05F;
    public static final int MAX_CORES = 32;

    private final Map<GlobalPos, Integer> netOf = new HashMap<>();
    private final Map<Integer, Settings> settings = new HashMap<>();
    private final Map<UUID, GlobalPos> chargers = new HashMap<>();
    private int next = 1;
    /** (Each network's cores, in order: worked out again when they change.) */
    private final Map<Integer, List<GlobalPos>> members = new HashMap<>();

    public static CoreNetworks get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(CoreNetworks::new, CoreNetworks::load, null), "skyblocks_core_networks");
    }

    @Nullable
    public Integer netOf(GlobalPos core) {
        return netOf.get(core);
    }

    public Settings settings(int net) {
        return settings.getOrDefault(net, new Settings(true, false));
    }

    public void setSettings(int net, Settings s) {
        settings.put(net, s);
        setDirty();
    }

    /** A network's cores (sorted: the same order everywhere). */
    public List<GlobalPos> members(int net) {
        return members.computeIfAbsent(net, n -> {
            List<GlobalPos> l = new ArrayList<>();
            netOf.forEach((p, id) -> {
                if (id == n) {
                    l.add(p);
                }
            });
            l.sort(ORDER);
            return l;
        });
    }

    private static final Comparator<GlobalPos> ORDER = Comparator.comparing((GlobalPos p) -> p.dimension().location().toString())
            .thenComparingLong(p -> p.pos().asLong());

    /** Two cores linked: one network (theirs joined, if they were in two). Null if it'd be too big. */
    @Nullable
    public Integer link(GlobalPos a, GlobalPos b) {
        Integer na = netOf.get(a), nb = netOf.get(b);
        if (na != null && na.equals(nb)) {
            return na;
        }
        int size = (na == null ? 1 : members(na).size()) + (nb == null ? 1 : members(nb).size());
        if (size > MAX_CORES) {
            return null;
        }
        int id;
        if (na == null && nb == null) {
            id = next++;
            netOf.put(a, id);
            netOf.put(b, id);
        } else if (na == null) {
            id = nb;
            netOf.put(a, id);
        } else if (nb == null) {
            id = na;
            netOf.put(b, id);
        } else {
            id = na;
            for (GlobalPos p : members(nb)) {
                netOf.put(p, id);
            }
            settings.remove(nb);
            members.remove(nb);
        }
        members.remove(id);
        setDirty();
        return id;
    }

    /** A core out of its network (the last one left alone isn't a network any more). */
    public void unlink(GlobalPos core) {
        Integer id = netOf.remove(core);
        if (id == null) {
            return;
        }
        members.remove(id);
        List<GlobalPos> left = members(id);
        if (left.size() < 2) {
            for (GlobalPos p : left) {
                netOf.remove(p);
            }
            settings.remove(id);
            members.remove(id);
        }
        setDirty();
    }

    /** A core gone (broken): out of its network, and no one charges from it now. */
    public void removed(GlobalPos core) {
        unlink(core);
        if (chargers.values().removeIf(core::equals)) {
            setDirty();
        }
    }

    @Nullable
    public GlobalPos chargingFrom(UUID player) {
        return chargers.get(player);
    }

    /** A player's gear charged from this core (or not any more, if it was). Whether it is now. */
    public boolean toggleCharging(UUID player, GlobalPos core) {
        boolean now = !core.equals(chargers.get(player));
        if (now) {
            chargers.put(player, core);
        } else {
            chargers.remove(player);
        }
        setDirty();
        return now;
    }

    /** Who charges from this core. */
    public List<UUID> chargersOf(GlobalPos core) {
        List<UUID> l = new ArrayList<>();
        chargers.forEach((u, p) -> {
            if (p.equals(core)) {
                l.add(u);
            }
        });
        return l;
    }

    // ---- saving ----

    private static GlobalPos read(CompoundTag t) {
        ResourceKey<net.minecraft.world.level.Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("d")));
        return GlobalPos.of(dim, BlockPos.of(t.getLong("p")));
    }

    private static CompoundTag write(GlobalPos p) {
        CompoundTag t = new CompoundTag();
        t.putString("d", p.dimension().location().toString());
        t.putLong("p", p.pos().asLong());
        return t;
    }

    private static CoreNetworks load(CompoundTag tag, HolderLookup.Provider registries) {
        CoreNetworks n = new CoreNetworks();
        n.next = Math.max(1, tag.getInt("next"));
        for (Tag e : tag.getList("cores", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            n.netOf.put(read(t), t.getInt("n"));
        }
        for (Tag e : tag.getList("settings", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            n.settings.put(t.getInt("n"), new Settings(t.getBoolean("dims"), t.getBoolean("loss")));
        }
        for (Tag e : tag.getList("chargers", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) e;
            n.chargers.put(t.getUUID("u"), read(t));
        }
        return n;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("next", next);
        ListTag cores = new ListTag();
        netOf.forEach((p, id) -> {
            CompoundTag t = write(p);
            t.putInt("n", id);
            cores.add(t);
        });
        tag.put("cores", cores);
        ListTag s = new ListTag();
        settings.forEach((id, v) -> {
            CompoundTag t = new CompoundTag();
            t.putInt("n", id);
            t.putBoolean("dims", v.acrossDimensions());
            t.putBoolean("loss", v.loss());
            s.add(t);
        });
        tag.put("settings", s);
        ListTag c = new ListTag();
        chargers.forEach((u, p) -> {
            CompoundTag t = write(p);
            t.putUUID("u", u);
            c.add(t);
        });
        tag.put("chargers", c);
        return tag;
    }

    /** A network's core, if it's loaded now. */
    @Nullable
    public static PowerCoreBlockEntity loaded(MinecraftServer server, GlobalPos p) {
        ServerLevel level = server.getLevel(p.dimension());
        if (level == null || !level.isLoaded(p.pos())) {
            return null;
        }
        return level.getBlockEntity(p.pos()) instanceof PowerCoreBlockEntity be && !be.isRemoved() ? be : null;
    }
}
