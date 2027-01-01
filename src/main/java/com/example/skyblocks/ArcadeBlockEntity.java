package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** An arcade cabinet: each of its games' scoreboard (the top three scores, and who got them). */
public class ArcadeBlockEntity extends BlockEntity {
    public static final String[] GAMES = {"snake", "breakout", "tetris", "whisker_maze", "pong", "frogger", "minesweeper", "showdown", "pulse_rider", "nightfall", "royal_rush"};
    /** The colours of a game's little picture on the screen (ArcadeFramePayload's cells). */
    public static final int[] PALETTE = {0x070B16, 0x3CC85A, 0xBEFF8C, 0xFF3A4A, 0xFFFFFF, 0x9AD8FF, 0xFF4D5E, 0xFF9A2E,
            0xFFE74A, 0x5BFF6A, 0x4DA6FF, 0xB45BFF, 0x00E5FF, 0x3A4A6A, 0x1A2238, 0xFF7AD9};
    /** The games' names as written on a trophy. */
    public static final String[] TITLES = {"Snake", "Breakout", "Tetris", "Whisker Maze", "Pong", "Frogger", "Minesweeper", "Tikkin", "Pulse Rider", "Nightfall", "Royal Rush"};
    /** Each game's scoreboard: its top three scores (best first) and who got them. */
    private final int[][] top = new int[GAMES.length][3];
    private final String[][] topBy = new String[GAMES.length][3];
    /** For each game, the best score each player has had a trophy for (one trophy for each new score on the board). */
    @SuppressWarnings("unchecked")
    private final java.util.Map<String, Integer>[] claimedBy = new java.util.Map[GAMES.length];

    {
        for (int g = 0; g < GAMES.length; g++) {
            java.util.Arrays.fill(topBy[g], "");
            claimedBy[g] = new java.util.HashMap<>();
        }
    }
    /** Client only: what someone is playing on it now (the picture, the game, their score and name; when it came). */
    public int[] livePicture;
    public int liveW, liveH, liveInput;
    /** Client only: the stick (how far over, how far forward) and the six buttons (how far down), easing to what's held. */
    public float stickX, stickY;
    public final float[] pushed = new float[6];
    public long pushedAt;
    public int liveGame, liveScore;
    public String liveName = "";
    public long liveAt = Long.MIN_VALUE / 2;

    /** The ghosts kept here (Tikkin: how each player fights, to fight at this cabinet) - the newest eight. */
    public record GhostEntry(String name, int fighter, String profile, long time) {}

    private final java.util.List<GhostEntry> ghosts = new java.util.ArrayList<>();

    public java.util.List<GhostEntry> ghosts() {
        return ghosts;
    }

    /** A player's ghost, kept (theirs replaced; past eight, the oldest gone). */
    public void putGhost(String name, int fighter, String profile) {
        ghosts.removeIf(g -> g.name().equals(name));
        ghosts.add(0, new GhostEntry(name, fighter, profile, level == null ? 0 : level.getGameTime()));
        while (ghosts.size() > 8) ghosts.remove(ghosts.size() - 1);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public ArcadeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ARCADE.get(), pos, state);
    }

    public int best(int game) {
        return top[game][0];
    }

    public String bestBy(int game) {
        return topBy[game][0];
    }

    /** The scoreboard's place (0 first .. 2 third): its score (0 if no one's there yet) and whose. */
    public int top(int game, int place) {
        return top[game][place];
    }

    public String topBy(int game, int place) {
        return topBy[game][place];
    }

    /** Where this player is on a game's scoreboard: 1, 2 or 3 - or 0, not on it. */
    public int placeOf(int game, String name) {
        if (game < 0 || game >= GAMES.length || name.isEmpty()) return 0;
        for (int r = 0; r < 3; r++) if (top[game][r] > 0 && name.equals(topBy[game][r])) return r + 1;
        return 0;
    }

    /** Whether this player is on a game's scoreboard with a score they haven't had a trophy for yet. */
    public boolean claimable(int game, String name) {
        int place = placeOf(game, name);
        return place > 0 && top[game][place - 1] > claimedBy[game].getOrDefault(name, 0);
    }

    /** This player claims their trophy for a game: its place (1 gold, 2 silver, 3 bronze) - 0 if there's none for them. */
    public int claim(int game, String name) {
        if (!claimable(game, name)) return 0;
        int place = placeOf(game, name);
        claimedBy[game].put(name, top[game][place - 1]);
        setChanged();
        return place;
    }

    /** A game played to its end: onto the scoreboard if it's in the top three (each player once there, with their best). */
    public void scored(int game, int score, String name) {
        if (game < 0 || game >= GAMES.length || score <= 0) return;
        int[] s = top[game];
        String[] by = topBy[game];
        int had = placeOf(game, name);
        if (had > 0 && s[had - 1] >= score) return; // (they've done better already)
        if (had == 0 && score <= s[2]) return; // (not enough for the board)
        // (their old place taken off, everyone below moved up)
        if (had > 0) {
            for (int r = had - 1; r < 2; r++) {
                s[r] = s[r + 1];
                by[r] = by[r + 1];
            }
            s[2] = 0;
            by[2] = "";
        }
        int at = 0;
        while (at < 3 && s[at] >= score) at++;
        for (int r = 2; r > at; r--) {
            s[r] = s[r - 1];
            by[r] = by[r - 1];
        }
        s[at] = score;
        by[at] = name;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        for (int i = 0; i < GAMES.length; i++) {
            // (the best, as before the scoreboard - and the whole board, and who's had trophies)
            tag.putInt(GAMES[i], top[i][0]);
            tag.putString(GAMES[i] + "_by", topBy[i][0]);
            tag.putInt(GAMES[i] + "_claimed", claimedBy[i].getOrDefault(topBy[i][0], 0));
            tag.putIntArray(GAMES[i] + "_top", top[i]);
            net.minecraft.nbt.ListTag names = new net.minecraft.nbt.ListTag();
            for (String n : topBy[i]) names.add(net.minecraft.nbt.StringTag.valueOf(n));
            tag.put(GAMES[i] + "_top_by", names);
            CompoundTag got = new CompoundTag();
            claimedBy[i].forEach(got::putInt);
            tag.put(GAMES[i] + "_claimed_by", got);
        }
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (GhostEntry g : ghosts) {
            CompoundTag t = new CompoundTag();
            t.putString("name", g.name());
            t.putInt("fighter", g.fighter());
            t.putString("profile", g.profile());
            t.putLong("time", g.time());
            list.add(t);
        }
        tag.put("ghosts", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        for (int i = 0; i < GAMES.length; i++) {
            java.util.Arrays.fill(top[i], 0);
            java.util.Arrays.fill(topBy[i], "");
            claimedBy[i].clear();
            int[] board = tag.getIntArray(GAMES[i] + "_top");
            if (board.length == 3) {
                System.arraycopy(board, 0, top[i], 0, 3);
                net.minecraft.nbt.ListTag names = tag.getList(GAMES[i] + "_top_by", net.minecraft.nbt.Tag.TAG_STRING);
                for (int r = 0; r < 3 && r < names.size(); r++) topBy[i][r] = names.getString(r);
                CompoundTag got = tag.getCompound(GAMES[i] + "_claimed_by");
                for (String n : got.getAllKeys()) claimedBy[i].put(n, got.getInt(n));
            } else {
                // (a cabinet from before the scoreboard: its best score, first)
                top[i][0] = tag.getInt(GAMES[i]);
                topBy[i][0] = tag.getString(GAMES[i] + "_by");
                if (tag.getInt(GAMES[i] + "_claimed") > 0) claimedBy[i].put(topBy[i][0], tag.getInt(GAMES[i] + "_claimed"));
            }
        }
        ghosts.clear();
        net.minecraft.nbt.ListTag list = tag.getList("ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            ghosts.add(new GhostEntry(t.getString("name"), t.getInt("fighter"), t.getString("profile"), t.getLong("time")));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
