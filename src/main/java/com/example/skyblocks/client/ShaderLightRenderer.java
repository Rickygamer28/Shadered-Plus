package com.example.skyblocks.client;

import com.example.skyblocks.ShaderLightBlock;
import com.example.skyblocks.ShaderLightBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The shader lights (ShaderLightBlock, from The Valley Mod by D0nkey100): each one met among the block entities this
 * frame is kept (where it is from the camera, its reach and colour); once the world's drawn (LatePass, first), the
 * nearest eight colour the picture - a copy of it and its depth, and one sheet over the screen with shaders/core/shader_light.
 * With a shader pack on (no late pass) they only give their ordinary light.
 */
public class ShaderLightRenderer implements BlockEntityRenderer<ShaderLightBlockEntity> {
    private static final GlCheck CHECK = new GlCheck();
    private static int lastDraw = -1;

    static ShaderInstance shader;
    private static TextureTarget copy;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "shader_light"), DefaultVertexFormat.POSITION,
                    s -> shader = s);
        }
    }

    /** A light this frame: from the camera (the world's way round), its reach, its colour. */
    private record Light(float x, float y, float z, float reach, int colour, float hole) {
        float far() {
            return x * x + y * y + z * z;
        }
    }

    private static final List<Light> LIGHTS = new ArrayList<>();
    /**
     * The shader lights loaded here. Their light is gathered from this list each frame - not from their block entity
     * renderers, which the game only calls once the chunk round a new one has been rebuilt (a moment after it's placed;
     * and one broken shone on till then) and not at all for a chunk it thinks is out of sight (a lamp just off the screen
     * whose light reaches onto it).
     */
    private static final java.util.Set<ShaderLightBlockEntity> LOADED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    public static void loaded(ShaderLightBlockEntity be) {
        LOADED.add(be);
    }
    private static boolean queued;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
    public static final class Frames {
        private Frames() {}

        @SubscribeEvent
        public static void onStage(RenderLevelStageEvent event) {
            if (MirrorRenderer.isRenderingReflection()) return;
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
                LIGHTS.clear();
                queued = false;
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && !LOADED.isEmpty()) {
                Minecraft mc = Minecraft.getInstance();
                net.minecraft.world.phys.Vec3 cam = event.getCamera().getPosition();
                PoseStack pose = event.getPoseStack();
                for (java.util.Iterator<ShaderLightBlockEntity> it = LOADED.iterator(); it.hasNext(); ) {
                    ShaderLightBlockEntity be = it.next();
                    if (be.isRemoved() || be.getLevel() != mc.level) {
                        it.remove();
                        continue;
                    }
                    net.minecraft.core.BlockPos p = be.getBlockPos();
                    if (p.distToCenterSqr(cam) > 80 * 80) continue;
                    int reach = be.getBlockState().hasProperty(ShaderLightBlock.LEVEL) ? be.getBlockState().getValue(ShaderLightBlock.LEVEL) : 12;
                    AABB lit = new AABB(p).inflate(reach);
                    if (reach <= 0 || !event.getFrustum().isVisible(lit) || !EntitySightCulling.inView(lit)) continue; // (all it lights hidden: no light pass for it)
                    pose.pushPose();
                    pose.translate(p.getX() - cam.x, p.getY() - cam.y, p.getZ() - cam.z);
                    add(pose, 0.5F, 0.5F, 0.5F, reach * reachNow(be), colourNow(be));
                    pose.popPose();
                }
            }
        }
    }

    /** A shader light's colour now, by its mode (ShaderLightBlockEntity): dimmed as it flickers, pulses or beats, or cycling round. */
    private static int colourNow(ShaderLightBlockEntity be) {
        int c = be.colour();
        float t = (float) LavaLampRenderer.seconds() + (be.getBlockPos().hashCode() & 255) * 0.37F;
        float k = switch (be.mode()) {
            case 1 -> { // a candle: wavering, now and then dipping
                float w = 0.82F + 0.1F * net.minecraft.util.Mth.sin(t * 7.3F) + 0.06F * net.minecraft.util.Mth.sin(t * 13.1F + 1.7F);
                yield w - (net.minecraft.util.Mth.sin(t * 2.1F) > 0.93F ? 0.25F : 0.0F);
            }
            case 2 -> 0.55F + 0.45F * net.minecraft.util.Mth.sin(t * 1.3F);
            case 4 -> {
                float b = com.example.skyblocks.client.tv.TvPlayers.beatNear(be.getBlockPos().getCenter(), 24);
                yield b < 0 ? 0.5F : 0.4F + 0.6F * b;
            }
            default -> 1.0F;
        };
        if (be.mode() == 3) { // colours cycling: round the wheel, as bright as its own colour
            int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
            float v = Math.max(r, Math.max(g, b)) / 255.0F;
            return net.minecraft.util.Mth.hsvToRgb((t * 0.05F) % 1.0F, 0.75F, Math.max(0.6F, v)) & 0xFFFFFF;
        }
        if (k >= 0.999F) return c;
        k = Math.max(0.0F, Math.min(1.0F, k));
        return ((int) (((c >> 16) & 255) * k) << 16) | ((int) (((c >> 8) & 255) * k) << 8) | (int) ((c & 255) * k);
    }

    /** Its reach now: a candle's light wavering in and out a little with its flame. */
    private static float reachNow(ShaderLightBlockEntity be) {
        if (be.mode() != 1) return 1.0F;
        float t = (float) LavaLampRenderer.seconds() + (be.getBlockPos().hashCode() & 255) * 0.37F;
        return 0.93F + 0.07F * net.minecraft.util.Mth.sin(t * 5.7F);
    }

    public ShaderLightRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ShaderLightBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        // (its light: gathered from the loaded ones each frame - see LOADED; here only made sure it's on that list)
        LOADED.add(be);
    }

    /**
     * A coloured light this frame (the shader lights; the moon and sun in their jars): at this spot of a block entity
     * renderer's pose, reaching this far (blocks), this colour (RGB).
     */
    private static final Vector3f AT = new Vector3f();

    public static void add(PoseStack pose, float x, float y, float z, float reach, int colour) {
        add(pose, x, y, z, reach, colour, 0.0F);
    }

    /**
     * The same, keeping its colour off what's within this far of it across (a lit column - a lava pillar - glowing on
     * the room round it, not tinting itself).
     */
    public static void add(PoseStack pose, float x, float y, float z, float reach, int colour, float hole) {
        if (shader == null || MirrorRenderer.isRenderingReflection() || com.example.skyblocks.client.iris.IrisCompat.renderingShadowPass()
                || com.example.skyblocks.client.island.IslandRendering.inIsland) {
            return;
        }
        Vector3f at = pose.last().pose().transformPosition(x, y, z, AT); // (kept: read straight away)
        if (LIGHTS.size() < 256) {
            LIGHTS.add(new Light(at.x, at.y, at.z, reach, colour, hole));
        }
        if (!queued) {
            queued = LatePass.first(ShaderLightRenderer::drawAll);
        }
    }

    // (worked in again each frame, not made new)
    private static final Matrix4f[] PLACES = {new Matrix4f(), new Matrix4f()}, COLOURS = {new Matrix4f(), new Matrix4f()};
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector4f COLUMN = new Vector4f();
    private static final int[] VIEWPORT = new int[4];

    private static void drawAll(MultiBufferSource.BufferSource source) {
        queued = false;
        if (LIGHTS.isEmpty() || shader == null) {
            LIGHTS.clear();
            return;
        }
        LIGHTS.sort(Comparator.comparingDouble(Light::far));
        int count = Math.min(LIGHTS.size(), 8);
        Matrix4f[] places = PLACES, colours = COLOURS;
        for (Matrix4f mat : places) mat.zero();
        for (Matrix4f mat : colours) mat.zero();
        for (int i = 0; i < count; i++) {
            Light l = LIGHTS.get(i);
            places[i / 4].setColumn(i % 4, COLUMN.set(l.x(), l.y(), l.z(), l.reach()));
            colours[i / 4].setColumn(i % 4, COLUMN.set(((l.colour() >> 16) & 255) / 255.0F, ((l.colour() >> 8) & 255) / 255.0F,
                    (l.colour() & 255) / 255.0F, l.hole()));
        }
        LIGHTS.clear();
        source.endBatch();
        if (!copyScreen()) {
            return;
        }
        Matrix4f inverse = INVERSE.set(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).invert();
        shader.safeGetUniform("InvViewProj").set(inverse);
        shader.safeGetUniform("LightsA").set(places[0]);
        shader.safeGetUniform("LightsB").set(places[1]);
        shader.safeGetUniform("ColoursA").set(colours[0]);
        shader.safeGetUniform("ColoursB").set(colours[1]);
        shader.safeGetUniform("LightCount").set((float) count);
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        RenderSystem.setShaderTexture(1, copy.getDepthTextureId());
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    /** Copies the picture drawn so far and its depth (false if it can't be). */
    private static boolean copyScreen() {
        int[] vp = VIEWPORT;
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
        int w = Math.max(vp[2], 1), h = Math.max(vp[3], 1);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null) {
            copy = new TextureTarget(w, h, true, Minecraft.ON_OSX);
        } else if (copy.width != w || copy.height != h) {
            copy.resize(w, h, Minecraft.ON_OSX);
            CHECK.reset();
        }
        if (main.isStencilEnabled() && !copy.isStencilEnabled()) {
            copy.enableStencil();
            CHECK.reset(); // (the same depth format as the picture's, or its depth can't be copied)
        }
        if (draw != lastDraw) { // (another picture drawn into - a mirror's: checked again)
            lastDraw = draw;
            CHECK.reset();
        }
        boolean checking = CHECK.begin(); // (only the first few times: each check stalls the driver)
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, draw);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GL30.glBlitFramebuffer(vp[0], vp[1], vp[0] + w, vp[1] + h, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        boolean ok = CHECK.end(checking) == GL11.GL_NO_ERROR;
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        return ok;
    }

    @Override
    public boolean shouldRenderOffScreen(ShaderLightBlockEntity be) {
        return true; // (its light reaches past the block)
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    @Override
    public AABB getRenderBoundingBox(ShaderLightBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(15.0);
    }
}
