package com.example.skyblocks.client;

import com.example.skyblocks.PhotoPayloads;
import com.example.skyblocks.PhotoStore;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import javax.annotation.Nullable;

/**
 * Taking a photo: the HUD and hand hidden for a couple of frames, the finished frame read back, cut to 4:3, shrunk to
 * PhotoStore's size, put through the camera's filter (PhotoFilters) and sent to the server (which prints it). Then a
 * little white flash. Looking through the camera (holding right-click): a viewfinder, zoom (scroll) and the filter's look
 * live; sneak + scroll: the filter. A tripod going off (TripodPayloads.Shoot): the same, from the tripod's lens - the
 * game's camera put there for a few frames (mixin/CameraTripodMixin).
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class CameraClient {
    private CameraClient() {}

    /** A tripod's picture: from where, looking which way (and which tripod, for the print). */
    public record Tripod(net.minecraft.core.BlockPos pos, net.minecraft.world.phys.Vec3 eye, float yaw, float pitch) {}

    /** Frames to go before the picture is taken (0: not taking one). */
    private static int frames;
    private static boolean hadHidden, hadBob;
    private static float flash;
    /** How many photos this client has taken (each picture's pieces carry it). */
    private static int takes;
    /** The picture being taken: its filter, zoom, and the tripod it's from (null: by hand). */
    private static int captureFilter;
    private static float captureZoom = 1.0F;
    @Nullable
    private static Tripod tripod;
    /** A tripod's that came while another picture was being taken: taken next. */
    @Nullable
    private static Tripod waitingTripod;
    private static int waitingFilter;
    /** Frames a tripod's picture waits (the world's visible parts worked out again from the tripod's place first). */
    private static final int TRIPOD_FRAMES = 8;
    /** The viewfinder's zoom (1: none). */
    private static float zoom = 1.0F;
    private static final float MAX_ZOOM = 6.0F;
    /** The filter just picked (until the camera's own says so: the server sets it), -1 none. */
    private static int pickedFilter = -1;
    private static int pickedFor;

    static void take() {
        if (frames > 0) {
            return;
        }
        captureFilter = heldFilter();
        captureZoom = zoom;
        tripod = null;
        begin(2);
    }

    /** A tripod's gone off for us: its picture taken from its lens. */
    static void takeFromTripod(net.minecraft.core.BlockPos pos, net.minecraft.world.phys.Vec3 eye, float yaw, float pitch, int filter) {
        Tripod t = new Tripod(pos, eye, yaw, pitch);
        if (frames > 0) {
            waitingTripod = t;
            waitingFilter = filter;
            return;
        }
        if (Minecraft.getInstance().screen != null) {
            Minecraft.getInstance().setScreen(null); // (the picture's of the world, not a screen)
        }
        captureFilter = com.example.skyblocks.PhotoFilters.clamp(filter);
        captureZoom = 1.0F;
        tripod = t;
        begin(TRIPOD_FRAMES);
    }

    private static void begin(int n) {
        Minecraft mc = Minecraft.getInstance();
        hadHidden = mc.options.hideGui;
        mc.options.hideGui = true;
        if (tripod != null) {
            hadBob = mc.options.bobView().get();
            mc.options.bobView().set(false);
        }
        frames = n;
    }

    /** The tripod whose picture's being taken now (the game's camera put at its lens: CameraTripodMixin), or null. */
    @Nullable
    public static Tripod tripodView() {
        return frames > 0 ? tripod : null;
    }

    /** Whether this tripod's picture is being taken (its camera not drawn: it'd be in the way). */
    public static boolean shooting(net.minecraft.core.BlockPos pos) {
        return frames > 0 && tripod != null && tripod.pos().equals(pos);
    }

    /** (The render test: the viewfinder's zoom.) */
    static void testZoom(float z) {
        zoom = z;
    }

    /** Whether we're looking through a camera (holding right-click with it). */
    public static boolean viewing() {
        net.minecraft.client.player.LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.isUsingItem() && p.getUseItem().getItem() instanceof com.example.skyblocks.CameraItem;
    }

    /** The camera in hand (main first), or EMPTY. */
    private static net.minecraft.world.item.ItemStack heldCamera() {
        net.minecraft.client.player.LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        if (p.isUsingItem() && p.getUseItem().getItem() instanceof com.example.skyblocks.CameraItem) {
            return p.getUseItem();
        }
        return p.getMainHandItem().getItem() instanceof com.example.skyblocks.CameraItem ? p.getMainHandItem()
                : p.getOffhandItem().getItem() instanceof com.example.skyblocks.CameraItem ? p.getOffhandItem() : net.minecraft.world.item.ItemStack.EMPTY;
    }

    private static int heldFilter() {
        net.minecraft.world.item.ItemStack camera = heldCamera();
        int own = com.example.skyblocks.PhotoFilters.clamp(camera.getOrDefault(com.example.skyblocks.ModComponents.CAMERA_FILTER.get(), 0));
        return pickedFilter >= 0 ? pickedFilter : own;
    }

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (frames == 0 && !viewing()) {
            zoom = 1.0F;
        }
        if (pickedFilter >= 0) {
            int own = com.example.skyblocks.PhotoFilters.clamp(heldCamera().getOrDefault(com.example.skyblocks.ModComponents.CAMERA_FILTER.get(), 0));
            if (own == pickedFilter || --pickedFor <= 0) {
                pickedFilter = -1;
            }
        }
    }

    /** Scrolling with a camera: sneaking, its filter; looking through it, the zoom. */
    @SubscribeEvent
    public static void onScroll(net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || heldCamera().isEmpty() || event.getScrollDeltaY() == 0) {
            return;
        }
        int dir = event.getScrollDeltaY() > 0 ? 1 : -1;
        if (mc.options.keyShift.isDown()) {
            int f = (heldFilter() + dir + com.example.skyblocks.PhotoFilters.COUNT) % com.example.skyblocks.PhotoFilters.COUNT;
            pickedFilter = f;
            pickedFor = 40;
            PacketDistributor.sendToServer(new PhotoPayloads.Filter(f));
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.camera.filter",
                    net.minecraft.network.chat.Component.translatable(com.example.skyblocks.PhotoFilters.key(f))), true);
            mc.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.3F, 1.6F);
            event.setCanceled(true);
        } else if (viewing()) {
            zoom = net.minecraft.util.Mth.clamp(zoom * (dir > 0 ? 1.2F : 1.0F / 1.2F), 1.0F, MAX_ZOOM);
            if (zoom < 1.05F) {
                zoom = 1.0F;
            }
            event.setCanceled(true);
        }
    }

    /** Zoomed in (looking through, or taking it); a tripod's picture at the plain field of view. */
    @SubscribeEvent
    public static void onFov(net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) {
            return;
        }
        if (frames > 0 && tripod != null) {
            event.setFOV(Minecraft.getInstance().options.fov().get());
            return;
        }
        float z = frames > 0 ? captureZoom : viewing() ? zoom : 1.0F;
        if (z > 1.0F) {
            double half = Math.toRadians(event.getFOV() / 2.0);
            event.setFOV(Math.toDegrees(2.0 * Math.atan(Math.tan(half) / z)));
        }
    }

    /** Zoomed in: turning slower, as much as the view's closer. */
    @SubscribeEvent
    public static void onTurn(net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent event) {
        if (!viewing() || zoom <= 1.0F) {
            return;
        }
        // (the game's turn speed goes with (s * 0.6 + 0.2) cubed)
        double f = event.getMouseSensitivity() * 0.6 + 0.2;
        double scaled = f / Math.cbrt(zoom);
        event.setMouseSensitivity(Math.max(0.0, (scaled - 0.2) / 0.6));
    }

    /** Looking through it: no hand in the way. */
    @SubscribeEvent
    public static void onHand(net.neoforged.neoforge.client.event.RenderHandEvent event) {
        if (viewing()) {
            event.setCanceled(true);
        }
    }

    /** Looking through it: no crosshair (the viewfinder has its own marks). */
    @SubscribeEvent
    public static void onLayer(net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre event) {
        if (viewing() && event.getName().equals(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CROSSHAIR)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        if (frames <= 0 || --frames > 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int filter = captureFilter;
        long from = tripod == null ? PhotoPayloads.BY_HAND : tripod.pos().asLong();
        try {
            int[] rgb = grab(mc);
            if (rgb != null) {
                // the screen read here (it has to be); filtered and squeezed in the background (the same bytes - no
                // hitch at the shutter), then sent from here again
                int take = ++takes;
                java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                            com.example.skyblocks.PhotoFilters.apply(rgb, PhotoStore.W, PhotoStore.H, filter);
                            return PhotoCodec.encodeFull(rgb, PhotoStore.W, PhotoStore.H);
                        }, net.minecraft.Util.backgroundExecutor())
                        .whenComplete((data, error) -> mc.execute(() -> {
                            if (error != null) {
                                SkyBlocksMod.LOGGER.warn("Couldn't take the photo: {}", error.toString());
                            } else if (data.length <= PhotoStore.MAX_BYTES && mc.getConnection() != null) {
                                // (in pieces: a packet to the server can't carry it all)
                                int total = (data.length + PhotoStore.PIECE - 1) / PhotoStore.PIECE;
                                for (int i = 0; i < total; i++) {
                                    int at = i * PhotoStore.PIECE, to = Math.min(data.length, at + PhotoStore.PIECE);
                                    PacketDistributor.sendToServer(new PhotoPayloads.Take(take, i, total, filter, from, java.util.Arrays.copyOfRange(data, at, to)));
                                }
                            }
                        }));
            }
        } catch (RuntimeException e) {
            SkyBlocksMod.LOGGER.warn("Couldn't take the photo: {}", e.toString());
        } finally {
            mc.options.hideGui = hadHidden;
            if (tripod != null) {
                mc.options.bobView().set(hadBob);
            }
            tripod = null;
            captureZoom = 1.0F;
            flash = 1.0F;
        }
        if (waitingTripod != null) {
            Tripod t = waitingTripod;
            waitingTripod = null;
            takeFromTripod(t.pos(), t.eye(), t.yaw(), t.pitch(), waitingFilter);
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

    /** Looking through it: the filter's look over the world, and the viewfinder (under the hotbar and chat). */
    @SubscribeEvent
    public static void onHudBefore(RenderGuiEvent.Pre event) {
        if (!viewing() || frames > 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int filter = heldFilter();
        var g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        int cw = w, ch = h;
        if (w * 3 > h * 4) {
            cw = h * 4 / 3;
        } else {
            ch = w * 3 / 4;
        }
        int x0 = (w - cw) / 2, y0 = (h - ch) / 2, x1 = x0 + cw, y1 = y0 + ch;
        if (filter != com.example.skyblocks.PhotoFilters.NONE) {
            g.flush();
            FilterPass.draw(mc.getMainRenderTarget(), filter, x0 / (float) w, 1.0F - y1 / (float) h, x1 / (float) w, 1.0F - y0 / (float) h);
        }
        // outside the picture: dimmed
        int dim = 0xB0000000;
        g.fill(0, 0, w, y0, dim);
        g.fill(0, y1, w, h, dim);
        g.fill(0, y0, x0, y1, dim);
        g.fill(x1, y0, w, y1, dim);
        // thirds, the middle, the corners
        int faint = 0x30FFFFFF, mark = 0xE0FFFFFF;
        for (int i = 1; i <= 2; i++) {
            g.fill(x0 + cw * i / 3, y0, x0 + cw * i / 3 + 1, y1, faint);
            g.fill(x0, y0 + ch * i / 3, x1, y0 + ch * i / 3 + 1, faint);
        }
        int cx = (x0 + x1) / 2, cy = (y0 + y1) / 2;
        g.fill(cx - 4, cy, cx + 5, cy + 1, 0x90FFFFFF);
        g.fill(cx, cy - 4, cx + 1, cy + 5, 0x90FFFFFF);
        int in = 6, len = Math.max(10, cw / 20);
        bracket(g, x0 + in, y0 + in, 1, 1, len, mark);
        bracket(g, x1 - in, y0 + in, -1, 1, len, mark);
        bracket(g, x0 + in, y1 - in, 1, -1, len, mark);
        bracket(g, x1 - in, y1 - in, -1, -1, len, mark);
        // what it's set to
        var font = mc.font;
        String z = String.format(java.util.Locale.ROOT, "%.1f\u00D7", zoom);
        g.drawString(font, z, x0 + in + 4, y0 + in + 4, 0xFFFFFFFF, true);
        var name = net.minecraft.network.chat.Component.translatable(com.example.skyblocks.PhotoFilters.key(filter));
        g.drawString(font, name, x1 - in - 4 - font.width(name), y0 + in + 4, 0xFFFFFFFF, true);
        if ((mc.level == null ? 0 : mc.level.getGameTime() / 10) % 2 == 0) {
            g.fill(x1 - in - 8 - font.width(name) - 6, y0 + in + 6, x1 - in - 8 - font.width(name) - 2, y0 + in + 10, 0xFFE03030);
        }
        var hint = net.minecraft.network.chat.Component.translatable("hud.skyblocks.camera.hint");
        g.drawString(font, hint, cx - font.width(hint) / 2, y0 + in + 18, 0xB0FFFFFF, true); // (at the top: the hotbar's at the bottom)
    }

    private static void bracket(net.minecraft.client.gui.GuiGraphics g, int x, int y, int dx, int dy, int len, int colour) {
        g.fill(Math.min(x, x + dx * len), Math.min(y, y + dy * 2), Math.max(x, x + dx * len), Math.max(y, y + dy * 2), colour);
        g.fill(Math.min(x, x + dx * 2), Math.min(y, y + dy * len), Math.max(x, x + dx * 2), Math.max(y, y + dy * len), colour);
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
