package com.example.skyblocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What everyone's pocket player plays (wherever it's carried), told once a second to those within 64 blocks - so they
 * hear it from them and see its words round them - and parties: those who've joined someone's party have their pocket
 * player play what the host's does, in step (its song, its time, paused or not), till they leave or change it themselves.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class NowPlaying {
    /** Who's joined whose party (member: host). */
    private static final Map<UUID, UUID> PARTY = new HashMap<>();
    /** Seconds in a row a party member couldn't follow (too far, elsewhere, no pocket player at hand) - a party ends only after a while
     * of that, not at a moment's hiccup (a pocket player being moved, a teleport, the host reloading a chunk). */
    private static final Map<UUID, Integer> LOST = new HashMap<>();
    private static final int LOST_FOR = 80; // (20 seconds, checked 4 times a second)
    /** What each was last told (they're told again only when it changes - and every other second, so they know it holds). */
    private static final Map<UUID, List<NowPlayingPayload.Entry>> TOLD = new HashMap<>();

    private NowPlaying() {}

    /** The pocket player someone carries that's playing (else their first one); empty if none. */
    /** Everything someone carries: what they wear in curio slots (Curios), then their inventory. */
    static java.util.List<ItemStack> carried(ServerPlayer p) {
        java.util.List<ItemStack> all = new ArrayList<>(CuriosCompat.stacks(p));
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) all.add(p.getInventory().getItem(i));
        // (and what's held on the mouse in an open inventory - moved from one slot to another, or into a curio slot: still
        // theirs, not gone)
        if (p.containerMenu != null && !p.containerMenu.getCarried().isEmpty()) all.add(p.containerMenu.getCarried());
        return all;
    }

    static ItemStack pocket(ServerPlayer p) {
        ItemStack first = ItemStack.EMPTY;
        for (ItemStack s : carried(p)) {
            if (!s.is(ModItems.POCKET_PLAYER.get())) continue;
            TabletState st = s.get(ModComponents.TABLET.get());
            if (st != null && !st.source().isEmpty()) return s;
            if (first.isEmpty()) first = s;
        }
        return first;
    }

    /** Whether they're in someone else's party (following its host - not choosing for themselves). */
    public static boolean isMember(ServerPlayer p) {
        return PARTY.containsKey(p.getUUID());
    }

    public static void join(ServerPlayer member, UUID host) {
        if (member.getUUID().equals(host)) return;
        // (no chains: joining a member is joining their host)
        UUID h = PARTY.getOrDefault(host, host);
        if (h.equals(member.getUUID())) return;
        PARTY.put(member.getUUID(), h);
        follow(member.server);
    }

    public static void leave(ServerPlayer member) {
        PARTY.remove(member.getUUID());
        LOST.remove(member.getUUID());
        PARTY.values().removeIf(h -> h.equals(member.getUUID())); // (a host leaving: their party's over)
        PARTY.entrySet().removeIf(e -> e.getValue().equals(member.getUUID()));
    }

    /** Someone changed what theirs plays themselves: out of any party they'd joined. */
    public static void changedOwn(ServerPlayer p, int action) {
        if (action == TelevisionPayload.CHOOSE || action == TelevisionPayload.SEEK
                || action == TelevisionPayload.PLAY || action == TelevisionPayload.PAUSE || action == TelevisionPayload.STOP) {
            if (PARTY.remove(p.getUUID()) != null) return;
        }
        follow(p.server); // (a host's change: passed on straight away)
    }

    /** Each member's pocket player set to play what their host's does. */
    private static void follow(MinecraftServer server) {
        PARTY.entrySet().removeIf(e -> {
            ServerPlayer member = server.getPlayerList().getPlayer(e.getKey()), host = server.getPlayerList().getPlayer(e.getValue());
            if (member == null) {
                LOST.remove(e.getKey());
                return true; // (left the game)
            }
            ItemStack h = host == null ? ItemStack.EMPTY : pocket(host), m = pocket(member);
            if (host == null || member.level() != host.level() || member.distanceToSqr(host) > 128 * 128 || h.isEmpty() || m.isEmpty()) {
                int n = LOST.merge(e.getKey(), 1, Integer::sum);
                if (n >= LOST_FOR) {
                    LOST.remove(e.getKey());
                    return true;
                }
                return false; // (for now: kept, in case it's only a moment)
            }
            LOST.remove(e.getKey());
            TabletState hs = h.getOrDefault(ModComponents.TABLET.get(), TabletState.EMPTY), ms = m.getOrDefault(ModComponents.TABLET.get(), TabletState.EMPTY);
            TabletState want = new TabletState(ms.id().getMostSignificantBits() == 0 && ms.id().getLeastSignificantBits() == 0 ? UUID.randomUUID() : ms.id(),
                    hs.source(), hs.chosenBy(), hs.start(), hs.paused(), hs.at(), ms.volume(), hs.loop(), hs.item(), hs.shuffle(), hs.shuffleSeed(), hs.shuffleFirst());
            if (!want.equals(ms)) m.set(ModComponents.TABLET.get(), want);
            return false;
        });
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 5 != 0) return; // (4 times a second: a song starting reaches those near at once, not up to a second late)
        follow(server);
        List<ServerPlayer> all = server.getPlayerList().getPlayers();
        if (TOLD.size() > all.size()) {
            java.util.Set<UUID> online = new java.util.HashSet<>();
            for (ServerPlayer p : all) online.add(p.getUUID());
            TOLD.keySet().retainAll(online);
        }
        Map<UUID, TabletState> playing = new HashMap<>();
        for (ServerPlayer p : all) {
            // (two players carried that think they're the same one - a copied stack: the copy made its own, so each plays)
            java.util.Set<UUID> ids = new java.util.HashSet<>();
            for (ItemStack st : carried(p)) {
                if (!PocketPlayerItem.handheld(st)) continue;
                TabletState t = st.get(ModComponents.TABLET.get());
                if (t == null || t.id().getMostSignificantBits() == 0 && t.id().getLeastSignificantBits() == 0) continue;
                long now = p.level().getGameTime();
                if (t.waiting() && (now - t.start() > TabletState.WAIT || now < t.start()) && !isMember(p)) {
                    // (chosen, but never loaded by its holder - it starts anyway)
                    st.set(ModComponents.TABLET.get(), t = t.apply(TelevisionPayload.READY, "", 0, now, p.getGameProfile().getName(), p.getRandom()));
                }
                if (!ids.add(t.id())) {
                    st.set(ModComponents.TABLET.get(), new TabletState(UUID.randomUUID(), t.source(), t.chosenBy(), t.start(), t.paused(), t.at(), t.volume(),
                            t.loop(), t.item(), t.shuffle(), t.shuffleSeed(), t.shuffleFirst()));
                }
            }
            ItemStack s = pocket(p);
            TabletState st = s.isEmpty() ? null : s.get(ModComponents.TABLET.get());
            if (st != null && !st.source().isEmpty()) playing.put(p.getUUID(), st);
        }
        for (ServerPlayer to : all) {
            List<NowPlayingPayload.Entry> list = new ArrayList<>();
            for (ServerPlayer p : all) {
                boolean near = p.level() == to.level() && p.distanceToSqr(to) < 64 * 64;
                TabletState st = playing.get(p.getUUID());
                UUID host = PARTY.get(p.getUUID());
                if (near && (st != null || PARTY.containsValue(p.getUUID()) || PARTY.containsKey(p.getUUID()))) {
                    list.add(new NowPlayingPayload.Entry(p.getUUID(), p.getGameProfile().getName(), st == null ? TabletState.EMPTY : st,
                            host == null ? new UUID(0, 0) : host));
                }
            }
            List<NowPlayingPayload.Entry> was = TOLD.get(to.getUUID());
            boolean same = list.equals(was);
            if (same && (list.isEmpty() || server.getTickCount() % 40 != 0)) continue;
            TOLD.put(to.getUUID(), list);
            PacketDistributor.sendToPlayer(to, new NowPlayingPayload(list));
        }
    }
}
