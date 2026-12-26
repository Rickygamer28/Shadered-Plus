package com.example.skyblocks;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * A block with a few settings kept in its block state (each a small choice: a number of steps, or on / off), changed
 * from its settings screen (client/BlockSettingsScreen) through BlockSettingPayload. Each setting is named
 * {@code setting.skyblocks.<key>.<property>}, its choices {@code setting.skyblocks.<key>.<property>.<value>}.
 */
public interface BlockSettings {
    /** Its settings, in the order the screen shows them. */
    List<Property<?>> settings();

    /** What its settings are called (in the language file). */
    String settingsKey();

    /** A setting changed (on the server): this block's state by default; a joined block may set all of its parts. */
    default void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        level.setBlock(pos, changed, Block.UPDATE_ALL);
    }

    /** The choice after this one (cycled round), for a property of one of these settings. */
    static <T extends Comparable<T>> BlockState next(BlockState state, Property<T> property, boolean back) {
        java.util.List<T> values = java.util.List.copyOf(property.getPossibleValues());
        int i = values.indexOf(state.getValue(property));
        int n = values.size();
        return state.setValue(property, values.get(Math.floorMod(i + (back ? -1 : 1), n)));
    }

    /** A setting's value as a number (its place among the choices), for its words on the screen. */
    static <T extends Comparable<T>> int index(BlockState state, Property<T> property) {
        return java.util.List.copyOf(property.getPossibleValues()).indexOf(state.getValue(property));
    }
}
