package com.example.skyblocks;

/**
 * A photo's shape: classic (4:3), wide (2:1), tall (3:4), or a photo booth's strip of four (1:3) - its picture's size
 * in pixels, and how wide it is for how high.
 */
public final class PhotoShapes {
    private PhotoShapes() {}

    public static final int CLASSIC = 0, WIDE = 1, TALL = 2, STRIP = 3;
    /** The shapes a camera takes (the strip is the photo booth's). */
    public static final int CAMERA_COUNT = 3;
    private static final String[] NAMES = {"classic", "wide", "tall", "strip"};
    private static final int[][] SIZE = {{PhotoStore.W, PhotoStore.H}, {448, 224}, {288, 384}, {192, 576}};

    public static int clamp(int shape) {
        return shape < 0 || shape >= SIZE.length ? CLASSIC : shape;
    }

    public static int width(int shape) {
        return SIZE[clamp(shape)][0];
    }

    public static int height(int shape) {
        return SIZE[clamp(shape)][1];
    }

    /** How wide for how high. */
    public static float aspect(int shape) {
        return width(shape) / (float) height(shape);
    }

    public static String key(int shape) {
        return "photo_shape.skyblocks." + NAMES[clamp(shape)];
    }
}
