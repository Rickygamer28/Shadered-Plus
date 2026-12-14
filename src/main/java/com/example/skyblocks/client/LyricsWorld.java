package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.client.tv.Music;
import com.example.skyblocks.client.tv.Pockets;
import com.example.skyblocks.client.tv.VideoPlayer;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/**
 * The words of the songs pocket players near you play, in the world round whoever's playing (yours round you), as
 * they're sung - styled as you chose (LyricsSettings): floating in front of them, a karaoke panel, circling them, big
 * over their head, or (yours) on your screen.
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class LyricsWorld {
    /** Which way each one's words face (smoothed, so they don't swing about with every turn of the head). */
    private static final Map<UUID, Float> YAW = new HashMap<>();
    private static long lastFrame;
    private static final float PX = 0.025F;
    /** The render test: your pocket player's words shown at this moment of a made-up song (-1: as it plays). */
    public static long testAt = -1;
    private static final Music TEST = Music.sample();

    private LyricsWorld() {}

    /** A song's words at this moment: the line now, the one before, the one after, how long the line's been going, how much of it is sung. */
    record Now(String line, String before, String after, long age, float fill, float fade, boolean titleCard, String sub, int index) {}

    static Now now(Music m, long pos, LyricsSettings s) {
        List<Music.Line> lines = m.lyrics;
        boolean timed = lines != null && !lines.isEmpty() && m.timed;
        int i = timed ? m.indexAt(pos) : -1;
        if (i < 0) {
            // (before the first line, or no timed words: the song's name, for its first seconds)
            long until = timed ? lines.get(0).ms() : 6000;
            if (!s.title || pos > Math.min(until, 8000) || pos < 0) return null;
            float fade = Mth.clamp((Math.min(until, 8000) - pos) / 600.0F, 0, 1);
            return new Now("♪ " + m.title, "", timed ? lines.get(0).text() : "", pos, -1, fade, true, m.artist, -1);
        }
        Music.Line l = lines.get(i);
        String text = l.text().isBlank() ? "♪ ♪ ♪" : l.text();
        long age = pos - l.ms();
        long dur = i + 1 < lines.size() ? Math.min(lines.get(i + 1).ms() - l.ms(), 9000) : 6000;
        float fill = Mth.clamp(age / Math.max(1.0F, dur * 0.9F), 0, 1);
        float fade = i + 1 < lines.size() ? 1 : 1 - Mth.clamp((age - 6000) / 1000.0F, 0, 1);
        String before = i > 0 ? lines.get(i - 1).text() : "", after = i + 1 < lines.size() ? lines.get(i + 1).text() : "";
        return new Now(text, before, after, age, fill, fade, false, "", i);
    }

    static float pulse(VideoPlayer vp) {
        float[] b = vp.bands();
        if (b == null || b.length < 4) return 0;
        return Mth.clamp((b[0] + b[1] + b[2] + b[3]) / 4.0F, 0, 1);
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        LyricsSettings s = LyricsSettings.get();
        if (mc.level == null || mc.player == null || s.style == LyricsSettings.Style.OFF) return;
        float pt = event.getPartialTick();
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        long nano = System.nanoTime();
        float dt = lastFrame == 0 ? 0.016F : Math.min(0.2F, (nano - lastFrame) / 1e9F);
        lastFrame = nano;
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = com.example.skyblocks.compat.Compat.levelPose(event); // (1.20.1: the camera's turn in the pose)
        pose.translate(-cam.x, -cam.y, -cam.z);
        boolean any = false;
        long time = System.currentTimeMillis();
        for (Player pl : mc.level.players()) {
            boolean me = pl == mc.player;
            if (!me && (!s.others || pl.distanceToSqr(cam) > 32 * 32)) continue;
            VideoPlayer vp = Pockets.state(pl.getUUID()) == null ? null : Pockets.player(pl.getUUID());
            Music m = vp == null ? null : vp.music();
            boolean test = me && testAt >= 0 && Pockets.state(pl.getUUID()) != null;
            if (test) m = TEST;
            else if (m == null || vp.state() != VideoPlayer.State.PLAYING) continue;
            LyricsSettings.Style style = s.style;
            if (style == LyricsSettings.Style.SCREEN) {
                if (me) continue; // (on your screen: onGui)
                style = LyricsSettings.Style.STAGE;
            }
            Now n = now(m, test ? testAt : vp.position() + s.offset, s);
            if (n == null) continue;
            float target = me ? pl.getViewYRot(pt) : Mth.rotLerp(pt, pl.yBodyRotO, pl.yBodyRot);
            Float was = YAW.get(pl.getUUID());
            float yaw = was == null ? target : was + Mth.wrapDegrees(target - was) * (1 - (float) Math.exp(-dt * 3.5F));
            YAW.put(pl.getUUID(), yaw);
            Vec3 at = pl.getPosition(pt);
            if (style == LyricsSettings.Style.WORLD) {
                world(pose, buffers, camera, s, pl, m, n, test ? testAt : vp.position() + s.offset, test ? 0.3F : pulse(vp), at, yaw, time, dt);
                any = true;
                continue;
            }
            draw(pose, buffers, camera, s, style, n, m.colour, test ? 0.3F : pulse(vp), at, pl.getEyeHeight(), pl.getBbHeight(), yaw, time,
                    me && mc.options.getCameraType().isFirstPerson());
            any = true;
        }
        if (any) buffers.endBatch();
        // (forget those no longer here)
        if (YAW.size() + PLACED.size() > 2 * mc.level.players().size() + 8) {
            java.util.Set<UUID> here = new java.util.HashSet<>();
            for (Player pl : mc.level.players()) here.add(pl.getUUID());
            YAW.keySet().retainAll(here);
            PLACED.keySet().retainAll(here);
            SONG.keySet().retainAll(here);
        }
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, Camera camera, LyricsSettings s, LyricsSettings.Style style, Now n, int song,
                             float pulse, Vec3 at, float eye, float tall, float yaw, long time, boolean firstPerson) {
        float size = s.size, r = yaw * Mth.DEG_TO_RAD;
        Vec3 fwd = new Vec3(-Mth.sin(r), 0, Mth.cos(r));
        if (style == LyricsSettings.Style.STAGE && firstPerson) style = LyricsSettings.Style.FLOATING; // (over your own head you'd not see it)
        if (n.titleCard()) {
            Vec3 c = style == LyricsSettings.Style.STAGE ? at.add(0, tall + 0.75 + s.height, 0) : at.add(fwd.scale(s.distance)).add(0, eye + s.height, 0);
            float k = style == LyricsSettings.Style.STAGE ? 1.3F : 1.0F;
            text(pose, buffers, camera, c, size * k, n.line(), n.age(), -1, n.fade(), s, song, time, pulse, false);
            text(pose, buffers, camera, c.add(0, -0.24 * size * k, 0), size * k * 0.65F, n.sub(), n.age() - 200, -1, n.fade() * 0.8F, s, song, time, 0, false);
            return;
        }
        float out = Mth.clamp(n.age() / 420.0F, 0, 1), up = out * out * (3 - 2 * out);
        switch (style) {
            case FLOATING -> {
                // (off to one side of where they face, the next line to the other - taking turns, the old one rising away)
                float sideDeg = ((n.index() & 1) == 0 ? 1 : -1) * Math.min(22, sideRoom(n.line(), s, size, s.distance));
                Vec3 c = at.add(dir(yaw + sideDeg).scale(s.distance)).add(0, eye + s.height, 0);
                Vec3 o = at.add(dir(yaw - sideDeg).scale(s.distance)).add(0, eye + s.height, 0);
                text(pose, buffers, camera, o.add(0, (0.45 + rowsUp(n.before(), s) * 0.8) * size * up, 0), size * 0.8F, n.before(), 5000, -1, (1 - up * 0.6F) * 0.85F * n.fade(), s, song, time, 0, false);
                text(pose, buffers, camera, c, size, n.line(), n.age(), -1, n.fade(), s, song, time, pulse, false);
                if (s.next) text(pose, buffers, camera, c.add(0, -(0.27 + rowsUp(n.line(), s) + rowsUp(n.after(), s) * 0.65) * size, 0), size * 0.65F, n.after(), 5000, -1, 0.45F * n.fade(), s, song, time, 0, false);
            }
            case KARAOKE -> {
                Vec3 c = at.add(fwd.scale(s.distance)).add(0, eye + s.height, 0);
                text(pose, buffers, camera, c, size, n.line(), n.age(), n.fill(), n.fade(), s, song, time, pulse, true);
                if (s.next) text(pose, buffers, camera, c.add(0, -(0.3 + rowsUp(n.line(), s) + rowsUp(n.after(), s) * 0.75) * size, 0), size * 0.75F, n.after(), 5000, -1, 0.6F * n.fade(), s, song, time, 0, true);
            }
            case SPIRAL -> {
                Vec3 c = at.add(0, eye * 0.75 + s.height, 0);
                spiral(pose, buffers, camera, c, s, n.line(), n.age(), n.fade(), song, time, yaw, 0);
                spiral(pose, buffers, camera, c.add(0, -0.3 * size * up, 0), s, n.before(), 5000, (1 - up) * 0.6F * n.fade(), song, time, yaw, 1);
            }
            default -> {
                Vec3 c = at.add(0, tall + 0.75 + s.height, 0);
                text(pose, buffers, camera, c.add(0, (0.38 + rowsUp(n.line(), s) * 1.3 + rowsUp(n.before(), s)) * size * up, 0), size, n.before(), 5000, -1, (1 - up) * 0.8F * n.fade(), s, song, time, 0, false);
                text(pose, buffers, camera, c, size * 1.3F, n.line(), n.age(), -1, n.fade(), s, song, time, pulse, false);
            }
        }
    }

    /** A line facing you, its middle at c. */
    private static void text(PoseStack pose, MultiBufferSource buffers, Camera camera, Vec3 c, float size, String line, long age, float fill, float alpha,
                             LyricsSettings s, int song, long time, float pulse, boolean bg) {
        if (line == null || line.isEmpty() || alpha < 0.02F) return;
        size *= near(camera, c);
        pose.pushPose();
        pose.translate(c.x, c.y, c.z);
        pose.mulPose(com.example.skyblocks.compat.Compat.face(camera.rotation()));
        pose.scale(PX * size, -PX * size, PX * size);
        LyricsDraw.line(pose, buffers, line, age, fill, alpha, s, song, time, pulse, bg);
        pose.popPose();
    }

    /** A line left in the world (the World style): where (and where it's gliding to), which way it faces, which line, its words, when it came. */
    private static final class Placed {
        Vec3 pos, to;
        float yaw = Float.NaN;
        long looked;
        final int index;
        final String text;
        final long start;

        Placed(Vec3 pos, int index, String text, long start) {
            this.pos = pos;
            this.to = pos;
            this.index = index;
            this.text = text;
            this.start = start;
        }
    }

    /** Each one's lines left in the world (newest last). */
    private static final Map<UUID, java.util.ArrayDeque<Placed>> PLACED = new HashMap<>();
    private static final Map<UUID, Music> SONG = new HashMap<>();

    /**
     * The World style: each line comes in front of whoever's playing - somewhere there's room for it, clear of blocks and
     * in sight (ahead of them if they're walking) - and stays there in the world, turning slowly to face you; if they walk
     * on or turn away while it's still being sung, it glides round in front of them again. Old lines stay behind, rising
     * and fading.
     */
    private static void world(PoseStack pose, MultiBufferSource buffers, Camera camera, LyricsSettings s, Player pl, Music m, Now n, long pos, float pulse,
                              Vec3 at, float yaw, long time, float dt) {
        UUID who = pl.getUUID();
        java.util.ArrayDeque<Placed> lines = PLACED.computeIfAbsent(who, k -> new java.util.ArrayDeque<>());
        if (SONG.get(who) != m) {
            lines.clear();
            SONG.put(who, m);
        }
        Vec3 eye = at.add(0, pl.getEyeHeight(), 0);
        Vec3 moving = new Vec3(pl.getX() - pl.xo, 0, pl.getZ() - pl.zo).scale(14); // (where they'll be in a moment)
        if (moving.length() > 3) moving = moving.normalize().scale(3);
        int index = n.titleCard() ? -1 : m.indexAt(pos);
        if (lines.isEmpty() || lines.peekLast().index != index) {
            if (!lines.isEmpty() && lines.peekLast().index > index) lines.clear(); // (gone back in the song)
            Vec3 p = room(pl, eye, yaw, moving, s, n.line(), lines, null);
            lines.add(new Placed(p, index, n.line(), pos - n.age()));
            while (lines.size() > 6) lines.removeFirst();
        }
        Placed now = lines.peekLast();
        if (now != null && time - now.looked > 150) {
            // (the line being sung: still in front of them, in sight? if not, somewhere that is)
            now.looked = time;
            if (now.to == null || !inFront(pl, eye, yaw, now.to, s, now.text)) {
                Vec3 p = room(pl, eye, yaw, moving, s, now.text, lines, now);
                if (p != null) {
                    if (now.pos == null) now.pos = p;
                    now.to = p;
                }
            }
        }
        Vec3 cam = camera.getPosition();
        for (java.util.Iterator<Placed> it = lines.iterator(); it.hasNext(); ) {
            Placed l = it.next();
            boolean current = l == now;
            long age = pos - l.start;
            // (after its time: rising, fading)
            float gone = current ? 0 : Mth.clamp((pos - nextStart(lines, l)) / 5000.0F, 0, 1);
            if (gone >= 1) {
                it.remove();
                continue;
            }
            if (l.pos == null) continue; // (no room for it yet)
            if (l.to != null && l.to != l.pos) l.pos = l.pos.add(l.to.subtract(l.pos).scale(1 - Math.exp(-dt * 5)));
            float alpha = current ? n.fade() : (1 - gone) * 0.75F;
            Vec3 p = l.pos.add(0, current ? 0 : gone * 0.9, 0);
            Vec3 d = cam.subtract(p);
            float want = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG) + 180;
            l.yaw = Float.isNaN(l.yaw) ? want : l.yaw + Mth.wrapDegrees(want - l.yaw) * (1 - (float) Math.exp(-dt * 2.5F));
            float size = s.size * near(camera, p) * (current ? 1 : 0.85F);
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - l.yaw));
            pose.scale(PX * size, -PX * size, PX * size);
            String text = l.index < 0 ? n.titleCard() && current ? n.line() : l.text : l.text;
            LyricsDraw.line(pose, buffers, text, current ? age : 5000, -1, alpha, s, m.colour, time, current ? pulse : 0, false);
            if (current && n.titleCard()) {
                pose.translate(0, 12, 0);
                pose.scale(0.65F, 0.65F, 1);
                LyricsDraw.line(pose, buffers, n.sub(), age - 200, -1, alpha * 0.8F, s, m.colour, time, 0, false);
            }
            pose.popPose();
        }
    }

    /** Half the height a line's extra rows add, in blocks at size 1 (0: one row). */
    private static double rowsUp(String text, LyricsSettings s) {
        return LyricsDraw.extraRows(text, s) * LyricsDraw.ROW * PX / 2;
    }

    /** Half of what you see across (degrees). */
    private static float halfView() {
        Minecraft mc = Minecraft.getInstance();
        double v = Math.toRadians(mc.options.fov().get()) / 2, aspect = mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight());
        return (float) Math.toDegrees(Math.atan(Math.tan(v) * aspect));
    }

    /** How far to the side (degrees) a line can go, this far off, and still all be in view. */
    private static float sideRoom(String text, LyricsSettings s, float size, double distance) {
        double half = LyricsDraw.wrappedWidth(text, s) * PX * size / 2;
        float across = (float) Math.toDegrees(Math.atan2(half, Math.max(0.5, distance)));
        return Math.max(0, halfView() - across - 5);
    }

    private static Vec3 dir(float yawDeg) {
        float r = yawDeg * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(r), 0, Mth.cos(r));
    }

    /** Whether a line there is still in front of them (not off to the side or behind, not too far, nothing in the way). */
    private static boolean inFront(Player pl, Vec3 eye, float yaw, Vec3 p, LyricsSettings s, String text) {
        double dx = p.x - eye.x, dz = p.z - eye.z, flat = Math.sqrt(dx * dx + dz * dz);
        if (flat > s.distance * 1.8 + 1.0 || flat < 0.9) return false;
        float r = yaw * Mth.DEG_TO_RAD;
        double cos = Mth.clamp((-Mth.sin(r) * dx + Mth.cos(r) * dz) / flat, -1, 1);
        // (all of it in view: its middle no further to the side than the line leaves room for, a little slack)
        float off = (float) Math.toDegrees(Math.acos(cos));
        return cos > 0 && off <= sideRoom(text, s, s.size, flat) + 4 && clear(pl, eye, p);
    }

    /** Nothing solid between their eyes and there. */
    private static boolean clear(Player pl, Vec3 eye, Vec3 p) {
        return pl.level().clip(new net.minecraft.world.level.ClipContext(eye, p, net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, pl)).getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Whether there's nothing solid at a spot. */
    private static boolean empty(Player pl, Vec3 p) {
        net.minecraft.core.BlockPos b = net.minecraft.core.BlockPos.containing(p);
        return pl.level().getBlockState(b).getCollisionShape(pl.level(), b).isEmpty();
    }

    /**
     * Somewhere in front of them with room for a line: straight ahead (where they're going, if walking) first, then a
     * little to either side, nearer, higher or lower - clear of blocks along its whole width, in sight, and not on top of
     * another line still showing. Null if there's nowhere.
     */
    private static Vec3 room(Player pl, Vec3 eye, float yaw, Vec3 moving, LyricsSettings s, String text, java.util.ArrayDeque<Placed> others, Placed self) {
        float half = LyricsDraw.wrappedWidth(text, s) * PX * s.size / 2 + 0.1F;
        // (off to a side first - taking turns, line by line - then the other side, wider, straight ahead)
        float k = (self != null ? self.index : others.isEmpty() ? 0 : others.peekLast().index + 1) % 2 == 0 ? 1 : -1;
        float[] turns = {24 * k, -24 * k, 40 * k, -40 * k, 10 * k, -10 * k, 0, 58 * k, -58 * k};
        float[] far = {1.0F, 0.75F, 1.3F, 0.5F};
        float[] up = {0, 0.5F, -0.4F};
        for (float f : far) {
            for (float t : turns) {
                for (float u : up) {
                    double d = Math.max(1.1, s.distance * f);
                    // (no further to the side than it can go and still all be seen)
                    float room = sideRoom(text, s, s.size, d);
                    if (Math.abs(t) > room + 0.5F) continue;
                    float r = (yaw + t) * Mth.DEG_TO_RAD;
                    Vec3 fwd = new Vec3(-Mth.sin(r), 0, Mth.cos(r));
                    Vec3 p = eye.add(fwd.scale(d)).add(0, s.height + u, 0).add(f >= 1 ? moving : Vec3.ZERO);
                    Vec3 side = new Vec3(-fwd.z, 0, fwd.x).scale(half);
                    if (!empty(pl, p) || !empty(pl, p.add(side)) || !empty(pl, p.subtract(side)) || !empty(pl, p.add(0, 0.25 * s.size, 0))) continue;
                    if (!clear(pl, eye, p) || !clear(pl, eye, p.add(side.scale(0.8))) || !clear(pl, eye, p.subtract(side.scale(0.8)))) continue;
                    boolean crowded = false;
                    for (Placed o : others) {
                        if (o.pos != null && o != self && o.pos.distanceTo(p) < 0.45 * s.size + 0.2) crowded = true;
                    }
                    if (!crowded) return p;
                }
            }
        }
        return null;
    }

    /** When the line after this one came (so this one's time is over). */
    private static long nextStart(java.util.ArrayDeque<Placed> lines, Placed l) {
        boolean found = false;
        for (Placed p : lines) {
            if (found) return p.start;
            if (p == l) found = true;
        }
        return Long.MAX_VALUE;
    }

    /** Smaller when right by you (someone playing just in front of you, or your own seen from the front), so it never fills the view. */
    private static float near(Camera camera, Vec3 c) {
        return (float) Mth.clamp(camera.getPosition().distanceTo(c) / 3.0, 0.3, 1.0);
    }

    /** A line round them (its letters along a circle, each facing you), turning slowly. */
    private static void spiral(PoseStack pose, MultiBufferSource buffers, Camera camera, Vec3 c, LyricsSettings s, String line, long age, float alpha,
                               int song, long time, float yaw, int ring) {
        if (line == null || line.isEmpty() || alpha < 0.02F) return;
        float px = PX * s.size, radius = s.distance;
        List<LyricsDraw.Glyph> gs = LyricsDraw.layout(line, age, -1, alpha, s, song, time);
        // (the line's middle towards you - seen from outside the ring, or, inside it (your own, or near them), where you look -
        // reading left to right either way, swaying a little round them as it's sung)
        Vec3 to = camera.getPosition().subtract(c);
        double len = Math.sqrt(to.x * to.x + to.z * to.z);
        boolean inside = len < radius;
        float vx, vz;
        if (inside) {
            float cy = camera.getYRot() * Mth.DEG_TO_RAD;
            vx = -Mth.sin(cy);
            vz = Mth.cos(cy);
        } else {
            vx = (float) (to.x / len);
            vz = (float) (to.z / len);
        }
        float side = inside ? 1 : -1;
        // (the ring turns on its own, slowly - not with your view; only which way its words run depends on whether
        // you're inside it or out, so they always read left to right)
        float base = time % 3_600_000L * 0.0005F + side * ring * 0.25F;
        float k = LyricsDraw.scale(s, age);
        for (LyricsDraw.Glyph g : gs) {
            float along = (g.x() + g.w() / 2) * px;
            float a = base + side * along / radius;
            Vec3 p = c.add(Mth.cos(a) * radius, along * 0.12F + g.dy() * px, Mth.sin(a) * radius);
            // (the far side of the ring, faint)
            float facing = Mth.cos(a) * vx + Mth.sin(a) * vz;
            float fa = g.alpha() * (0.25F + 0.75F * Mth.clamp((facing + 0.3F) / 1.3F, 0, 1));
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            pose.mulPose(com.example.skyblocks.compat.Compat.face(camera.rotation()));
            float kk = k * near(camera, p);
            pose.scale(px * kk, -px * kk, px * kk);
            LyricsDraw.glyph(pose, buffers, new LyricsDraw.Glyph(g.g(), 0, g.w(), 0, fa, g.colour()), s, true, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
    }

    /** Your own song's words on your screen (the "On screen" style). */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LyricsSettings s = LyricsSettings.get();
        if (s.style != LyricsSettings.Style.SCREEN || mc.player == null || mc.options.hideGui) return;
        VideoPlayer vp = Pockets.state(mc.player.getUUID()) == null ? null : Pockets.player(mc.player.getUUID());
        Music m = vp == null ? null : vp.music();
        if (m == null || vp.state() != VideoPlayer.State.PLAYING) return;
        Now n = now(m, vp.position() + s.offset, s);
        if (n == null) return;
        GuiGraphics g = event.getGuiGraphics();
        screen(g, s, n, m.colour, pulse(vp), System.currentTimeMillis(), g.guiWidth() / 2.0F, g.guiHeight() - 72 - s.height * 40);
    }

    /** The words flat (on screen, and the settings' preview), their middle at x, y. */
    static void screen(GuiGraphics g, LyricsSettings s, Now n, int song, float pulse, long time, float x, float y) {
        PoseStack pose = g.pose();
        float k = 0.7F + s.size * 0.6F;
        float out = Mth.clamp(n.age() / 420.0F, 0, 1), up = out * out * (3 - 2 * out);
        pose.pushPose();
        pose.translate(x, y, 200);
        pose.scale(k, k, 1);
        if (n.titleCard()) {
            LyricsDraw.line(pose, g.bufferSource(), n.line(), n.age(), -1, n.fade(), s, song, time, pulse, false);
            pose.translate(0, 11, 0);
            pose.scale(0.75F, 0.75F, 1);
            LyricsDraw.line(pose, g.bufferSource(), n.sub(), n.age() - 200, -1, n.fade() * 0.8F, s, song, time, 0, false);
        } else {
            boolean kar = s.style == LyricsSettings.Style.KARAOKE;
            pose.pushPose();
            pose.translate(0, -(12 + (LyricsDraw.extraRows(n.line(), s) + LyricsDraw.extraRows(n.before(), s) * 0.8F) * LyricsDraw.ROW / 2) * up, 0);
            pose.scale(0.8F, 0.8F, 1);
            if (!kar) LyricsDraw.line(pose, g.bufferSource(), n.before(), 5000, -1, (1 - up * 0.5F) * 0.8F * n.fade(), s, song, time, 0, false);
            pose.popPose();
            LyricsDraw.line(pose, g.bufferSource(), n.line(), n.age(), kar ? n.fill() : -1, n.fade(), s, song, time, pulse, kar);
            if (s.next) {
                pose.translate(0, 12 + (LyricsDraw.extraRows(n.line(), s) + LyricsDraw.extraRows(n.after(), s) * 0.7F) * LyricsDraw.ROW / 2, 0);
                pose.scale(0.7F, 0.7F, 1);
                LyricsDraw.line(pose, g.bufferSource(), n.after(), 5000, -1, 0.5F * n.fade(), s, song, time, 0, kar);
            }
        }
        pose.popPose();
        g.flush();
    }
}
