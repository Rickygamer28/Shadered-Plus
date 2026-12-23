package com.example.skyblocks.client;

import org.lwjgl.opengl.GL11;

/**
 * An error check that's only made until it has come out fine a few times (and again after {@link #reset}, when what it
 * checks is made anew). glGetError makes the game wait for the graphics driver to catch up - every frame, on some
 * drivers (NVIDIA's threaded one), that's a stall: the graphics card sits idle and the frame rate drops.
 */
public final class GlCheck {
    private static final int TIMES = 4;
    private int fine;

    /** Whether to check this time (clearing older errors first, so the check after is about this alone). */
    public boolean begin() {
        if (fine >= TIMES) {
            return false;
        }
        for (int i = 0; i < 8 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
            // (earlier errors, not ours)
        }
        return true;
    }

    /** The error, if checking (begin said so), else none. */
    public int end(boolean checking) {
        if (!checking) {
            return GL11.GL_NO_ERROR;
        }
        int error = GL11.glGetError();
        if (error == GL11.GL_NO_ERROR) {
            fine++;
        }
        return error;
    }

    public void reset() {
        fine = 0;
    }
}
