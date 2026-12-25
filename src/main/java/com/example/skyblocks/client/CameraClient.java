package com.example.skyblocks.client;

import com.example.skyblocks.PhotoPayloads;
import com.example.skyblocks.PhotoStore;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Taking a photo: the HUD and hand hidden for a couple of frames, the finished frame read back, cut to 4:3, shrunk to
 * PhotoStore's size and sent to the server (which prints it). Then a little white flash.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class CameraClient {
    private CameraClient() {}

    /** Frames to go before the picture is taken (0: not taking one). */
    private static int frames;
    private static boolean hadHidden;
    private static float flash;
    /** How many photos this client has taken (each picture's pieces carry it). */
    private static int takes;

    static void take() {
        if (frames > 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        hadHidden = mc.options.hideGui;
        mc.options.hideGui = true;
        frames = 2;
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        boolean shutter = frames == 1;
        long timed = System.nanoTime();
        onFrame0(event);
        if (shutter) RenderTest.time("photo shutter (render thread)", timed);
    }

    private static void onFrame0(RenderFrameEvent.Post event) {
        if (frames <= 0 || --frames > 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            int[] rgb = grab(mc);
            if (rgb != null) {
                int[] whole = grabWhole(mc);
                SkyBlocksMod.LOGGER.info("Shadered+ render test: photo from the middle read alone matches the whole screen read: {}", java.util.Arrays.equals(rgb, whole));
                // the screen read here (it has to be); squeezed in the background (the same bytes - no hitch at the
                // shutter), then sent from here again
                int take = ++takes;
                java.util.concurrent.CompletableFuture.supplyAsync(() -> PhotoCodec.encodeFull(rgb, PhotoStore.W, PhotoStore.H), net.minecraft.Util.backgroundExecutor())
                        .whenComplete((data, error) -> mc.execute(() -> {
                            if (error != null) {
                                SkyBlocksMod.LOGGER.warn("Couldn't take the photo: {}", error.toString());
                            } else if (data.length <= PhotoStore.MAX_BYTES && mc.getConnection() != null) {
                                // (in pieces: a packet to the server can't carry it all)
                                int total = (data.length + PhotoStore.PIECE - 1) / PhotoStore.PIECE;
                                for (int i = 0; i < total; i++) {
                                    int from = i * PhotoStore.PIECE, to = Math.min(data.length, from + PhotoStore.PIECE);
                                    PacketDistributor.sendToServer(new PhotoPayloads.Take(take, i, total, java.util.Arrays.copyOfRange(data, from, to)));
                                }
                            }
                        }));
            }
        } catch (RuntimeException e) {
            SkyBlocksMod.LOGGER.warn("Couldn't take the photo: {}", e.toString());
        } finally {
            mc.options.hideGui = hadHidden;
            flash = 1.0F;
        }
    }

    /** The screen as it is now, the middle 4:3 of it, shrunk (each pixel the average of the ones it covers). */
    private static int[] grab(Minecraft mc) {
        com.mojang.blaze3d.pipeline.RenderTarget target = mc.getMainRenderTarget();
        int w = target.width, h = target.height;
        int cw0 = w, ch0 = h;
        if (w * 3 > h * 4) {
            cw0 = h * 4 / 3;
        } else {
            ch0 = w * 3 / 4;
        }
        int ox0 = (w - cw0) / 2, oy0 = (h - ch0) / 2;
        // only that middle read from the graphics card (not the bars either side of it): its rows bottom first, as the
        // card keeps them - the same pixels the whole screen's picture had there
        java.nio.ByteBuffer px = org.lwjgl.system.MemoryUtil.memAlloc(cw0 * ch0 * 4);
        try {
            com.mojang.blaze3d.systems.RenderSystem.assertOnRenderThread();
            int was = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
            com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, target.frameBufferId);
            com.mojang.blaze3d.platform.GlStateManager._glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 0);
            com.mojang.blaze3d.platform.GlStateManager._pixelStore(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 4);
            org.lwjgl.opengl.GL11.glReadPixels(ox0, h - oy0 - ch0, cw0, ch0, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, px);
            com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, was);
            int W = PhotoStore.W, H = PhotoStore.H;
            int[] out = new int[W * H];
            for (int y = 0; y < H; y++) {
                int y0 = oy0 + y * ch0 / H, y1 = Math.max(y0 + 1, oy0 + (y + 1) * ch0 / H);
                for (int x = 0; x < W; x++) {
                    int x0 = ox0 + x * cw0 / W, x1 = Math.max(x0 + 1, ox0 + (x + 1) * cw0 / W);
                    long r = 0, g = 0, b = 0;
                    int n = 0;
                    // (a few source pixels across each is plenty, and much quicker on a big screen)
                    int step = Math.max(1, (x1 - x0) / 3);
                    for (int sy = y0; sy < y1; sy += step) {
                        int row = ch0 - 1 - (sy - oy0); // (the card's rows: bottom first)
                        for (int sx = x0; sx < x1; sx += step) {
                            int at = (row * cw0 + (sx - ox0)) * 4;
                            r += px.get(at) & 255;
                            g += px.get(at + 1) & 255;
                            b += px.get(at + 2) & 255;
                            n++;
                        }
                    }
                    out[y * W + x] = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
                }
            }
            return out;
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(px);
        }
    }

    /** The screen as it is now, the whole of it read (as it was): kept to check grab() against in the render test. */
    static int[] grabWhole(Minecraft mc) {
        try (NativeImage img = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int w = img.getWidth(), h = img.getHeight();
            int cw = w, ch = h;
            if (w * 3 > h * 4) {
                cw = h * 4 / 3;
            } else {
                ch = w * 3 / 4;
            }
            int ox = (w - cw) / 2, oy = (h - ch) / 2;
            int W = PhotoStore.W, H = PhotoStore.H;
            int[] out = new int[W * H];
            for (int y = 0; y < H; y++) {
                int y0 = oy + y * ch / H, y1 = Math.max(y0 + 1, oy + (y + 1) * ch / H);
                for (int x = 0; x < W; x++) {
                    int x0 = ox + x * cw / W, x1 = Math.max(x0 + 1, ox + (x + 1) * cw / W);
                    long r = 0, g = 0, b = 0;
                    int n = 0;
                    // (a few source pixels across each is plenty, and much quicker on a big screen)
                    int step = Math.max(1, (x1 - x0) / 3);
                    for (int sy = y0; sy < y1; sy += step) {
                        for (int sx = x0; sx < x1; sx += step) {
                            int c = img.getPixelRGBA(sx, sy); // (ABGR)
                            r += c & 255;
                            g += c >> 8 & 255;
                            b += c >> 16 & 255;
                            n++;
                        }
                    }
                    out[y * W + x] = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
                }
            }
            return out;
        }
    }

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Post event) {
        if (flash <= 0) {
            return;
        }
        int a = (int) (Math.min(1.0F, flash) * 200);
        var g = event.getGuiGraphics();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), a << 24 | 0xFFFFFF);
        flash -= 0.12F;
    }
}
