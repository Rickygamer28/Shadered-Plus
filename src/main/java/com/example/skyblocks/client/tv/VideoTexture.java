package com.example.skyblocks.client.tv;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL21;

/** A television's picture: a texture the newest frame is copied into (on the render thread). */
final class VideoTexture extends AbstractTexture {
    int width, height;

    @Override
    public void load(ResourceManager manager) {
    }

    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        // (kept filtered and mipmapped - not the blocky sampling its render type asks for)
        GlStateManager._bindTexture(getId());
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, width > 0 ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    /** Pictures uploaded so far, and at which of them its smaller copies (mipmaps) were last made. */
    private int uploads, mipsAt = -1;
    /** Its pixel buffer: the picture handed to the driver through it, which copies it on while the game goes on. */
    private int pbo;
    private boolean pboBroken;
    private static final com.example.skyblocks.client.GlCheck CHECK = new com.example.skyblocks.client.GlCheck();
    /** How many times the driver's been asked whether another mod left a pixel buffer bound; whether one ever was. */
    private static int asked;
    private static boolean sawOther;

    void upload(ByteBuffer rgba, int w, int h) {
        RenderSystem.assertOnRenderThread();
        if (rgba.remaining() < w * h * 4) {
            return;
        }
        // (another mod may have left a pixel buffer bound: put back after. Asked the first times, then now and then -
        // each question makes the game wait for the driver - and every time once one was seen)
        int other = 0;
        if (sawOther || asked < 16 || asked % 600 == 0) {
            other = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
            sawOther |= other != 0;
        }
        asked++;
        int id = getId();
        if (w != width || h != height) {
            TextureUtil.prepareImage(id, 0, w, h); // (its smaller copies gone with the old size: none till needed)
            width = w;
            height = h;
            mipsAt = -1;
        }
        GlStateManager._bindTexture(id);

        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        boolean sent = false;
        if (!pboBroken) {
            // through its pixel buffer: given fresh memory each time (the last picture may still be on its way), the
            // texture filled from it by the driver - no waiting for the graphics card to be done with the old one
            boolean checking = CHECK.begin();
            if (pbo == 0) {
                pbo = org.lwjgl.opengl.GL15.glGenBuffers();
            }
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, pbo);
            org.lwjgl.opengl.GL15.glBufferData(GL21.GL_PIXEL_UNPACK_BUFFER, rgba, org.lwjgl.opengl.GL15.GL_STREAM_DRAW);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            int error = CHECK.end(checking);
            if (error == GL11.GL_NO_ERROR) {
                sent = true;
            } else {
                pboBroken = true;
                com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Shadered+ TV: the picture couldn't go through a pixel buffer (GL error {}); uploaded directly from now on", error);
            }
        }
        if (!sent) {
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, rgba);
        }
        uploads++;
        if (other != 0) {
            GlStateManager._glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, other);
        }
    }

    /**
     * Its smaller copies (mipmaps: no shimmer from afar) made for the picture it has now - only when it's drawn small
     * enough to use them; seen big, the graphics card reads only the picture itself, and they aren't made.
     */
    void mipmapIfUsed(boolean used) {
        if (used && mipsAt != uploads && width > 0) {
            com.example.skyblocks.client.SmoothTexture.mipmap(getId());
            mipsAt = uploads;
        }
    }

    @Override
    public void releaseId() {
        int buffer = pbo;
        pbo = 0;
        if (buffer != 0) {
            if (RenderSystem.isOnRenderThread()) {
                org.lwjgl.opengl.GL15.glDeleteBuffers(buffer);
            } else {
                RenderSystem.recordRenderCall(() -> org.lwjgl.opengl.GL15.glDeleteBuffers(buffer));
            }
        }
        super.releaseId();
    }
}
