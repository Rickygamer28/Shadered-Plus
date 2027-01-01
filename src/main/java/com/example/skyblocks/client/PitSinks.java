package com.example.skyblocks.client;

import com.example.skyblocks.BottomlessPitBlock;
import com.example.skyblocks.PitSinkPayload;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

/**
 * Things dropped on a void-bin bottomless pit, sinking away down its shaft (BottomlessPitBlock, PitSinkPayload): each
 * drawn just as the game drew it lying there - turning, bobbing - going down, faster and faster, seen through the pit's
 * top (shaders/core/pit_sink) and darker the deeper it goes, until it's lost in the dark.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class PitSinks {
    static ShaderInstance shader;
    /** How long one's seen going (ticks); how many at most at once. */
    private static final int LIFE = 50, MOST = 48;

    private record Sink(BlockPos pit, double x, double y, double z, ItemStack stack, float age, float bob, int id, float start, int light) {}

    private static final List<Sink> SINKING = new ArrayList<>();
    private static Level of;
    private static ByteBufferBuilder memory;
    private static final RandomSource RANDOM = RandomSource.create();
    /** (The render test: each held a little way down, not lost in the dark between slow frames.) */
    static boolean testHold;

    private PitSinks() {}

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "pit_sink"), DefaultVertexFormat.NEW_ENTITY, s -> shader = s);
        }
    }

    abstract static class Types extends RenderType {
        private static final Map<RenderType, Optional<RenderType>> SINK = new HashMap<>();
        private static final java.util.regex.Pattern TEXTURE = java.util.regex.Pattern.compile("texture\\[Optional\\[([a-z0-9_.-]+:[a-z0-9_./-]+)\\]");

        /** The way to draw, sinking, what's drawn one way: the same picture (none: drawn not at all - a glint, say). */
        static Optional<RenderType> sink(RenderType type) {
            return SINK.computeIfAbsent(type, t -> {
                String name = t.toString();
                if (name.contains("glint") || name.contains("lines") || name.contains("shadow")) {
                    return Optional.empty();
                }
                java.util.regex.Matcher m = TEXTURE.matcher(name);
                ResourceLocation tex = m.find() ? ResourceLocation.tryParse(m.group(1)) : null;
                if (tex == null) {
                    return Optional.empty();
                }
                return Optional.of(create("skyblocks_pit_sink", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, true, true,
                        CompositeState.builder()
                                .setShaderState(new ShaderStateShard(() -> shader))
                                .setTextureState(new TextureStateShard(tex, false, false))
                                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                                .setLightmapState(LIGHTMAP)
                                .setOverlayState(OVERLAY)
                                .createCompositeState(true)));
            });
        }

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    /** One's gone (PitSinkPayload): seen sinking from where it lay - turning and bobbing on from just where it was. */
    public static void add(PitSinkPayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || p.stack().isEmpty()) {
            return;
        }
        if (of != level) {
            SINKING.clear();
            of = level;
        }
        float age = p.age(), bob = p.bob();
        double x = p.x(), y = p.y(), z = p.z();
        if (level.getEntity(p.id()) instanceof ItemEntity mine) { // (as this game had it: no jump from how it was drawn)
            age = mine.getAge();
            bob = mine.bobOffs;
            x = mine.getX();
            y = mine.getY();
            z = mine.getZ();
        }
        if (SINKING.size() >= MOST) {
            SINKING.remove(0);
        }
        int light = LevelRenderer.getLightColor(level, BlockPos.containing(x, y + 0.1, z));
        SINKING.add(new Sink(p.pit(), x, y, z, p.stack(), age, bob, p.id(), level.getGameTime(), light));
        // a few seconds on, faint, from far below: it's landed - somewhere down there
        if (THUDS.size() < 16) THUDS.add(new long[] {p.pit().asLong(), level.getGameTime() + 56 + RANDOM.nextInt(24)});
    }

    /** Thuds still to come back up (the pit, when). */
    private static final List<long[]> THUDS = new ArrayList<>();

    @SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (THUDS.isEmpty()) return;
        if (level == null || level != of) {
            THUDS.clear();
            return;
        }
        long now = level.getGameTime();
        THUDS.removeIf(t -> {
            if (now < t[1] && t[1] - now < 400) return false;
            BlockPos pit = BlockPos.of(t[0]);
            if (now >= t[1] && level.getBlockState(pit).getBlock() instanceof BottomlessPitBlock) {
                level.playLocalSound(pit.getX() + 0.5, pit.getY() - 2.0, pit.getZ() + 0.5, net.minecraft.sounds.SoundEvents.BASALT_FALL,
                        net.minecraft.sounds.SoundSource.BLOCKS, 0.35F, 0.5F + RANDOM.nextFloat() * 0.1F, false);
            }
            return true;
        });
    }

    /** How brightly a thing glows (0 - 1; a torch, a lantern, glowstone...): a block's own light, or none. */
    private static float glow(ItemStack stack) {
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem bi) return bi.getBlock().defaultBlockState().getLightEmission() / 15.0F;
        return 0.0F;
    }

    /**
     * The (at most two) glowing things falling down pits now - for the shafts' walls to be lit by them as they pass
     * (BottomlessPitRenderer): where each is, from the camera, and how bright (x, y, z, brightness - 0 when none).
     */
    static void lights(float now, Vec3 cam, float[] out) {
        java.util.Arrays.fill(out, 0.0F);
        int k = 0;
        for (Sink s : SINKING) {
            float g = glow(s.stack());
            if (g <= 0.0F) continue;
            float t = Math.max(0.0F, now - s.start());
            if (testHold) t = Math.min(t, 12.0F);
            float drop = 0.004F * t * t + 0.012F * t;
            out[k * 4] = (float) (s.x() - cam.x);
            out[k * 4 + 1] = (float) (s.y() + 0.2 - drop - cam.y);
            out[k * 4 + 2] = (float) (s.z() - cam.z);
            out[k * 4 + 3] = g;
            if (++k == 2) break;
        }
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || SINKING.isEmpty() || shader == null
                || MirrorRenderer.isRenderingReflection()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || level != of) {
            SINKING.clear();
            return;
        }
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float now = level.getGameTime() + pt;
        SINKING.removeIf(s -> !testHold && now - s.start() > LIFE || now < s.start() - 1 || !(level.getBlockState(s.pit()).getBlock() instanceof BottomlessPitBlock));
        if (SINKING.isEmpty()) {
            return;
        }
        if (com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse()) {
            // (with a shader pack: where the pits' tops are drawn - over the pack's image - or they'd cover it)
            if (com.example.skyblocks.client.iris.IrisCompat.renderingShadowPass()) {
                return;
            }
            org.joml.Matrix4f view = new org.joml.Matrix4f(event.getModelViewMatrix()), projection = new org.joml.Matrix4f(event.getProjectionMatrix());
            com.example.skyblocks.client.iris.IrisIslandTarget.drawInCatTarget(() -> {
                org.joml.Matrix4f savedProjection = new org.joml.Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix());
                com.mojang.blaze3d.vertex.VertexSorting savedSorting = com.mojang.blaze3d.systems.RenderSystem.getVertexSorting();
                org.joml.Matrix4fStack stack = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
                stack.pushMatrix();
                try {
                    com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
                    stack.set(view);
                    com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
                    com.example.skyblocks.client.iris.IrisIslandTarget.rebindCatTarget();
                    draw(mc, level, event, now);
                } finally {
                    stack.popMatrix();
                    com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
                    com.mojang.blaze3d.systems.RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
                }
            });
            return;
        }
        draw(mc, level, event, now);
    }

    private static void draw(Minecraft mc, ClientLevel level, RenderLevelStageEvent event, float now) {
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        if (memory == null) {
            memory = new ByteBufferBuilder(1 << 18);
        }
        MultiBufferSource.BufferSource out = MultiBufferSource.immediate(memory);
        MultiBufferSource sinking = type -> {
            Optional<RenderType> t = Types.sink(type);
            return t.isPresent() ? out.getBuffer(t.get()) : NOTHING;
        };
        var items = mc.getItemRenderer();
        for (Sink s : SINKING) {
            float t = Math.max(0.0F, now - s.start());
            if (testHold) {
                t = Math.min(t, 12.0F); // (the render test: caught a little way down, however slow the frames)
            }
            float drop = 0.004F * t * t + 0.012F * t;
            BottomlessPitRenderer.Hole hole = BottomlessPitRenderer.hole(level, s.pit());
            shader.safeGetUniform("TopY").set((float) (s.pit().getY() + 1 - cam.y));
            shader.safeGetUniform("Rect").set((float) (hole.x0() - cam.x), (float) (hole.z0() - cam.z), (float) (hole.x1() - cam.x), (float) (hole.z1() - cam.z));
            // (as ItemEntityRenderer draws one lying there: bobbing, turning)
            float age = s.age() + t;
            BakedModel model = items.getModel(s.stack(), level, null, s.id());
            boolean bob = IClientItemExtensions.of(s.stack()).shouldBobAsEntity(s.stack());
            float up = bob ? Mth.sin(age / 10.0F + s.bob()) * 0.1F + 0.1F : 0.0F;
            float scale = model.getTransforms().getTransform(ItemDisplayContext.GROUND).scale.y();
            pose.pushPose();
            pose.translate(s.x() - cam.x, s.y() - drop - cam.y, s.z() - cam.z);
            pose.translate(0.0F, up + 0.25F * scale, 0.0F);
            pose.mulPose(Axis.YP.rotation(age / 20.0F + s.bob()));
            RANDOM.setSeed(ItemEntityRenderer.getSeedForItemStack(s.stack()));
            try {
                ItemEntityRenderer.renderMultipleFromCount(items, pose, sinking, s.light(), s.stack(), model, model.isGui3d(), RANDOM);
            } catch (RuntimeException ignored) {
                // (something it couldn't draw so: not drawn)
            }
            pose.popPose();
            out.endBatch(); // (each with its own pit's top)
        }
    }

    private static final com.mojang.blaze3d.vertex.VertexConsumer NOTHING = new com.mojang.blaze3d.vertex.VertexConsumer() {
        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public com.mojang.blaze3d.vertex.VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    };
}
