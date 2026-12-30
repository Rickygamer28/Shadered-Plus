package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SkyGlow;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Glow trails (SkyGlow): behind an arrow or trident in flight, or a player gliding on elytra, a ribbon of its sky -
 * its picture (sky paint) turned to face you, narrowing away to nothing at its tail, with a chain of little sky diamonds
 * along it and a soft glow along its edges.
 * Once the arrow stops (or the glide ends), the trail draws in after it and is gone.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
public final class GlowTrails {
    private static final int LENGTH = 26, GLIDE_LENGTH = 40;
    private static final Map<Integer, Trail> TRAILS = new HashMap<>();
    private static final Map<Integer, String> PENDING = new HashMap<>();
    private static final SkyWindow.Quads QUADS = new SkyWindow.Quads();

    private GlowTrails() {}

    private static final class Trail {
        final String sky;
        final float width;
        final ArrayDeque<Vec3> points = new ArrayDeque<>();
        boolean live = true;

        Trail(String sky, float width) {
            this.sky = sky;
            this.width = width;
        }
    }

    /** An arrow or trident (its id) trails this sky (sent by the server: SkyGlow.Trail). */
    public static void track(int id, String sky) {
        PENDING.put(id, sky);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            TRAILS.clear();
            PENDING.clear();
            return;
        }
        // (arrows and tridents)
        for (Iterator<Map.Entry<Integer, String>> it = PENDING.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, String> e = it.next();
            Entity entity = level.getEntity(e.getKey());
            if (entity != null) {
                TRAILS.computeIfAbsent(e.getKey(), k -> new Trail(e.getValue(), entity instanceof ThrownTrident ? 0.34F : 0.24F));
                it.remove();
            }
        }
        // (players gliding on glowing elytra: their own trails, by -id - 1)
        for (Player p : level.players()) {
            ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
            String sky = chest.is(Items.ELYTRA) ? SkyGlow.of(chest) : null;
            if (sky != null && p.isFallFlying()) {
                TRAILS.computeIfAbsent(-p.getId() - 1, k -> new Trail(sky, 0.7F)).live = true;
            }
        }
        for (Iterator<Map.Entry<Integer, Trail>> it = TRAILS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Trail> e = it.next();
            Trail trail = e.getValue();
            int id = e.getKey();
            Entity entity = level.getEntity(id < 0 ? -id - 1 : id);
            boolean moving = entity != null && entity.isAlive() && entity.getDeltaMovement().lengthSqr() > 0.004
                    && (id >= 0 || entity instanceof Player p && p.isFallFlying());
            Vec3 at = entity == null ? null : id < 0 ? behind(entity, entity.position()) : entity.position();
            if (moving && (trail.points.isEmpty() || trail.points.peekLast().distanceToSqr(at) > 1.0E-4)) {
                trail.points.addLast(at);
                while (trail.points.size() > (id < 0 ? GLIDE_LENGTH : LENGTH)) {
                    trail.points.removeFirst();
                }
            } else if (!trail.points.isEmpty()) {
                trail.points.removeFirst(); // (stopped: the trail draws in)
                if (!trail.points.isEmpty()) {
                    trail.points.removeFirst();
                }
            }
            trail.live = moving;
            if (trail.points.isEmpty() && (entity == null || !entity.isAlive() || id < 0)) {
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        boolean pack = com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse();
        // (with a shader pack: windows into the sky, late in the frame - kept for the pack's end of the frame like the
        // other skies; without: sky paint, with the block entities)
        if (event.getStage() != (pack ? RenderLevelStageEvent.Stage.AFTER_PARTICLES : RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) || TRAILS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = new PoseStack();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f m = pose.last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        // (drawn with the camera's own turn set here - not trusting whatever's set at this point of the frame, which
        // differs with some renderers)
        org.joml.Matrix4fStack view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.set(event.getModelViewMatrix());
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        try {
            drawTrails(event, level, pt, cam, m, buffers, pack);
        } finally {
            view.popMatrix();
            com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        }
    }

    private static void drawTrails(RenderLevelStageEvent event, ClientLevel level, float pt, Vec3 cam, Matrix4f m, MultiBufferSource.BufferSource buffers, boolean pack) {
        List<float[][]> glows = new ArrayList<>();
        for (Map.Entry<Integer, Trail> e : TRAILS.entrySet()) {
            Trail trail = e.getValue();
            if (trail.points.size() < 2) {
                continue;
            }
            List<Vec3> all = new ArrayList<>(trail.points);
            int id = e.getKey();
            Entity entity = level.getEntity(id < 0 ? -id - 1 : id);
            if (trail.live && entity != null) {
                Vec3 head = entity.getPosition(pt);
                all.add(id < 0 ? behind(entity, head) : head);
            }
            // (nothing right by the camera: a glider's own trail would fill the screen)
            List<Vec3> pts = new ArrayList<>(all.size());
            for (Vec3 p : all) {
                if (p.distanceToSqr(cam) > 1.5 * 1.5) {
                    pts.add(p);
                }
            }
            if (pts.size() < 2) {
                continue;
            }
            SkyblockType sky = SkyGlow.sky(trail.sky);
            Vector3f up = event.getCamera().getUpVector(), left = event.getCamera().getLeftVector();
            if (pack) {
                RenderType window = sky == null ? null : SkyWindow.type(sky.name(), "NORMAL");
                if (window == null) {
                    continue;
                }
                float[][] in = sides(pts, cam, trail.width, 1.0F), out = sides(pts, cam, trail.width, 1.8F);
                QUADS.clear();
                for (int i = 0; i + 1 < in.length; i++) {
                    QUADS.add(in[i][0], in[i][1], in[i][2], in[i][3], in[i][4], in[i][5], in[i + 1][3], in[i + 1][4], in[i + 1][5],
                            in[i + 1][0], in[i + 1][1], in[i + 1][2]);
                }
                int n = pts.size();
                for (int i = n - 1; i >= 1; i -= 2) {
                    Vec3 p = pts.get(i);
                    float k = i / (float) (n - 1), s = trail.width * (0.25F + 0.45F * k);
                    float x = (float) p.x, y = (float) p.y, z = (float) p.z;
                    QUADS.add(x + up.x * s, y + up.y * s, z + up.z * s, x + left.x * s, y + left.y * s, z + left.z * s,
                            x - up.x * s, y - up.y * s, z - up.z * s, x - left.x * s, y - left.y * s, z - left.z * s);
                }
                SkyWindow.draw(buffers, window, m, QUADS.data, QUADS.count);
                buffers.endBatch(window);
                glows.add(in);
                glows.add(out);
                continue;
            }
            int style = sky == null ? 0 : com.example.skyblocks.ShaderPaintStyles.of(sky.ordinal(), 0);
            RenderType paint = style == 0 ? null : ShaderPaintRender.type(style);
            if (paint == null) {
                continue;
            }
            // (the sky as a picture along the trail - shaders/core/sky_paint, as painted armour shows it: ready
            // whatever's drawing the world, Sodium's or a shader pack's)
            float[][] in = sides(pts, cam, trail.width, 1.0F), out = sides(pts, cam, trail.width, 1.8F);
            VertexConsumer vc = buffers.getBuffer(paint);
            int n = in.length;
            for (int i = 0; i + 1 < n; i++) {
                float u0 = i / (float) (n - 1), u1 = (i + 1) / (float) (n - 1);
                float[][] q = {{in[i][0], in[i][1], in[i][2], u0, 0}, {in[i][3], in[i][4], in[i][5], u0, 1},
                        {in[i + 1][3], in[i + 1][4], in[i + 1][5], u1, 1}, {in[i + 1][0], in[i + 1][1], in[i + 1][2], u1, 0}};
                paintQuad(vc, m, q, style);
            }
            // (and a chain of little diamonds of the sky, turned to face you: seen whichever way the trail runs -
            // even straight away from you, as an arrow you've just shot)
            for (int i = n - 1; i >= 1; i -= 2) {
                Vec3 p = pts.get(i);
                float k = i / (float) (n - 1), s = trail.width * (0.25F + 0.45F * k);
                float x = (float) p.x, y = (float) p.y, z = (float) p.z;
                float c = k * 0.8F;
                paintQuad(vc, m, new float[][] {{x + up.x * s, y + up.y * s, z + up.z * s, c, 0.1F}, {x + left.x * s, y + left.y * s, z + left.z * s, c + 0.1F, 0.5F},
                        {x - up.x * s, y - up.y * s, z - up.z * s, c + 0.2F, 0.9F}, {x - left.x * s, y - left.y * s, z - left.z * s, c + 0.1F, 0.5F}}, style);
            }
            buffers.endBatch(paint);
            glows.add(in);
            glows.add(out);
        }
        if (!glows.isEmpty()) {
            VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
            for (int g = 0; g < glows.size(); g += 2) {
                edge(vc, m, glows.get(g), glows.get(g + 1));
            }
            buffers.endBatch(RenderType.lightning());
        }
    }

    /** A quad of sky paint (corners x y z u v), both ways round. */
    private static void paintQuad(VertexConsumer vc, Matrix4f m, float[][] q, int style) {
        for (int pass = 0; pass < 2; pass++) {
            for (int k = 0; k < 4; k++) {
                float[] c = q[pass == 0 ? k : 3 - k];
                ShaderPaintRender.vertex(vc, m, c[0], c[1], c[2], c[3], c[4], style, 64);
            }
        }
    }

    /** A trail's sides at each point (x y z of both), turned to face the camera, narrowing to nothing at its tail. */
    private static float[][] sides(List<Vec3> p, Vec3 cam, float width, float scale) {
        int n = p.size();
        float[][] out = new float[n][6];
        Vector3f tan = new Vector3f(), view = new Vector3f(), side = new Vector3f();
        for (int i = 0; i < n; i++) {
            Vec3 a = p.get(Math.max(0, i - 1)), b = p.get(Math.min(n - 1, i + 1)), c = p.get(i);
            tan.set((float) (b.x - a.x), (float) (b.y - a.y), (float) (b.z - a.z));
            view.set((float) (cam.x - c.x), (float) (cam.y - c.y), (float) (cam.z - c.z));
            tan.cross(view, side);
            if (side.lengthSquared() < 1.0E-10F) {
                side.set(0, 1, 0);
            }
            float k = i / (float) (n - 1);
            side.normalize(width * scale * k * (2.0F - k) * 0.5F + 0.001F);
            out[i][0] = (float) c.x - side.x;
            out[i][1] = (float) c.y - side.y;
            out[i][2] = (float) c.z - side.z;
            out[i][3] = (float) c.x + side.x;
            out[i][4] = (float) c.y + side.y;
            out[i][5] = (float) c.z + side.z;
        }
        return out;
    }

    private static void edge(VertexConsumer vc, Matrix4f m, float[][] in, float[][] out) {
        for (int side = 0; side < 2; side++) {
            int o = side * 3;
            for (int i = 0; i + 1 < in.length; i++) {
                int a0 = (int) (120.0F * i / in.length), a1 = (int) (120.0F * (i + 1) / in.length);
                for (int pass = 0; pass < 2; pass++) {
                    int a = pass == 0 ? i : i + 1, b = pass == 0 ? i + 1 : i;
                    vc.addVertex(m, in[a][o], in[a][o + 1], in[a][o + 2]).setColor(235, 240, 255, a == i ? a0 : a1);
                    vc.addVertex(m, in[b][o], in[b][o + 1], in[b][o + 2]).setColor(235, 240, 255, b == i ? a0 : a1);
                    vc.addVertex(m, out[b][o], out[b][o + 1], out[b][o + 2]).setColor(200, 210, 255, 0);
                    vc.addVertex(m, out[a][o], out[a][o + 1], out[a][o + 2]).setColor(200, 210, 255, 0);
                }
            }
        }
    }

    /** Where a glider's trail streams from: the middle of its body, a little behind it. */
    private static Vec3 behind(Entity entity, Vec3 at) {
        Vec3 v = entity.getDeltaMovement();
        Vec3 back = v.lengthSqr() > 1.0E-4 ? v.normalize().scale(-1.2) : Vec3.ZERO;
        return at.add(back.x, 0.3 + back.y, back.z);
    }

    /** (for the render test) */
    public static String debug() {
        StringBuilder b = new StringBuilder("pending " + PENDING.size() + ", trails " + TRAILS.size() + ":");
        TRAILS.forEach((id, t) -> b.append(' ').append(id).append('=').append(t.sky).append('/').append(t.points.size()).append(t.live ? " live" : ""));
        return b.toString();
    }

    /** Glowing items say which sky. */
    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        Integer coat = event.getItemStack().get(com.example.skyblocks.ModComponents.COAT.get());
        if (coat != null && coat != 0) { // (an OIIA cat's coat)
            event.getToolTip().add(Component.translatable("coat.skyblocks." + com.example.skyblocks.OiiaCatCoat.NAMES[com.example.skyblocks.OiiaCatCoat.clamp(coat)])
                    .withStyle(ChatFormatting.GRAY));
        }
        String name = SkyGlow.of(event.getItemStack());
        SkyblockType sky = SkyGlow.sky(name);
        if (sky == null) {
            return;
        }
        Component skyName = Component.translatable(sky.getTranslationKey());
        event.getToolTip().add(Component.translatable("tooltip.skyblocks.sky_glow", skyName).withStyle(ChatFormatting.AQUA));
    }
}
