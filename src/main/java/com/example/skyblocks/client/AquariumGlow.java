package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * A tank lighting up the room round it: its rippling light thrown on the floor, walls and ceiling near it. A box round
 * the tank (4 blocks out) is drawn over the world; for each pixel in it, where the world's surface there is (from a copy of
 * the screen's depth), lit by the tank as it faces it, the nearer the more - added as light (each surface brightened in
 * its own colour). Not with a shader pack.
 */
public final class AquariumGlow {
    private static final GlCheck CHECK = new GlCheck();

    static final double REACH = 4.0;
    private static ShaderInstance shader;
    private static TextureTarget depth;
    private static boolean broken;

    private AquariumGlow() {}

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "aquarium_glow"), DefaultVertexFormat.POSITION, s -> shader = s);
        }
    }

    /** One tank's glow: its corner and size (in the world), its light's colour, how strong. */
    record Glow(double x, double y, double z, int sx, int sy, int sz, float r, float g, float b, float strength) {}

    /** Draws the glows (the world's blocks drawn so far, the camera at cam). */
    static void draw(java.util.List<Glow> glows, Vec3 cam, Matrix4f view, Matrix4f projection, float seconds) {
        if (glows.isEmpty() || shader == null || broken || com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse()
                || MirrorRenderer.isRenderingReflection()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        try {
            if (depth == null) {
                depth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                if (main.isStencilEnabled()) depth.enableStencil();
                depth.setFilterMode(GL11.GL_NEAREST);
                CHECK.reset();
            } else if (depth.width != main.width || depth.height != main.height) {
                CHECK.reset();
                depth.resize(main.width, main.height, Minecraft.ON_OSX);
                depth.setFilterMode(GL11.GL_NEAREST);
            }
            if (main.isStencilEnabled() && !depth.isStencilEnabled()) { // (the screen given a stencil since: the same again here)
                depth.enableStencil();
                CHECK.reset();
            }
            boolean checking = CHECK.begin(); // (only the first few times: each check stalls the driver)
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, depth.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
            int error = CHECK.end(checking);
            main.bindWrite(true);
            if (error != GL11.GL_NO_ERROR) {
                broken = true;
                SkyBlocksMod.LOGGER.info("Shadered+: the aquariums' glow on the room is off (depth copy failed: {})", error);
                return;
            }
        } catch (RuntimeException e) {
            broken = true;
            SkyBlocksMod.LOGGER.warn("Shadered+: the aquariums' glow on the room is off", e);
            main.bindWrite(true);
            return;
        }
        Matrix4f invProj = new Matrix4f(projection).invert(), invView = new Matrix4f(view).invert();
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().set(view);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ONE); // (light: each surface brightened in its own colour)
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_FRONT); // (the box's far sides: drawn even with the eye inside it)
        try {
            shader.setSampler("DepthTex", depth.getDepthTextureId());
            shader.safeGetUniform("InvProj").set(invProj);
            shader.safeGetUniform("InvView").set(invView);
            shader.safeGetUniform("ScreenSize").set((float) main.width, (float) main.height);
            shader.safeGetUniform("Time").set(seconds);
            RenderSystem.setShader(() -> shader);
            for (Glow gl : glows) {
                float bx = (float) (gl.x() - cam.x), by = (float) (gl.y() - cam.y), bz = (float) (gl.z() - cam.z);
                shader.safeGetUniform("BoxMin").set(bx, by, bz);
                shader.safeGetUniform("BoxSize").set((float) gl.sx(), (float) gl.sy(), (float) gl.sz());
                shader.safeGetUniform("GlowCol").set(gl.r(), gl.g(), gl.b());
                shader.safeGetUniform("Strength").set(gl.strength());
                float r = (float) REACH;
                MeshData box = box(bx - r, by - r, bz - r, bx + gl.sx() + r, by + gl.sy() + r, bz + gl.sz() + r);
                if (box != null) BufferUploader.drawWithShader(box);
            }
        } finally {
            GL11.glCullFace(GL11.GL_BACK);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static MeshData box(float x0, float y0, float z0, float x1, float y1, float z1) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        // (each side wound to face out)
        b.addVertex(x0, y0, z0); b.addVertex(x1, y0, z0); b.addVertex(x1, y0, z1); b.addVertex(x0, y0, z1); // down
        b.addVertex(x0, y1, z0); b.addVertex(x0, y1, z1); b.addVertex(x1, y1, z1); b.addVertex(x1, y1, z0); // up
        b.addVertex(x0, y0, z0); b.addVertex(x0, y1, z0); b.addVertex(x1, y1, z0); b.addVertex(x1, y0, z0); // north
        b.addVertex(x0, y0, z1); b.addVertex(x1, y0, z1); b.addVertex(x1, y1, z1); b.addVertex(x0, y1, z1); // south
        b.addVertex(x0, y0, z0); b.addVertex(x0, y0, z1); b.addVertex(x0, y1, z1); b.addVertex(x0, y1, z0); // west
        b.addVertex(x1, y0, z0); b.addVertex(x1, y1, z0); b.addVertex(x1, y1, z1); b.addVertex(x1, y0, z1); // east
        return b.build();
    }
}
