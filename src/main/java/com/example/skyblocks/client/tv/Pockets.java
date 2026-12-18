package com.example.skyblocks.client.tv;

import com.example.skyblocks.ModComponents;
import com.example.skyblocks.ModItems;
import com.example.skyblocks.NowPlayingPayload;
import com.example.skyblocks.TabletState;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * The pocket players near you, as the server tells once a second (NowPlaying): what each plays and whose party
 * they're in - and your own, from your inventory. Players in step with one another (a party) share one player here,
 * so a party sounds as one.
 */
public final class Pockets {
    private static final Map<UUID, NowPlayingPayload.Entry> NEAR = new HashMap<>();
    private static long heard;

    private Pockets() {}

    public static void heard(NowPlayingPayload p) {
        NEAR.clear();
        for (NowPlayingPayload.Entry e : p.entries()) NEAR.put(e.player(), e);
        heard = System.currentTimeMillis();
    }

    private static boolean fresh() {
        return System.currentTimeMillis() - heard < 10000; // (told every 2 seconds: a hitch - a song loading - isn't the party gone)
    }

    /** Everyone near (with a pocket player playing, or hosting a party). */
    public static java.util.Collection<NowPlayingPayload.Entry> near() {
        return fresh() ? NEAR.values() : java.util.List.of();
    }

    /** Whose party someone's in (none: null). */
    @Nullable
    public static UUID hostOf(UUID player) {
        NowPlayingPayload.Entry e = fresh() ? NEAR.get(player) : null;
        return e == null || e.host().getMostSignificantBits() == 0 && e.host().getLeastSignificantBits() == 0 ? null : e.host();
    }

    /** Your own pocket player that's playing (else null): the stack. */
    public static ItemStack mine() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return ItemStack.EMPTY;
        java.util.List<ItemStack> all = new java.util.ArrayList<>(com.example.skyblocks.CuriosCompat.stacks(mc.player));
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) all.add(mc.player.getInventory().getItem(i));
        for (ItemStack s : all) {
            TabletState st = s.is(ModItems.POCKET_PLAYER.get()) ? s.get(ModComponents.TABLET.get()) : null;
            if (st != null && !st.source().isEmpty()) return s;
        }
        return ItemStack.EMPTY;
    }

    /** What someone's pocket player plays (you: yours), or null - unless it's in step with one already played here. */
    @Nullable
    public static TabletState playing(UUID player) {
        TabletState s = state(player);
        if (s == null) return null;
        Minecraft mc = Minecraft.getInstance();
        TabletState own = mc.player == null ? null : state(mc.player.getUUID());
        if (own != null && !player.equals(mc.player.getUUID()) && same(own, s)) return null;
        for (NowPlayingPayload.Entry e : near()) {
            if (e.player().compareTo(player) < 0 && (mc.player == null || !e.player().equals(mc.player.getUUID())) && same(e.state(), s)) return null;
        }
        return s;
    }

    /** What someone's pocket player plays (you: yours), or null. */
    @Nullable
    public static TabletState state(UUID player) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && player.equals(mc.player.getUUID())) {
            ItemStack s = mine();
            return s.isEmpty() ? null : s.get(ModComponents.TABLET.get());
        }
        NowPlayingPayload.Entry e = fresh() ? NEAR.get(player) : null;
        return e == null || e.state().source().isEmpty() ? null : e.state();
    }

    /** The player its sound and words come from here (theirs, or the one it's in step with). */
    @Nullable
    public static VideoPlayer player(UUID player) {
        TabletState s = state(player);
        if (s == null) return null;
        VideoPlayer p = TvPlayers.tablet(s.id());
        if (p != null) return p;
        Minecraft mc = Minecraft.getInstance();
        TabletState own = mc.player == null ? null : state(mc.player.getUUID());
        if (own != null && same(own, s)) return TvPlayers.tablet(own.id());
        for (NowPlayingPayload.Entry e : near()) {
            if (same(e.state(), s) && (p = TvPlayers.tablet(e.state().id())) != null) return p;
        }
        return null;
    }

    private static boolean same(TabletState a, TabletState b) {
        return a.source().equals(b.source()) && a.start() == b.start() && a.paused() == b.paused() && a.at() == b.at() && a.item() == b.item();
    }
}
