package com.example.skyblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * Records' covers: each picture fetched once (off the game's thread), cut to a square (a video's picture: its middle,
 * where an album's art sits) and kept as a 128 x 128 texture.
 */
public final class CoverArt {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final Map<String, ResourceLocation> MADE = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> ASKED = new ConcurrentHashMap<>();

    private CoverArt() {}

    /** The cover at this address, if it's come (asked for, the first time). */
    @Nullable
    public static ResourceLocation get(String url) {
        if (url == null || url.isEmpty()) return null;
        ResourceLocation r = MADE.get(url);
        if (r != null || ASKED.putIfAbsent(url, true) != null) return r;
        CompletableFuture.runAsync(() -> {
            try {
                HttpResponse<byte[]> res = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12))
                        .header("User-Agent", "Mozilla/5.0").GET().build(), HttpResponse.BodyHandlers.ofByteArray());
                BufferedImage img = javax.imageio.ImageIO.read(new ByteArrayInputStream(res.body()));
                if (img == null) return;
                int w = img.getWidth(), h = img.getHeight();
                int side = Math.abs(w - h) < Math.min(w, h) / 20 ? Math.min(w, h) : (int) (Math.min(w, h) * 0.75F);
                int x0 = (w - side) / 2, y0 = (h - side) / 2, n = 128;
                NativeImage out = new NativeImage(n, n, false);
                for (int y = 0; y < n; y++) {
                    for (int x = 0; x < n; x++) {
                        // (averaged over the picture's pixels under each of ours)
                        int sx0 = x0 + x * side / n, sx1 = Math.max(sx0 + 1, x0 + (x + 1) * side / n);
                        int sy0 = y0 + y * side / n, sy1 = Math.max(sy0 + 1, y0 + (y + 1) * side / n);
                        long rr = 0, g = 0, b = 0, k = 0;
                        for (int yy = sy0; yy < sy1; yy += Math.max(1, (sy1 - sy0) / 3)) {
                            for (int xx = sx0; xx < sx1; xx += Math.max(1, (sx1 - sx0) / 3)) {
                                int c = img.getRGB(Math.min(w - 1, xx), Math.min(h - 1, yy));
                                rr += c >> 16 & 255;
                                g += c >> 8 & 255;
                                b += c & 255;
                                k++;
                            }
                        }
                        out.setPixelRGBA(x, y, 0xFF000000 | (int) (b / k) << 16 | (int) (g / k) << 8 | (int) (rr / k));
                    }
                }
                Minecraft.getInstance().execute(() -> {
                    DynamicTexture tex = new DynamicTexture(out);
                    MADE.put(url, Minecraft.getInstance().getTextureManager().register("skyblocks_cover", tex));
                });
            } catch (Exception ignored) {
                // (no cover: a plain label)
            }
        });
        return null;
    }
}
