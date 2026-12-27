package com.example.skyblocks.client;

import com.example.skyblocks.ShaderPaintStyles;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.SkyLanternBlockEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import com.noodlegamer76.shadered.client.util.skyblock.SkyblockPass;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The sky lantern's sky - its picture inside the glass, as the infusion altar's paint shows a sky (shaders/core/sky_paint)
 * - and its light on the room round it: every face it can see, tinted the sky's colour, fading with distance. The colour
 * is the sky's picture shrunk to a few pixels and averaged, every few ticks, and blended over a couple of seconds: the
 * picture is the sky as seen the way you're looking, so it changes as you turn - blended, the light holds steady (and
 * settles on the sky's colour all round).
 */
public class SkyLanternRenderer implements BlockEntityRenderer<SkyLanternBlockEntity> {
    abstract static class Types extends RenderType {
        /**
         * A sky's light on the blocks round the lantern: their colours tinted towards it (multiplied: a lit white wall
         * turns the sky's colour, which light added on top of it couldn't do).
         */
        static final TransparencyStateShard TINT = new TransparencyStateShard("skyblocks_tint", () -> {
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.DST_COLOR,
                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
        }, () -> {
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        });

        static final RenderType GLOW = create("skyblocks_sky_lantern_glow", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 8192, false, true,
                    CompositeState.builder()
                            .setShaderState(POSITION_COLOR_SHADER)
                            .setTransparencyState(TINT)
                            .setCullState(NO_CULL)
                            .setWriteMaskState(COLOR_WRITE)
                            .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                            .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    /** Each sky's colour, as a light (blended over time: see the top), and when it's next looked at. */
    private static final class SkyColour {
        float r = 1, g = 1, b = 1;
        /** The last colour read: the light eases towards it. */
        float tr = 1, tg = 1, tb = 1;
        boolean known;
        long next, eased;
    }

    private static final Map<Integer, SkyColour> COLOURS = new HashMap<>();
    private static int readFbo = -1, smallFbo = -1, smallTex = -1;
    private static boolean sampleFailed;
    /** How far its light reaches (blocks), and how strong it is right by it. */
    private static final int REACH = 7;
    private static final float STRENGTH = 0.8F;

    private static final class Lit {
        long at = -1000;
        boolean hanging;
        /** What the blocks round it were when its light was last worked out (only worked out again if they've changed). */
        long blocks = Long.MIN_VALUE;
        /** Each lit face: four corners (x y z, from the lantern's block) and how strong the light is at each. */
        final List<float[]> faces = new ArrayList<>();
    }

    private static final Map<SkyLanternBlockEntity, Lit> LIT = new WeakHashMap<>();

    public SkyLanternRenderer(BlockEntityRendererProvider.Context context) {}

    /** The lantern's style (ShaderPaintStyles): its sky and pass, by index; 0 if they aren't skies here. */
    static int style(SkyLanternBlockEntity be) {
        try {
            int sky = SkyblockType.valueOf(be.sky()).ordinal();
            int pass = SkyblockPass.valueOf(be.pass()).ordinal();
            return ShaderPaintStyles.of(sky, pass);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    @Override
    public void render(SkyLanternBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls - all of it, light and all: nothing to see)
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        if (level == null || !state.hasProperty(LanternBlock.HANGING)) {
            return;
        }
        boolean hanging = state.getValue(LanternBlock.HANGING);
        int style = style(be);
        RenderType sky = ShaderPaintRender.type(style);
        if (sky == null) {
            return;
        }
        MultiBufferSource.BufferSource source = DrawNow.now(buffers);
        // the paper lantern: the sky glowing through its paper, its little burner lit under it
        long nowTick = level.getGameTime();
        float flame = 0.9F + 0.1F * Mth.sin((nowTick + partialTick) * 0.37F + be.getBlockPos().hashCode());
        drawLantern(poseStack, source, style, hanging ? BODY_HANGING : BODY_STANDING, 1.0F, flame);
        // its light on the room
        Lit lit = LIT.computeIfAbsent(be, k -> new Lit());
        long now = level.getGameTime();
        if (now - lit.at > 40 || now < lit.at - 40 || lit.hanging != hanging) {
            // (the blocks round it looked over - cheap - and its light, which traces a line to every face, worked
            // out again only if any changed)
            long blocks = blocksAround(level, be.getBlockPos());
            if (blocks != lit.blocks || lit.hanging != hanging) {
                light(level, be.getBlockPos(), hanging, lit);
                lit.blocks = blocks;
            }
            lit.at = now + Math.floorMod(be.getBlockPos().hashCode(), 20); // (lanterns take turns)
            lit.hanging = hanging;
        }
        if (lit.faces.isEmpty()) {
            return;
        }
        SkyColour col = colour(ShaderPaintStyles.sky(style), now);
        if (!col.known) {
            return;
        }
        VertexConsumer g = source.getBuffer(Types.GLOW);
        PoseStack.Pose p = poseStack.last();
        float flicker = 0.96F + 0.04F * Mth.sin((now + partialTick) * 0.11F + be.getBlockPos().hashCode());
        for (float[] f : lit.faces) {
            for (int c = 0; c < 4; c++) {
                // (white - no change - far off; the sky's colour close by: multiplied onto what's there)
                float w = Mth.clamp(f[12 + c] * flicker, 0.0F, 1.0F);
                g.addVertex(p, f[c * 3], f[c * 3 + 1], f[c * 3 + 2]).setColor(1.0F + (col.r - 1.0F) * w, 1.0F + (col.g - 1.0F) * w, 1.0F + (col.b - 1.0F) * w, 1.0F);
            }
        }
        source.endBatch(Types.GLOW);
    }

    /**
     * A sky's colour as a light: read about once a second (the whole picture brought up to date for it, then read back
     * without waiting), the light easing towards it smoothly every frame - steadier than steps, and the whole picture
     * drawn once a second for it, not every frame.
     */
    private static SkyColour colour(int sky, long now) {
        SkyColour c = COLOURS.computeIfAbsent(sky, k -> new SkyColour());
        boolean start = now >= c.next || now < c.next - 100;
        if (start) {
            c.next = now + 20;
        }
        float[] seen = sample(sky, start);
        if (seen != null) {
            // (a light's colour: the hue, its brightest part full; a grey sky barely tints, a colourful one strongly)
            float peak = Math.max(seen[0], Math.max(seen[1], seen[2]));
            float r = 1, g = 1, b = 1;
            if (peak > 0.02F) {
                r = seen[0] / peak;
                g = seen[1] / peak;
                b = seen[2] / peak;
                float grey = (r + g + b) / 3.0F;
                r = Mth.clamp(grey + (r - grey) * 1.35F, 0.0F, 1.0F);
                g = Mth.clamp(grey + (g - grey) * 1.35F, 0.0F, 1.0F);
                b = Mth.clamp(grey + (b - grey) * 1.35F, 0.0F, 1.0F);
            }
            c.tr = r;
            c.tg = g;
            c.tb = b;
            if (!c.known) {
                c.r = r;
                c.g = g;
                c.b = b;
                c.known = true;
            }
        }
        // (eased: about two seconds to settle, as the old blend every quarter second)
        long t = System.nanoTime();
        float dt = c.eased == 0L ? 0.0F : Math.min(1.0F, (t - c.eased) / 1.0e9F);
        c.eased = t;
        float k = 1.0F - (float) Math.exp(-dt / 2.0F);
        c.r += (c.tr - c.r) * k;
        c.g += (c.tg - c.g) * k;
        c.b += (c.tb - c.b) * k;
        return c;
    }

    /** A read of a sky's shrunk picture on its way back from the graphics card (into a buffer, without waiting for it). */
    private static final class Reading {
        int pbo = -1;
        long fence;
    }

    private static final java.util.Map<Integer, Reading> READINGS = new java.util.HashMap<>();

    /**
     * A sky's picture, shrunk to 16 x 16 (the graphics card blits it down) and read back: its average colour (r g b, 0 .. 1),
     * or null if it couldn't be, or isn't back yet. The read is handed to the card and collected on a later call, once
     * it's done - never waited for (reading straight back stalled the frame till the card caught up).
     */
    private static float[] sample(int sky, boolean begin) {
        if (sampleFailed) {
            return null;
        }
        Reading r = READINGS.computeIfAbsent(sky, k -> new Reading());
        float[] got = null;
        try {
            if (r.fence != 0L) {
                int status = org.lwjgl.opengl.GL32.glClientWaitSync(r.fence, 0, 0L);
                if (status != org.lwjgl.opengl.GL32.GL_ALREADY_SIGNALED && status != org.lwjgl.opengl.GL32.GL_CONDITION_SATISFIED) {
                    return null; // (not back yet)
                }
                org.lwjgl.opengl.GL32.glDeleteSync(r.fence);
                r.fence = 0L;
                got = collect(r);
            }
            if (begin) {
                start(sky, r);
            }
        } catch (RuntimeException | LinkageError e) {
            sampleFailed = true;
            SkyBlocksMod.LOGGER.warn("Shadered+ sky lantern: couldn't read its sky's colour; its light stays white", e);
            return null;
        }
        return got;
    }

    /** The finished read's average colour. */
    private static float[] collect(Reading r) {
        int prevPack = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, r.pbo);
        try {
            java.nio.ByteBuffer buf = org.lwjgl.opengl.GL30.glMapBufferRange(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 0, 16 * 16 * 4,
                    org.lwjgl.opengl.GL30.GL_MAP_READ_BIT);
            if (buf == null) {
                return null;
            }
            float cr = 0, cg = 0, cb = 0;
            for (int i = 0; i < 256; i++) {
                cr += (buf.get(i * 4) & 255);
                cg += (buf.get(i * 4 + 1) & 255);
                cb += (buf.get(i * 4 + 2) & 255);
            }
            org.lwjgl.opengl.GL15.glUnmapBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER);
            return new float[] {cr / 256 / 255, cg / 256 / 255, cb / 256 / 255};
        } finally {
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, prevPack);
        }
    }

    /** Shrinks the sky's picture and starts reading it back into the reading's buffer. */
    private static void start(int sky, Reading r) {
        // (the average's over all of the picture: brought up to date all over for it - only now and then, for the read)
        SkyUsage.ensureAllNow(com.noodlegamer76.shadered.client.renderer.SkyblockRenderer.getData(ShaderPaintRender.skies()[sky]));
        int id = net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(ShaderPaintRender.picture(sky)).getId();
        if (id <= 0) {
            return;
        }
        int prevRead = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDraw = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevPack = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        boolean scissor = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        try {
            com.mojang.blaze3d.platform.GlStateManager._bindTexture(id);
            int w = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_WIDTH);
            int h = org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_TEXTURE_HEIGHT);
            if (w <= 0 || h <= 0) {
                return;
            }
            if (readFbo < 0) {
                readFbo = org.lwjgl.opengl.GL30.glGenFramebuffers();
                smallFbo = org.lwjgl.opengl.GL30.glGenFramebuffers();
                smallTex = com.mojang.blaze3d.platform.GlStateManager._genTexture();
                com.mojang.blaze3d.platform.GlStateManager._bindTexture(smallTex);
                org.lwjgl.opengl.GL11.glTexImage2D(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL11.GL_RGBA8, 16, 16, 0, org.lwjgl.opengl.GL11.GL_RGBA,
                        org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
                org.lwjgl.opengl.GL11.glTexParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER, org.lwjgl.opengl.GL11.GL_NEAREST);
                org.lwjgl.opengl.GL11.glTexParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D, org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER, org.lwjgl.opengl.GL11.GL_NEAREST);
                org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, smallFbo);
                org.lwjgl.opengl.GL30.glFramebufferTexture2D(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0,
                        org.lwjgl.opengl.GL11.GL_TEXTURE_2D, smallTex, 0);
            }
            if (r.pbo < 0) {
                r.pbo = org.lwjgl.opengl.GL15.glGenBuffers();
                org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, r.pbo);
                org.lwjgl.opengl.GL15.glBufferData(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 16 * 16 * 4, org.lwjgl.opengl.GL15.GL_STREAM_READ);
            }
            if (scissor) {
                org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            }
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, readFbo);
            org.lwjgl.opengl.GL30.glFramebufferTexture2D(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, org.lwjgl.opengl.GL30.GL_COLOR_ATTACHMENT0,
                    org.lwjgl.opengl.GL11.GL_TEXTURE_2D, id, 0);
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, smallFbo);
            org.lwjgl.opengl.GL30.glBlitFramebuffer(0, 0, w, h, 0, 0, 16, 16, org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT, org.lwjgl.opengl.GL11.GL_LINEAR);
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, smallFbo);
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, r.pbo);
            org.lwjgl.opengl.GL11.glReadPixels(0, 0, 16, 16, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, 0L);
            r.fence = org.lwjgl.opengl.GL32.glFenceSync(org.lwjgl.opengl.GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        } finally {
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, prevPack);
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, prevRead);
            org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
            if (scissor) {
                org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
            }
        }
    }

    /** A box of sky (all six sides, each the whole picture), seen from inside or out. */
    /** Where its paper starts (just over its bamboo ring), standing or hanging. */
    static final float BODY_STANDING = 1.75F / 16.0F, BODY_HANGING = 3.75F / 16.0F;
    /** Its paper: this wide at the bottom and at the top (half widths), this tall, and its rounded top's step. */
    private static final float LOW = 2.95F / 16.0F, HIGH = 4.25F / 16.0F, TALL = 10.25F / 16.0F, CAP = 3.5F / 16.0F, CAP_H = 0.6F / 16.0F;
    private static final net.minecraft.resources.ResourceLocation PAPER = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/block/sky_lantern_paper.png"),
            BURNER = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/block/sky_lantern_burner.png"),
            BAMBOO = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/block/sky_lantern_bamboo.png");

    /**
     * A sky lantern's paper body (placed, or drifting away: SkyLanternEntity): tapering out from its bamboo ring to its
     * rounded top, the sky filling it and showing through the thin paper, its seams and ribs darker; the ember of its
     * burner glowing under it. In block units, the lantern's corner at the pose; its paper from {@code y0} up.
     */
    public static void drawLantern(PoseStack pose, MultiBufferSource.BufferSource source, int style, float y0, float paperAlpha, float flame) {
        drawLantern(pose, source, style, y0, paperAlpha, flame, false);
    }

    /** (ring: its bamboo ring and wires too - flying, with no block model under it.) */
    public static void drawLantern(PoseStack pose, MultiBufferSource.BufferSource source, int style, float y0, float paperAlpha, float flame, boolean ring) {
        RenderType sky = ShaderPaintRender.type(style);
        Matrix4f m = pose.last().pose();
        float y1 = y0 + TALL, c = 0.5F;
        if (sky != null) {
            VertexConsumer vc = source.getBuffer(sky);
            taper(vc, m, c, y0, y1, LOW - 0.002F, HIGH - 0.002F, style);
            taper(vc, m, c, y1, y1 + CAP_H, HIGH - 0.002F, CAP - 0.002F, style);
            float yt = y1 + CAP_H - 0.001F, a = c - CAP + 0.002F, b = c + CAP - 0.002F;
            ShaderPaintRender.vertex(vc, m, a, yt, b, 0, 0, style, 16);
            ShaderPaintRender.vertex(vc, m, b, yt, b, 1, 0, style, 16);
            ShaderPaintRender.vertex(vc, m, b, yt, a, 1, 1, style, 16);
            ShaderPaintRender.vertex(vc, m, a, yt, a, 0, 1, style, 16);
            source.endBatch(sky);
        }
        PoseStack.Pose p = pose.last();
        int full = net.minecraft.client.renderer.LightTexture.FULL_BRIGHT;
        VertexConsumer paper = source.getBuffer(RenderType.entityTranslucent(PAPER));
        int al = Math.round(255 * paperAlpha);
        paperSides(paper, p, c, y0, y1, LOW, HIGH, al, full, 0.0F, 1.0F);
        paperSides(paper, p, c, y1, y1 + CAP_H, HIGH, CAP, al, full, 0.0F, 0.1F);
        float yt = y1 + CAP_H, a = c - CAP, b = c + CAP;
        quad(paper, p, a, yt, b, b, yt, b, b, yt, a, a, yt, a, 0, 1, 0, al, full);
        source.endBatch(RenderType.entityTranslucent(PAPER));
        if (ring) {
            VertexConsumer bamboo = source.getBuffer(RenderType.entityTranslucent(BAMBOO));
            int ba = Math.round(255 * paperAlpha), lt = full;
            float r0 = 5.0F / 16, r1 = 11.0F / 16, w = 0.75F / 16, ry0 = y0 - 0.75F / 16;
            cube(bamboo, p, r0, ry0, r0, r1, y0, r0 + w, ba, lt);
            cube(bamboo, p, r0, ry0, r1 - w, r1, y0, r1, ba, lt);
            cube(bamboo, p, r0, ry0, r0 + w, r0 + w, y0, r1 - w, ba, lt);
            cube(bamboo, p, r1 - w, ry0, r0 + w, r1, y0, r1 - w, ba, lt);
            cube(bamboo, p, r0 + w, ry0 + 0.25F / 16, c - 0.15F / 16, r1 - w, ry0 + 0.55F / 16, c + 0.15F / 16, ba, lt);
            cube(bamboo, p, c - 0.15F / 16, ry0 + 0.25F / 16, r0 + w, c + 0.15F / 16, ry0 + 0.55F / 16, r1 - w, ba, lt);
            source.endBatch(RenderType.entityTranslucent(BAMBOO));
        }
        // its burner: an ember glowing in the wires across its ring, and the soft light of its little flame
        VertexConsumer ember = source.getBuffer(RenderType.entityTranslucent(BURNER));
        float e0 = c - 1.0F / 16, e1 = c + 1.0F / 16, ey0 = y0 - 1.5F / 16, ey1 = y0 - 0.5F / 16;
        cube(ember, p, e0, ey0, e0, e1, ey1, e1, Math.round(255 * Math.min(1.0F, paperAlpha * 1.2F)), full);
        source.endBatch(RenderType.entityTranslucent(BURNER));
        if (com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse()) {
            source.endBatch(); // (a shader pack lights its ember itself: no soft glows - drawn at once, they'd show as squares)
            return;
        }
        Vector3f[] cam = MachineRenderers.camera();
        VertexConsumer g = MachineRenderers.glows(source);
        MachineRenderers.glow(g, m, cam[0], cam[1], c, ey1 + 0.6F / 16, c, 0.16F * flame, 1.0F, 0.62F, 0.22F, 0.75F * flame * paperAlpha);
        MachineRenderers.glow(g, m, cam[0], cam[1], c, y0 + TALL * 0.35F, c, 0.5F, 1.0F, 0.8F, 0.5F, 0.18F * flame * paperAlpha);
        source.endBatch();
    }

    /** The four sides of a tapering band of sky, from half width {@code w0} at {@code y0} to {@code w1} at {@code y1}. */
    private static void taper(VertexConsumer vc, Matrix4f m, float c, float y0, float y1, float w0, float w1, int style) {
        float a0 = c - w0, b0 = c + w0, a1 = c - w1, b1 = c + w1;
        float[][][] faces = {
                {{a1, y1, a1}, {b1, y1, a1}, {b0, y0, a0}, {a0, y0, a0}},
                {{b1, y1, b1}, {a1, y1, b1}, {a0, y0, b0}, {b0, y0, b0}},
                {{a1, y1, b1}, {a1, y1, a1}, {a0, y0, a0}, {a0, y0, b0}},
                {{b1, y1, a1}, {b1, y1, b1}, {b0, y0, b0}, {b0, y0, a0}}};
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (float[][] f : faces) {
            for (int i = 0; i < 4; i++) {
                ShaderPaintRender.vertex(vc, m, f[i][0], f[i][1], f[i][2], uv[i][0], uv[i][1], style, 16);
            }
        }
    }

    /** The paper over a tapering band: its four sides, just outside the sky (texture rows v0 to v1, bottom to top). */
    private static void paperSides(VertexConsumer vc, PoseStack.Pose p, float c, float y0, float y1, float w0, float w1, int alpha, int light, float v0, float v1) {
        float a0 = c - w0, b0 = c + w0, a1 = c - w1, b1 = c + w1;
        float slope = (w1 - w0) / (y1 - y0); // (its sides lean out: their normals tilt down a little)
        float ny = -slope / (float) Math.sqrt(1 + slope * slope), nh = 1.0F / (float) Math.sqrt(1 + slope * slope);
        quadUv(vc, p, a0, y0, a0, b0, y0, a0, b1, y1, a1, a1, y1, a1, 0, ny, -nh, alpha, light, v0, v1);
        quadUv(vc, p, b0, y0, b0, a0, y0, b0, a1, y1, b1, b1, y1, b1, 0, ny, nh, alpha, light, v0, v1);
        quadUv(vc, p, a0, y0, b0, a0, y0, a0, a1, y1, a1, a1, y1, b1, -nh, ny, 0, alpha, light, v0, v1);
        quadUv(vc, p, b0, y0, a0, b0, y0, b0, b1, y1, b1, b1, y1, a1, nh, ny, 0, alpha, light, v0, v1);
    }

    private static void quadUv(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                               float x3, float y3, float z3, float nx, float ny, float nz, int alpha, int light, float v0, float v1) {
        corner(vc, p, x0, y0, z0, 0, 1 - v0, nx, ny, nz, alpha, light);
        corner(vc, p, x1, y1, z1, 1, 1 - v0, nx, ny, nz, alpha, light);
        corner(vc, p, x2, y2, z2, 1, 1 - v1, nx, ny, nz, alpha, light);
        corner(vc, p, x3, y3, z3, 0, 1 - v1, nx, ny, nz, alpha, light);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float nx, float ny, float nz, int alpha, int light) {
        quadUv(vc, p, x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3, nx, ny, nz, alpha, light, 0, 1);
    }

    private static void cube(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, int alpha, int light) {
        quad(vc, p, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, alpha, light);
        quad(vc, p, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, alpha, light);
        quad(vc, p, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1, alpha, light);
        quad(vc, p, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, 0, 0, 1, alpha, light);
        quad(vc, p, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1, 0, 0, alpha, light);
        quad(vc, p, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0, alpha, light);
    }

    private static void corner(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v, float nx, float ny, float nz, int alpha, int light) {
        vc.addVertex(p, x, y, z).setColor(255, 255, 255, alpha).setUv(u, v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(p, nx, ny, nz);
    }

    private static void box(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int style) {
        float[][][] faces = {
                {{x0, y1, z0}, {x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}},
                {{x1, y1, z1}, {x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}},
                {{x0, y1, z1}, {x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}},
                {{x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}},
                {{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}},
                {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}}};
        float[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (float[][] f : faces) {
            for (int i = 0; i < 4; i++) {
                ShaderPaintRender.vertex(vc, m, f[i][0], f[i][1], f[i][2], uv[i][0], uv[i][1], style, 16);
            }
        }
    }

    /**
     * Its light: every face of a block round it that faces it and that it can see, fading with distance (worked out at
     * each corner, so it fades smoothly across the faces).
     */
    /** A fingerprint of the blocks within its reach (any change - a block placed, broken or changed - changes it). */
    private static long blocksAround(Level level, BlockPos pos) {
        long h = 1125899906842597L;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dx = -REACH - 1; dx <= REACH + 1; dx++) {
            for (int dy = -REACH - 1; dy <= REACH + 1; dy++) {
                for (int dz = -REACH - 1; dz <= REACH + 1; dz++) {
                    at.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    h = 31 * h + System.identityHashCode(level.getBlockState(at));
                }
            }
        }
        return h;
    }

    private static void light(Level level, BlockPos pos, boolean hanging, Lit lit) {
        lit.faces.clear();
        Vec3 centre = Vec3.atLowerCornerOf(pos).add(0.5, hanging ? 0.38 : 0.31, 0.5);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), next = new BlockPos.MutableBlockPos();
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dy = -REACH; dy <= REACH; dy++) {
                for (int dz = -REACH; dz <= REACH; dz++) {
                    if (dx * dx + dy * dy + dz * dz > (REACH + 1) * (REACH + 1) || dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    at.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    BlockState st = level.getBlockState(at);
                    if (st.isAir() || !st.isSolidRender(level, at)) {
                        continue;
                    }
                    for (Direction d : Direction.values()) {
                        next.setWithOffset(at, d);
                        if (level.getBlockState(next).isSolidRender(level, next)) {
                            continue;
                        }
                        Vec3 mid = Vec3.atCenterOf(at).add(d.getStepX() * 0.5, d.getStepY() * 0.5, d.getStepZ() * 0.5);
                        Vec3 to = centre.subtract(mid);
                        if (to.x * d.getStepX() + to.y * d.getStepY() + to.z * d.getStepZ() <= 0.05) {
                            continue; // (facing away)
                        }
                        BlockHitResult hit = level.clip(new ClipContext(centre, mid.add(d.getStepX() * 0.02, d.getStepY() * 0.02, d.getStepZ() * 0.02),
                                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
                        if (hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(at) && !hit.getBlockPos().equals(pos)) {
                            continue; // (something in the way)
                        }
                        float[] f = face(at, d, pos, centre);
                        if (f[12] + f[13] + f[14] + f[15] > 0.004F) {
                            lit.faces.add(f); // (one its light doesn't reach - at the edge of its reach - not drawn at all)
                        }
                    }
                }
            }
        }
    }

    private static float[] face(BlockPos at, Direction d, BlockPos lantern, Vec3 centre) {
        float o = 0.003F, x0 = at.getX(), y0 = at.getY(), z0 = at.getZ();
        float[][] c = switch (d) {
            case UP -> new float[][] {{x0, y0 + 1 + o, z0}, {x0 + 1, y0 + 1 + o, z0}, {x0 + 1, y0 + 1 + o, z0 + 1}, {x0, y0 + 1 + o, z0 + 1}};
            case DOWN -> new float[][] {{x0, y0 - o, z0}, {x0, y0 - o, z0 + 1}, {x0 + 1, y0 - o, z0 + 1}, {x0 + 1, y0 - o, z0}};
            case NORTH -> new float[][] {{x0, y0, z0 - o}, {x0, y0 + 1, z0 - o}, {x0 + 1, y0 + 1, z0 - o}, {x0 + 1, y0, z0 - o}};
            case SOUTH -> new float[][] {{x0, y0, z0 + 1 + o}, {x0 + 1, y0, z0 + 1 + o}, {x0 + 1, y0 + 1, z0 + 1 + o}, {x0, y0 + 1, z0 + 1 + o}};
            case WEST -> new float[][] {{x0 - o, y0, z0}, {x0 - o, y0, z0 + 1}, {x0 - o, y0 + 1, z0 + 1}, {x0 - o, y0 + 1, z0}};
            case EAST -> new float[][] {{x0 + 1 + o, y0, z0}, {x0 + 1 + o, y0 + 1, z0}, {x0 + 1 + o, y0 + 1, z0 + 1}, {x0 + 1 + o, y0, z0 + 1}};
        };
        float[] f = new float[16];
        for (int i = 0; i < 4; i++) {
            float cx = c[i][0], cy = c[i][1], cz = c[i][2];
            double dist = Math.sqrt((cx - centre.x) * (cx - centre.x) + (cy - centre.y) * (cy - centre.y) + (cz - centre.z) * (cz - centre.z));
            float fade = (float) Math.max(0.0, 1.0 - dist / (REACH + 0.5));
            f[i * 3] = cx - lantern.getX();
            f[i * 3 + 1] = cy - lantern.getY();
            f[i * 3 + 2] = cz - lantern.getZ();
            f[12 + i] = fade * (0.35F + 0.65F * fade) * STRENGTH;
        }
        return f;
    }

    /** Drawn even when the lantern's own bit of the world is out of sight: its light on the walls you can see stays on. */
    @Override
    public boolean shouldRenderOffScreen(SkyLanternBlockEntity be) {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(SkyLanternBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(REACH + 1);
    }

    @Override
    public int getViewDistance() {
        return 64;
    }
}
