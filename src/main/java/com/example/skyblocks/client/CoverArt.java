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
 * Records' covers: each picture fetched once (off the game's thread) at the biggest size there is, cut to a square (a
 * video's picture: its middle, where an album's art sits) and kept as a smooth 512 x 512 texture.
 */
public final class CoverArt {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final Map<String, ResourceLocation> MADE = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> ASKED = new ConcurrentHashMap<>();

    /** Its size (pixels a side). */
    private static final int N = 512;

    private CoverArt() {}

    /** Where to look for it: the biggest of its sizes first. */
    private static java.util.List<String> sources(String url) {
        java.util.List<String> out = new java.util.ArrayList<>();
        java.util.regex.Matcher yt = java.util.regex.Pattern.compile("i\\.ytimg\\.com/vi/([^/]+)/").matcher(url);
        if (yt.find()) {
            for (String size : new String[] {"maxresdefault", "sddefault", "hqdefault"}) out.add("https://i.ytimg.com/vi/" + yt.group(1) + "/" + size + ".jpg");
        } else if (url.contains("googleusercontent.com") || url.contains("ggpht.com")) {
            out.add(url.replaceAll("=w\\d+-h\\d+.*$", "") + "=w1000-h1000-l90-rj");
        }
        out.add(url);
        return out;
    }

    /**
     * Its square (a 16:9 picture's middle, its full height - where an album's art sits; a 4:3 one's, inside its black
     * bars; a square one whole), scaled smoothly to n a side.
     */
    private static NativeImage square(BufferedImage img, int n) {
        int w = img.getWidth(), h = img.getHeight();
        float ar = w / (float) h;
        int side = Math.abs(ar - 1) < 0.05F ? Math.min(w, h) : ar > 1.6F ? h : (int) (h * 0.75F);
        side = Math.min(side, Math.min(w, h));
        BufferedImage cur = img.getSubimage((w - side) / 2, (h - side) / 2, side, side);
        // (halved step by step, then to its size: no lost detail, no jagged edges)
        int s = side;
        while (s / 2 >= n) {
            s /= 2;
            cur = scaled(cur, s);
        }
        if (s != n) cur = scaled(cur, n);
        NativeImage out = new NativeImage(n, n, false);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int c = cur.getRGB(x, y);
                out.setPixelRGBA(x, y, 0xFF000000 | (c & 255) << 16 | (c & 0xFF00) | (c >> 16 & 255));
            }
        }
        return out;
    }

    private static BufferedImage scaled(BufferedImage src, int n) {
        BufferedImage dst = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = dst.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, n, n, null);
        g.dispose();
        return dst;
    }

    /** (The render test: a cover for this address, from a texture of the mod's own - no fetching.) */
    static void testCover(String url, ResourceLocation texture) {
        MADE.put(url, texture);
    }

    /** The cover at this address, if it's come (asked for, the first time). */
    @Nullable
    public static ResourceLocation get(String url) {
        if (url == null || url.isEmpty()) return null;
        ResourceLocation r = MADE.get(url);
        if (r != null || ASKED.putIfAbsent(url, true) != null) return r;
        CompletableFuture.runAsync(() -> {
            for (String u : sources(url)) {
                try {
                    HttpResponse<byte[]> res = HTTP.send(HttpRequest.newBuilder(URI.create(u)).timeout(Duration.ofSeconds(12))
                            .header("User-Agent", "Mozilla/5.0").GET().build(), HttpResponse.BodyHandlers.ofByteArray());
                    if (res.statusCode() != 200) continue;
                    BufferedImage img = javax.imageio.ImageIO.read(new ByteArrayInputStream(res.body()));
                    if (img == null || img.getWidth() < 200) continue; // (YouTube's "no such size" stand-in is tiny)
                    NativeImage out = square(img, N);
                    Minecraft.getInstance().execute(() -> MADE.put(url, Minecraft.getInstance().getTextureManager().register("skyblocks_cover", new SmoothTexture(out))));
                    return;
                } catch (Exception ignored) {
                    // (the next size)
                }
            }
        });
        return null;
    }
}
