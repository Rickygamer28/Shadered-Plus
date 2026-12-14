package com.example.skyblocks.client;

import com.example.skyblocks.ModFluids;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SkyNames;
import com.example.skyblocks.SkyTypes;
import com.example.skyblocks.island.ShaderedSkyItems;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noodlegamer76.shadered.client.renderer.ComplexPassRenderer;
import com.noodlegamer76.shadered.client.renderer.SkyblockRenderer;
import com.noodlegamer76.shadered.client.renderer.complexpasses.SkyboxRenderPass;
import com.noodlegamer76.shadered.client.util.RenderStage;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import com.noodlegamer76.shadered.client.util.skyblock.SkyblockBatchData;
import com.noodlegamer76.shadered.client.util.skyblock.SkyboxTranslation;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import org.joml.Matrix4f;

/**
 * Skies drawn by a shader: Shadered skies like the others (sky block, Illusorite ores, Sky Liquid, Sky Emitter, portals,
 * islands, the item in hand...), except that their screen-sized picture is drawn by a shader instead of six pictures.
 * <ul>
 * <li>chaos: Draconic Evolution's chaos shader (adapted from Draconic Evolution / BrandonsCore by brandon3055, credited
 * in the tooltip and CREDITS.md)</li>
 * <li>synthwave: Shadered+'s own (sunset, striped sun, wireframe mountains, stars, moving neon grid)</li>
 * </ul>
 */
public final class ShaderSky {
    static final ResourceLocation NOISE = new ResourceLocation(SkyBlocksMod.MOD_ID, "textures/effect/chaos_noise.png");
    private static ShaderInstance chaos;
    private static ShaderInstance synthwave;
    private static ShaderInstance aurora;
    private static ShaderInstance underwater;
    /** The Sky Studio's skies (StudioSkies), and the studio screen's preview of one. */
    private static ShaderInstance studio, studioPreview;

    @org.jetbrains.annotations.Nullable
    public static ShaderInstance studioPreview() {
        return studioPreview;
    }
    /** The Valley Mod's skies (SkyNames.TVM), by name. */
    private static final java.util.Map<String, ShaderInstance> TVM = new java.util.HashMap<>();
    static final ResourceLocation END_SKY = ResourceLocation.withDefaultNamespace("textures/environment/end_sky.png");
    static final ResourceLocation END_PORTAL = ResourceLocation.withDefaultNamespace("textures/entity/end_portal.png");

    private ShaderSky() {}

    /** The pass for a sky drawn by a shader, or null if the sky is made of pictures. */
    @org.jetbrains.annotations.Nullable
    public static SkyboxRenderPass passFor(String name, ResourceLocation folder, SkyblockBatchData batch) {
        return switch (name) {
            case SkyNames.CHAOS -> new Pass(folder, batch, () -> chaos, NOISE, null);
            case SkyNames.AURORA -> new Pass(folder, batch, () -> aurora, null, null);
            case SkyNames.UNDERWATER -> new Pass(folder, batch, () -> underwater, null, null);
            case "swirl", "light_cycle", "universe_within", "data_cube", "end_portal", "end_gateway", "classic_end_portal", "ink_swirl", "lava_blobs", "marble" ->
                    new Pass(folder, batch, () -> TVM.get(name), END_SKY, shader -> {
                        // (the camera's turn - the Data Cube sits ahead of you, the Universe's layers drift with it - and
                        // the End Portal's stars)
                        net.minecraft.client.Camera camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
                        shader.safeGetUniform("CamYaw").set((float) Math.toRadians(camera.getYRot()));
                        shader.safeGetUniform("CamPitch").set((float) Math.toRadians(camera.getXRot()));
                        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(1, END_PORTAL);
                        if (name.equals("light_cycle")) {
                            LightCycleMusic.apply(shader);
                        }
                    });
            case "studio_1", "studio_2", "studio_3", "studio_4", "studio_5", "studio_6", "studio_7", "studio_8" -> {
                int slot = Integer.parseInt(name.substring("studio_".length())) - 1;
                yield new Pass(folder, batch, () -> studio, null, shader -> StudioSkiesClient.apply(shader, com.example.skyblocks.StudioSkiesStore.PARAMS[slot]));
            }
            default -> SynthwavePalettes.has(name) // the synthwave skies: one scene, their own colours, reacting to music
                    ? new Pass(folder, batch, () -> synthwave, MusicReactor.HISTORY, shader -> {
                        MusicReactor.apply(shader);
                        SynthwavePalettes.apply(shader, name);
                    })
                    : null;
        };
    }

    @Mod.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) throws java.io.IOException {
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "chaos_sky"), DefaultVertexFormat.POSITION, s -> chaos = s);
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "synthwave_sky"), DefaultVertexFormat.POSITION, s -> synthwave = s);
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "aurora_sky"), DefaultVertexFormat.POSITION, s -> aurora = s);
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "studio_sky"), DefaultVertexFormat.POSITION, s -> studio = s);
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "studio_preview"), DefaultVertexFormat.POSITION_TEX, s -> studioPreview = s);
            com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "underwater_sky"), DefaultVertexFormat.POSITION, s -> underwater = s);
            for (String name : SkyNames.TVM) {
                com.example.skyblocks.client.ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "tvm_" + name + "_sky"),
                        DefaultVertexFormat.POSITION, s -> TVM.put(name, s));
            }
        }
    }

    @Mod.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class Tooltips {
        private Tooltips() {}

        /** The credit, on the chaos sky's items (sky block, liquid bucket). */
        @SubscribeEvent
        public static void onTooltip(ItemTooltipEvent event) {
            // (The Valley Mod's skies: its credit, and the Shadertoy author's where it's theirs)
            String tvm = tvmSky(event.getItemStack());
            if (tvm != null) {
                event.getToolTip().add(Component.translatable("tooltip.skyblocks.tvm_credit").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
                String key = "tooltip.skyblocks.tvm_credit." + tvm;
                if (net.minecraft.client.resources.language.I18n.exists(key)) {
                    event.getToolTip().add(Component.translatable(key).withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
                }
            }
            if (isChaos(event.getItemStack())) {
                event.getToolTip().add(Component.translatable("tooltip.skyblocks.draconic_credit")
                        .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            }
        }

        @org.jetbrains.annotations.Nullable
        private static String tvmSky(ItemStack stack) {
            if (stack.isEmpty()) {
                return null;
            }
            ShaderedSkyItems.Sky sky = ShaderedSkyItems.sky(stack);
            for (String name : SkyNames.TVM) {
                int index = java.util.Arrays.asList(SkyNames.NAMES).indexOf(name);
                SkyblockType type = SkyTypes.type(index);
                if (sky != null ? sky.type() == type : isBucket(stack, type)) {
                    return name;
                }
            }
            return null;
        }

        private static boolean isBucket(ItemStack stack, SkyblockType type) {
            ModFluids.SkyLiquid liquid = ModFluids.of(type);
            return liquid != null && liquid.bucket != null && stack.is(liquid.bucket.get());
        }

        private static boolean isChaos(ItemStack stack) {
            int index = SkyNames.chaosIndex();
            if (index < 0 || stack.isEmpty()) {
                return false;
            }
            SkyblockType chaos = SkyTypes.type(index);
            ShaderedSkyItems.Sky sky = ShaderedSkyItems.sky(stack);
            if (sky != null) {
                return sky.type() == chaos;
            }
            ModFluids.SkyLiquid liquid = ModFluids.of(chaos);
            return liquid != null && liquid.bucket != null && stack.is(liquid.bucket.get());
        }
    }

    /** A shader sky's pass: draws its shader into the sky's screen-sized picture (as SkyboxRenderPass does). */
    public static final class Pass extends SkyboxRenderPass {
        private final SkyblockBatchData batch;
        private final java.util.function.Supplier<ShaderInstance> shaderSource;
        @org.jetbrains.annotations.Nullable
        private final ResourceLocation texture;
        @org.jetbrains.annotations.Nullable
        private final java.util.function.Consumer<ShaderInstance> setup;
        private TextureTarget target;

        Pass(ResourceLocation folder, SkyblockBatchData batch, java.util.function.Supplier<ShaderInstance> shader,
             @org.jetbrains.annotations.Nullable ResourceLocation texture,
             @org.jetbrains.annotations.Nullable java.util.function.Consumer<ShaderInstance> setup) {
            super(folder, batch, new SkyboxTranslation());
            this.batch = batch;
            this.shaderSource = shader;
            this.texture = texture;
            this.setup = setup;
        }

        @Override
        public void render(RenderStage stage, PoseStack poseStack, int renderTick, float partialTick) {
            // (what SkyPassMixin does at the start of Shadered's own sky passes)
            if (stage == RenderStage.AFTER_SKY) {
                SkyUsage.skyStage(renderTick, partialTick);
            }
            ShaderInstance shader = shaderSource.get();
            if (shader == null || !SkyUsage.drawAtSkyStage(batch)) {
                return; // (unused; or only sky blocks use it: drawn just before them, where they are - SkyUsage)
            }
            if ((Object) this instanceof SkyUsage.Pass tracked) { // (added to SkyboxRenderPass by SkyPassMixin)
                tracked.skyblocks$setDrawnFrame(SkyUsage.frame());
            }
            ComplexPassRenderer renderer = ComplexPassRenderer.getInstance();
            if (target == null) {
                target = new TextureTarget(renderer.getPreviousWidth(), renderer.getPreviousHeight(), false, Minecraft.ON_OSX);
            } else if (target.width != renderer.getPreviousWidth() || target.height != renderer.getPreviousHeight()) {
                target.resize(renderer.getPreviousWidth(), renderer.getPreviousHeight(), Minecraft.ON_OSX);
            }
            SkyblockRenderer.DATA_LIST.put(batch, target.getColorTextureId());
            target.bindWrite(true);
            if (setup != null) {
                setup.accept(shader); // (its own uniforms / texture brought up to date)
            }
            target.bindWrite(true);
            // (Shadered passes the frame's length in ticks as partialTick, not the part of the tick gone by, so the
            // time would only move 20 times a second: animations stepping instead of moving smoothly)
            float partial = Minecraft.getInstance().getFrameTime();
            int timing = WorldTiming.start(WorldTiming.SKY_BLOCKS);
            try {
                draw(shader, texture, poseStack.last().pose(), (renderTick % 240000) + partial);
            } finally {
                SkyUsage.endSkyStageDraw(); // (a hotbar-only picture's scissor)
                WorldTiming.stop(timing);
            }
            renderer.getRenderBuffer().bindWrite(true);
        }

        @Override
        public TextureTarget getSkyboxTarget() {
            SkyUsage.markLight(batch); // (whoever asks says what for: the render types - ModRenderTypesMixin)
            return target;
        }

        /** A cube around the camera turned by the view (like Shadered's skyboxes), every pixel coloured by the shader. */
        private static void draw(ShaderInstance shader, @org.jetbrains.annotations.Nullable ResourceLocation texture, Matrix4f view,
                                 float ticks) {
            com.mojang.blaze3d.vertex.PoseStack modelView = RenderSystem.getModelViewStack();
            modelView.pushPose();
            // just the camera's turn, worked out here: what's in the stack and the pose handed in differ by where it's
            // drawn (at the sky stage, or in the middle of the world just before the sky blocks showing it - turned by
            // twice, the sky swung round with the mouse)
            net.minecraft.client.Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
            modelView.setIdentity();
            modelView.mulPose(com.mojang.math.Axis.XP.rotationDegrees(camera.getXRot()));
            modelView.mulPose(com.mojang.math.Axis.YP.rotationDegrees(camera.getYRot() + 180.0F));
            float far = Math.max(16.0F, Minecraft.getInstance().gameRenderer.getRenderDistance());
            modelView.scale(far, far, far);
            RenderSystem.applyModelViewMatrix();
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            try {
                shader.safeGetUniform("Time").set(ticks);
                if (texture != null) {
                    RenderSystem.setShaderTexture(0, texture);
                }
                RenderSystem.setShader(() -> shader);
                BufferBuilder b = Tesselator.getInstance().getBuilder();
                b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
                // the six faces of a cube from -1 to 1, scaled to the render distance like Shadered's skyboxes: the view
                // bobbing's small sideways / up-down shift (in the projection) must be tiny next to it, or the whole
                // picture swims as you walk
                quad(b, -1, -1, -1, 1, -1, -1, 1, 1, -1, -1, 1, -1);
                quad(b, -1, -1, 1, -1, 1, 1, 1, 1, 1, 1, -1, 1);
                quad(b, -1, -1, -1, -1, 1, -1, -1, 1, 1, -1, -1, 1);
                quad(b, 1, -1, -1, 1, -1, 1, 1, 1, 1, 1, 1, -1);
                quad(b, -1, 1, -1, 1, 1, -1, 1, 1, 1, -1, 1, 1);
                quad(b, -1, -1, -1, -1, -1, 1, 1, -1, 1, 1, -1, -1);
                BufferBuilder.RenderedBuffer mesh = b.end();
                if (mesh != null) {
                    BufferUploader.drawWithShader(mesh);
                }
            } finally {
                modelView.popPose();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.enableCull();
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
            }
        }

        private static void quad(BufferBuilder b, float x0, float y0, float z0, float x1, float y1, float z1,
                                 float x2, float y2, float z2, float x3, float y3, float z3) {
            b.vertex(x0, y0, z0).endVertex();
            b.vertex(x1, y1, z1).endVertex();
            b.vertex(x2, y2, z2).endVertex();
            b.vertex(x3, y3, z3).endVertex();
        }
    }

    /** The Light Cycle sky's music (client/MusicReactor): the bands, and its flight - faster down the tunnel with the bass. */
    static final class LightCycleMusic {
        private static double flight;
        private static long last;

        private LightCycleMusic() {}

        static void apply(ShaderInstance shader) {
            MusicReactor.apply(shader); // (Music, Bass, Mid, High)
            long now = System.nanoTime();
            float dt = last == 0 ? 0.0F : Math.min(0.25F, (now - last) / 1.0e9F);
            last = now;
            if (!net.minecraft.client.Minecraft.getInstance().isPaused()) {
                float bass = MusicReactor.bass() * Math.min(1.0F, MusicReactor.music());
                flight = (flight + dt * (1.0F + 2.5F * bass * bass)) % 600.0; // (starting over every ten minutes, as without music)
            }
            shader.safeGetUniform("Flight").set((float) flight);
        }
    }
}
