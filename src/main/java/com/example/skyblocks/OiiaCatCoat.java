package com.example.skyblocks;

import net.minecraft.world.item.DyeColor;

/**
 * The OIIA cat's coats: the tabby it always was, and its recolours - a cat block takes one from a dye, a companion
 * keeps the coat of the block it came from (a spawn egg's: any). Drawn by client/OiiaCatCoats.
 */
public final class OiiaCatCoat {
    public static final String[] NAMES = {"tabby", "ginger", "grey", "black", "white", "cream", "chocolate", "siamese", "tuxedo"};
    public static final int COUNT = NAMES.length;

    private OiiaCatCoat() {}

    /** The coat a dye gives a cat block (-1: none - that dye's no cat's colour). */
    public static int fromDye(DyeColor dye) {
        return switch (dye) {
            case BROWN -> 0;
            case ORANGE -> 1;
            case GRAY, LIGHT_GRAY -> 2;
            case BLACK -> 3;
            case WHITE -> 4;
            case YELLOW -> 5;
            case RED -> 6;
            case LIGHT_BLUE -> 7;
            case BLUE -> 8;
            default -> -1;
        };
    }

    public static int clamp(int coat) {
        return coat < 0 || coat >= COUNT ? 0 : coat;
    }
}
