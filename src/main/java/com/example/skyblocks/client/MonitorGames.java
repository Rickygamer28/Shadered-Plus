package com.example.skyblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * Arcade games played on a monitor (ArcadeScreen in its monitor mode): the latest picture of each, as a texture the
 * monitor draws - straight from the game for whoever plays it, passed on by the server for everyone else.
 */
public final class MonitorGames {
    public static final class Pic {
        DynamicTexture tex;
        public ResourceLocation loc;
        public int w, h, game, score;
        public String who = "", name = "";
        long at;
    }

    private static final Map<BlockPos, Pic> PICS = new HashMap<>();

    private MonitorGames() {}

    /** A new picture (0xRRGGBB, w x h) of the game on the monitor at pos. */
    public static void show(BlockPos pos, int[] px, int w, int h, int game, int score, String who) {
        Pic p = PICS.computeIfAbsent(pos.immutable(), k -> new Pic());
        if (p.tex == null || p.w != w || p.h != h) {
            if (p.tex != null) p.tex.close();
            p.tex = new DynamicTexture(new NativeImage(w, h, false));
            p.loc = Minecraft.getInstance().getTextureManager().register("skyblocks_monitor_game", p.tex);
            p.w = w;
            p.h = h;
        }
        NativeImage img = p.tex.getPixels();
        if (img == null) return;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = px[y * w + x];
                img.setPixelRGBA(x, y, 0xFF000000 | (c & 255) << 16 | (c & 0xFF00) | (c >> 16 & 255));
            }
        }
        p.tex.upload();
        p.game = game;
        p.score = score;
        p.who = who;
        p.name = game >= 0 && game < ArcadeScreen.NAMES.length ? ArcadeScreen.NAMES[game] : "";
        p.at = System.currentTimeMillis();
    }

    /** The game on this monitor now, if one's been seen in the last second and a half. */
    public static Pic live(BlockPos pos) {
        Pic p = PICS.get(pos);
        return p != null && p.loc != null && System.currentTimeMillis() - p.at < 1500 ? p : null;
    }

    public static void stop(BlockPos pos) {
        Pic p = PICS.remove(pos);
        if (p != null && p.tex != null) p.tex.close();
    }
}
