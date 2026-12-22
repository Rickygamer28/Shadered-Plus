package com.example.skyblocks.client;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/**
 * A copy of the depth of whatever is being drawn into now (the screen, a mirror's picture, a shader pack's target),
 * in a texture made in exactly that depth's own format - only then can it be copied. As the black hole does it.
 */
final class DepthCopy {
    private int tex, fbo, w, h, format;
    // (what the last framebuffer drawn into held: its depth's format - asked of the driver only when it's another one,
    // each question stalls it)
    private int knownDraw = -1, knownName = -1, knownType, knownFormat;
    private final GlCheck check = new GlCheck();
    private int uses;

    /** The copy's texture (valid after copy() said true). */
    int texture() {
        return tex;
    }

    /** Copies the depth of the framebuffer being drawn into (its viewport); false if it can't (nothing is changed then). */
    boolean copy() {
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try {
            int type, name, fmt;
            if (draw == knownDraw && draw != 0 && ++uses % 600 != 0) { // (asked again now and then all the same)
                type = knownType;
                name = knownName;
                fmt = knownFormat;
            } else {
            type = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
            name = type == GL11.GL_NONE ? 0 : GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
            if (type == GL11.GL_TEXTURE) {
                int prev = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, name);
                fmt = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prev);
            } else if (type == GL30.GL_RENDERBUFFER) {
                int prev = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
                GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, name);
                fmt = GL30.glGetRenderbufferParameteri(GL30.GL_RENDERBUFFER, GL30.GL_RENDERBUFFER_INTERNAL_FORMAT);
                GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, prev);
            } else {
                return false; // (the default framebuffer, or no depth at all: nothing to copy)
            }
            knownDraw = draw;
            knownType = type;
            knownName = name;
            knownFormat = fmt;
            check.reset();
            }
            int[] vp = new int[4];
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
            int vw = Math.max(vp[2], 1), vh = Math.max(vp[3], 1);
            boolean stencil = fmt == GL30.GL_DEPTH24_STENCIL8 || fmt == GL30.GL_DEPTH32F_STENCIL8 || fmt == GL30.GL_DEPTH_STENCIL;
            if (tex == 0 || w != vw || h != vh || format != fmt) {
                if (tex == 0) {
                    tex = GL11.glGenTextures();
                    fbo = GL30.glGenFramebuffers();
                }
                int prev = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
                int ext = stencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT;
                int ty = fmt == GL30.GL_DEPTH32F_STENCIL8 ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV : stencil ? GL30.GL_UNSIGNED_INT_24_8 : GL11.GL_FLOAT;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, fmt, vw, vh, 0, ext, ty, (java.nio.ByteBuffer) null);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prev);
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, stencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, tex, 0);
                GL11.glDrawBuffer(GL11.GL_NONE);
                GL11.glReadBuffer(GL11.GL_NONE);
                w = vw;
                h = vh;
                format = fmt;
                check.reset();
            }
            boolean checking = check.begin(); // (the first few times only)
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, draw);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo);
            GL30.glBlitFramebuffer(vp[0], vp[1], vp[0] + vw, vp[1] + vh, 0, 0, vw, vh, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
            boolean ok = check.end(checking) == GL11.GL_NO_ERROR;
            if (!ok) knownDraw = -1; // (asked again next time)
            return ok;
        } catch (RuntimeException e) {
            return false;
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        }
    }
}
