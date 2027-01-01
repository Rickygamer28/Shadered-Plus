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
 * Taking a photo: the HUD and hand hidden for a couple of frames, the finished frame read back, cut to the camera's shape
 * (PhotoShapes), shrunk to its size, lit by a flash if it's dark and put in portrait focus if it's set to (PhotoLens, from
 * the world's depth), put through the camera's filter (PhotoFilters) and sent to the server (which prints it). Then a
 * little white flash. Looking through the camera (holding right-click): a viewfinder, zoom (scroll) and the filter's look
 * live; sneak + scroll: the filter; left-click: portrait focus. A tripod going off (TripodPayloads.Shoot): the same, from
 * the tripod's lens - the game's camera put there for a few frames (mixin/CameraTripodMixin); a time-lapse's shot waits
 * for any screen to be closed; a photo booth's four shots are made into one strip, sent once all four are in.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class CameraClient {
    private CameraClient() {}

    /** A tripod's picture: from where, looking which way (and which tripod, for the print). */
    public record Tripod(net.minecraft.core.BlockPos pos, net.minecraft.world.phys.Vec3 eye, float yaw, float pitch, int shape, int part) {}

    /** A Shoot's part: a tripod's ordinary picture, a time-lapse's (waits for screens to close), or a photo booth's shot 0 .. 3. */
    public static final int PLAIN = -1, LAPSE = -2;
    /** A photo booth strip's four shots, as they come in (each filtered, BOOTH_W x BOOTH_H). */
    private static final int[][] booth = new int[4][];
    private static net.minecraft.core.BlockPos boothAt;
    private static final int BOOTH_W = 176, BOOTH_H = 132;
    /** A time-lapse shot waiting for a screen to be closed. */
    @Nullable
    private static Tripod waitingLapse;
    private static int waitingLapseFilter;

    /** Frames to go before the picture is taken (0: not taking one). */
    private static int frames;
    private static boolean hadHidden, hadBob;
    private static float flash;
    /** How many photos this client has taken (each picture's pieces carry it). */
    private static int takes;
    /** The picture being taken: its filter, zoom, and the tripod it's from (null: by hand). */
    private static int captureFilter, captureShape;
    private static boolean captureFocus;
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
    /** Portrait focus just switched (until the camera's own says so), null none. */
    @Nullable
    private static Boolean pickedFocus;
    private static int pickedFocusFor;

    static void take() {
        if (frames > 0) {
            return;
        }
        captureFilter = heldFilter();
        captureShape = com.example.skyblocks.PhotoShapes.clamp(heldCamera().getOrDefault(com.example.skyblocks.ModComponents.CAMERA_SHAPE.get(), 0));
        captureFocus = heldFocus();
        captureZoom = zoom;
        tripod = null;
        begin(2);
    }

    /** A tripod's gone off for us: its picture taken from its lens. */
    static void takeFromTripod(net.minecraft.core.BlockPos pos, net.minecraft.world.phys.Vec3 eye, float yaw, float pitch, int filter, int shape, int part) {
        Tripod t = new Tripod(pos, eye, yaw, pitch, com.example.skyblocks.PhotoShapes.clamp(shape), part);
        if (part == LAPSE && (frames > 0 || Minecraft.getInstance().screen != null)) { // (a time-lapse's shot: when nothing's in the way)
            waitingLapse = t;
            waitingLapseFilter = filter;
            return;
        }
        if (frames > 0) {
            waitingTripod = t;
            waitingFilter = filter;
            return;
        }
        if (Minecraft.getInstance().screen != null) {
            Minecraft.getInstance().setScreen(null); // (the picture's of the world, not a screen)
        }
        captureFilter = com.example.skyblocks.PhotoFilters.clamp(filter);
        captureShape = t.shape();
        captureFocus = false;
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

    private static boolean heldFocus() {
        return pickedFocus != null ? pickedFocus : heldCamera().getOrDefault(com.example.skyblocks.ModComponents.CAMERA_FOCUS.get(), false);
    }

    private static int heldShape() {
        return com.example.skyblocks.PhotoShapes.clamp(heldCamera().getOrDefault(com.example.skyblocks.ModComponents.CAMERA_SHAPE.get(), 0));
    }

    /** Looking through it, left-click: portrait focus on or off (not a swing). */
    @SubscribeEvent
    public static void onClick(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || !viewing()) {
            return;
        }
        boolean on = !heldFocus();
        pickedFocus = on;
        pickedFocusFor = 40;
        PacketDistributor.sendToServer(new PhotoPayloads.Focus(on));
        Minecraft mc = Minecraft.getInstance();
        mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(on ? "message.skyblocks.camera.focus_on" : "message.skyblocks.camera.focus_off"), true);
        mc.player.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.3F, on ? 1.8F : 1.4F);
        event.setSwingHand(false);
        event.setCanceled(true);
    }

    private static int heldFilter() {
        net.minecraft.world.item.ItemStack camera = heldCamera();
        int own = com.example.skyblocks.PhotoFilters.clamp(camera.getOrDefault(com.example.skyblocks.ModComponents.CAMERA_FILTER.get(), 0));
        return pickedFilter >= 0 ? pickedFilter : own;
    }

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        lookForCat();
        if (frames == 0 && !viewing()) {
            zoom = 1.0F;
        }
        if (pickedFocus != null && (heldCamera().getOrDefault(com.example.skyblocks.ModComponents.CAMERA_FOCUS.get(), false) == pickedFocus || --pickedFocusFor <= 0)) {
            pickedFocus = null;
        }
        if (waitingLapse != null && frames == 0 && Minecraft.getInstance().screen == null) { // (a time-lapse's shot, now nothing's in the way)
            Tripod t = waitingLapse;
            waitingLapse = null;
            takeFromTripod(t.pos(), t.eye(), t.yaw(), t.pitch(), waitingLapseFilter, t.shape(), t.part());
        }
        if (pickedFilter >= 0) {
            int own = com.example.skyblocks.PhotoFilters.clamp(heldCamera().getOrDefault(com.example.skyblocks.ModComponents.CAMERA_FILTER.get(), 0));
            if (own == pickedFilter || --pickedFor <= 0) {
                pickedFilter = -1;
            }
        }
    }

    /** The cat being looked at through the camera (its id; -1: none) - it poses (OiiaCatEntity.PoseGoal). */
    public static int posingCat = -1;
    private static int poseSentAt;

    private static void lookForCat() {
        Minecraft mc = Minecraft.getInstance();
        int was = posingCat;
        posingCat = -1;
        if (!viewing() || frames > 0 || mc.player == null || mc.level == null) return;
        net.minecraft.world.phys.Vec3 eye = mc.player.getEyePosition(), look = mc.player.getViewVector(1.0F);
        double range = 32.0, best = Math.cos(Math.toRadians(6.0 / Math.max(1.0F, zoom)));
        net.minecraft.world.phys.AABB around = mc.player.getBoundingBox().expandTowards(look.scale(range)).inflate(2.0);
        for (com.example.skyblocks.OiiaCatEntity cat : mc.level.getEntitiesOfClass(com.example.skyblocks.OiiaCatEntity.class, around, c -> c.isAlive())) {
            net.minecraft.world.phys.Vec3 to = cat.getBoundingBox().getCenter().subtract(eye);
            double d = to.length();
            if (d > range || d < 0.5) continue;
            double dot = to.dot(look) / d;
            if (dot > best && mc.player.hasLineOfSight(cat)) {
                best = dot;
                posingCat = cat.getId();
            }
        }
        if (posingCat >= 0 && (posingCat != was || mc.player.tickCount - poseSentAt >= 10 || mc.player.tickCount < poseSentAt)) {
            poseSentAt = mc.player.tickCount;
            PacketDistributor.sendToServer(new PhotoPayloads.CatPose(posingCat));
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

    /** The picture's shape and size now (a booth's shot: classic, small). */
    private static int[] captureSize() {
        boolean boothShot = tripod != null && tripod.part() >= 0;
        int shape = boothShot ? com.example.skyblocks.PhotoShapes.CLASSIC : captureShape;
        return new int[] {boothShot ? BOOTH_W : com.example.skyblocks.PhotoShapes.width(shape), boothShot ? BOOTH_H : com.example.skyblocks.PhotoShapes.height(shape), shape};
    }

    /** The middle of the screen a picture of this shape takes: x, y (from the top), width, height. */
    private static int[] crop(int w, int h, float aspect) {
        int cw = w, ch = h;
        if (w > h * aspect) {
            cw = Math.round(h * aspect);
        } else {
            ch = Math.round(w / aspect);
        }
        return new int[] {(w - cw) / 2, (h - ch) / 2, cw, ch};
    }

    /** The world just drawn on the frame the picture's taken: its depth read (PhotoLens: the flash, portrait focus). */
    @SubscribeEvent
    public static void onLevelDrawn(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
        if (frames != 1 || event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        com.mojang.blaze3d.pipeline.RenderTarget target = Minecraft.getInstance().getMainRenderTarget();
        int[] size = captureSize();
        int[] c = crop(target.width, target.height, size[0] / (float) size[1]);
        PhotoLens.readDepth(c[0], c[1], c[2], c[3], size[0], size[1]);
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Post event) {
        if (frames <= 0 || --frames > 0) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int filter = captureFilter;
        long from = tripod == null ? PhotoPayloads.BY_HAND : tripod.pos().asLong();
        int part = tripod == null ? PLAIN : tripod.part();
        boolean focus = captureFocus;
        net.minecraft.core.BlockPos boothPos = tripod == null ? null : tripod.pos();
        try {
            int[] size = captureSize();
            int W = size[0], H = size[1], shape = size[2];
            int[] rgb = grab(mc, W, H);
            float[] depth = PhotoLens.takeDepth(W, H);
            if (rgb != null) {
                // the screen read here (it has to be); lit, focused, filtered and squeezed in the background (the same
                // bytes - no hitch at the shutter), then sent from here again
                java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                            if (depth != null && PhotoLens.dark(rgb)) {
                                PhotoLens.flash(rgb, depth, W, H);
                            }
                            if (depth != null && focus) {
                                PhotoLens.focus(rgb, depth, W, H);
                            }
                            com.example.skyblocks.PhotoFilters.apply(rgb, W, H, filter);
                            return rgb;
                        }, net.minecraft.Util.backgroundExecutor())
                        .whenComplete((pic, error) -> mc.execute(() -> {
                            if (error != null) {
                                SkyBlocksMod.LOGGER.warn("Couldn't take the photo: {}", error.toString());
                            } else if (part >= 0) {
                                boothShot(mc, pic, part, boothPos, filter, from);
                            } else {
                                send(mc, pic, W, H, filter, from, shape);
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
            takeFromTripod(t.pos(), t.eye(), t.yaw(), t.pitch(), waitingFilter, t.shape(), t.part());
        }
    }

    /** A finished picture squeezed and sent to the server in pieces (a packet can't carry it all). */
    private static void send(Minecraft mc, int[] rgb, int W, int H, int filter, long from, int shape) {
        int take = ++takes;
        java.util.concurrent.CompletableFuture.supplyAsync(() -> PhotoCodec.encodeFull(rgb, W, H), net.minecraft.Util.backgroundExecutor())
                .whenComplete((data, error) -> mc.execute(() -> {
                    if (error != null) {
                        SkyBlocksMod.LOGGER.warn("Couldn't take the photo: {}", error.toString());
                    } else if (data.length <= PhotoStore.MAX_BYTES && mc.getConnection() != null) {
                        int total = (data.length + PhotoStore.PIECE - 1) / PhotoStore.PIECE;
                        for (int i = 0; i < total; i++) {
                            int at = i * PhotoStore.PIECE, to = Math.min(data.length, at + PhotoStore.PIECE);
                            PacketDistributor.sendToServer(new PhotoPayloads.Take(take, i, total, filter, from, shape, java.util.Arrays.copyOfRange(data, at, to)));
                        }
                    }
                }));
    }

    /**
     * One of a photo booth's four shots in: kept; with all four, made into its strip - the four one under another on
     * white card, a wider strip of card at the bottom - and sent as one photo.
     */
    private static void boothShot(Minecraft mc, int[] pic, int part, net.minecraft.core.BlockPos pos, int filter, long from) {
        if (part == 0 || !pos.equals(boothAt)) {
            java.util.Arrays.fill(booth, null);
            boothAt = pos;
        }
        booth[Math.min(3, part)] = pic;
        if (part < 3) return;
        for (int[] b : booth) {
            if (b == null) return;
        }
        int W = com.example.skyblocks.PhotoShapes.width(com.example.skyblocks.PhotoShapes.STRIP), H = com.example.skyblocks.PhotoShapes.height(com.example.skyblocks.PhotoShapes.STRIP);
        int[] strip = new int[W * H];
        java.util.Arrays.fill(strip, 0xF6F3EC);
        int ox = (W - BOOTH_W) / 2, gap = 8;
        for (int k = 0; k < 4; k++) {
            int oy = gap + k * (BOOTH_H + gap);
            for (int y = 0; y < BOOTH_H; y++) {
                System.arraycopy(booth[k], y * BOOTH_W, strip, (oy + y) * W + ox, BOOTH_W);
            }
        }
        java.util.Arrays.fill(booth, null);
        send(mc, strip, W, H, filter, from, com.example.skyblocks.PhotoShapes.STRIP);
    }

    /** The screen as it is now, the middle of it in the picture's shape, shrunk to W x H (each pixel the average of the ones it covers). */
    private static int[] grab(Minecraft mc, int W, int H) {
        com.mojang.blaze3d.pipeline.RenderTarget target = mc.getMainRenderTarget();
        int w = target.width, h = target.height;
        int[] c = crop(w, h, W / (float) H);
        int ox0 = c[0], oy0 = c[1], cw0 = c[2], ch0 = c[3];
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
        int shape = heldShape();
        int[] crop = crop(w, h, com.example.skyblocks.PhotoShapes.aspect(shape));
        int cw = crop[2], ch = crop[3];
        int x0 = crop[0], y0 = crop[1], x1 = x0 + cw, y1 = y0 + ch;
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
        boolean focusOn = heldFocus();
        if (focusOn) { // (portrait focus: a square round what'll be sharp)
            int s = 12, fc = 0xE0FFD24A;
            g.renderOutline(cx - s, cy - s, s * 2 + 1, s * 2 + 1, fc);
        }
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
        var setting = net.minecraft.network.chat.Component.translatable(com.example.skyblocks.PhotoShapes.key(shape));
        if (focusOn) setting = setting.copy().append(" \u00B7 ").append(net.minecraft.network.chat.Component.translatable("hud.skyblocks.camera.focus"));
        g.drawString(font, setting, x0 + in + 4, y1 - in - 12, 0xFFFFFFFF, true);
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
