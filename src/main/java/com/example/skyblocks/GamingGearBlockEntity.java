package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Gaming gear: its lights are drawn by client/GamingGearRenderer. A PC tower also keeps the best scores of the arcade
 * games played on the monitors near it (one per game, and who got it).
 */
public class GamingGearBlockEntity extends BlockEntity {
    public static final int GAMES = 16;
    /** A PC's lighting: 0 music (its colours turning, pulsing to the music), 1 rainbow, 2 breathing, 3 one colour. */
    public static final int MUSIC = 0, RAINBOW = 1, BREATHING = 2, FIXED = 3, MODES = 4;
    private int lightMode = MUSIC, lightColour = 0x3AB3DA;

    public int lightMode() {
        return lightMode;
    }

    public int lightColour() {
        return lightColour;
    }

    public void setLighting(int mode, int colour) {
        lightMode = Math.floorMod(mode, MODES);
        lightColour = colour & 0xFFFFFF;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
    private final int[] best = new int[GAMES];
    private final String[] bestBy = new String[GAMES];

    /** (Client: when each of a keyboard's keys was last pressed by someone typing in its search, ns - KeyPressPayload.) */
    public final long[] pressedAt = new long[KeyPressPayload.KEYS];

    public GamingGearBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.GAMING_GEAR.get(), pos, state);
        java.util.Arrays.fill(bestBy, "");
    }

    /** A game played to its end on a monitor near it: kept if it's the best yet. */
    public void scored(int game, int score, String who) {
        if (game < 0 || game >= GAMES || score <= best[game]) return;
        best[game] = score;
        bestBy[game] = who;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public int best(int game) {
        return game >= 0 && game < GAMES ? best[game] : 0;
    }

    /** Its best score of all, as a line ("Best: SNAKE 42 - name"); empty if none yet. */
    public String bestLine() {
        int g = -1;
        for (int i = 0; i < GAMES; i++) if (best[i] > 0 && (g < 0 || best[i] > best[g])) g = i;
        if (g < 0) return "";
        String name = g < com.example.skyblocks.GamingGearBlockEntity.NAMES.length ? NAMES[g] : "GAME " + g;
        return "Best: " + name + " " + best[g] + (bestBy[g].isEmpty() ? "" : " - " + bestBy[g]);
    }

    /** The arcade's games' names (as its screen has them). */
    public static final String[] NAMES = {"SNAKE", "BREAKOUT", "TETRIS", "WHISKER MAZE", "PONG", "FROGGER", "MINESWEEPER", "TIKKIN", "PULSE RIDER", "NIGHTFALL", "ROYAL RUSH"};

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putIntArray("best", best);
        for (int i = 0; i < GAMES; i++) if (!bestBy[i].isEmpty()) tag.putString("by" + i, bestBy[i]);
        if (lightMode != MUSIC) tag.putInt("light_mode", lightMode);
        tag.putInt("light_colour", lightColour);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int[] b = tag.getIntArray("best");
        for (int i = 0; i < GAMES; i++) {
            best[i] = i < b.length ? b[i] : 0;
            bestBy[i] = tag.getString("by" + i);
        }
        lightMode = Math.floorMod(tag.getInt("light_mode"), MODES);
        if (tag.contains("light_colour")) lightColour = tag.getInt("light_colour") & 0xFFFFFF;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
