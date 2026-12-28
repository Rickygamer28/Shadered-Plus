package com.example.skyblocks.client;

import com.example.skyblocks.EchoFieldBlock;
import com.example.skyblocks.SimpleRenderedBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Echo fields (EchoFieldBlock): whatever moves near one - players, mobs, dropped items - leaves a trail of ghosts of
 * itself where it was, each drawn again just as it was then (turned, mid-step) but glowing and see-through, red to
 * violet from oldest to newest (or as its field's set: ghostly, a dye's colour), fading away. Its block entity's renderer only says where the fields are; every few
 * ticks things in them that have moved are noted, and after the world's creatures are drawn, their ghosts are.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class EchoField {
    /** How often a ghost's left (ticks), how many things at most have trails; how far one must have moved (blocks). */
    private static final int EVERY = 3, MOST_THINGS = 48;
    /** By a field's trail length (short, as they were, long): how long a ghost lasts (ticks), how many at most each. */
    private static final int[] LIVES = {16, 32, 64}, MOSTS = {5, 9, 16};
    private static final double MOVED = 0.3;

    /** The fields in sight lately: where, how far they reach, when last seen. */
    private record Field_(BlockPos pos, int radius, int colour, int length, int who, long seen) {}

    private static final Map<BlockPos, Field_> FIELDS = new HashMap<>();

    private record Ghost(double x, double y, double z, float yRot, float xRot, float body, float head, float walkPos, float walkSpeed, long at) {}

    private static final class Trail {
        final ArrayDeque<Ghost> ghosts = new ArrayDeque<>();
        long lastAt;
        int count;
        /** As the field that last left a ghost of it says: its ghosts' colours, how long they last, how many at most. */
        int colour, life = 32, most = 9;
    }

    private static final Map<Integer, Trail> TRAILS = new HashMap<>();
    private static ByteBufferBuilder memory;

    private EchoField() {}

    /** (For the render test: the fields, trails, ghosts, and how many kinds of picture could / couldn't be ghosted.) */
    public static String debug() {
        int ghosts = 0;
        for (Trail t : TRAILS.values()) {
            ghosts += t.ghosts.size();
        }
        long ok = GHOST_TYPES.values().stream().filter(Optional::isPresent).count();
        return FIELDS.size() + " fields, " + TRAILS.size() + " trails, " + ghosts + " ghosts, picture kinds " + ok + " ghosted / "
                + (GHOST_TYPES.size() - ok) + " not " + GHOST_TYPES.keySet();
    }

    /** Says where a field is (its block entity's renderer, each frame it's in sight). */
    public static final class Renderer implements BlockEntityRenderer<SimpleRenderedBlockEntity> {
        public Renderer(BlockEntityRendererProvider.Context context) {}

        @Override
        public void render(SimpleRenderedBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
            if (be.getLevel() != null && be.getBlockState().getBlock() instanceof EchoFieldBlock) {
                net.minecraft.world.level.block.state.BlockState s = be.getBlockState();
                int r = EchoFieldBlock.RADII[s.getValue(EchoFieldBlock.SIZE)];
                FIELDS.put(be.getBlockPos(), new Field_(be.getBlockPos(), r, s.getValue(EchoFieldBlock.COLOUR), s.getValue(EchoFieldBlock.LENGTH),
                        s.getValue(EchoFieldBlock.WHO), be.getLevel().getGameTime()));
            }
        }

        @Override
        public AABB getRenderBoundingBox(SimpleRenderedBlockEntity be) {
            return new AABB(be.getBlockPos()).inflate(12);
        }

        @Override
        public boolean shouldRenderOffScreen(SimpleRenderedBlockEntity be) {
            return true;
        }
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            FIELDS.clear();
            TRAILS.clear();
            return;
        }
        long now = level.getGameTime();
        FIELDS.values().removeIf(f -> now - f.seen() > 20 || now < f.seen());
        TRAILS.values().forEach(t -> t.ghosts.removeIf(g -> now - g.at() > t.life || now < g.at()));
        TRAILS.values().removeIf(t -> t.ghosts.isEmpty() && now - t.lastAt > t.life);
        if (FIELDS.isEmpty() || now % EVERY != 0) {
            return;
        }
        for (Field_ f : FIELDS.values()) {
            Vec3 c = Vec3.atCenterOf(f.pos());
            java.util.function.Predicate<Entity> whose = switch (f.who()) {
                case 1 -> e -> e instanceof net.minecraft.world.entity.player.Player;
                case 2 -> e -> e instanceof LivingEntity && !(e instanceof net.minecraft.world.entity.player.Player) && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand);
                default -> e -> e instanceof LivingEntity || e instanceof ItemEntity;
            };
            for (Entity e : level.getEntities((Entity) null, new AABB(f.pos()).inflate(f.radius()), whose)) {
                if (e.distanceToSqr(c) > (double) f.radius() * f.radius() || TRAILS.size() >= MOST_THINGS && !TRAILS.containsKey(e.getId())) {
                    continue;
                }
                Trail trail = TRAILS.computeIfAbsent(e.getId(), k -> new Trail());
                Ghost last = trail.ghosts.peekLast();
                if (trail.lastAt == now || last != null && e.distanceToSqr(last.x(), last.y(), last.z()) < MOVED * MOVED) {
                    continue;
                }
                trail.lastAt = now;
                trail.count++;
                trail.colour = f.colour();
                trail.life = LIVES[f.length()];
                trail.most = MOSTS[f.length()];
                float body = e.getYRot(), head = e.getYHeadRot(), walkPos = 0, walkSpeed = 0;
                if (e instanceof LivingEntity le) {
                    body = le.yBodyRot;
                    head = le.yHeadRot;
                    walkPos = le.walkAnimation.position();
                    walkSpeed = le.walkAnimation.speed();
                }
                trail.ghosts.addLast(new Ghost(e.getX(), e.getY(), e.getZ(), e.getYRot(), e.getXRot(), body, head, walkPos, walkSpeed, now));
                while (trail.ghosts.size() > trail.most) {
                    trail.ghosts.removeFirst();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || TRAILS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float now = level.getGameTime() + pt;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        if (memory == null) {
            memory = new ByteBufferBuilder(1 << 20);
        }
        MultiBufferSource.BufferSource out = MultiBufferSource.immediate(memory);
        for (Iterator<Map.Entry<Integer, Trail>> it = TRAILS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Trail> entry = it.next();
            Entity e = level.getEntity(entry.getKey());
            if (e == null || e.isRemoved()) {
                it.remove();
                continue;
            }
            EntityRenderer<? super Entity> renderer = mc.getEntityRenderDispatcher().getRenderer(e);
            Trail trail = entry.getValue();
            int i = 0, n = trail.ghosts.size();
            AABB size = null;
            for (Ghost g : trail.ghosts) {
                float age = (now - g.at()) / trail.life;
                float fade = Math.max(0.0F, 1.0F - age);
                float along = (float) i / Math.max(n - 1, 1);
                // (the newest, right by the real one, faintest - it's still almost there)
                float near = i == n - 1 ? 0.5F : 1.0F;
                i++;
                if (fade <= 0.01F || e.distanceToSqr(g.x(), g.y(), g.z()) < 0.04) {
                    continue;
                }
                // (off the screen, or behind walls - it'd be hidden there: not drawn. As the game sees whether to draw a thing)
                if (size == null) {
                    size = e.getBoundingBoxForCulling().inflate(0.5);
                }
                AABB there = size.move(g.x() - e.getX(), g.y() - e.getY(), g.z() - e.getZ());
                if (!event.getFrustum().isVisible(there) || !EntitySightCulling.inView(there)) {
                    continue;
                }
                drawGhost(e, renderer, g, pose, cam, out, colour(trail.colour, along), fade * fade * 0.6F * near);
            }
        }
        out.endBatch();
    }

    /**
     * A ghost's colour, by its trail's colours and how far along it it is (0 oldest .. 1 newest): rainbow red to violet;
     * ghostly a cold blue to near white; a dye's, its colour brightening toward the newest.
     */
    private static int colour(int colours, float along) {
        if (colours == 0) {
            return net.minecraft.util.Mth.hsvToRgb(along * 0.8F, 0.75F, 1.0F);
        }
        int from, to;
        if (colours == 1) {
            from = 0x2E9BFF;
            to = 0xD8FFFF;
        } else {
            int dye = net.minecraft.world.item.DyeColor.byId(colours - 2).getTextureDiffuseColor() & 0xFFFFFF;
            from = scale(dye, 0.7F);
            to = mixWhite(dye, 0.25F);
        }
        return lerp(from, to, along);
    }

    private static int scale(int rgb, float f) {
        return (int) ((rgb >> 16 & 255) * f) << 16 | (int) ((rgb >> 8 & 255) * f) << 8 | (int) ((rgb & 255) * f);
    }

    private static int mixWhite(int rgb, float f) {
        return lerp(rgb, 0xFFFFFF, f);
    }

    private static int lerp(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    /** One ghost: the thing posed as it was, drawn glowing and see-through in a colour. */
    private static void drawGhost(Entity e, EntityRenderer<? super Entity> renderer, Ghost g, PoseStack pose, Vec3 cam, MultiBufferSource.BufferSource out,
                                  int rgb, float alpha) {
        float[] saved = pose(e, g);
        try {
            pose.pushPose();
            Vec3 off = renderer.getRenderOffset(e, 1.0F);
            pose.translate(g.x() - cam.x + off.x, g.y() - cam.y + off.y, g.z() - cam.z + off.z);
            renderer.render(e, g.yRot(), 1.0F, pose, ghostly(out, rgb, alpha), LightTexture.FULL_BRIGHT);
        } catch (RuntimeException ignored) {
            // (something it couldn't draw as a ghost: no ghost)
        } finally {
            pose.popPose();
            unpose(e, saved);
        }
    }

    /** Poses it as the ghost was; what it was, to put back. */
    private static float[] pose(Entity e, Ghost g) {
        float[] s = {e.getYRot(), e.yRotO, e.getXRot(), e.xRotO, 0, 0, 0, 0, 0, 0, 0};
        e.setYRot(g.yRot());
        e.yRotO = g.yRot();
        e.setXRot(g.xRot());
        e.xRotO = g.xRot();
        if (e instanceof LivingEntity le) {
            s[4] = le.yBodyRot;
            s[5] = le.yBodyRotO;
            s[6] = le.yHeadRot;
            s[7] = le.yHeadRotO;
            WalkAnimationState w = le.walkAnimation;
            s[8] = w.position();
            s[9] = w.speed();
            s[10] = walk(w, Float.NaN, Float.NaN);
            le.yBodyRot = le.yBodyRotO = g.body();
            le.yHeadRot = le.yHeadRotO = g.head();
            walk(w, g.walkPos(), g.walkSpeed());
        }
        return s;
    }

    private static void unpose(Entity e, float[] s) {
        e.setYRot(s[0]);
        e.yRotO = s[1];
        e.setXRot(s[2]);
        e.xRotO = s[3];
        if (e instanceof LivingEntity le) {
            le.yBodyRot = s[4];
            le.yBodyRotO = s[5];
            le.yHeadRot = s[6];
            le.yHeadRotO = s[7];
            walk(le.walkAnimation, s[8], s[9]);
            setOld(le.walkAnimation, s[10]);
        }
    }

    // ---- a walk's place in its step (WalkAnimationState's own fields: position, speed, speedOld) ----

    private static Field POSITION, SPEED, SPEED_OLD;
    private static boolean looked;

    private static void fields() {
        if (looked) {
            return;
        }
        looked = true;
        try {
            POSITION = WalkAnimationState.class.getDeclaredField("position");
            SPEED = WalkAnimationState.class.getDeclaredField("speed");
            SPEED_OLD = WalkAnimationState.class.getDeclaredField("speedOld");
            POSITION.setAccessible(true);
            SPEED.setAccessible(true);
            SPEED_OLD.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            POSITION = null;
        }
    }

    /** Sets where it is in its step (NaN: leaves it); gives what speedOld was. */
    private static float walk(WalkAnimationState w, float position, float speed) {
        fields();
        if (POSITION == null) {
            return 0;
        }
        try {
            float old = SPEED_OLD.getFloat(w);
            if (!Float.isNaN(position)) {
                POSITION.setFloat(w, position);
                SPEED.setFloat(w, speed);
                SPEED_OLD.setFloat(w, speed);
            }
            return old;
        } catch (IllegalAccessException ex) {
            return 0;
        }
    }

    private static void setOld(WalkAnimationState w, float old) {
        if (POSITION != null) {
            try {
                SPEED_OLD.setFloat(w, old);
            } catch (IllegalAccessException ignored) {
                // (never)
            }
        }
    }

    // ---- drawing it as a ghost: each of its pictures glowing and see-through, in one colour ----

    private static final Map<RenderType, Optional<RenderType>> GHOST_TYPES = new HashMap<>();
    private static final java.util.regex.Pattern TEXTURE = java.util.regex.Pattern.compile("texture\\[Optional\\[([a-z0-9_.-]+:[a-z0-9_./-]+)\\]");

    /**
     * The ghost's way to draw what's drawn one way: the same picture, glowing, see-through (none: drawn not at all). Its
     * picture read from how the way it's drawn describes itself ("texture[Optional[minecraft:textures/entity/...]").
     */
    private static Optional<RenderType> ghostType(RenderType type) {
        return GHOST_TYPES.computeIfAbsent(type, t -> {
            String name = t.toString();
            if (name.contains("text") && !name.contains("texture[") || name.startsWith("RenderType[text") || name.contains("shadow")
                    || name.contains("lines") || name.contains("glint")) {
                return Optional.empty();
            }
            java.util.regex.Matcher m = TEXTURE.matcher(name);
            if (!m.find()) {
                return Optional.empty();
            }
            ResourceLocation tex = ResourceLocation.tryParse(m.group(1));
            return tex == null ? Optional.empty() : Optional.of(RenderType.entityTranslucentEmissive(tex));
        });
    }

    private static MultiBufferSource ghostly(MultiBufferSource.BufferSource out, int rgb, float alpha) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255, a = Math.round(alpha * 255);
        return type -> {
            Optional<RenderType> ghost = ghostType(type);
            return ghost.isPresent() ? new Tinted(out.getBuffer(ghost.get()), r, g, b, a) : NOTHING;
        };
    }

    /** Passes everything on, its colour tinted and faded (its own colour's brightness kept), fully lit. */
    private record Tinted(VertexConsumer to, int r, int g, int b, int a) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            float v = Math.max(red, Math.max(green, blue)) / 255.0F;
            to.setColor(Math.round(r * (0.4F + 0.6F * v)), Math.round(g * (0.4F + 0.6F * v)), Math.round(b * (0.4F + 0.6F * v)), a * alpha / 255);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(LightTexture.FULL_BRIGHT & 0xFFFF, LightTexture.FULL_BRIGHT >> 16 & 0xFFFF);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }

    private static final VertexConsumer NOTHING = new VertexConsumer() {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };
}
