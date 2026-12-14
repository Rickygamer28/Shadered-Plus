package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** An arcade cabinet: the best score in each of its games, and who got it. */
public class ArcadeBlockEntity extends BlockEntity {
    public static final String[] GAMES = {"snake", "breakout", "tetris", "whisker_maze", "pong", "frogger", "minesweeper", "showdown"};
    /** The colours of a game's little picture on the screen (ArcadeFramePayload's cells). */
    public static final int[] PALETTE = {0x070B16, 0x3CC85A, 0xBEFF8C, 0xFF3A4A, 0xFFFFFF, 0x9AD8FF, 0xFF4D5E, 0xFF9A2E,
            0xFFE74A, 0x5BFF6A, 0x4DA6FF, 0xB45BFF, 0x00E5FF, 0x3A4A6A, 0x1A2238, 0xFF7AD9};
    /** The games' names as written on a trophy. */
    public static final String[] TITLES = {"Snake", "Breakout", "Tetris", "Whisker Maze", "Pong", "Frogger", "Minesweeper", "Tikkin"};
    private final int[] best = new int[GAMES.length];
    /** For each game, the best score a trophy has been given for (one trophy for each new best). */
    private final int[] claimed = new int[GAMES.length];
    private final String[] bestBy = java.util.Collections.nCopies(GAMES.length, "").toArray(new String[0]);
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
        return best[game];
    }

    public String bestBy(int game) {
        return bestBy[game];
    }

    /** Whether this player holds this game's best score and hasn't had its trophy yet (if so, it's theirs now). */
    public boolean claim(int game, String name) {
        if (game < 0 || game >= GAMES.length || best[game] <= 0 || !name.equals(bestBy[game]) || claimed[game] >= best[game]) {
            return false;
        }
        claimed[game] = best[game];
        setChanged();
        return true;
    }

    public boolean claimable(int game, String name) {
        return game >= 0 && game < GAMES.length && best[game] > 0 && name.equals(bestBy[game]) && claimed[game] < best[game];
    }

    /** A game played to its end: kept if it's the best yet. */
    public void scored(int game, int score, String name) {
        if (game >= 0 && game < GAMES.length && score > best[game]) {
            best[game] = score;
            bestBy[game] = name;
            setChanged();
            if (level != null) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.saveAdditional(tag);
        for (int i = 0; i < GAMES.length; i++) {
            tag.putInt(GAMES[i], best[i]);
            tag.putString(GAMES[i] + "_by", bestBy[i]);
            tag.putInt(GAMES[i] + "_claimed", claimed[i]);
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
    public void load(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.load(tag);
        for (int i = 0; i < GAMES.length; i++) {
            best[i] = tag.getInt(GAMES[i]);
            bestBy[i] = tag.getString(GAMES[i] + "_by");
            claimed[i] = tag.getInt(GAMES[i] + "_claimed");
        }
        ghosts.clear();
        net.minecraft.nbt.ListTag list = tag.getList("ghosts", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            ghosts.add(new GhostEntry(t.getString("name"), t.getInt("fighter"), t.getString("profile"), t.getLong("time")));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 1.20.1: how big it's drawn - its renderer says (1.21 asks the renderer). */
    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        net.minecraft.world.phys.AABB box = com.example.skyblocks.compat.RenderBoxes.box(this);
        return box != null ? box : super.getRenderBoundingBox();
    }
}
